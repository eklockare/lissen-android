package org.grakovne.lissen.ui.adaptive

import dagger.Module
import dagger.Provides
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
object DeviceClassModule {
  @Provides
  fun provideDeviceClass(detector: DeviceClassDetector): DeviceClass = detector.deviceClass
}

@EntryPoint
@InstallIn(SingletonComponent::class)
interface DeviceClassEntryPoint {
  fun deviceClassDetector(): DeviceClassDetector
}
