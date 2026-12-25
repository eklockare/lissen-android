package org.grakovne.lissen.ui.screens.library.paging

import androidx.paging.PagingState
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
}
