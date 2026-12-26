package org.grakovne.lissen.ui.adaptive.tv.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.tv.material3.ListItem
import androidx.tv.material3.ListItemDefaults
import androidx.tv.material3.Text
import org.grakovne.lissen.R
import org.grakovne.lissen.ui.adaptive.tv.TV_OVERSCAN_HORIZONTAL
import org.grakovne.lissen.ui.adaptive.tv.TV_OVERSCAN_VERTICAL
import org.grakovne.lissen.ui.adaptive.tv.TV_SECTION_SPACING
import org.grakovne.lissen.ui.adaptive.tv.tvContentWidth
import org.grakovne.lissen.ui.navigation.AppNavigationService
import org.grakovne.lissen.viewmodel.ConnectionSettingsViewModel
import org.grakovne.lissen.viewmodel.LibrarySettingsViewModel
import kotlin.math.roundToInt

/**
 * Minimal 10-foot settings: a focusable list covering the high-value items (library selection,
 * playback and seek preferences, logout). Deep/advanced settings keep routing to the phone
 * composables until they are replaced screen by screen.
 */
@Composable
fun TvSettingsScreen(
  navController: AppNavigationService,
  viewModel: ConnectionSettingsViewModel = hiltViewModel(),
  librarySettingsViewModel: LibrarySettingsViewModel = hiltViewModel(),
) {
  val tvPreferences = rememberTvPreferences()
  val dimTimeoutSeconds by tvPreferences.dimTimeoutSecondsFlow
    .collectAsState(initial = tvPreferences.getDimTimeoutSeconds())
  val dimOpacity by tvPreferences.dimOpacityFlow
    .collectAsState(initial = tvPreferences.getDimOpacity())
  val dimImmediately by tvPreferences.dimImmediatelyFlow
    .collectAsState(initial = tvPreferences.getDimImmediately())

  var confirmLogout by remember { mutableStateOf(false) }

  val host by viewModel.host.collectAsState()
  val username by viewModel.username.collectAsState()
  val libraries by librarySettingsViewModel.libraries.collectAsState()
  val preferredLibrary by librarySettingsViewModel.preferredLibrary.collectAsState()

  LaunchedEffect(Unit) {
    librarySettingsViewModel.fetchLibraries()
    viewModel.refreshConnectionInfo()
  }

  Column(
    modifier =
      Modifier
        .fillMaxSize()
        .padding(
          horizontal = TV_OVERSCAN_HORIZONTAL,
          vertical = TV_OVERSCAN_VERTICAL,
        ),
  ) {
    Text(
      text = stringResource(R.string.settings_screen_title),
      style =
        MaterialTheme.typography.headlineMedium.copy(
          fontWeight = FontWeight.SemiBold,
          color = MaterialTheme.colorScheme.onBackground,
        ),
    )

    username?.let {
      Spacer(modifier = Modifier.height(8.dp))

      Text(
        text = "${stringResource(R.string.settings_screen_connected_as_title)} $it • ${host?.url.orEmpty()}",
        style =
          MaterialTheme.typography.bodyMedium.copy(
            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f),
          ),
      )
    }

    Spacer(modifier = Modifier.height(TV_SECTION_SPACING))

    LazyColumn(modifier = Modifier.width(tvContentWidth(560.dp))) {
      // Account rows need a session; Settings is also reachable from the login screen.
      if (username != null) {
        item(key = "library") {
          TvSettingsItem(
            title = stringResource(R.string.library_screen_library_title),
            value = preferredLibrary?.title,
            onClick = {
              if (libraries.isNotEmpty()) {
                val currentIndex = libraries.indexOfFirst { it.id == preferredLibrary?.id }
                val next = libraries[(currentIndex + 1) % libraries.size]
                librarySettingsViewModel.preferLibrary(next)
              }
            },
          )
        }
      }

      item(key = "connection") {
        TvSettingsItem(
          title = stringResource(R.string.connection_settings_title),
          onClick = { navController.showConnectionSettings() },
        )
      }

      item(key = "playback") {
        TvSettingsItem(
          title = stringResource(R.string.playback_preferences_title),
          onClick = { navController.showPlaybackPreferences() },
        )
      }

      item(key = "seek") {
        TvSettingsItem(
          title = stringResource(R.string.settings_screen_seek_time_title),
          onClick = { navController.showSeekSettings() },
        )
      }

      item(key = "sleep_timer") {
        TvSettingsItem(
          title = stringResource(R.string.sleep_timer_settings_title),
          onClick = { navController.showSleepTimerSettings() },
        )
      }

      item(key = "appearance") {
        TvSettingsItem(
          title = stringResource(R.string.appearance_preferences_title),
          onClick = { navController.showAppearancePreferences() },
        )
      }

      item(key = "download_settings") {
        TvSettingsItem(
          title = stringResource(R.string.download_settings_title),
          onClick = { navController.showCacheSettings() },
        )
      }

      item(key = "downloads") {
        TvSettingsItem(
          title = stringResource(R.string.settings_screen_cached_items_title),
          onClick = { navController.showCachedItemsSettings() },
        )
      }

      item(key = "advanced") {
        TvSettingsItem(
          title = stringResource(R.string.settings_screen_advanced_preferences_title),
          onClick = { navController.showAdvancedSettings() },
        )
      }

      item(key = "dimming_header") {
        Spacer(modifier = Modifier.height(TV_SECTION_SPACING))

        Text(
          text = stringResource(R.string.tv_settings_screen_dimming_title),
          style =
            MaterialTheme.typography.titleMedium.copy(
              fontWeight = FontWeight.SemiBold,
              color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.8f),
            ),
          modifier = Modifier.padding(vertical = 8.dp),
        )
      }

      item(key = "dim_immediately") {
        TvSettingsItem(
          title = stringResource(R.string.tv_settings_dim_immediately_title),
          value =
            stringResource(
              when (dimImmediately) {
                true -> R.string.tv_settings_dim_immediately_on
                false -> R.string.tv_settings_dim_immediately_off
              },
            ),
          onClick = {
            tvPreferences.saveDimImmediately(dimImmediately.not())
          },
        )
      }

      item(key = "dim_timeout") {
        TvSettingsItem(
          title = stringResource(R.string.tv_settings_dim_timeout_title),
          value = dimTimeoutLabel(dimTimeoutSeconds),
          onClick = {
            tvPreferences.saveDimTimeoutSeconds(nextDimTimeout(dimTimeoutSeconds))
          },
        )
      }

      item(key = "dim_opacity") {
        TvSettingsItem(
          title = stringResource(R.string.tv_settings_dim_opacity_title),
          value =
            stringResource(
              R.string.tv_settings_dim_opacity_percent,
              (dimOpacity * 100).roundToInt(),
            ),
          onClick = {
            tvPreferences.saveDimOpacity(nextDimOpacity(dimOpacity))
          },
        )
      }

      if (username != null) {
        item(key = "logout") {
          TvSettingsItem(
            title = stringResource(R.string.disconnect_from_server_title),
            value = stringResource(R.string.disconnect_from_server_confirmation_message).takeIf { confirmLogout },
            onClick = { confirmLogout = !confirmLogout },
          )
        }

        // A second, explicit step, like the phone's confirmation sheet.
        if (confirmLogout) {
          item(key = "logout_confirm") {
            TvSettingsItem(
              title = stringResource(R.string.disconnect_from_server_confirm),
              onClick = {
                confirmLogout = false
                navController.showLogin()
                viewModel.logout()
              },
            )
          }

          item(key = "logout_cancel") {
            TvSettingsItem(
              title = stringResource(R.string.mini_player_action_close),
              onClick = { confirmLogout = false },
            )
          }
        }
      }
    }
  }
}

