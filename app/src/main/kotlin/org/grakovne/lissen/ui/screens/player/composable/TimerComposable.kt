package org.grakovne.lissen.ui.screens.player.composable

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.grakovne.lissen.R
import org.grakovne.lissen.common.withHaptic
import org.grakovne.lissen.domain.ChaptersTimerOption
import org.grakovne.lissen.domain.DurationTimerOption
import org.grakovne.lissen.domain.LibraryType
import org.grakovne.lissen.domain.SmartTimerOption
import org.grakovne.lissen.domain.TimerOption
import org.grakovne.lissen.ui.components.LissenModalBottomSheet
import org.grakovne.lissen.ui.components.slider.SleepTimerSlider
import org.grakovne.lissen.ui.screens.settings.composable.SmartSleepPermissionPromptEffect

// the default timer is set without a book, so the chapter count is capped here and
// clamped again against the real book when the timer is armed
internal const val MAX_DEFAULT_TIMER_CHAPTERS = 10

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimerComposable(
  currentOption: TimerOption?,
  libraryType: LibraryType,
  maxChapters: Int,
  onOptionSelected: (TimerOption?) -> Unit,
  onDismissRequest: () -> Unit,
  shouldPromptSmartSleepPermissions: () -> Boolean = { false },
  onSmartSleepPermissionsPrompted: () -> Unit = {},
  onLocationPermissionResult: (Boolean) -> Unit = {},
) {
  val view = LocalView.current
  val context = LocalContext.current
  var smartSleepActivated by remember { mutableStateOf(false) }

  SmartSleepPermissionPromptEffect(
    trigger = smartSleepActivated || currentOption == SmartTimerOption,
    shouldPromptOnce = shouldPromptSmartSleepPermissions,
    onPrompted = onSmartSleepPermissionsPrompted,
    onLocationPermissionResult = onLocationPermissionResult,
  )

  val presets: List<TimerOption?> =
    when (currentOption) {
      is ChaptersTimerOption -> listOf(null) + CHAPTER_PRESETS.map { ChaptersTimerOption(it) }
      else -> listOf(null) + DURATION_PRESETS.map { DurationTimerOption(it) }
    }

  LissenModalBottomSheet(
    containerColor = colorScheme.background,
    onDismissRequest = onDismissRequest,
    content = {
      Column(
        modifier =
          Modifier
            .fillMaxWidth()
            .padding(bottom = 16.dp)
            .padding(horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
      ) {
        Text(
          text = stringResource(R.string.timer_title),
          style = typography.bodyLarge,
        )

        SleepTimerSlider(
          libraryType = libraryType,
          context = context,
          option = currentOption,
          maxChapters = maxChapters,
          modifier =
            Modifier
              .fillMaxWidth()
              .padding(vertical = 16.dp),
          onUpdate = {
            onOptionSelected(it)
          },
        )

        val smartSelected = currentOption.isSame(SmartTimerOption)

        FilledTonalButton(
          onClick = {
            withHaptic(view) {
              smartSleepActivated = true
              onOptionSelected(SmartTimerOption)
            }
          },
          modifier =
            Modifier
              .fillMaxWidth()
              .padding(bottom = 12.dp),
          shape = CircleShape,
          colors =
            ButtonDefaults.filledTonalButtonColors(
              containerColor =
                if (smartSelected) {
                  colorScheme.primary
                } else {
                  colorScheme.surfaceContainer
                },
              contentColor =
                if (smartSelected) {
                  colorScheme.onPrimary
                } else {
                  colorScheme.onSurfaceVariant
                },
            ),
        ) {
          Icon(
            imageVector = Icons.Outlined.Bedtime,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(8.dp))
          Text(
            text = stringResource(R.string.timer_option_smart_pill),
            style =
              if (smartSelected) {
                typography.labelLarge.copy(fontWeight = FontWeight.Bold)
              } else {
                typography.labelLarge
              },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
          presets.forEach { value ->
            FilledTonalButton(
              onClick = {
                withHaptic(view) {
                  onOptionSelected(value)
                }
              },
              enabled = value !is ChaptersTimerOption || value.chapters <= maxChapters,
              modifier = Modifier.size(56.dp),
              shape = CircleShape,
              colors =
                ButtonDefaults.filledTonalButtonColors(
                  containerColor =
                    if (currentOption.isSame(value)) {
                      colorScheme.primary
                    } else {
                      colorScheme.surfaceContainer
                    },
                  contentColor =
                    if (currentOption.isSame(value)) {
                      colorScheme.onPrimary
                    } else {
                      colorScheme.onSurfaceVariant
                    },
                ),
              contentPadding = PaddingValues(0.dp),
            ) {
              if (value == null) {
                val fontSize = typography.labelMedium.fontSize
                val iconSize = with(LocalDensity.current) { fontSize.toDp() } * 1.5f

                Icon(
                  imageVector = Icons.Outlined.Close,
                  contentDescription = null,
                  modifier = Modifier.size(iconSize),
                )
              } else {
                Text(
                  text =
                    when (value) {
                      is ChaptersTimerOption -> value.chapters.toString()
                      is DurationTimerOption -> value.duration.toString()
                      SmartTimerOption -> stringResource(R.string.timer_option_smart_short)
                    },
                  style =
                    if (currentOption.isSame(value)) {
                      typography.labelMedium.copy(fontWeight = FontWeight.Bold)
                    } else {
                      typography.labelMedium
                    },
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
            }
          }
        }
      }
    },
  )
}

private fun TimerOption?.isSame(that: TimerOption?) =
  when (this) {
    is ChaptersTimerOption -> that is ChaptersTimerOption && that.chapters == chapters
    is DurationTimerOption -> that is DurationTimerOption && that.duration == duration
    SmartTimerOption -> that == SmartTimerOption
    null -> that == null
  }

private val CHAPTER_PRESETS = listOf(2, 3, 5, 7)
private val DURATION_PRESETS = listOf(10, 15, 30, 60)
