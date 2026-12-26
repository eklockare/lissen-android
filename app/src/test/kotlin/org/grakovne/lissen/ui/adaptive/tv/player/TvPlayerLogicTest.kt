package org.grakovne.lissen.ui.adaptive.tv.player

import androidx.compose.ui.unit.dp
import org.grakovne.lissen.domain.CurrentEpisodeTimerOption
import org.grakovne.lissen.domain.DurationTimerOption
import org.grakovne.lissen.ui.extensions.formatTime
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test

class TvPlayerLogicTest {
  @Nested
  inner class PanelToggle {
    @Test
    fun `opens a panel when none is open`() {
      assertEquals(TvPlayerPanel.INFO, null.toggle(TvPlayerPanel.INFO))
    }

    @Test
    fun `closes the panel that is open`() {
      assertNull(TvPlayerPanel.INFO.toggle(TvPlayerPanel.INFO))
    }

    @Test
    fun `switches to another panel`() {
      assertEquals(TvPlayerPanel.BOOKMARKS, TvPlayerPanel.CHAPTERS.toggle(TvPlayerPanel.BOOKMARKS))
    }
  }

  @Nested
  inner class CoverVisibility {
    @Test
    fun `cover stays when no panel is open`() {
      assertTrue(tvCoverVisible(panelOpen = false, coverSize = 486.dp, panelWidth = 345.dp, spacing = 24.dp, safeWidth = 300.dp))
    }

    @Test
    fun `cover hides on the standard canvas when a panel opens`() {
      assertFalse(tvCoverVisible(panelOpen = true, coverSize = 486.dp, panelWidth = 345.dp, spacing = 24.dp, safeWidth = 864.dp))
    }

    @Test
    fun `cover stays on a wide window when a panel opens`() {
      // 486 + 360 + 360 + 48 = 1254
      assertTrue(tvCoverVisible(panelOpen = true, coverSize = 486.dp, panelWidth = 360.dp, spacing = 24.dp, safeWidth = 1254.dp))
    }
  }

  @Nested
  inner class Presets {
    @Test
    fun `skip cycles through presets and back to off`() {
      assertEquals(10, nextSkip(0))
      assertEquals(30, nextSkip(15))
      assertEquals(0, nextSkip(180))
      assertEquals(15, nextSkip(12))
    }

    @Test
    fun `download count cycles up to the maximum, then back to one`() {
      assertEquals(2, nextDownloadCount(1, 10))
      assertEquals(10, nextDownloadCount(5, 10))
      assertEquals(1, nextDownloadCount(10, 10))
      assertEquals(7, nextDownloadCount(5, 7))
      assertEquals(1, nextDownloadCount(1, 1))
    }

    @Test
    fun `speed cycles through presets`() {
      assertEquals(1.2f, nextSpeed(1f))
      assertEquals(1.5f, nextSpeed(1.3f))
      assertEquals(1f, nextSpeed(3f))
    }

    @Test
    fun `timer steps by 15 minutes up to an hour, then turns off`() {
      assertEquals(15, (nextTimerOption(null) as DurationTimerOption).duration)
      assertEquals(30, (nextTimerOption(DurationTimerOption(15)) as DurationTimerOption).duration)
      assertNull(nextTimerOption(DurationTimerOption(60)))
      assertNull(nextTimerOption(CurrentEpisodeTimerOption))
    }
  }

  @Nested
  inner class BookPosition {
    @Test
    fun `shows elapsed, total and percent`() {
      assertEquals("${3600.formatTime()} / ${7200.formatTime()} · 50%", bookPositionLabel(3600.0, 7200.0))
    }

    @Test
    fun `is hidden without a duration`() {
      assertNull(bookPositionLabel(10.0, 0.0))
    }

    @Test
    fun `percent stays within bounds`() {
      assertTrue(bookPositionLabel(200.0, 100.0)!!.endsWith("100%"))
    }
  }

  @Nested
  inner class EndsAt {
    @Test
    fun `adds the remaining time at normal speed`() {
      assertEquals(1_000L + 3_600_000L, tvEndsAt(1_000L, 3_600.0, 1f))
    }

    @Test
    fun `a faster speed ends sooner`() {
      assertEquals(2_400_000L, tvEndsAt(0L, 3_600.0, 1.5f))
    }

    @Test
    fun `nothing left shows nothing`() {
      assertNull(tvEndsAt(0L, 0.0, 1f))
      assertNull(tvEndsAt(0L, -5.0, 1f))
    }

    @Test
    fun `a zero speed does not divide by zero`() {
      assertEquals(36_000_000L, tvEndsAt(0L, 3_600.0, 0f))
    }
  }
}
