package org.grakovne.lissen.ui.adaptive.tv.settings

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class TvSettingsLogicTest {
  @Test
  fun `dim timeout cycles through presets and wraps to off`() {
    assertEquals(30, nextDimTimeout(0))
    assertEquals(600, nextDimTimeout(300))
    assertEquals(0, nextDimTimeout(1800))
  }

  @Test
  fun `dim opacity steps by 5 percent and wraps to 50`() {
    assertEquals(0.55f, nextDimOpacity(0.5f), 0.001f)
    assertEquals(1f, nextDimOpacity(0.95f), 0.001f)
    assertEquals(0.5f, nextDimOpacity(1f), 0.001f)
  }
}
