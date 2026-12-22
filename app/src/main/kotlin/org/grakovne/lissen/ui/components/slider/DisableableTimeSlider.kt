package org.grakovne.lissen.ui.components.slider

import android.content.Context
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import kotlin.math.roundToInt

/** Every number of seconds from one up to [maxSeconds], or off at the very left. */
@Composable
fun DisableableTimeSlider(
  context: Context,
  label: String,
  seconds: Int?,
  maxSeconds: Int,
  @PluralsRes secondsLabel: Int,
  @StringRes offLabel: Int,
  modifier: Modifier = Modifier,
  onUpdate: (Int?) -> Unit,
) {
  CommonSlider(
    internalValue = seconds ?: OFF,
    range = OFF..maxSeconds,
    label = label,
    formatHeader = { value ->
      when (val v = value.roundToInt().coerceIn(OFF, maxSeconds)) {
        OFF -> context.getString(offLabel)
        else -> context.resources.getQuantityString(secondsLabel, v, v)
      }
    },
    modifier = modifier,
    readerStep = 5,
    onUpdate = { onUpdate(it.roundToInt().coerceIn(OFF, maxSeconds).takeUnless { v -> v == OFF }) },
  )
}

private const val OFF = 0
