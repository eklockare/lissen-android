package org.grakovne.lissen.ui.adaptive.tv.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.flow.Flow
import org.grakovne.lissen.persistence.preferences.SecurePreferenceStore
import javax.inject.Inject
import javax.inject.Singleton

/**
 * TV-only user settings, kept out of the shared preference classes to avoid upstream merge
 * conflicts. Backed by the same [SecurePreferenceStore] the phone preferences use.
 */
@Singleton
class TvPreferences
  @Inject
  constructor(
    private val store: SecurePreferenceStore,
  ) {
    val dimTimeoutSecondsFlow: Flow<Int> = store.asFlow(KEY_TV_DIM_TIMEOUT_SECONDS, ::getDimTimeoutSeconds)
    val dimOpacityFlow: Flow<Float> = store.asFlow(KEY_TV_DIM_OPACITY, ::getDimOpacity)
    val dimImmediatelyFlow: Flow<Boolean> = store.asFlow(KEY_TV_DIM_IMMEDIATELY, ::getDimImmediately)

    /** When enabled, the player dims as soon as a book plays, overriding the timeout setting. */
    fun getDimImmediately(): Boolean = store.getBoolean(KEY_TV_DIM_IMMEDIATELY, DEFAULT_DIM_IMMEDIATELY)

    fun saveDimImmediately(enabled: Boolean) = store.putBoolean(KEY_TV_DIM_IMMEDIATELY, enabled)

    /** Seconds of playback without remote input before the player dims; [DIM_TIMEOUT_DISABLED] turns dimming off. */
    fun getDimTimeoutSeconds(): Int = store.getInt(KEY_TV_DIM_TIMEOUT_SECONDS, DEFAULT_DIM_TIMEOUT_SECONDS)

    fun saveDimTimeoutSeconds(seconds: Int) = store.putInt(KEY_TV_DIM_TIMEOUT_SECONDS, seconds.coerceAtLeast(DIM_TIMEOUT_DISABLED))

    /** Scrim opacity while dimmed, 0..1. */
    fun getDimOpacity(): Float = store.getFloat(KEY_TV_DIM_OPACITY, DEFAULT_DIM_OPACITY).coerceIn(0f, 1f)

    fun saveDimOpacity(opacity: Float) = store.putFloat(KEY_TV_DIM_OPACITY, opacity.coerceIn(0f, 1f))

    companion object {
      const val DIM_TIMEOUT_DISABLED = 0
      const val DEFAULT_DIM_TIMEOUT_SECONDS = 300
      const val DEFAULT_DIM_OPACITY = 0.95f
      const val DEFAULT_DIM_IMMEDIATELY = false

      private const val KEY_TV_DIM_TIMEOUT_SECONDS = "tv_dim_timeout_seconds"
      private const val KEY_TV_DIM_OPACITY = "tv_dim_opacity"
      private const val KEY_TV_DIM_IMMEDIATELY = "tv_dim_immediately"
    }
  }

@EntryPoint
@InstallIn(SingletonComponent::class)
interface TvPreferencesEntryPoint {
  fun tvPreferences(): TvPreferences
}

@Composable
fun rememberTvPreferences(): TvPreferences {
  val appContext = LocalContext.current.applicationContext

  return remember(appContext) {
    EntryPointAccessors
      .fromApplication(appContext, TvPreferencesEntryPoint::class.java)
      .tvPreferences()
  }
}
