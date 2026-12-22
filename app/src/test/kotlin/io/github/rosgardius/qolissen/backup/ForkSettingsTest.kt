package io.github.rosgardius.qolissen.backup

import android.content.Context
import android.content.SharedPreferences
import io.github.rosgardius.qolissen.update.UpdateManager
import io.github.rosgardius.qolissen.update.UpdateState
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.MutableStateFlow
import org.grakovne.lissen.persistence.preferences.LissenConfigProvider
import org.grakovne.lissen.persistence.preferences.SettingsBackup
import org.grakovne.lissen.persistence.preferences.SettingsBackupManager
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

class ForkSettingsTest {
  @TempDir
  lateinit var cache: File

  private val stored = mutableMapOf<String, Any>()
  private val context = mockk<Context>(relaxed = true)
  private val updateState = MutableStateFlow(mockk<UpdateState>())
  private val updates = mockk<UpdateManager>(relaxed = true)
  private val upstream = mockk<SettingsBackupManager>(relaxed = true)

  private val settings = ForkSettings(context, updates)
  private val provider = LissenConfigProvider(context, upstream, settings)

  private val defaults =
    ForkSettingsBackup(
      covers = true,
      groupScreens = false,
      playerBookProgress = false,
      playerSeriesProgress = false,
      playerChapters = true,
      smoothSpeed = false,
      seriesAutoplay = false,
      streamReserveMinutes = 1,
      seriesDownloadWithFinished = false,
      updatesAutoCheck = true,
      updatesAutoInstall = false,
    )

  private val changed =
    ForkSettingsBackup(
      covers = false,
      groupScreens = true,
      playerBookProgress = true,
      playerSeriesProgress = true,
      playerChapters = false,
      smoothSpeed = true,
      seriesAutoplay = true,
      streamReserveMinutes = 25,
      seriesDownloadWithFinished = true,
      updatesAutoCheck = false,
      updatesAutoInstall = true,
    )

  @BeforeEach
  fun setUp() {
    val editor = mockk<SharedPreferences.Editor>(relaxed = true)
    val prefs = mockk<SharedPreferences>(relaxed = true)
    every { context.applicationContext } returns context
    every { context.cacheDir } returns cache
    every { context.getSharedPreferences(any(), any()) } returns prefs
    every { prefs.edit() } returns editor
    every { prefs.getBoolean(any(), any()) } answers { stored[firstArg()] as? Boolean ?: secondArg() }
    every { prefs.getInt(any(), any()) } answers { stored[firstArg()] as? Int ?: secondArg() }
    every { editor.putBoolean(any(), any()) } answers {
      stored[firstArg()] = secondArg<Boolean>()
      editor
    }
    every { editor.putInt(any(), any()) } answers {
      stored[firstArg()] = secondArg<Int>()
      editor
    }

    every { updates.state } returns updateState
    updates(autoCheck = true, autoInstall = false)
    every { updates.setAutoCheck(any()) } answers { updates(firstArg(), updateState.value.autoInstall) }
    every { updates.setAutoInstall(any()) } answers { updates(updateState.value.autoCheck, firstArg()) }
    every { upstream.exportSettings() } returns SettingsBackup(colorScheme = "DARK")

    settings.import(defaults)
  }

  // the settings are objects, shared by the tests of one process
  @AfterEach
  fun tearDown() = settings.import(defaults)

  private fun updates(
    autoCheck: Boolean,
    autoInstall: Boolean,
  ) {
    updateState.value =
      mockk {
        every { this@mockk.autoCheck } returns autoCheck
        every { this@mockk.autoInstall } returns autoInstall
      }
  }

  @Test
  fun `the exported file brings every setting back`() {
    settings.import(changed)
    val json = provider.exportConfigFile()!!.readText()
    settings.import(defaults)
    assertEquals(defaults, settings.export())

    assertTrue(provider.importConfig(json))

    assertEquals(changed, settings.export())
    assertEquals(false, stored["covers"])
    assertEquals(25, stored["stream_reserve_minutes"])
    verify { upstream.importSettings(match { it.colorScheme == "DARK" }) }
  }

  @Test
  fun `a file of Lissen leaves the fork's settings as they are`() {
    settings.import(changed)

    assertTrue(provider.importConfig("""{"schemaVersion":1,"colorScheme":"DARK"}"""))

    assertEquals(changed, settings.export())
    verify { upstream.importSettings(match { it.colorScheme == "DARK" }) }
  }

  @Test
  fun `a setting missing from the file stays as it is, an unknown one is skipped`() {
    settings.import(changed)

    assertTrue(provider.importConfig("""{"schemaVersion":1,"qolissen":{"covers":true,"later":{"a":[1]}},"unknown":{"b":2}}"""))

    assertEquals(changed.copy(covers = true), settings.export())
  }
}
