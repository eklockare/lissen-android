package org.grakovne.lissen.playback.service

import android.os.SystemClock
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.grakovne.lissen.channel.common.OperationError
import org.grakovne.lissen.content.LissenMediaProvider
import org.grakovne.lissen.domain.DetailedItem
import org.grakovne.lissen.domain.PlaybackProgress
import org.grakovne.lissen.domain.PlaybackSession
import org.grakovne.lissen.domain.PlaybackSessionSource
import org.grakovne.lissen.persistence.preferences.LissenSharedPreferences
import org.grakovne.lissen.playback.service.PlaybackService.Companion.CHAPTER_START_MS
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PlaybackSynchronizationService
  @Inject
  constructor(
    private val exoPlayer: ExoPlayer,
    private val mediaChannel: LissenMediaProvider,
    private val sharedPreferences: LissenSharedPreferences,
  ) {
    private var currentItem: DetailedItem? = null
    private var playbackSession: PlaybackSession? = null
    private var transcodeRequested = false
    private val serviceScope = MainScope()
    private var syncJob: Job? = null
    private var listeningMark = ListeningMark(playingSince = null, unsyncedMs = 0)
    private val syncRunner = CoalescingRunner<SyncSnapshot>()

    init {
      exoPlayer.addListener(
        object : Player.Listener {
          override fun onEvents(
            player: Player,
            events: Player.Events,
          ) {
            if (syncEvents.any(events::contains)) {
              handleSyncEvent()
            }
          }
        },
      )
    }

    suspend fun startPlaybackSynchronization(
      item: DetailedItem,
      forceTranscode: Boolean = false,
    ): PlaybackSession {
      Timber.d("Starting playback synchronization for ${item.id}")
      serviceScope.coroutineContext.cancelChildren()
      syncJob = null
      currentItem = item
      listeningMark = listeningMark.copy(playingSince = null)
      transcodeRequested = forceTranscode || MimeTypeProvider.requiresServerTranscoding(item.files)
      if (transcodeRequested) {
        Timber.i(
          "Server transcoding requested for ${item.id}: " +
            item.files.joinToString { "${it.codec ?: "unknown"}/${it.channels ?: 0}ch/${it.mimeType}" },
        )
      }
      val progress = item.progress?.currentTime ?: 0.0
      playbackSession = openPlaybackSession(progress)
      return playbackSession ?: PlaybackSession.local(item.id)
    }

    fun cancelSynchronization() {
      Timber.d("Cancelling playback synchronization for ${currentItem?.id}")
      serviceScope.coroutineContext.cancelChildren()
      syncJob = null
      listeningMark = listeningMark.copy(playingSince = null)
    }

    private fun handleSyncEvent() {
      serviceScope.launch { runSync() }

      if (syncJob?.isActive == true) return

      syncJob =
        serviceScope
          .launch {
            while (
              isActive &&
              exoPlayer.playWhenReady &&
              exoPlayer.playbackState != Player.STATE_ENDED
            ) {
              delay(chooseSyncInterval(exoPlayer.duration, exoPlayer.currentPosition))

              runSync()
            }
          }.also { job ->
            job.invokeOnCompletion { syncJob = null }
          }
    }

    private suspend fun runSync() {
      val overallProgress = getProgress(exoPlayer) ?: return
      val currentItem = currentItem ?: return

      Timber.d("Trying to sync $overallProgress for ${currentItem.id}")

      if (overallProgress.currentTotalTime == 0.0) {
        Timber.d("Skipping sync for ${currentItem.id} due to playing doesn't started ")
        return
      }

      listeningMark = accumulateListening(listeningMark, exoPlayer.isPlaying, SystemClock.elapsedRealtime())

      val snapshot =
        SyncSnapshot(
          progress = overallProgress,
          timeListened = listeningMark.unsyncedMs / 1000.0,
        )

      withContext(Dispatchers.IO) {
        syncRunner.submit(snapshot) { value ->
          try {
            performSync(currentItem, value)
          } catch (e: Exception) {
            Timber.e(e, "Error during sync")
          }
        }
      }
    }

    private suspend fun performSync(
      currentItem: DetailedItem,
      snapshot: SyncSnapshot,
    ) {
      val overallProgress = snapshot.progress

      if (playbackSession == null ||
        playbackSession?.itemId != currentItem.id ||
        playbackSession?.sessionSource == PlaybackSessionSource.LOCAL
      ) {
        openPlaybackSession(overallProgress.currentTotalTime)
      }

      playbackSession?.let {
        requestSync(
          item = currentItem,
          it = it,
          snapshot = snapshot,
        )
      }
    }

    private suspend fun requestSync(
      item: DetailedItem,
      it: PlaybackSession,
      snapshot: SyncSnapshot,
    ): Unit? =
      mediaChannel
        .syncProgress(
          sessionId = it.sessionId,
          detailedItem = item,
          progress = snapshot.progress,
          timeListened = snapshot.timeListened,
        ).foldAsync(
          onSuccess = {
            // Subtract only what was sent: listening that accrued while the request was in flight
            // stays in the accumulator for the next sync.
            withContext(serviceScope.coroutineContext) {
              val sentMs = (snapshot.timeListened * 1000).toLong()
              listeningMark = listeningMark.copy(unsyncedMs = (listeningMark.unsyncedMs - sentMs).coerceAtLeast(0))
            }
          },
          onFailure = {
            when (it.code) {
              OperationError.NotFoundError -> {
                openPlaybackSession(snapshot.progress.currentTotalTime)
                Unit
              }

              else -> {
                Unit
              }
            }
          },
        )

    private suspend fun openPlaybackSession(overallPosition: Double): PlaybackSession? =
      currentItem
        ?.let { item ->
          Timber.d("Opening new playback session for ${item.id} at position=${overallPosition.toInt()}s")
          val chapterIndex = calculateChapterIndex(item, overallPosition).coerceIn(item.chapters.indices)
          mediaChannel
            .startPlayback(
              itemId = item.id,
              deviceId = sharedPreferences.getDeviceId(),
              supportedMimeTypes = MimeTypeProvider.getSupportedMimeTypes(item.files),
              chapterId = item.chapters[chapterIndex].id,
              forceTranscode = transcodeRequested,
            ).fold(
              onSuccess = { it.also { opened -> playbackSession = opened } },
              onFailure = { null },
            )
        }

    private fun getProgress(exoPlayer: ExoPlayer): PlaybackProgress? =
      exoPlayer.currentMediaItem
        ?.mediaMetadata
        ?.extras
        ?.getLong(CHAPTER_START_MS, -1)
        ?.takeIf { it >= 0 }
        ?.let { currentChapterOffsetMs ->
          PlaybackProgress(
            currentTotalTime = (currentChapterOffsetMs + exoPlayer.currentPosition) / 1000.0,
            currentChapterTime = exoPlayer.currentPosition / 1000.0,
          )
        }

    companion object {
      private val syncEvents =
        listOf(
          Player.EVENT_MEDIA_ITEM_TRANSITION,
          Player.EVENT_PLAYBACK_STATE_CHANGED,
          Player.EVENT_IS_PLAYING_CHANGED,
        )
    }
  }

private data class SyncSnapshot(
  val progress: PlaybackProgress,
  val timeListened: Double,
)

internal const val SYNC_INTERVAL_LONG = 45_000L
internal const val SYNC_INTERVAL_SHORT = 5_000L
internal const val SHORT_SYNC_WINDOW = SYNC_INTERVAL_LONG * 2 - 1

internal fun chooseSyncInterval(
  durationMs: Long,
  positionMs: Long,
): Long {
  val nearStart = positionMs < SHORT_SYNC_WINDOW
  val nearEnd = durationMs != C.TIME_UNSET && durationMs - positionMs < SHORT_SYNC_WINDOW

  return when (nearStart || nearEnd) {
    true -> SYNC_INTERVAL_SHORT
    false -> SYNC_INTERVAL_LONG
  }
}
