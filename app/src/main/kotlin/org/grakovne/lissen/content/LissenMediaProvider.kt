package org.grakovne.lissen.content

import android.net.Uri
import org.grakovne.lissen.channel.audiobookshelf.AudiobookshelfChannelProvider
import org.grakovne.lissen.channel.common.ChannelAuthService
import org.grakovne.lissen.channel.common.MediaChannel
import org.grakovne.lissen.channel.common.OperationError
import org.grakovne.lissen.channel.common.OperationResult
import org.grakovne.lissen.common.NetworkService
import org.grakovne.lissen.content.cache.persistent.LocalCacheRepository
import org.grakovne.lissen.content.cache.temporary.CachedBookmarkProvider
import org.grakovne.lissen.content.cache.temporary.CachedCoverProvider
import org.grakovne.lissen.content.catalog.LibraryCatalogQuery
import org.grakovne.lissen.content.catalog.LibraryCatalogRepository
import org.grakovne.lissen.content.folder.FolderRepository
import org.grakovne.lissen.domain.Book
import org.grakovne.lissen.domain.Bookmark
import org.grakovne.lissen.domain.DetailedItem
import org.grakovne.lissen.domain.Library
import org.grakovne.lissen.domain.LibraryCatalog
import org.grakovne.lissen.domain.LibraryEntry
import org.grakovne.lissen.domain.LibraryType
import org.grakovne.lissen.domain.PagedItems
import org.grakovne.lissen.domain.PlaybackProgress
import org.grakovne.lissen.domain.PlaybackSession
import org.grakovne.lissen.domain.RecentBook
import org.grakovne.lissen.domain.UserAccount
import org.grakovne.lissen.domain.isSame
import org.grakovne.lissen.persistence.preferences.LissenSharedPreferences
import timber.log.Timber
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class LissenMediaProvider
  @Inject
  constructor(
    private val preferences: LissenSharedPreferences,
    private val channelProvider: AudiobookshelfChannelProvider,
    private val localCacheRepository: LocalCacheRepository,
    private val cachedCoverProvider: CachedCoverProvider,
    private val cachedBookmarkProvider: CachedBookmarkProvider,
    private val folderRepository: FolderRepository,
    private val networkService: NetworkService,
    private val catalogRepository: LibraryCatalogRepository,
  ) {
    suspend fun dropBookmark(bookmark: Bookmark) {
      Timber.d("Dropping bookmark for ${bookmark.libraryItemId} at position=${bookmark.totalPosition.toInt()}s")
      cachedBookmarkProvider.dropBookmark(bookmark = bookmark)
    }

    suspend fun createBookmark(
      title: String,
      libraryItemId: String,
      totalPosition: Double,
    ): Bookmark {
      Timber.d("Creating bookmark for $libraryItemId at position=${totalPosition.toInt()}s")
      return cachedBookmarkProvider
        .createBookmark(
          title = title,
          libraryItemId = libraryItemId,
          totalTime = totalPosition,
        )
    }

    suspend fun provideBookmarks(playingItemId: String): List<Bookmark> =
      cachedBookmarkProvider
        .provideBookmarks(playingItemId)
        .sortedByDescending { it.createdAt }
        .fold(emptyList()) { acc, item -> if (acc.any { it.isSame(item) }) acc else acc + item }

    suspend fun updateAndProvideBookmarks(playingItemId: String): List<Bookmark> =
      cachedBookmarkProvider
        .fetchBookmarks(playingItemId)
        .sortedByDescending { it.createdAt }
        .fold(emptyList()) { acc, b -> if (acc.any { it.isSame(b) }) acc else acc + b }

    fun provideFileUri(
      libraryItemId: String,
      chapterId: String,
      negotiatedRemoteUri: Uri? = null,
      negotiatedRemoteMimeType: String? = null,
    ): OperationResult<Uri> {
      Timber.d("Resolving file URI: bookId=$libraryItemId, chapterId=$chapterId")

      return when (useLocalCache()) {
        true -> {
          localCacheRepository
            .provideFileUri(libraryItemId, chapterId)
            ?.let { OperationResult.Success(it) }
            ?: OperationResult.Error(OperationError.InternalError)
        }

        false -> {
          negotiatedRemoteUri
            ?.takeIf { negotiatedRemoteMimeType.isHlsMimeType() }
            ?.let { OperationResult.Success(it) }
            ?: localCacheRepository
              .provideFileUri(libraryItemId, chapterId)
              ?.let { OperationResult.Success(it) }
            ?: negotiatedRemoteUri
              ?.let { OperationResult.Success(it) }
            ?: providePreferredChannel()
              .provideFileUri(libraryItemId, chapterId)
              .let { OperationResult.Success(it) }
        }
      }
    }

    private fun String?.isHlsMimeType(): Boolean =
      this.equals("application/vnd.apple.mpegurl", ignoreCase = true) ||
        this.equals("application/x-mpegurl", ignoreCase = true)

    suspend fun syncProgress(
      sessionId: String,
      detailedItem: DetailedItem,
      progress: PlaybackProgress,
      timeListened: Double,
    ): OperationResult<Unit> {
      Timber.d(
        "Syncing progress: bookId=${detailedItem.id}, totalTime=${progress.currentTotalTime.toInt()}s, listened=${timeListened.toInt()}s",
      )

      localCacheRepository.syncProgress(detailedItem, progress)

      // Downloads is a library filter, not an offline switch: progress still reaches ABS whenever
      // the server is reachable. While automatically offline, report the sync as not delivered so
      // the listened time keeps accumulating and goes out with the first successful sync.
      if (networkService.offline.value) {
        return OperationResult.Error(OperationError.NetworkError)
      }

      return providePreferredChannel()
        .syncProgress(sessionId, progress, timeListened)
        .trackAvailability()
    }

    suspend fun markAsListened(
      itemId: String,
      isFinished: Boolean,
    ): OperationResult<Unit> {
      Timber.d("Marking as listened: bookId=$itemId, isFinished=$isFinished")

      localCacheRepository.updateFinishedState(itemId, isFinished)
      catalogRepository.updateFinished(itemId, isFinished)

      return when (useLocalCache()) {
        true -> {
          OperationResult.Success(Unit)
        }

        false -> {
          providePreferredChannel()
            .updateListenedState(itemId, isFinished)
            .trackAvailability()
            .let { result ->
              if (result is OperationResult.Error && result.code == OperationError.NetworkError) {
                OperationResult.Success(Unit)
              } else {
                result
              }
            }
        }
      }
    }

    /** [width] bounds the ABS response for list-sized artwork; null asks for the original. */
    suspend fun fetchBookCover(
      bookId: String,
      width: Int? = null,
    ): OperationResult<File> {
      Timber.d("Fetching book cover: bookId=$bookId, width=${width ?: "original"}")
      return when (useLocalCache()) {
        true -> {
          // Downloaded covers are stored at full quality; width only shapes remote requests.
          localCacheRepository.fetchBookCover(bookId)
        }

        false -> {
          cachedCoverProvider.provideCover(
            channel = providePreferredChannel(),
            itemId = bookId,
            width = width,
          )
        }
      }
    }

    suspend fun fetchAuthorCover(
      authorId: String,
      width: Int? = null,
    ): OperationResult<File> {
      Timber.d("Fetching author cover: authorId=$authorId, width=${width ?: "original"}")
      return when (useLocalCache()) {
        true -> {
          localCacheRepository.fetchAuthorCover(authorId)
        }

        false -> {
          cachedCoverProvider.provideAuthorCover(
            channel = providePreferredChannel(),
            authorId = authorId,
            width = width,
          )
        }
      }
    }

    suspend fun searchBooks(
      libraryId: String,
      query: String,
      limit: Int,
    ): OperationResult<List<Book>> {
      Timber.d("Searching books: libraryId=$libraryId, query='$query'")

      if (useLocalCache()) {
        return localCacheRepository.searchBooks(libraryId = libraryId, query = query)
      }

      catalogRepository.cached(libraryId)?.let { catalog ->
        return OperationResult.Success(LibraryCatalogQuery.search(catalog, query, catalogOptions()))
      }

      val foldedIds = folderRepository.foldedBookIds()
      return providePreferredChannel()
        .searchBooks(
          libraryId = libraryId,
          query = query,
          limit = limit,
        ).map { books -> books.filterNot { it.id in foldedIds } }
        .fallbackOnNetworkError { localCacheRepository.searchBooks(libraryId = libraryId, query = query) }
    }

    suspend fun fetchBooks(
      libraryId: String,
      pageSize: Int,
      pageNumber: Int,
    ): OperationResult<PagedItems<Book>> {
      Timber.d("Fetching books: libraryId=$libraryId, page=$pageNumber, pageSize=$pageSize")

      if (useLocalCache()) {
        return localCacheRepository.fetchBooks(libraryId = libraryId, pageSize = pageSize, pageNumber = pageNumber)
      }

      return catalogRepository
        .get(libraryId)
        .map { catalog ->
          LibraryCatalogQuery
            .books(catalog, catalogOptions().copy(prioritizedIds = emptySet()))
            .page(pageSize, pageNumber)
        }.fallbackOnNetworkError {
          localCacheRepository.fetchBooks(libraryId = libraryId, pageSize = pageSize, pageNumber = pageNumber)
        }
    }

    /**
     * Online, the whole library is served from the local [LibraryCatalog] snapshot: grouping,
     * ordering, folders, hide-completed, and downloaded-first are all applied in memory, so every
     * page after the first sync is instant. Downloads mode and automatic offline mode keep using
     * the downloaded-books cache.
     */
    suspend fun fetchLibrary(
      libraryId: String,
      pageSize: Int,
      pageNumber: Int,
    ): OperationResult<PagedItems<LibraryEntry>> {
      Timber.d("Fetching library: libraryId=$libraryId, page=$pageNumber, pageSize=$pageSize")

      if (useLocalCache()) {
        return localCacheRepository.fetchLibrary(
          libraryId = libraryId,
          pageSize = pageSize,
          pageNumber = pageNumber,
          libraryGrouping = preferences.getLibraryGrouping(),
        )
      }

      return catalogRepository
        .get(libraryId)
        .map { catalog -> catalogEntries(catalog, catalogOptions()).page(pageSize, pageNumber) }
        .fallbackOnNetworkError {
          localCacheRepository.fetchLibrary(
            libraryId = libraryId,
            pageSize = pageSize,
            pageNumber = pageNumber,
            libraryGrouping = preferences.getLibraryGrouping(),
          )
        }
    }

    @Volatile
    private var entriesMemo: EntriesMemo? = null

    /** Paging asks for one page at a time; compute the full ordered list once per catalog/options. */
    private fun catalogEntries(
      catalog: LibraryCatalog,
      options: LibraryCatalogQuery.Options,
    ): List<LibraryEntry> {
      entriesMemo
        ?.takeIf { it.catalog === catalog && it.options == options }
        ?.let { return it.entries }

      return LibraryCatalogQuery
        .entries(catalog, options)
        .also { entriesMemo = EntriesMemo(catalog, options, it) }
    }

    private class EntriesMemo(
      val catalog: LibraryCatalog,
      val options: LibraryCatalogQuery.Options,
      val entries: List<LibraryEntry>,
    )

    private suspend fun catalogOptions() =
      LibraryCatalogQuery.Options(
        grouping = preferences.getLibraryGrouping(),
        ordering = preferences.getLibraryOrdering(),
        hideCompleted = preferences.getHideCompleted(),
        foldedIds = folderRepository.foldedBookIds(),
        prioritizedIds =
          when (preferences.getDownloadedFirst()) {
            true -> localCacheRepository.fetchCachedBookIds()
            false -> emptySet()
          },
        authorThreshold = preferences.getAuthorGroupingThreshold(),
      )

    private fun <T> List<T>.page(
      pageSize: Int,
      pageNumber: Int,
    ): PagedItems<T> =
      PagedItems(
        items = drop(pageNumber * pageSize).take(pageSize),
        currentPage = pageNumber,
        totalItems = size,
      )

    suspend fun fetchSeriesItems(
      libraryId: String,
      seriesId: String,
    ): OperationResult<List<Book>> {
      Timber.d("Fetching series items: libraryId=$libraryId, seriesId=$seriesId")

      if (useLocalCache()) {
        return localCacheRepository.fetchSeriesItems(libraryId = libraryId, seriesId = seriesId)
      }

      catalogRepository
        .cached(libraryId)
        ?.let { LibraryCatalogQuery.seriesBooks(it, seriesId, catalogOptions()) }
        ?.let { return OperationResult.Success(it) }

      val foldedIds = folderRepository.foldedBookIds()
      return providePreferredChannel()
        .fetchSeriesItems(libraryId = libraryId, seriesId = seriesId)
        .map { books -> books.filterNot { it.id in foldedIds } }
        .fallbackOnNetworkError {
          localCacheRepository.fetchSeriesItems(libraryId = libraryId, seriesId = seriesId)
        }
    }

    suspend fun fetchAuthorBooks(
      libraryId: String,
      authorId: String,
    ): OperationResult<List<Book>> {
      Timber.d("Fetching author books: libraryId=$libraryId, authorId=$authorId")

      if (useLocalCache()) {
        return localCacheRepository.fetchAuthorItems(libraryId = libraryId, authorId = authorId)
      }

      catalogRepository
        .cached(libraryId)
        ?.let { LibraryCatalogQuery.authorBooks(it, authorId, catalogOptions()) }
        ?.let { return OperationResult.Success(it) }

      val foldedIds = folderRepository.foldedBookIds()
      return providePreferredChannel()
        .fetchAuthorBooks(libraryId = libraryId, authorId = authorId)
        .map { books -> books.filterNot { it.id in foldedIds } }
        .fallbackOnNetworkError {
          localCacheRepository.fetchAuthorItems(libraryId = libraryId, authorId = authorId)
        }
    }

    /** Pull the full catalog now (pull-to-refresh); focus syncs go through [LibraryCatalogSyncTrigger]. */
    suspend fun syncCatalog(
      libraryId: String,
      minIntervalMillis: Long = 0L,
    ): OperationResult<LibraryCatalog> =
      when (useLocalCache()) {
        true -> OperationResult.Error(OperationError.NetworkError)
        false -> catalogRepository.sync(libraryId, minIntervalMillis)
      }

    suspend fun fetchLibraries(): OperationResult<List<Library>> {
      Timber.d("Fetching libraries: source=${if (useLocalCache()) "cache" else "network"}")

      return when (useLocalCache()) {
        true -> {
          localCacheRepository.fetchLibraries()
        }

        false -> {
          providePreferredChannel()
            .fetchLibraries()
            .also {
              it.foldAsync(
                onSuccess = { libraries -> localCacheRepository.updateLibraries(libraries) },
                onFailure = {},
              )
            }.fallbackOnNetworkError { localCacheRepository.fetchLibraries() }
        }
      }
    }

    suspend fun startPlayback(
      itemId: String,
      chapterId: String,
      supportedMimeTypes: List<String>,
      deviceId: String,
      forceTranscode: Boolean = false,
    ): OperationResult<PlaybackSession> {
      Timber.d("Starting playback: itemId=$itemId, chapterId=$chapterId, mimeTypes=$supportedMimeTypes")

      if (networkService.offline.value) {
        return OperationResult.Success(PlaybackSession.local(itemId))
      }

      // In Downloads mode the session exists only to report progress: audio always comes from the
      // downloaded files, so never ask ABS to transcode and never hand negotiated (possibly HLS)
      // tracks to the player, which would route a local file through the HLS parser.
      val downloadsOnly = preferences.isForceCache()

      return providePreferredChannel()
        .startPlayback(
          bookId = itemId,
          episodeId = chapterId,
          supportedMimeTypes = supportedMimeTypes,
          deviceId = deviceId,
          forceTranscode = forceTranscode && !downloadsOnly,
        ).trackAvailability()
        .foldAsync(
          onSuccess = { session ->
            OperationResult.Success(if (downloadsOnly) session.copy(tracks = emptyList()) else session)
          },
          onFailure = {
            OperationResult.Success(PlaybackSession.local(itemId))
          },
        )
    }

    suspend fun fetchRecentListenedBooks(libraryId: String): OperationResult<List<RecentBook>> {
      Timber.d("Fetching recent books: libraryId=$libraryId")

      return when (useLocalCache()) {
        true -> {
          localCacheRepository.fetchRecentListenedBooks(libraryId)
        }

        false -> {
          val foldedIds = folderRepository.foldedBookIds()
          providePreferredChannel()
            .fetchRecentListenedBooks(libraryId)
            .map { items -> syncFromLocalProgress(libraryId = libraryId, detailedItems = items) }
            .map { books -> books.filterNot { it.id in foldedIds } }
            .fallbackOnNetworkError { localCacheRepository.fetchRecentListenedBooks(libraryId) }
        }
      }
    }

    suspend fun fetchBook(bookId: String): OperationResult<DetailedItem> {
      Timber.d("Fetching book: bookId=$bookId")

      return when (useLocalCache()) {
        true -> {
          localCacheRepository
            .fetchBook(bookId)
            ?.let { OperationResult.Success(it) }
            ?: OperationResult.Error(OperationError.InternalError)
        }

        false -> {
          providePreferredChannel()
            .fetchBook(bookId)
            .map { syncFromLocalProgress(it) }
            .map { trimProgress(it) }
            .fallbackOnNetworkError {
              localCacheRepository
                .fetchBook(bookId)
                ?.let { OperationResult.Success(it) }
                ?: OperationResult.Error(OperationError.InternalError)
            }
        }
      }
    }

    /** Logout: the catalog is server- and account-scoped, so it must not outlive the session. */
    suspend fun clearCatalog() {
      Timber.d("Clearing local library catalog")
      catalogRepository.clear()
    }

    /**
     * The stored playing item carries the progress of the moment it was stored, while the local
     * cache has every sync tick since. Playback resuming from the stored item, say when the server
     * cannot be reached in time, starts from the fresher of the two (upstream #532).
     */
    suspend fun withLatestProgress(item: DetailedItem): DetailedItem = trimProgress(syncFromLocalProgress(item))

    suspend fun authorize(
      host: String,
      username: String,
      password: String,
    ): OperationResult<UserAccount> {
      Timber.d("Authorizing for $host")
      return provideAuthService().authorize(host, username, password) { onPostLogin(host, it) }
    }

    suspend fun startOAuth(
      host: String,
      onSuccess: () -> Unit,
      onFailure: (OperationError) -> Unit,
    ) {
      Timber.d("Starting OAuth for $host")

      return provideAuthService()
        .startOAuth(
          host = host,
          onSuccess = onSuccess,
          onFailure = { onFailure(it) },
        )
    }

    suspend fun onPostLogin(
      host: String,
      account: UserAccount,
    ) {
      Timber.d("Post-login setup for $host")
      provideAuthService()
        .persistCredentials(
          host = host,
          username = account.username,
          token = account.token,
          accessToken = account.accessToken,
          refreshToken = account.refreshToken,
        )

      wipeFoldersOnServerChange(host)

      fetchLibraries()
        .fold(
          onSuccess = {
            val preferredLibrary =
              it
                .find { item -> item.id == account.preferredLibraryId }
                ?: it.firstOrNull()

            preferredLibrary
              ?.let { library ->
                preferences.savePreferredLibrary(
                  Library(
                    id = library.id,
                    title = library.title,
                    type = library.type,
                  ),
                )
              }
          },
          onFailure = {
            account
              .preferredLibraryId
              ?.let { library ->
                Library(
                  id = library,
                  title = "Default Library",
                  type = LibraryType.LIBRARY,
                )
              }?.let { preferences.savePreferredLibrary(it) }
          },
        )
    }

    /**
     * Folders store server-scoped book ids. If we just logged into a different host than the one the
     * existing folders were created against, those ids are dead — wipe them. Re-login to the same host
     * leaves folders untouched. Requires [persistCredentials] to have already saved the new host.
     */
    private suspend fun wipeFoldersOnServerChange(host: String) {
      if (host != preferences.getFoldersHost() && folderRepository.folderCount() > 0) {
        Timber.i("Server changed (folders belonged to ${preferences.getFoldersHost()}, now $host); wiping local folders")
        folderRepository.clear()
        preferences.saveFoldersHost(host)
      }
    }

    private suspend fun syncFromLocalProgress(
      libraryId: String,
      detailedItems: List<RecentBook>,
    ): List<RecentBook> {
      val localRecentlyBooks =
        localCacheRepository
          .fetchRecentListenedBooks(libraryId)
          .fold(
            onSuccess = { it },
            onFailure = { return@fold detailedItems },
          )

      val syncedRecentlyBooks =
        detailedItems
          .mapNotNull { item -> localRecentlyBooks.find { it.id == item.id }?.let { item to it } }
          .map { (remote, local) ->
            val localTimestamp = local.listenedLastUpdate ?: return@map remote
            val remoteTimestamp = remote.listenedLastUpdate ?: return@map remote

            when (remoteTimestamp > localTimestamp) {
              true -> remote
              false -> local
            }
          }

      return detailedItems
        .map { item ->
          syncedRecentlyBooks
            .find { item.id == it.id }
            ?.let { local -> item.copy(listenedPercentage = local.listenedPercentage) }
            ?: item
        }
    }

    private fun trimProgress(detailedItem: DetailedItem): DetailedItem {
      val totalDuration = detailedItem.chapters.sumOf { it.duration }
      val progress = detailedItem.progress?.currentTime ?: return detailedItem

      return when {
        progress <= 0 -> detailedItem.copy(progress = null)
        progress >= totalDuration -> detailedItem.copy(progress = null)
        else -> detailedItem
      }
    }

    private suspend fun syncFromLocalProgress(detailedItem: DetailedItem): DetailedItem {
      val cachedProgress = localCacheRepository.fetchPlayingItemProgress(detailedItem.id)
      val channelProgress = detailedItem.progress

      val updatedProgress =
        listOfNotNull(cachedProgress, channelProgress)
          .maxByOrNull { it.lastUpdate }
          ?: return detailedItem

      Timber.d(
        """
        Merging local playback progress into channel-fetched:
            Channel Progress: $channelProgress
            Cached Progress: $cachedProgress
            Final Progress: $updatedProgress
        """.trimIndent(),
      )

      return detailedItem.copy(progress = updatedProgress)
    }

    fun fetchConnectionHost() = providePreferredChannel().fetchConnectionHost()

    suspend fun fetchConnectionInfo() = providePreferredChannel().fetchConnectionInfo()

    fun provideAuthService(): ChannelAuthService = channelProvider.provideChannelAuth()

    fun providePreferredChannel(): MediaChannel = channelProvider.provideMediaChannel()

    fun useLocalCache(): Boolean = preferences.isForceCache() || networkService.offline.value

    private fun <T> OperationResult<T>.trackAvailability(): OperationResult<T> =
      also { result ->
        when (result) {
          is OperationResult.Success -> {
            networkService.reportServerReachable()
          }

          is OperationResult.Error -> {
            if (result.code == OperationError.NetworkError) {
              networkService.reportServerUnreachable()
            }
          }
        }
      }

    private suspend fun <T> OperationResult<T>.fallbackOnNetworkError(local: suspend () -> OperationResult<T>): OperationResult<T> {
      trackAvailability()
      return when {
        this is OperationResult.Error && code == OperationError.NetworkError -> local()
        else -> this
      }
    }
  }
