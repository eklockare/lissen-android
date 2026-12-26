package org.grakovne.lissen.ui.adaptive

import android.app.UiModeManager
import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration
import io.mockk.every
import io.mockk.mockk
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class DeviceClassDetectorTest {
  @Test
  fun `television ui mode alone yields television`() {
    val result =
      DeviceClassDetector.detectDeviceClass(
        isTelevisionUiMode = true,
        hasLeanbackFeature = false,
      )

    assertEquals(DeviceClass.TELEVISION, result)
  }

  @Test
  fun `leanback feature alone yields television`() {
    val result =
      DeviceClassDetector.detectDeviceClass(
        isTelevisionUiMode = false,
        hasLeanbackFeature = true,
      )

    assertEquals(DeviceClass.TELEVISION, result)
  }

  @Test
  fun `both signals yield television`() {
    val result =
      DeviceClassDetector.detectDeviceClass(
        isTelevisionUiMode = true,
        hasLeanbackFeature = true,
      )

    assertEquals(DeviceClass.TELEVISION, result)
  }

  @Test
  fun `neither signal yields phone`() {
    val result =
      DeviceClassDetector.detectDeviceClass(
        isTelevisionUiMode = false,
        hasLeanbackFeature = false,
      )

    assertEquals(DeviceClass.PHONE, result)
  }

  @Test
  fun `detector reads ui mode manager and package manager from context`() {
    val uiModeManager =
      mockk<UiModeManager> {
        every { currentModeType } returns Configuration.UI_MODE_TYPE_TELEVISION
      }
    val packageManager =
      mockk<PackageManager> {
        every { hasSystemFeature(PackageManager.FEATURE_LEANBACK) } returns false
      }
    val context =
      mockk<Context> {
        every { getSystemService(Context.UI_MODE_SERVICE) } returns uiModeManager
        every { getPackageManager() } returns packageManager
      }

    assertEquals(DeviceClass.TELEVISION, DeviceClassDetector(context).deviceClass)
  }

  @Test
  fun `detector falls back to phone when no signal is present`() {
    val uiModeManager =
      mockk<UiModeManager> {
        every { currentModeType } returns Configuration.UI_MODE_TYPE_NORMAL
      }
    val packageManager =
      mockk<PackageManager> {
        every { hasSystemFeature(PackageManager.FEATURE_LEANBACK) } returns false
      }
    val context =
      mockk<Context> {
        every { getSystemService(Context.UI_MODE_SERVICE) } returns uiModeManager
        every { getPackageManager() } returns packageManager
      }

    assertEquals(DeviceClass.PHONE, DeviceClassDetector(context).deviceClass)
  }
}
