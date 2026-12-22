package org.grakovne.lissen.ui.components.slider

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import org.grakovne.lissen.R
import kotlin.math.roundToInt

@Composable
fun VolumeBoostSlider(
  db: Int,
  modifier: Modifier = Modifier,
  onUpdate: (Int) -> Unit,
) {
  CommonSlider(
    internalValue = db.coerceIn(MIN_DB, MAX_DB),
    range = MIN_DB..MAX_DB,
    label = stringResource(R.string.volume_boost_title),
    formatHeader = { "${it.roundToInt()} dB" },
    modifier = modifier,
    onUpdate = { onUpdate(it.roundToInt().coerceIn(MIN_DB, MAX_DB)) },
  )
}

private const val MIN_DB = 0
private const val MAX_DB = 25
