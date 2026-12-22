package org.grakovne.lissen.ui.components.slider

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import io.github.rosgardius.qolissen.ui.ValueSlider

@Composable
fun CommonSlider(
  internalValue: Int,
  range: IntRange,
  label: String,
  formatHeader: (Float) -> String,
  modifier: Modifier = Modifier,
  readerStep: Int = 1,
  onUpdate: (Float) -> Unit,
) {
  val value = internalValue.coerceIn(range)

  ValueSlider(
    value = value,
    range = range,
    label = label,
    valueText = formatHeader(value.toFloat()),
    onChange = { onUpdate(it.toFloat()) },
    modifier = modifier,
    readerStep = readerStep,
  )
}
