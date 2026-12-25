package org.grakovne.lissen.ui.screens.library.paging

import androidx.paging.PagingState
import org.grakovne.lissen.channel.common.OperationResult
import org.grakovne.lissen.channel.common.OperationResult.Success
import org.grakovne.lissen.common.LibraryOrderingConfiguration
import org.grakovne.lissen.common.LibraryOrderingDirection
import org.grakovne.lissen.common.LibraryOrderingOption
import org.grakovne.lissen.common.LibraryPagingException
import org.grakovne.lissen.common.LibraryPagingSource
import org.grakovne.lissen.content.LissenMediaProvider
import org.grakovne.lissen.domain.LibraryEntry
import org.grakovne.lissen.persistence.preferences.LibraryPreferences

class LibraryDefaultPagingSource(
  private val preferences: LibraryPreferences,
  private val mediaChannel: LissenMediaProvider,
  onTotalCountChanged: (Int) -> Unit,
) : LibraryPagingSource<LibraryEntry>(onTotalCountChanged) {
  override fun getRefreshKey(state: PagingState<Int, LibraryEntry>) =
    state
      .anchorPosition
      ?.let { anchorPosition ->
        state
          .closestPageToPosition(anchorPosition)
          ?.prevKey
          ?.plus(1)
          ?: state.closestPageToPosition(anchorPosition)?.nextKey?.minus(1)
      }

  override suspend fun load(params: LoadParams<Int>): LoadResult<Int, LibraryEntry> {
    val libraryId =
      preferences
        .getPreferredLibrary()
        ?.id
        ?: return LoadResult.Page(emptyList(), null, null)

    val ordering = preferences.getLibraryOrdering()

    if (ordering.option in RATING_SORTED_OPTIONS) {
      return loadRatingSorted(libraryId, ordering, params)
    }

    return mediaChannel
      .fetchLibrary(
        libraryId = libraryId,
        pageSize = params.loadSize,
        pageNumber = params.key ?: 0,
      ).fold(
        onSuccess = { result ->
          val nextPage = if (result.items.isEmpty()) null else result.currentPage + 1
          val prevKey = if (result.currentPage == 0) null else result.currentPage - 1

          onTotalCountChanged.invoke(result.totalItems)

          LoadResult.Page(
            // Local-only rating filter: the offline cache keeps no ratings, so it would hide everything.
            data = filterByRating(result.items),
            prevKey = prevKey,
            nextKey = nextPage,
          )
        },
        onFailure = {
          LoadResult.Error(LibraryPagingException(it.code, it.message))
        },
      )
  }

  // Plus-fork ratings have no server-side sort column, so rating sorts are local-only:
  // the whole library is fetched, sorted here and returned as a single page. In the
  // offline cache nothing is rated, so such a sort keeps the cached (title) order.
  private suspend fun loadRatingSorted(
    libraryId: String,
    ordering: LibraryOrderingConfiguration,
    params: LoadParams<Int>,
  ): LoadResult<Int, LibraryEntry> =
    fetchAllLibraryEntries(
      libraryId = libraryId,
      pageSize = params.loadSize,
      pageNumber = 0,
    ).fold(
      onSuccess = { entries ->
        onTotalCountChanged.invoke(entries.size)

        LoadResult.Page(
          data = filterByRating(sortByRating(entries, ordering)),
          prevKey = null,
          nextKey = null,
        )
      },
      onFailure = {
        LoadResult.Error(LibraryPagingException(it.code, it.message))
      },
    )

  private suspend fun fetchAllLibraryEntries(
    libraryId: String,
    pageSize: Int,
    pageNumber: Int,
    acc: List<LibraryEntry> = emptyList(),
  ): OperationResult<List<LibraryEntry>> =
    mediaChannel
      .fetchLibrary(
        libraryId = libraryId,
        pageSize = pageSize,
        pageNumber = pageNumber,
      ).flatMap { page ->
        val entries = acc + page.items

        when {
          page.items.isEmpty() || entries.size >= page.totalItems -> Success(entries)
          else -> fetchAllLibraryEntries(libraryId, pageSize, pageNumber + 1, entries)
        }
      }

  // Unrated books (and non-book entries like series headers) sort last in both directions.
  private fun sortByRating(
    entries: List<LibraryEntry>,
    ordering: LibraryOrderingConfiguration,
  ): List<LibraryEntry> {
    fun rating(entry: LibraryEntry): Double? {
      val book = (entry as? LibraryEntry.BookEntry)?.book ?: return null

      return when (ordering.option) {
        LibraryOrderingOption.SERVER_RATING -> book.serverRating?.averageRating
        else -> book.audibleRating?.averageRating
      }
    }

    val (rated, unrated) = entries.partition { rating(it) != null }

    val sorted =
      when (ordering.direction) {
        LibraryOrderingDirection.ASCENDING -> rated.sortedBy { rating(it) }
        LibraryOrderingDirection.DESCENDING -> rated.sortedByDescending { rating(it) }
      }

    return sorted + unrated
  }

  // Group headers (series, authors, ...) carry no single rating and stay visible.
  private fun filterByRating(entries: List<LibraryEntry>): List<LibraryEntry> {
    val minimumServerRating = preferences.getMinimumRating()
    val minimumAudibleRating = preferences.getMinimumAudibleRating()

    // Both filters apply (AND); either being off means that side passes everything.
    if ((minimumServerRating <= 0.0 && minimumAudibleRating <= 0.0) || preferences.isForceCache()) {
      return entries
    }

    return entries.filter { entry ->
      entry !is LibraryEntry.BookEntry ||
        (
          (minimumServerRating <= 0.0 || (entry.book.serverRating?.averageRating ?: 0.0) >= minimumServerRating) &&
            (minimumAudibleRating <= 0.0 || (entry.book.audibleRating?.averageRating ?: 0.0) >= minimumAudibleRating)
        )
    }
  }

  private companion object {
    val RATING_SORTED_OPTIONS =
      setOf(LibraryOrderingOption.SERVER_RATING, LibraryOrderingOption.AUDIBLE_RATING)
  }
}
