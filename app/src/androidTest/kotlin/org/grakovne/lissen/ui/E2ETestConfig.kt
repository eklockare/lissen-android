package org.grakovne.lissen.ui

import android.content.Context
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.core.content.edit
import androidx.test.platform.app.InstrumentationRegistry

internal const val DEMO_HOST = "https://demo.lissenapp.org"
internal const val DEMO_USERNAME = "demo"
internal const val DEMO_PASSWORD = "demo"
internal const val TIMEOUT_MS = 45_000L

internal object E2ESession {
  private var snapshot: Map<String, Any?>? = null

  val available: Boolean
    get() = snapshot != null

  fun capture() {
    snapshot = securePrefs().all.toMap()
  }

  fun restore() {
    val data = snapshot ?: return

    securePrefs().edit(commit = true) {
      data.forEach { (key, value) ->
        when (value) {
          is String -> putString(key, value)
          is Boolean -> putBoolean(key, value)
          is Int -> putInt(key, value)
          is Long -> putLong(key, value)
          is Float -> putFloat(key, value)
          is Set<*> -> putStringSet(key, value.filterIsInstance<String>().toSet())
        }
      }
    }
  }

  private fun securePrefs() =
    InstrumentationRegistry
      .getInstrumentation()
      .targetContext
      .getSharedPreferences("secure_prefs", Context.MODE_PRIVATE)
}

@OptIn(ExperimentalTestApi::class)
internal fun ComposeTestRule.loginToLibrary(scrollToButton: Boolean = false) {
  if (E2ESession.available) {
    waitUntilAtLeastOneExists(
      matcher = hasTestTag("libraryScreen"),
      timeoutMillis = TIMEOUT_MS,
    )
    return
  }

  onNodeWithTag("hostInput").performTextInput(DEMO_HOST)
  onNodeWithTag("usernameInput").performTextInput(DEMO_USERNAME)
  onNodeWithTag("passwordInput").performTextInput(DEMO_PASSWORD)

  val loginButton = onNodeWithTag("loginButton")
  if (scrollToButton) {
    loginButton.performScrollTo()
  }
  loginButton.performClick()

  waitUntilAtLeastOneExists(
    matcher = hasTestTag("libraryScreen"),
    timeoutMillis = TIMEOUT_MS,
  )
  E2ESession.capture()
}
