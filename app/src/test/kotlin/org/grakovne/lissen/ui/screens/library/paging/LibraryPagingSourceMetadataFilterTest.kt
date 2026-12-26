package org.grakovne.lissen.ui.screens.library.paging

import androidx.paging.PagingSource.LoadParams
import androidx.paging.PagingSource.LoadResult
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.grakovne.lissen.channel.common.OperationResult
import org.grakovne.lissen.common.LibraryOrderingConfiguration
import org.grakovne.lissen.common.MetadataFilterGroup
import org.grakovne.lissen.common.MetadataFilterOperator
import org.grakovne.lissen.common.MetadataFilterState
import org.grakovne.lissen.common.MetadataGroupSelection
import org.grakovne.lissen.common.MetadataTagValue
import org.grakovne.lissen.content.LissenMediaProvider
import org.grakovne.lissen.domain.Book
import org.grakovne.lissen.domain.Library
import org.grakovne.lissen.domain.LibraryEntry
import org.grakovne.lissen.domain.LibraryType
import org.grakovne.lissen.domain.PagedItems
import org.grakovne.lissen.persistence.preferences.LibraryPreferences
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class LibraryPagingSourceMetadataFilterTest {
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

  private fun book(
    id: String,
    moods: List<String> = emptyList(),
    genres: List<String> = emptyList(),
    cws: List<String> = emptyList(),
    tags: List<String> = emptyList(),
  ) = Book(
    id = id,
    subtitle = null,
    series = null,
    title = id,
    author = null,
    moods = moods,
    genres = genres,
    contentWarnings = cws,
    tags = tags,
  )

  private fun filter(
    moods: Set<String> = emptySet(),
    moodOperator: MetadataFilterOperator = MetadataFilterOperator.AND,
    genres: Set<String> = emptySet(),
    genreOperator: MetadataFilterOperator = MetadataFilterOperator.OR,
    cws: Set<String> = emptySet(),
    cwOperator: MetadataFilterOperator = MetadataFilterOperator.OR,
    groupsOperator: MetadataFilterOperator = MetadataFilterOperator.AND,
    query: String = "",
  ) = MetadataFilterState(
    groups =
      listOf(
        MetadataGroupSelection(MetadataFilterGroup.MOOD, moods, moodOperator),
        MetadataGroupSelection(MetadataFilterGroup.GENRE, genres, genreOperator),
        MetadataGroupSelection(MetadataFilterGroup.CONTENT_WARNING, cws, cwOperator),
      ),
    groupsOperator = groupsOperator,
    query = query,
  )

  private suspend fun loadWith(
    filter: MetadataFilterState,
    books: List<Book>,
    onMetadata: (Map<MetadataFilterGroup, List<MetadataTagValue>>) -> Unit = {},
  ): LoadResult<Int, LibraryEntry> {
    every { preferences.getMetadataFilter() } returns filter
    coEvery { mediaChannel.fetchLibrary(any(), any(), any()) } returns
      OperationResult.Success(
        PagedItems(
          items = books.map { LibraryEntry.BookEntry(it) },
          currentPage = 0,
          totalItems = books.size,
        ),
      )

    val source = LibraryDefaultPagingSource(preferences, mediaChannel, onLoadedMetadataChanged = onMetadata) {}
    return source.load(refreshParams)
  }

  private fun ids(result: LoadResult<Int, LibraryEntry>): List<String> =
    (result as LoadResult.Page).data.map { (it as LibraryEntry.BookEntry).book.id }

  @Test
  fun `mood AND group keeps only books with every selected mood`() =
    runTest {
      val books =
        listOf(
          book("both", moods = listOf("sad", "tense")),
          book("one", moods = listOf("sad")),
          book("none", moods = listOf("happy")),
        )

      val result = loadWith(filter(moods = setOf("sad", "tense")), books)

      assertEquals(listOf("both"), ids(result))
    }

  @Test
  fun `genre OR group keeps books with any selected genre`() =
    runTest {
      val books =
        listOf(
          book("fiction", genres = listOf("Fiction")),
          book("mystery", genres = listOf("Mystery")),
          book("horror", genres = listOf("Horror")),
        )

      val result = loadWith(filter(genres = setOf("fiction", "mystery")), books)

      assertEquals(listOf("fiction", "mystery"), ids(result))
    }

  @Test
  fun `groups ANDed together match eriks example`() =
    runTest {
      val books =
        listOf(
          book("match", moods = listOf("sad", "tense"), genres = listOf("fiction")),
          book("missing-mood", moods = listOf("sad"), genres = listOf("fiction")),
          book("missing-genre", moods = listOf("sad", "tense"), genres = listOf("horror")),
        )

      val result = loadWith(filter(moods = setOf("sad", "tense"), genres = setOf("fiction", "mystery")), books)

      assertEquals(listOf("match"), ids(result))
    }

  @Test
  fun `query box is ANDed with the chips`() =
    runTest {
      val books =
        listOf(
          book("both", moods = listOf("sad"), genres = listOf("fiction")),
          book("query-only", moods = listOf("sad"), genres = listOf("horror")),
        )

      val result = loadWith(filter(genres = setOf("fiction", "horror"), query = "mood=sad AND genre=fiction"), books)

      assertEquals(listOf("both"), ids(result))
    }

  @Test
  fun `group headers stay visible through the metadata filter`() =
    runTest {
      every { preferences.getMetadataFilter() } returns filter(moods = setOf("sad"))
      coEvery { mediaChannel.fetchLibrary(any(), any(), any()) } returns
        OperationResult.Success(
          PagedItems(
            items =
              listOf(
                LibraryEntry.SeriesEntry(id = "s1", title = "Series", author = null, bookCount = 1, coverItemIds = listOf("b1")),
                LibraryEntry.BookEntry(book("b1", moods = listOf("happy"))),
              ),
            currentPage = 0,
            totalItems = 2,
          ),
        )

      val source = LibraryDefaultPagingSource(preferences, mediaChannel) {}
      val result = source.load(refreshParams) as LoadResult.Page

      assertEquals(1, result.data.size)
      assertTrue(result.data.single() is LibraryEntry.SeriesEntry)
    }

  @Test
  fun `metadata filter is skipped in offline cache mode`() =
    runTest {
      every { preferences.isForceCache() } returns true
      val result = loadWith(filter(moods = setOf("sad")), listOf(book("b1", moods = listOf("happy"))))

      assertEquals(listOf("b1"), ids(result))
    }

  @Test
  fun `tags group filters on plain abs tags`() =
    runTest {
      val books =
        listOf(
          book("tagged", tags = listOf("Classic")),
          book("untagged"),
        )

      val result = loadWith(MetadataFilterState().withValueAdded(MetadataFilterGroup.TAGS, "classic"), books)

      assertEquals(listOf("tagged"), ids(result))
    }

  @Test
  fun `loaded metadata union is reported for the filter chips`() =
    runTest {
      var reported: Map<MetadataFilterGroup, List<MetadataTagValue>> = emptyMap()

      val books =
        listOf(
          book("b1", moods = listOf("Sad"), genres = listOf("Fiction")),
          book("b2", moods = listOf("Happy"), genres = listOf("Science Fiction"), cws = listOf("Violence"), tags = listOf("classic")),
        )

      loadWith(MetadataFilterState(), books) { reported = it }

      assertEquals(
        listOf(MetadataTagValue("happy", "Happy"), MetadataTagValue("sad", "Sad")),
        reported[MetadataFilterGroup.MOOD],
      )
      assertEquals(
        listOf(MetadataTagValue("fiction", "Fiction"), MetadataTagValue("science_fiction", "Science Fiction")),
        reported[MetadataFilterGroup.GENRE],
      )
      assertEquals(listOf(MetadataTagValue("violence", "Violence")), reported[MetadataFilterGroup.CONTENT_WARNING])
      assertEquals(listOf(MetadataTagValue("classic", "classic")), reported[MetadataFilterGroup.TAGS])
    }
}
