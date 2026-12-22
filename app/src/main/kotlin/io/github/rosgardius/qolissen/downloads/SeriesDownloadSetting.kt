package io.github.rosgardius.qolissen.downloads

import android.content.Context
import androidx.annotation.StringRes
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

/** Whether the download of a series takes its finished books too. Off by default, as upstream. */
object SeriesDownloadSetting {
  private const val PREFS = "qolissen_downloads"
  private const val KEY = "series_with_finished"

  @Volatile
  private var state: MutableStateFlow<Boolean>? = null

  fun withFinished(context: Context): StateFlow<Boolean> = state(context).asStateFlow()

  fun isWithFinished(context: Context): Boolean = state(context).value

  fun set(
    context: Context,
    value: Boolean,
  ) {
    prefs(context).edit { putBoolean(KEY, value) }
    state(context).value = value
  }

  /** Why a series had nothing to queue. */
  @StringRes
  fun nothingToDownload(context: Context): Int =
    when (isWithFinished(context)) {
      true -> R.string.qol_series_download_nothing
      false -> R.string.qol_groups_download_nothing
    }

  private fun state(context: Context): MutableStateFlow<Boolean> =
    state ?: synchronized(this) {
      state ?: MutableStateFlow(prefs(context).getBoolean(KEY, false)).also { state = it }
    }

  private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}

/** The switch in the download settings. */
@Composable
fun SeriesDownloadSettingsItem() {
  val context = LocalContext.current
  val checked by SeriesDownloadSetting.withFinished(context).collectAsState()

  SettingsToggleItem(
    title = stringResource(R.string.qol_series_download_setting_title),
    description = stringResource(R.string.qol_series_download_setting_description),
    initialState = checked,
  ) { SeriesDownloadSetting.set(context, it) }
}