@Composable
private fun dimTimeoutLabel(seconds: Int): String =
  when {
    seconds <= TvPreferences.DIM_TIMEOUT_DISABLED -> {
      stringResource(R.string.tv_settings_dim_timeout_off)
    }

    seconds < SECONDS_PER_MINUTE -> {
      stringResource(R.string.tv_settings_dim_timeout_seconds, seconds)
    }

    else -> {
      stringResource(R.string.tv_settings_dim_timeout_minutes, seconds / SECONDS_PER_MINUTE)
    }
  }

private val DIM_TIMEOUT_PRESETS = listOf(0, 30, 60, 120, 300, 600, 900, 1800)

internal fun nextDimTimeout(current: Int): Int {
  val index = DIM_TIMEOUT_PRESETS.indexOf(current)
  return DIM_TIMEOUT_PRESETS[(index + 1) % DIM_TIMEOUT_PRESETS.size]
}

internal fun nextDimOpacity(current: Float): Float {
  val percent = (current * 100).roundToInt()

  val next =
    when {
      percent >= DIM_OPACITY_MAX_PERCENT -> DIM_OPACITY_MIN_PERCENT
      else -> (percent + DIM_OPACITY_STEP_PERCENT).coerceIn(DIM_OPACITY_MIN_PERCENT, DIM_OPACITY_MAX_PERCENT)
    }

  return next / 100f
}

private const val SECONDS_PER_MINUTE = 60
private const val DIM_OPACITY_MIN_PERCENT = 50
private const val DIM_OPACITY_MAX_PERCENT = 100
private const val DIM_OPACITY_STEP_PERCENT = 5

@Composable
private fun TvSettingsItem(
  title: String,
  value: String? = null,
  onClick: () -> Unit,
) {
  ListItem(
    selected = false,
    onClick = onClick,
    colors =
      ListItemDefaults.colors(
        containerColor = androidx.compose.ui.graphics.Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onBackground,
        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        focusedContentColor = MaterialTheme.colorScheme.onBackground,
      ),
    headlineContent = { Text(text = title) },
    supportingContent = {
      value?.let {
        Text(
          text = it,
          style =
            MaterialTheme.typography.bodySmall.copy(
              color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f),
            ),
        )
      }
    },
  )
}
