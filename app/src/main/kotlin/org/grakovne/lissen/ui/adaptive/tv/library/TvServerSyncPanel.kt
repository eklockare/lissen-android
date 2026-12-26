package org.grakovne.lissen.ui.adaptive.tv.library

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.tv.material3.ListItem
import androidx.tv.material3.Text
import org.grakovne.lissen.R
import org.grakovne.lissen.ui.adaptive.tv.TV_PANEL_TEXT_INSET
import org.grakovne.lissen.ui.adaptive.tv.player.TvPanelTitle
import org.grakovne.lissen.ui.adaptive.tv.player.tvPanelItemColors
import org.grakovne.lissen.ui.adaptive.tv.tvSidePanel

/**
 * Confirmation for "replace with the server": what it does, a confirm row, and Cancel. Cancel
 * has the first focus, so a stray click changes nothing. Back cancels.
 */
@Composable
internal fun TvServerSyncPanel(
  working: Boolean,
  failed: Boolean,
  blockedByRefresh: Boolean,
  onConfirm: () -> Unit,
  onCancel: () -> Unit,
) {
  val cancelFocus = remember { FocusRequester() }
  LaunchedEffect(Unit) { runCatching { cancelFocus.requestFocus() } }

  BackHandler(enabled = working.not()) { onCancel() }

  LazyColumn(
    modifier =
      Modifier
        .tvSidePanel(),
    verticalArrangement = Arrangement.spacedBy(4.dp),
  ) {
    item(key = "title") { TvPanelTitle(stringResource(R.string.tv_server_sync_title)) }

    item(key = "message") {
      Text(
        text = stringResource(R.string.tv_server_sync_message),
        style = MaterialTheme.typography.bodyMedium,
        modifier = Modifier.padding(start = TV_PANEL_TEXT_INSET, end = TV_PANEL_TEXT_INSET, bottom = 8.dp),
      )
    }

    item(key = "cancel") {
      ListItem(
        selected = false,
        enabled = working.not(),
        onClick = onCancel,
        colors = tvPanelItemColors(),
        modifier = Modifier.fillMaxWidth().focusRequester(cancelFocus),
        headlineContent = { Text(stringResource(R.string.mini_player_action_close)) },
      )
    }

    item(key = "confirm") {
      ListItem(
        selected = false,
        enabled = working.not(),
        onClick = onConfirm,
        colors = tvPanelItemColors(),
        modifier = Modifier.fillMaxWidth(),
        headlineContent = {
          Text(
            text = stringResource(R.string.tv_server_sync_confirm),
            color = MaterialTheme.colorScheme.error,
          )
        },
      )
    }

    if (working) {
      item(key = "working") {
        CircularProgressIndicator(
          modifier = Modifier.padding(start = TV_PANEL_TEXT_INSET).size(24.dp),
          strokeWidth = 2.dp,
        )
      }
    }

    if (blockedByRefresh) {
      item(key = "blocked") {
        Text(
          text = stringResource(R.string.tv_server_sync_refresh_running),
          color = MaterialTheme.colorScheme.error,
          modifier = Modifier.padding(horizontal = TV_PANEL_TEXT_INSET, vertical = 8.dp),
        )
      }
    }

    if (failed) {
      item(key = "failed") {
        Text(
          text = stringResource(R.string.tv_server_sync_failed),
          color = MaterialTheme.colorScheme.error,
          modifier = Modifier.padding(horizontal = TV_PANEL_TEXT_INSET, vertical = 8.dp),
        )
      }
    }
  }
}
