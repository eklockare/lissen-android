package org.grakovne.lissen.ui.adaptive.tv.sync

import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import io.mockk.Runs
import io.mockk.coVerify
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.grakovne.lissen.playback.service.PlaybackSynchronizationService
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TvPlaybackProgressSyncTest {
  private val player = mockk<ExoPlayer>(relaxed = true)
  private val synchronization = mockk<PlaybackSynchronizationService>(relaxed = true)

  private val listener = slot<Player.Listener>()

  private lateinit var sync: TvPlaybackProgressSync

  @BeforeEach
  fun setUp() {
    Dispatchers.setMain(UnconfinedTestDispatcher())
    every { player.addListener(capture(listener)) } just Runs

    sync = TvPlaybackProgressSync(player, synchronization)
    sync.install()
  }

  @AfterEach
  fun tearDown() {
    Dispatchers.resetMain()
  }

  @Test
  fun `install adds the listener only once`() {
    sync.install()

    verify(exactly = 1) { player.addListener(any()) }
  }

  @Test
  fun `user pause pushes the local progress`() {
    listener.captured.onPlayWhenReadyChanged(false, Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST)

    coVerify(timeout = 2_000) { synchronization.forceSync() }
  }

  @Test
  fun `user play does not sync or touch the player`() {
    listener.captured.onPlayWhenReadyChanged(true, Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST)

    coVerify(exactly = 0) { synchronization.forceSync() }
    verify(exactly = 0) { player.playWhenReady = any() }
    verify(exactly = 0) { player.seekTo(any<Int>(), any<Long>()) }
  }

  @Test
  fun `pause that is not a user request is ignored`() {
    listener.captured.onPlayWhenReadyChanged(false, Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_FOCUS_LOSS)

    coVerify(exactly = 0) { synchronization.forceSync() }
  }
}
