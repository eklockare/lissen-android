package org.grakovne.lissen.ui.adaptive.tv.sync

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.platform.LocalContext
import androidx.media3.common.util.UnstableApi
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.grakovne.lissen.channel.audiobookshelf.AudiobookshelfChannelProvider
import org.grakovne.lissen.channel.audiobookshelf.common.api.AudioBookshelfRepository
import org.grakovne.lissen.channel.audiobookshelf.common.model.MediaProgressResponse
import org.grakovne.lissen.channel.common.OperationResult
import org.grakovne.lissen.content.cache.persistent.LocalCacheRepository
import org.grakovne.lissen.content.cache.persistent.LocalCacheStorage
import org.grakovne.lissen.content.cache.persistent.dao.CachedBookDao
import org.grakovne.lissen.content.cache.persistent.entity.MediaProgressEntity
import org.grakovne.lissen.domain.Bookmark
import org.grakovne.lissen.domain.BookmarkSyncState
import org.grakovne.lissen.playback.MediaRepository
import org.grakovne.lissen.playback.service.PlaybackSynchronizationService
import timber.log.Timber
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/** The progress changes that make the local cache match the server. */
internal data class TvProgressMirrorPlan(
  val upserts: List<MediaProgressEntity>,
  val deletes: List<String>,
)

/**
 * Plans the progress mirror. A local book with server progress takes the server values (and
 * the server lastUpdate); a local book without server progress loses its local progress. A
 * podcast keeps its local row: the server keeps podcast progress per episode, and the local
 * table has one row per item. The loaded book also takes server progress when it has no row.
 */
internal fun planProgressMirror(
  localIds: Set<String>,
  server: List<MediaProgressResponse>,
  loadedId: String?,
): TvProgressMirrorPlan {
  val serverBooks = server.filter { it.episodeId == null }.associateBy { it.libraryItemId }
  val podcastIds = server.filter { it.episodeId != null }.map { it.libraryItemId }.toSet()

  val targets = localIds + listOfNotNull(loadedId)

  val upserts =
    targets.mapNotNull { id ->
      serverBooks[id]?.let { MediaProgressEntity(id, it.currentTime, it.isFinished, it.lastUpdate) }
    }

  val deletes = localIds.filter { it !in serverBooks && it !in podcastIds }

  return TvProgressMirrorPlan(upserts = upserts, deletes = deletes)
}

/** A progress upload of the app: an offline-session batch or a playback sync. */
internal fun isProgressUpload(path: String): Boolean =
  path.endsWith("/api/session/local-all") || (path.contains("/api/session/") && path.endsWith("/sync"))

/** The position the loaded book jumps to: the server position, or the start without one. */
internal fun mirroredPosition(
  plan: TvProgressMirrorPlan,
  loadedId: String,
  duration: Double,
): Double =
  (plan.upserts.firstOrNull { it.bookId == loadedId }?.currentTime ?: 0.0)
    .coerceIn(0.0, duration.coerceAtLeast(0.0))

/**
 * TV-only "replace with the server": the local progress and bookmarks become the server's,
 * the queued offline listening sessions are deleted, and nothing local is pushed. An upload
 * that already started (an offline-session batch or a playback sync) is waited for, so the
 * server copy includes it. Everything is read from the server before any write; if a read
 * fails, nothing changes.
 *
 * The loaded book is paused with its synchronization stopped, so the pause does not push the
 * local position. It then jumps to the server position, and the synchronization restarts in
 * its prepared state: it pushes again only after the next play or seek.
 *
 * The local lists come from read-only queries, because the shared DAOs have no "all rows"
 * query and the fork does not change shared files. All writes go through the DAOs.
 */
