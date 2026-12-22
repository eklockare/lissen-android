package org.grakovne.lissen.ui.components.slider

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import org.grakovne.lissen.R
import org.grakovne.lissen.ui.extensions.formatPlaybackSpeed
import kotlin.math.roundToInt

@Composable
fun PlaybackSpeedSlider(
  speed: Float,
  speedRange: ClosedRange<Float>,
  modifier: Modifier = Modifier,
  onSpeedUpdate: (Float) -> Unit,
) {
  val sliderRange = speedRange.start.toSliderValue()..speedRange.endInclusive.toSliderValue()

  CommonSlider(
    internalValue = speed.toSliderValue(),
    range = sliderRange,
    label = stringResource(R.string.playback_speed_title),
    readerStep = 2,
    formatHeader = { it.roundToInt().toSpeed().formatPlaybackSpeed() },
    modifier = modifier,
    onUpdate = { onSpeedUpdate(it.toInt().toSpeed()) },
  )
}

private const val SPEED_STEP = 0.05f

private fun Float.toSliderValue(): Int = (this / SPEED_STEP).roundToInt()

private fun Int.toSpeed(): Float = this * SPEED_STEP
