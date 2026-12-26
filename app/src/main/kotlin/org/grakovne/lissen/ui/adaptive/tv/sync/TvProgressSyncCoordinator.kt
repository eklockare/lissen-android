package org.grakovne.lissen.ui.adaptive.tv.sync

import androidx.compose.runtime.Composable
import androidx.media3.common.util.UnstableApi
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.platform.LocalContext
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.sync.withLock
import org.grakovne.lissen.channel.audiobookshelf.common.api.AudioBookshelfRepository
import org.grakovne.lissen.channel.audiobookshelf.common.model.MediaProgressResponse
import org.grakovne.lissen.content.cache.persistent.dao.CachedBookDao
import org.grakovne.lissen.content.cache.persistent.entity.MediaProgressEntity
import org.grakovne.lissen.playback.MediaRepository
import org.grakovne.lissen.playback.service.PlaybackSynchronizationService
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

/**
 * TV-only newest-wins progress sync, run from the library refresh action.
 *
 * Pulls the server-side progress for every locally tracked book before any
 * push: entries whose server lastUpdate is newer than the local one are
 * written back to the local cache (keeping the server timestamp), and the
 * currently loaded book is seeked to the newer server position. The regular
 * push then uploads the — possibly just pulled — playing position, so the
 * most recent change wins in both directions.
 */
@OptIn(UnstableApi::class)
@Singleton
class TvProgressSyncCoordinator
  @Inject
  constructor(
    private val audioBookshelfRepository: AudioBookshelfRepository,
    private val cachedBookDao: CachedBookDao,
    private val mediaRepository: MediaRepository,
    private val synchronizationService: PlaybackSynchronizationService,
  ) {
    // Takes turns with "replace with the server" and the long-press progress actions.
    suspend fun syncNewestWins(): Result<Unit> = tvProgressLock.withLock { sync() }

    private suspend fun sync(): Result<Unit> {
      // Read the server state before pushing anything: a push bumps the
      // server lastUpdate and would make the local progress always win.
      val serverProgress =
        audioBookshelfRepository
          .fetchUserInfoResponse()
          .fold(
            onSuccess = { it.mediaProgress.orEmpty() },
            onFailure = {
              Timber.w("TV sync: unable to fetch the server progress, pushing only: $it")
              emptyList()
            },
          )

      serverProgress.forEach { pullIfServerNewer(it) }

      return runCatching { synchronizationService.forceSync() }
    }

    private suspend fun pullIfServerNewer(server: MediaProgressResponse) {
      // Podcast progress is per-episode while the local table is keyed by
      // item; episodes keep the existing newest-wins merge at book open.
      if (server.episodeId != null) return

      val playingBook = mediaRepository.playingBook.value
      val local = cachedBookDao.fetchMediaProgress(server.libraryItemId)

      if (local == null && server.libraryItemId != playingBook?.id) return
      if (server.lastUpdate <= (local?.lastUpdate ?: 0L) + CLOCK_SKEW_TOLERANCE_MS) return

      Timber.d("TV sync: server progress for ${server.libraryItemId} is newer, pulling")

      cachedBookDao.upsertMediaProgress(
        MediaProgressEntity(
          bookId = server.libraryItemId,
          currentTime = server.currentTime,
          isFinished = server.isFinished,
          lastUpdate = server.lastUpdate,
        ),
      )

      if (playingBook?.id == server.libraryItemId &&
        mediaRepository.isPlaying.value.not() &&
        server.currentTime in 0.0..playingBook.chapters.sumOf { it.duration }
      ) {
        mediaRepository.setTotalPosition(server.currentTime)
      }
    }

    companion object {
      private const val CLOCK_SKEW_TOLERANCE_MS = 1_000L
    }
  }

@EntryPoint
@InstallIn(SingletonComponent::class)
interface TvProgressSyncEntryPoint {
  fun tvProgressSyncCoordinator(): TvProgressSyncCoordinator
}

@Composable
@ReadOnlyComposable
fun tvProgressSyncCoordinator(): TvProgressSyncCoordinator =
  EntryPointAccessors
    .fromApplication(
      LocalContext.current.applicationContext,
      TvProgressSyncEntryPoint::class.java,
    ).tvProgressSyncCoordinator()
