package org.grakovne.lissen.channel.common

import android.net.Uri
import okhttp3.OkHttpClient
import okio.Buffer
import org.grakovne.lissen.channel.audiobookshelf.Host
import org.grakovne.lissen.domain.Book
import org.grakovne.lissen.domain.Bookmark
import org.grakovne.lissen.domain.CreateBookmarkRequest
import org.grakovne.lissen.domain.DetailedItem
import org.grakovne.lissen.domain.Library
import org.grakovne.lissen.domain.LibraryCatalog
import org.grakovne.lissen.domain.LibraryType
import org.grakovne.lissen.domain.PagedItems
import org.grakovne.lissen.domain.PlaybackProgress
import org.grakovne.lissen.domain.PlaybackSession
import org.grakovne.lissen.domain.RecentBook

interface MediaChannel {
  fun getLibraryType(): LibraryType

  fun provideFileUri(
    libraryItemId: String,
    fileId: String,
  ): Uri

  fun provideDownloadClient(): OkHttpClient?

  suspend fun syncProgress(
    sessionId: String,
    progress: PlaybackProgress,
    timeListened: Double,
  ): OperationResult<Unit>

  suspend fun updateListenedState(
    itemId: String,
    isFinished: Boolean,
  ): OperationResult<Unit>

  suspend fun fetchBookCover(
    bookId: String,
    width: Int? = null,
  ): OperationResult<Buffer>

  suspend fun fetchAuthorCover(
    authorId: String,
    width: Int? = null,
  ): OperationResult<Buffer> = OperationResult.Error(OperationError.InternalError)

  suspend fun fetchBooks(
    libraryId: String,
    pageSize: Int,
    pageNumber: Int,
  ): OperationResult<PagedItems<Book>>

  /** The whole library in one snapshot, for local browsing. See [LibraryCatalog]. */
  suspend fun fetchCatalog(libraryId: String): OperationResult<LibraryCatalog> = OperationResult.Error(OperationError.InternalError)

  suspend fun fetchSeriesItems(
    libraryId: String,
    seriesId: String,
  ): OperationResult<List<Book>> = OperationResult.Success(emptyList())

  suspend fun fetchAuthorBooks(
    libraryId: String,
    authorId: String,
  ): OperationResult<List<Book>> = OperationResult.Success(emptyList())

  suspend fun searchBooks(
    libraryId: String,
    query: String,
    limit: Int,
  ): OperationResult<List<Book>>

  suspend fun fetchLibraries(): OperationResult<List<Library>>

  suspend fun startPlayback(
    bookId: String,
    episodeId: String,
    supportedMimeTypes: List<String>,
    deviceId: String,
    forceTranscode: Boolean = false,
  ): OperationResult<PlaybackSession>

  fun fetchConnectionHost(): OperationResult<Host>

  suspend fun fetchConnectionInfo(): OperationResult<ConnectionInfo>

  suspend fun fetchRecentListenedBooks(libraryId: String): OperationResult<List<RecentBook>>

  suspend fun fetchBook(bookId: String): OperationResult<DetailedItem>

  suspend fun fetchBookmarks(libraryItemId: String): OperationResult<List<Bookmark>>

  suspend fun dropBookmark(bookmark: Bookmark): OperationResult<Unit>

  suspend fun createBookmark(request: CreateBookmarkRequest): OperationResult<Bookmark>
}
