package org.grakovne.lissen.channel.audiobookshelf.library

import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.runBlocking
import org.grakovne.lissen.channel.audiobookshelf.common.api.AudioBookshelfRepository
import org.grakovne.lissen.channel.audiobookshelf.common.model.MediaProgressResponse
import org.grakovne.lissen.channel.audiobookshelf.common.model.user.UserResponse
import org.grakovne.lissen.channel.audiobookshelf.library.converter.LibraryCatalogConverter
import org.grakovne.lissen.channel.audiobookshelf.library.converter.LibrarySearchItemsConverter
import org.grakovne.lissen.channel.audiobookshelf.library.model.LibraryAuthorItem
import org.grakovne.lissen.channel.audiobookshelf.library.model.LibraryAuthorsResponse
import org.grakovne.lissen.channel.audiobookshelf.library.model.LibraryItem
import org.grakovne.lissen.channel.audiobookshelf.library.model.LibraryItemsResponse
import org.grakovne.lissen.channel.audiobookshelf.library.model.LibraryMetadata
import org.grakovne.lissen.channel.audiobookshelf.library.model.LibrarySeriesBook
import org.grakovne.lissen.channel.audiobookshelf.library.model.LibrarySeriesItem
import org.grakovne.lissen.channel.audiobookshelf.library.model.LibrarySeriesPageResponse
import org.grakovne.lissen.channel.audiobookshelf.library.model.Media
import org.grakovne.lissen.channel.common.OperationError
import org.grakovne.lissen.channel.common.OperationResult
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Test

class LibraryAudiobookshelfChannelTest {
  private val repository = mockk<AudioBookshelfRepository>()

  private val channel =
    LibraryAudiobookshelfChannel(
      hostProvider = mockk(relaxed = true),
      repository = repository,
      recentListeningResponseConverter = mockk(relaxed = true),
      preferences = mockk(relaxed = true),
      syncService = mockk(relaxed = true),
      sessionResponseConverter = mockk(relaxed = true),
      libraryResponseConverter = mockk(relaxed = true),
      connectionInfoResponseConverter = mockk(relaxed = true),
      bookmarksResponseConverter = mockk(relaxed = true),
      bookmarkItemResponseConverter = mockk(relaxed = true),
      libraryOrderingRequestConverter = mockk(relaxed = true),
      libraryFilteringRequestConverter = mockk(relaxed = true),
      libraryPageResponseConverter = mockk(relaxed = true),
      libraryCatalogConverter = LibraryCatalogConverter(),
      bookResponseConverter = mockk(relaxed = true),
      librarySearchItemsConverter = LibrarySearchItemsConverter(),
    )

  @Test
  fun `fetchSeriesItems collects books across all pages and stops once total is reached`() =
    runBlocking {
      coEvery { repository.fetchSeriesItems(LIBRARY, SERIES, any(), 0) } returns page((1..20).map { "b$it" }, total = 45)
      coEvery { repository.fetchSeriesItems(LIBRARY, SERIES, any(), 1) } returns page((21..40).map { "b$it" }, total = 45)
      coEvery { repository.fetchSeriesItems(LIBRARY, SERIES, any(), 2) } returns page((41..45).map { "b$it" }, total = 45)

      val result = channel.fetchSeriesItems(LIBRARY, SERIES)

      assertInstanceOf(OperationResult.Success::class.java, result)
      assertEquals((1..45).map { "b$it" }, (result as OperationResult.Success).data.map { it.id })

      coVerify(exactly = 1) { repository.fetchSeriesItems(LIBRARY, SERIES, any(), 0) }
      coVerify(exactly = 1) { repository.fetchSeriesItems(LIBRARY, SERIES, any(), 1) }
      coVerify(exactly = 1) { repository.fetchSeriesItems(LIBRARY, SERIES, any(), 2) }
      coVerify(exactly = 0) { repository.fetchSeriesItems(LIBRARY, SERIES, any(), 3) }
    }

  @Test
  fun `fetchSeriesItems fetches a single page when the series fits in one`() =
    runBlocking {
      coEvery { repository.fetchSeriesItems(LIBRARY, SERIES, any(), 0) } returns page(listOf("b1", "b2", "b3"), total = 3)

      val result = channel.fetchSeriesItems(LIBRARY, SERIES) as OperationResult.Success
      assertEquals(listOf("b1", "b2", "b3"), result.data.map { it.id })

      coVerify(exactly = 1) { repository.fetchSeriesItems(LIBRARY, SERIES, any(), any()) }
    }

  @Test
  fun `fetchSeriesItems stops when a page comes back empty even if total is larger`() =
    runBlocking {
      coEvery { repository.fetchSeriesItems(LIBRARY, SERIES, any(), 0) } returns page((1..20).map { "b$it" }, total = 100)
      coEvery { repository.fetchSeriesItems(LIBRARY, SERIES, any(), 1) } returns page(emptyList(), total = 100)

      val result = channel.fetchSeriesItems(LIBRARY, SERIES) as OperationResult.Success
      assertEquals((1..20).map { "b$it" }, result.data.map { it.id })

      coVerify(exactly = 1) { repository.fetchSeriesItems(LIBRARY, SERIES, any(), 1) }
      coVerify(exactly = 0) { repository.fetchSeriesItems(LIBRARY, SERIES, any(), 2) }
    }