@OptIn(UnstableApi::class)
@Singleton
class TvServerMirror
  @Inject
  constructor(
    private val repository: AudioBookshelfRepository,
    private val channelProvider: AudiobookshelfChannelProvider,
    private val storage: LocalCacheStorage,
    private val cachedBookDao: CachedBookDao,
    private val localCacheRepository: LocalCacheRepository,
    private val mediaRepository: MediaRepository,
    private val synchronizationService: PlaybackSynchronizationService,
  ) {
    // NonCancellable: leaving the library must not stop it halfway, with the loaded book's
    // synchronization still stopped.
    suspend fun replaceWithServer(): Result<Unit> = withContext(NonCancellable) { tvProgressLock.withLock { replace() } }

    private suspend fun replace(): Result<Unit> {
      val loaded = mediaRepository.playingBook.value

      // 1. Stop the loaded book without a push, so the player sends nothing new.
      if (loaded != null) {
        withContext(Dispatchers.Main) {
          synchronizationService.cancelSynchronization()
          if (mediaRepository.isPlaying.value) mediaRepository.togglePlayPause()
        }
      }

      return runCatching {
        // 2. Let any upload that already started land on the server, then read everything.
        awaitUploads()
        var snapshot = readServerState(loaded?.id)

        // 3. Queued offline listening sessions would push old positions later: drop them.
        // An upload that took them just before the drop must land before the server copy
        // is final, so read again if one was running.
        localCacheRepository.dropAllOfflineSessions()
        delay(UPLOAD_START_GRACE_MS)
        if (awaitUploads()) snapshot = readServerState(loaded?.id)

        val plan = planProgressMirror(snapshot.localProgressIds, snapshot.progress, loaded?.id)
        Timber.d("TV mirror: ${plan.upserts.size} progress from the server, ${plan.deletes.size} cleared")

        // 4. Write the server state.
        plan.upserts.forEach { cachedBookDao.upsertMediaProgress(it) }
        plan.deletes.forEach { cachedBookDao.deleteMediaProgress(it) }
        snapshot.bookmarks.forEach { (itemId, remote) -> mirrorBookmarks(itemId, remote) }

        plan
      }.fold(
        onSuccess = { plan ->
          loaded?.let { restartLoadedBook(it.id, mirroredPosition(plan, it.id, it.chapters.sumOf { chapter -> chapter.duration })) }
          Result.success(Unit)
        },
        onFailure = {
          Timber.e(it, "TV mirror: failed, nothing written")
          // Nothing changed: the book keeps its position and syncs again as before.
          loaded?.let { book -> restartLoadedBook(book.id, position = null) }
          Result.failure(it)
        },
      )
    }

    private data class ServerState(
      val progress: List<MediaProgressResponse>,
      val localProgressIds: Set<String>,
      val bookmarks: Map<String, List<Bookmark>>,
    )

    private suspend fun readServerState(loadedId: String?): ServerState {
      val progress =
        when (val result = repository.fetchUserInfoResponse()) {
          is OperationResult.Success -> result.data.mediaProgress.orEmpty()
          is OperationResult.Error -> throw IOException("Unable to read the server progress: ${result.code}")
        }

      val localProgressIds = queryIds("SELECT bookId FROM media_progress")
      val bookmarkItemIds = queryIds("SELECT DISTINCT libraryItemId FROM cached_bookmark") + listOfNotNull(loadedId)

      val channel = channelProvider.provideMediaChannel()
      val bookmarks =
        bookmarkItemIds.associateWith { itemId ->
          when (val result = channel.fetchBookmarks(itemId)) {
            is OperationResult.Success -> result.data
            is OperationResult.Error -> throw IOException("Unable to read the server bookmarks: ${result.code}")
          }
        }

      return ServerState(progress, localProgressIds, bookmarks)
    }

    /**
     * Waits while a progress upload of the app is in flight: an offline-session batch
     * (`api/session/local-all`) or a playback sync (`api/session/{id}/sync`). They use the
     * same HTTP client, so its dispatcher lists them. True when it had to wait.
     */
    private suspend fun awaitUploads(): Boolean {
      val client = repository.provideHttpClient() ?: return false
      var waited = false
      val deadline = System.currentTimeMillis() + UPLOAD_WAIT_TIMEOUT_MS

      while (client.dispatcher.runningCalls().any { isProgressUpload(it.request().url.encodedPath) }) {
        if (System.currentTimeMillis() > deadline) throw IOException("A progress upload is still running")
        waited = true
        delay(UPLOAD_POLL_MS)
      }

      return waited
    }

    /** Moves the loaded book (when [position] is set), then restarts its synchronization. */
    private suspend fun restartLoadedBook(
      bookId: String,
      position: Double?,
    ) {
      position?.let { withContext(Dispatchers.Main) { mediaRepository.setTotalPosition(it) } }

      // The player reports the pause and the seek asynchronously: let them pass first.
      delay(PLAYER_EVENTS_SETTLE_MS)
      withContext(Dispatchers.Main) {
        mediaRepository.playingBook.value
          ?.takeIf { it.id == bookId }
          ?.let { synchronizationService.startPlaybackSynchronization(it) }
      }

      if (position != null) runCatching { mediaRepository.updateBookmarks() }
    }

    private suspend fun mirrorBookmarks(
      itemId: String,
      remote: List<Bookmark>,
    ) {
      // Local drafts and pending deletes are dropped: the server copy wins.
      localCacheRepository
        .fetchBookmarks(itemId)
        .forEach { localCacheRepository.deleteBookmark(it.libraryItemId, it.totalPosition) }

      remote.forEach { localCacheRepository.upsertBookmark(it.copy(syncState = BookmarkSyncState.SYNCED)) }
    }

    private suspend fun queryIds(sql: String): Set<String> =
      withContext(Dispatchers.IO) {
        storage.query(sql, null).use { cursor ->
          buildSet {
            while (cursor.moveToNext()) {
              cursor.getString(0)?.let(::add)
            }
          }
        }
      }

    companion object {
      private const val PLAYER_EVENTS_SETTLE_MS = 500L
      private const val UPLOAD_START_GRACE_MS = 300L
      private const val UPLOAD_POLL_MS = 200L
      private const val UPLOAD_WAIT_TIMEOUT_MS = 30_000L
    }
  }

@EntryPoint
@InstallIn(SingletonComponent::class)
interface TvServerMirrorEntryPoint {
  fun tvServerMirror(): TvServerMirror
}

@Composable
@ReadOnlyComposable
fun tvServerMirror(): TvServerMirror =
  EntryPointAccessors
    .fromApplication(
      LocalContext.current.applicationContext,
      TvServerMirrorEntryPoint::class.java,
    ).tvServerMirror()
