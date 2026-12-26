package org.grakovne.lissen.ui.adaptive.tv

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min

/*
 * Shared layout sizes for the television screens. They follow the current window, so the TV UI
 * fits other densities, split screen and picture-in-picture as well as the standard 960×540dp
 * TV canvas. On that canvas every value equals the original fixed size. Text sizes stay with the
 * theme; only spacing and widths adapt.
 */

// The standard Android TV canvas in dp, for which the base sizes below were designed.
private const val BASE_WIDTH_DP = 960f
private const val BASE_HEIGHT_DP = 540f

/** Window width in dp. */
val tvWindowWidth: Dp
  @Composable @ReadOnlyComposable
  get() = LocalConfiguration.current.screenWidthDp.dp

/** Window height in dp. */
val tvWindowHeight: Dp
  @Composable @ReadOnlyComposable
  get() = LocalConfiguration.current.screenHeightDp.dp

/** Scale against the base canvas: the smaller of the width and height ratios, bounded. */
private val tvScale: Float
  @Composable @ReadOnlyComposable
  get() {
    val configuration = LocalConfiguration.current
    val scale =
      minOf(
        configuration.screenWidthDp / BASE_WIDTH_DP,
        configuration.screenHeightDp / BASE_HEIGHT_DP,
      )
    return scale.coerceIn(MIN_SCALE, MAX_SCALE)
  }

/** Overscan-safe padding: 5% of the window, as the Android TV guidance asks (48dp / 27dp at 960×540). */
val TV_OVERSCAN_HORIZONTAL: Dp
  @Composable @ReadOnlyComposable
  get() = tvWindowWidth * OVERSCAN_FRACTION

val TV_OVERSCAN_VERTICAL: Dp
  @Composable @ReadOnlyComposable
  get() = tvWindowHeight * OVERSCAN_FRACTION

/** Width of a focusable cover card in rows and grids. */
val TV_CARD_WIDTH: Dp
  @Composable @ReadOnlyComposable
  get() = (160.dp * tvScale).coerceIn(112.dp, 280.dp)

/** Spacing between cards inside rows and grids. */
val TV_CARD_SPACING: Dp
  @Composable @ReadOnlyComposable
  get() = 16.dp * tvScale

/** Vertical spacing between screen sections (header, rows, grid). */
val TV_SECTION_SPACING: Dp
  @Composable @ReadOnlyComposable
  get() = 24.dp * tvScale

/** Width of a side panel (player panels, library options): never more than 40% of the window. */
val TV_PANEL_WIDTH: Dp
  @Composable @ReadOnlyComposable
  get() = min((360.dp * tvScale).coerceAtLeast(240.dp), tvWindowWidth * 0.4f)

/** Width of a centered form or list (settings, login): never wider than the safe area. */
@Composable
@ReadOnlyComposable
fun tvContentWidth(base: Dp): Dp = min(base * tvScale, tvWindowWidth - TV_OVERSCAN_HORIZONTAL * 2)

private const val OVERSCAN_FRACTION = 0.05f
private const val MIN_SCALE = 0.6f
private const val MAX_SCALE = 2f

/** Text inside a side panel starts here, in line with the text of its list rows. */
val TV_PANEL_TEXT_INSET = 16.dp

/**
 * A side panel (player panels, library options, long-press actions, replace with the server):
 * [TV_PANEL_WIDTH] wide and full height, with a gap from the content on its left, and a
 * rounded surface so it stands apart from the grid or the player.
 */
@Composable
fun Modifier.tvSidePanel(): Modifier =
  this
    .width(TV_PANEL_WIDTH)
    .fillMaxHeight()
    .padding(start = TV_CARD_SPACING)
    .clip(RoundedCornerShape(16.dp))
    .background(MaterialTheme.colorScheme.surfaceContainerLow)
    .padding(horizontal = 8.dp, vertical = 12.dp)
