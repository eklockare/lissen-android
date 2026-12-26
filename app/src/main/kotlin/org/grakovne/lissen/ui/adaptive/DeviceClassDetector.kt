package org.grakovne.lissen.ui.adaptive

import android.app.UiModeManager
import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DeviceClassDetector
  @Inject
  constructor(
    @ApplicationContext private val context: Context,
  ) {
    val deviceClass: DeviceClass by lazy {
      val uiModeManager = context.getSystemService(Context.UI_MODE_SERVICE) as? UiModeManager

      detectDeviceClass(
        isTelevisionUiMode = uiModeManager?.currentModeType == Configuration.UI_MODE_TYPE_TELEVISION,
        hasLeanbackFeature = context.packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK),
      )
    }

    companion object {
      fun detectDeviceClass(
        isTelevisionUiMode: Boolean,
        hasLeanbackFeature: Boolean,
      ): DeviceClass =
        when (isTelevisionUiMode || hasLeanbackFeature) {
          true -> DeviceClass.TELEVISION
          false -> DeviceClass.PHONE
        }
    }
  }
