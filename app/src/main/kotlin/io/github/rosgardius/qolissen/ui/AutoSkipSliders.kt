package io.github.rosgardius.qolissen.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import org.grakovne.lissen.R
import org.grakovne.lissen.ui.extensions.formatTime
import org.grakovne.lissen.ui.extensions.spokenDuration

/** How much to skip at the start and at the end of a chapter, up to five minutes each: a slider for either. */
@Composable
fun AutoSkipSliders(
  introSeconds: Int,
  outroSeconds: Int,
  modifier: Modifier = Modifier,
  onUpdateFinished: () -> Unit,
  onUpdate: (introSeconds: Int, outroSeconds: Int) -> Unit,
) {
  val currentOnUpdateFinished by rememberUpdatedState(onUpdateFinished)

  // closing the sheet during a drag cancels the gesture: the dragged value still counts
  DisposableEffect(Unit) { onDispose { currentOnUpdateFinished() } }

  Column(
    modifier = modifier,
    verticalArrangement = Arrangement.spacedBy(16.dp),
  ) {
    ValueSlider(
      value = introSeconds / STEP_SECONDS,
      range = 0..MAX_STEPS,
      label = stringResource(R.string.qol_skip_intro),
      valueText = stringResource(R.string.player_settings_intro_value, introSeconds.formatTime()),
      spokenValue = stringResource(R.string.player_settings_intro_value, spokenDuration(introSeconds)),
      sliderState = spokenDuration(introSeconds),
      lessLabel = stringResource(R.string.qol_skip_intro_less),
      moreLabel = stringResource(R.string.qol_skip_intro_more),
      onChange = { onUpdate(it * STEP_SECONDS, outroSeconds) },
      onChangeFinished = onUpdateFinished,
    )

    ValueSlider(
      value = outroSeconds / STEP_SECONDS,
      range = 0..MAX_STEPS,
      label = stringResource(R.string.qol_skip_outro),
      valueText = stringResource(R.string.player_settings_outro_value, outroSeconds.formatTime()),
      spokenValue = stringResource(R.string.player_settings_outro_value, spokenDuration(outroSeconds)),
      sliderState = spokenDuration(outroSeconds),
      lessLabel = stringResource(R.string.qol_skip_outro_less),
      moreLabel = stringResource(R.string.qol_skip_outro_more),
      onChange = { onUpdate(introSeconds, it * STEP_SECONDS) },
      onChangeFinished = onUpdateFinished,
    )
  }
}

private const val STEP_SECONDS = 5
private const val MAX_STEPS = 60
