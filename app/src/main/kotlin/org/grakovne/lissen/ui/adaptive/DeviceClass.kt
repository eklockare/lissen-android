package org.grakovne.lissen.ui.adaptive

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.platform.LocalContext
import dagger.hilt.android.EntryPointAccessors

enum class DeviceClass {
  PHONE,
  TELEVISION,
}

@Composable
@ReadOnlyComposable
fun deviceClass(): DeviceClass =
  EntryPointAccessors
    .fromApplication(
      LocalContext.current.applicationContext,
      DeviceClassEntryPoint::class.java,
    ).deviceClassDetector()
    .deviceClass
