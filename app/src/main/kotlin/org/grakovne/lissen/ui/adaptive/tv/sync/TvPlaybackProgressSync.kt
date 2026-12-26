package org.grakovne.lissen.ui.adaptive.tv.sync

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.platform.LocalContext
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch
import org.grakovne.lissen.playback.service.PlaybackSynchronizationService
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

/**
 * TV-only, silent progress push on every user pause: UI button, media key, notification.
 *
 * It listens on the shared [ExoPlayer], so the upstream session wiring stays unchanged.
 * Play is not intercepted; pulling newer server progress happens on the library refresh
 * ([TvProgressSyncCoordinator]).
 *
 * [install] is called from the TV navigation graph, so it is never active on a phone.
 */
@UnstableApi
@Singleton
class TvPlaybackProgressSync
  @Inject
  constructor(
    private val exoPlayer: ExoPlayer,
    private val synchronizationService: PlaybackSynchronizationService,
  ) : Player.Listener {
    private val scope = MainScope()
    private var installed = false

    fun install() {
      if (installed) return
      installed = true
      exoPlayer.addListener(this)
    }

    override fun onPlayWhenReadyChanged(
      playWhenReady: Boolean,
      reason: Int,
    ) {
      if (playWhenReady || reason != Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST) return

      scope.launch {
        runCatching { synchronizationService.forceSync() }
          .onFailure { Timber.e(it, "Unable to push the local progress on pause") }
      }
    }
  }

@EntryPoint
@InstallIn(SingletonComponent::class)
interface TvPlaybackProgressSyncEntryPoint {
  @UnstableApi
  fun tvPlaybackProgressSync(): TvPlaybackProgressSync
}

@UnstableApi
@Composable
@ReadOnlyComposable
fun tvPlaybackProgressSync(): TvPlaybackProgressSync =
  EntryPointAccessors
    .fromApplication(
      LocalContext.current.applicationContext,
      TvPlaybackProgressSyncEntryPoint::class.java,
    ).tvPlaybackProgressSync()
