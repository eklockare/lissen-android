package io.github.rosgardius.qolissen.ui

import android.view.accessibility.AccessibilityNodeInfo
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** The slider moved the way a screen reader does it, through the accessibility actions of its node. */
class ValueSliderActionsTest {
  @get:Rule
  val composeRule = createComposeRule()

  private var value by mutableIntStateOf(0)

  @Test
  fun aScreenReaderMovesTheSleepTimerByFive() {
    show(start = 10, range = -1..120, readerStep = 5)

    assertEquals(listOf(15, 20), List(2) { move(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD) })
    assertEquals(listOf(15, 10, 5, 0, -1), List(5) { move(AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD) })
    assertEquals(0, move(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD))
  }

  @Test
  fun aScreenReaderMovesTheSpeedByTwoOfItsSteps() {
    show(start = 20, range = 10..60, readerStep = 2)

    assertEquals(listOf(22, 24), List(2) { move(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD) })
    assertEquals(22, move(AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD))
  }

  @Test
  fun buttonsGoByOneAndStopAtTheEnd() {
    show(start = 58, range = 1..60, readerStep = 5)

    repeat(2) { composeRule.onNodeWithContentDescription("more").performClick() }

    assertEquals(60, value)
    composeRule.onNodeWithContentDescription("more").assertIsNotEnabled()
  }

  @Test
  fun draggingReachesTheEnd() {
    show(start = 1, range = 1..60, readerStep = 5)

    // the finger goes past the edge: the slider does not count the first pixels, which tell a drag from a tap
    composeRule.onNodeWithContentDescription(LABEL).performTouchInput { swipeRight(startX = left + 1f, endX = right + 24.dp.toPx()) }

    composeRule.waitForIdle()
    assertEquals(60, value)
  }

  private fun show(
    start: Int,
    range: IntRange,
    readerStep: Int,
  ) {
    value = start
    composeRule.setContent {
      ValueSlider(
        value = value,
        range = range,
        label = LABEL,
        valueText = "$value",
        onChange = { value = it },
        modifier = Modifier.padding(horizontal = 32.dp),
        readerStep = readerStep,
        lessLabel = "less",
        moreLabel = "more",
      )
    }
  }

  private fun move(action: Int): Int {
    composeRule.waitForIdle()
    assertTrue(sliderNode().performAction(action))
    composeRule.waitForIdle()
    return value
  }

  private fun sliderNode(): AccessibilityNodeInfo {
    val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
    composeRule.waitUntil(5_000) { automation.rootInActiveWindow?.let(::find) != null }
    return requireNotNull(automation.rootInActiveWindow?.let(::find))
  }

  private fun find(node: AccessibilityNodeInfo): AccessibilityNodeInfo? =
    if (node.contentDescription == LABEL) {
      node
    } else {
      (0 until node.childCount).firstNotNullOfOrNull { index -> node.getChild(index)?.let(::find) }
    }

  private companion object {
    const val LABEL = "slider under test"
  }
}