  @Test
  fun `fetchSeriesItems propagates an error from a later page`() =
    runBlocking {
      coEvery { repository.fetchSeriesItems(LIBRARY, SERIES, any(), 0) } returns page((1..20).map { "b$it" }, total = 45)
      coEvery { repository.fetchSeriesItems(LIBRARY, SERIES, any(), 1) } returns OperationResult.Error(OperationError.NetworkError)

      val result = channel.fetchSeriesItems(LIBRARY, SERIES)

      assertInstanceOf(OperationResult.Error::class.java, result)
      assertEquals(OperationError.NetworkError, (result as OperationResult.Error).code)
      coVerify(exactly = 0) { repository.fetchSeriesItems(LIBRARY, SERIES, any(), 2) }
    }

  @Test
  fun `fetchCatalog pulls every page of series and authors and attaches books by author name`() =
    runBlocking {
      val books =
        listOf(
          item("b1", author = "Frank Herbert"),
          item("b2", author = "Brian Herbert, Kevin J. Anderson"),
          item("b3", author = "Martin Luther King, Jr."),
          item("b4", author = null),
        )
      coEvery { repository.fetchLibraryItems(LIBRARY, 0, 0, any(), any(), null, false) } returns
        OperationResult.Success(LibraryItemsResponse(books, page = 0, total = books.size))
      coEvery { repository.fetchLibrarySeries(LIBRARY, any(), 0) } returns
        OperationResult.Success(LibrarySeriesPageResponse(listOf(series("s1", "b1")), total = 2))
      coEvery { repository.fetchLibrarySeries(LIBRARY, any(), 1) } returns
        OperationResult.Success(LibrarySeriesPageResponse(listOf(series("s2", "b2", "missing")), total = 2))
      coEvery { repository.fetchLibraryAuthors(LIBRARY, any(), 0) } returns
        OperationResult.Success(
          LibraryAuthorsResponse(
            results =
              listOf(
                LibraryAuthorItem("a1", "Frank Herbert", 1, "Herbert, Frank"),
                LibraryAuthorItem("a2", "Kevin J. Anderson", 1, "Anderson, Kevin J."),
                LibraryAuthorItem("a3", "Martin Luther King, Jr.", 1),
                LibraryAuthorItem("a4", "Herbert", 0),
              ),
            page = 0,
            total = 4,
          ),
        )
      coEvery { repository.fetchUserInfoResponse() } returns
        OperationResult.Success(
          UserResponse(
            listOf(
              MediaProgressResponse("b1", null, 10.0, isFinished = true, lastUpdate = 1L, progress = 1.0),
              MediaProgressResponse("b2", null, 10.0, isFinished = false, lastUpdate = 1L, progress = 0.5),
            ),
          ),
        )

      val catalog = (channel.fetchCatalog(LIBRARY) as OperationResult.Success).data

      assertEquals(listOf("b1", "b2", "b3", "b4"), catalog.books.map { it.id })
      assertEquals(listOf("s1", "s2"), catalog.series.map { it.id })
      assertEquals(listOf("b2"), catalog.series[1].bookIds)
      assertEquals(
        mapOf("a1" to listOf("b1"), "a2" to listOf("b2"), "a3" to listOf("b3"), "a4" to emptyList()),
        catalog.authors.associate { it.id to it.bookIds },
      )
      assertEquals("Herbert, Frank", catalog.authors[0].nameSort)
      assertEquals(setOf("b1"), catalog.finishedBookIds)
    }

  @Test
  fun `fetchCatalog fails when any part of the catalog fails`() =
    runBlocking {
      coEvery { repository.fetchLibraryItems(LIBRARY, 0, 0, any(), any(), null, false) } returns
        OperationResult.Success(LibraryItemsResponse(emptyList(), page = 0, total = 0))
      coEvery { repository.fetchLibrarySeries(LIBRARY, any(), any()) } returns OperationResult.Error(OperationError.NetworkError)
      coEvery { repository.fetchLibraryAuthors(LIBRARY, any(), any()) } returns
        OperationResult.Success(LibraryAuthorsResponse(emptyList(), page = 0, total = 0))
      coEvery { repository.fetchUserInfoResponse() } returns OperationResult.Success(UserResponse(emptyList()))

      val result = channel.fetchCatalog(LIBRARY)

      assertEquals(OperationError.NetworkError, (result as OperationResult.Error).code)
    }

  private fun series(
    id: String,
    vararg bookIds: String,
  ) = LibrarySeriesItem(id = id, name = "Series $id", books = bookIds.map { LibrarySeriesBook(it) })

  private fun page(
    ids: List<String>,
    total: Int,
  ): OperationResult<LibraryItemsResponse> =
    OperationResult.Success(
      LibraryItemsResponse(
        results = ids.map { item(it) },
        page = 0,
        total = total,
      ),
    )

  private fun item(
    id: String,
    author: String? = "Frank Herbert",
  ): LibraryItem =
    LibraryItem(
      id = id,
      media =
        Media(
          numChapters = null,
          metadata =
            LibraryMetadata(
              title = "Title $id",
              subtitle = null,
              seriesName = "Dune",
              authorName = author,
            ),
        ),
    )

  companion object {
    private const val LIBRARY = "lib-1"
    private const val SERIES = "ser-1"
  }
}
