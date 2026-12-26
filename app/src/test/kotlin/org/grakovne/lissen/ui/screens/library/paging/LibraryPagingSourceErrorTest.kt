package org.grakovne.lissen.ui.screens.library.paging

import androidx.paging.PagingSource.LoadParams
import androidx.paging.PagingSource.LoadResult
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.grakovne.lissen.channel.common.OperationError
import org.grakovne.lissen.channel.common.OperationResult
import org.grakovne.lissen.common.LibraryOrderingConfiguration
import org.grakovne.lissen.common.LibraryOrderingDirection
import org.grakovne.lissen.common.LibraryOrderingOption
import org.grakovne.lissen.common.LibraryPagingException
import org.grakovne.lissen.common.MetadataFilterState
import org.grakovne.lissen.content.LissenMediaProvider
import org.grakovne.lissen.domain.AudibleRating
import org.grakovne.lissen.domain.Book
import org.grakovne.lissen.domain.Library
import org.grakovne.lissen.domain.LibraryEntry
import org.grakovne.lissen.domain.LibraryType
import org.grakovne.lissen.domain.PagedItems
import org.grakovne.lissen.domain.ServerRating
import org.grakovne.lissen.persistence.preferences.LibraryPreferences
import org.grakovne.lissen.viewmodel.LibraryViewModel
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class LibraryPagingSourceErrorTest {
  private val preferences =
    mockk<LibraryPreferences> {
      every { getPreferredLibrary() } returns Library("lib-1", "Library", LibraryType.LIBRARY)
      every { getLibraryOrdering() } returns LibraryOrderingConfiguration.default
      every { getMinimumRating() } returns 0.0
      every { getMinimumAudibleRating() } returns 0.0
      every { getMetadataFilter() } returns MetadataFilterState()
      every { isForceCache() } returns false
    }

  private val mediaChannel = mockk<LissenMediaProvider>()

  private val refreshParams: LoadParams<Int> = LoadParams.Refresh(key = null, loadSize = 20, placeholdersEnabled = false)

  @Test
  fun `default source surfaces network failure as load error`() =
    runTest {
      coEvery { mediaChannel.fetchLibrary(any(), any(), any()) } returns
        OperationResult.Error(OperationError.NetworkError)

      val source = LibraryDefaultPagingSource(preferences, mediaChannel) {}

      val result = source.load(refreshParams)

      assertTrue(result is LoadResult.Error)
      val error = (result as LoadResult.Error).throwable as LibraryPagingException
      assertEquals(OperationError.NetworkError, error.code)
    }

  @Test
  fun `default source returns page on success`() =
    runTest {
      val book = Book(id = "b1", subtitle = null, series = null, title = "Book", author = null)
      coEvery { mediaChannel.fetchLibrary(any(), any(), any()) } returns
        OperationResult.Success(
          PagedItems(items = listOf(LibraryEntry.BookEntry(book)), currentPage = 0, totalItems = 1),
        )

      var totalCount = 0
      val source = LibraryDefaultPagingSource(preferences, mediaChannel) { totalCount = it }

      val result = source.load(refreshParams)

      assertTrue(result is LoadResult.Page)
      assertEquals(1, (result as LoadResult.Page).data.size)
      assertEquals(1, totalCount)
    }

  @Test
  fun `default source applies both rating filters together`() =
    runTest {
      val strong =
        Book(
          id = "b1",
          subtitle = null,
          series = null,
          title = "Strong",
          author = null,
          serverRating = ServerRating(averageRating = 4.5),
          audibleRating = AudibleRating(averageRating = 4.1),
        )
      val weakAudible =
        Book(
          id = "b2",
          subtitle = null,
          series = null,
          title = "Weak Audible",
          author = null,
          serverRating = ServerRating(averageRating = 4.5),
          audibleRating = AudibleRating(averageRating = 3.9),
        )
      val unrated = Book(id = "b3", subtitle = null, series = null, title = "Unrated", author = null)

      every { preferences.getMinimumRating() } returns 4.0
      every { preferences.getMinimumAudibleRating() } returns 4.0

      coEvery { mediaChannel.fetchLibrary(any(), any(), any()) } returns
        OperationResult.Success(
          PagedItems(
            items = listOf(LibraryEntry.BookEntry(strong), LibraryEntry.BookEntry(weakAudible), LibraryEntry.BookEntry(unrated)),
            currentPage = 0,
            totalItems = 3,
          ),
        )

      val source = LibraryDefaultPagingSource(preferences, mediaChannel) {}

      val result = source.load(refreshParams) as LoadResult.Page

      // unrated b3 passes: a minimum-rating filter only excludes books rated below it
      assertEquals(listOf("b1", "b3"), result.data.map { (it as LibraryEntry.BookEntry).book.id })
    }

  @Test
  fun `minimum rating filter excludes only books rated below it`() =
    runTest {
      val below =
        Book(
          id = "b1",
          subtitle = null,
          series = null,
          title = "Below",
          author = null,
          serverRating = ServerRating(averageRating = 3.2),
        )
      val above =
        Book(
          id = "b2",
          subtitle = null,
          series = null,
          title = "Above",
          author = null,
          serverRating = ServerRating(averageRating = 4.8),
        )
      val unrated = Book(id = "b3", subtitle = null, series = null, title = "Unrated", author = null)

      every { preferences.getMinimumRating() } returns 4.0
      every { preferences.getMinimumAudibleRating() } returns 0.0

      coEvery { mediaChannel.fetchLibrary(any(), any(), any()) } returns
        OperationResult.Success(
          PagedItems(
            items = listOf(LibraryEntry.BookEntry(below), LibraryEntry.BookEntry(above), LibraryEntry.BookEntry(unrated)),
            currentPage = 0,
            totalItems = 3,
          ),
        )

      val source = LibraryDefaultPagingSource(preferences, mediaChannel) {}

      val result = source.load(refreshParams) as LoadResult.Page

      assertEquals(listOf("b2", "b3"), result.data.map { (it as LibraryEntry.BookEntry).book.id })
    }

  @Test
  fun `rating sort fetches every page and sorts by server rating with unrated last`() =
    runTest {
      val low =
        Book(
          id = "b1",
          subtitle = null,
          series = null,
          title = "Low",
          author = null,
          serverRating = ServerRating(averageRating = 3.2),
        )
      val high =
        Book(
          id = "b2",
          subtitle = null,
          series = null,
          title = "High",
          author = null,
          serverRating = ServerRating(averageRating = 4.8),
        )
      val unrated = Book(id = "b3", subtitle = null, series = null, title = "Unrated", author = null)

      every { preferences.getLibraryOrdering() } returns
        LibraryOrderingConfiguration(LibraryOrderingOption.SERVER_RATING, LibraryOrderingDirection.DESCENDING)

      coEvery { mediaChannel.fetchLibrary("lib-1", 20, 0) } returns
        OperationResult.Success(
          PagedItems(items = listOf(LibraryEntry.BookEntry(low), LibraryEntry.BookEntry(high)), currentPage = 0, totalItems = 3),
        )
      coEvery { mediaChannel.fetchLibrary("lib-1", 20, 1) } returns
        OperationResult.Success(
          PagedItems(items = listOf(LibraryEntry.BookEntry(unrated)), currentPage = 1, totalItems = 3),
        )

      var totalCount = 0
      val source = LibraryDefaultPagingSource(preferences, mediaChannel) { totalCount = it }

      val result = source.load(refreshParams) as LoadResult.Page

      assertEquals(listOf("b2", "b1", "b3"), result.data.map { (it as LibraryEntry.BookEntry).book.id })
      assertEquals(null, result.prevKey)
      assertEquals(null, result.nextKey)
      assertEquals(3, totalCount)
      coVerify(exactly = 2) { mediaChannel.fetchLibrary(any(), any(), any()) }
    }

  @Test
  fun `rating sort orders by audible rating ascending with unrated last`() =
    runTest {
      val low =
        Book(
          id = "b1",
          subtitle = null,
          series = null,
          title = "Low",
          author = null,
          audibleRating = AudibleRating(averageRating = 3.4),
        )
      val high =
        Book(
          id = "b2",
          subtitle = null,
          series = null,
          title = "High",
          author = null,
          audibleRating = AudibleRating(averageRating = 4.6),
        )
      val unrated = Book(id = "b3", subtitle = null, series = null, title = "Unrated", author = null)

      every { preferences.getLibraryOrdering() } returns
        LibraryOrderingConfiguration(LibraryOrderingOption.AUDIBLE_RATING, LibraryOrderingDirection.ASCENDING)

      coEvery { mediaChannel.fetchLibrary(any(), any(), any()) } returns
        OperationResult.Success(
          PagedItems(
            items = listOf(LibraryEntry.BookEntry(unrated), LibraryEntry.BookEntry(high), LibraryEntry.BookEntry(low)),
            currentPage = 0,
            totalItems = 3,
          ),
        )

      val source = LibraryDefaultPagingSource(preferences, mediaChannel) {}

      val result = source.load(refreshParams) as LoadResult.Page

      assertEquals(listOf("b1", "b2", "b3"), result.data.map { (it as LibraryEntry.BookEntry).book.id })
    }

  @Test
  fun `server sort keeps the paged behavior`() =
    runTest {
      val book = Book(id = "b1", subtitle = null, series = null, title = "Book", author = null)
      every { preferences.getLibraryOrdering() } returns
        LibraryOrderingConfiguration(LibraryOrderingOption.CREATED_AT, LibraryOrderingDirection.DESCENDING)

      coEvery { mediaChannel.fetchLibrary(any(), any(), any()) } returns
        OperationResult.Success(
          PagedItems(items = listOf(LibraryEntry.BookEntry(book)), currentPage = 0, totalItems = 1),
        )

      val source = LibraryDefaultPagingSource(preferences, mediaChannel) {}

      val result = source.load(refreshParams) as LoadResult.Page

      assertEquals(listOf("b1"), result.data.map { (it as LibraryEntry.BookEntry).book.id })
      assertEquals(1, result.nextKey)
    }

  @Test
  fun `search source surfaces network failure as load error`() =
    runTest {
      coEvery { mediaChannel.searchBooks(any(), any(), any()) } returns
        OperationResult.Error(OperationError.NetworkError)

      val source =
        LibrarySearchPagingSource(
          preferences = preferences,
          mediaChannel = mediaChannel,
          searchToken = "query",
          limit = 50,
        ) {}

      val result = source.load(refreshParams)

      assertTrue(result is LoadResult.Error)
      val error = (result as LoadResult.Error).throwable as LibraryPagingException
      assertEquals(OperationError.NetworkError, error.code)
    }

  @Test
  fun `search source returns page on success`() =
    runTest {
      val book = Book(id = "b1", subtitle = null, series = null, title = "Book", author = null)
      coEvery { mediaChannel.searchBooks(any(), any(), any()) } returns
        OperationResult.Success(listOf(book))

      val source =
        LibrarySearchPagingSource(
          preferences = preferences,
          mediaChannel = mediaChannel,
          searchToken = "query",
          limit = 50,
        ) {}

      val result = source.load(refreshParams)

      assertTrue(result is LoadResult.Page)
      assertEquals(1, (result as LoadResult.Page).data.size)
      assertEquals(1, (result as LoadResult.Page).nextKey)
    }

  @Test
  fun `search source loads author page second and excludes primary ids`() =
    runTest {
      val primary = Book(id = "b1", subtitle = null, series = null, title = "Primary", author = null)
      val byAuthor = Book(id = "b2", subtitle = null, series = null, title = "By Author", author = null)
      coEvery { mediaChannel.searchBooks(any(), any(), any()) } returns
        OperationResult.Success(listOf(primary))
      coEvery { mediaChannel.searchBooksByAuthors(any(), any(), any(), any()) } returns
        OperationResult.Success(listOf(byAuthor))

      val source =
        LibrarySearchPagingSource(
          preferences = preferences,
          mediaChannel = mediaChannel,
          searchToken = "query",
          limit = 50,
        ) {}

      val first = source.load(refreshParams) as LoadResult.Page
      assertEquals(1, first.data.size)

      val second =
        source.load(LoadParams.Append(key = 1, loadSize = 20, placeholdersEnabled = false)) as LoadResult.Page

      assertEquals(1, second.data.size)
      assertEquals(null, second.nextKey)
      coVerify { mediaChannel.searchBooksByAuthors(any(), any(), any(), setOf("b1")) }
    }

  @Test
  fun `search source loads author matches at once when the primary page is empty`() =
    runTest {
      val byAuthor = Book(id = "b2", subtitle = null, series = null, title = "By Author", author = null)
      coEvery { mediaChannel.searchBooks(any(), any(), any()) } returns
        OperationResult.Success(emptyList())
      coEvery { mediaChannel.searchBooksByAuthors(any(), any(), any(), any()) } returns
        OperationResult.Success(listOf(byAuthor))

      var totalCount = -1
      val source =
        LibrarySearchPagingSource(
          preferences = preferences,
          mediaChannel = mediaChannel,
          searchToken = "herbert",
          limit = 50,
        ) { totalCount = it }

      val result = source.load(refreshParams) as LoadResult.Page

      assertEquals(listOf("b2"), result.data.map { (it as LibraryEntry.BookEntry).book.id })
      assertEquals(null, result.prevKey)
      assertEquals(null, result.nextKey)
      assertEquals(1, totalCount)
      coVerify(exactly = 1) { mediaChannel.searchBooks(any(), any(), any()) }
      coVerify { mediaChannel.searchBooksByAuthors(any(), any(), any(), emptySet()) }
    }

  @Test
  fun `search pager config lets the author page load once the last result is shown`() {
    assertTrue(LibraryViewModel.searchPagingConfig().prefetchDistance >= 1)
  }

  @Test
  fun `search source returns empty page for a single-character query`() =
    runTest {
      val source =
        LibrarySearchPagingSource(
          preferences = preferences,
          mediaChannel = mediaChannel,
          searchToken = "а",
          limit = 50,
        ) {}

      val result = source.load(refreshParams)

      assertTrue(result is LoadResult.Page)
      assertEquals(0, (result as LoadResult.Page).data.size)
      coVerify(exactly = 0) { mediaChannel.searchBooks(any(), any(), any()) }
    }
}
