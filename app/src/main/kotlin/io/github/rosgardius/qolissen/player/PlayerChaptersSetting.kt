package io.github.rosgardius.qolissen.player

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.grakovne.lissen.R
import org.grakovne.lissen.ui.screens.settings.composable.SettingsToggleItem

/**
 * Whether the player shows the chapters under the controls. Off, they open with the Chapters button only. On by
 * default, as upstream. Kept apart from Hilt, as the other fork settings.
 */
object PlayerChaptersSetting {
  private const val PREFS = "qolissen_player"
  private const val KEY = "chapters"

  @Volatile
  private var state: MutableStateFlow<Boolean>? = null

  fun enabled(context: Context): StateFlow<Boolean> = state(context).asStateFlow()

  fun set(
    context: Context,
    value: Boolean,
  ) {
    prefs(context).edit { putBoolean(KEY, value) }
    state(context).value = value
  }

  private fun state(context: Context): MutableStateFlow<Boolean> =
    state ?: synchronized(this) {
      state ?: MutableStateFlow(prefs(context).getBoolean(KEY, true)).also { state = it }
    }

  private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}

@Composable
fun playerChaptersShown(): Boolean {
  val context = LocalContext.current
  val shown by PlayerChaptersSetting.enabled(context).collectAsState()
  return shown
}

/** The switch in the appearance settings. */
@Composable
fun PlayerChaptersSettingsItem() {
  val context = LocalContext.current

  SettingsToggleItem(
    title = stringResource(R.string.qol_player_chapters_setting_title),
    description = stringResource(R.string.qol_player_chapters_setting_description),
    initialState = playerChaptersShown(),
  ) { PlayerChaptersSetting.set(context, it) }
}
