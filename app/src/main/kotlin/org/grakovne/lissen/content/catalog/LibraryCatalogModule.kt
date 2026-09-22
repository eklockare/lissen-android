package org.grakovne.lissen.content.catalog

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import org.grakovne.lissen.common.RunningComponent

@Module
@InstallIn(SingletonComponent::class)
interface LibraryCatalogModule {
  @Binds
  @IntoSet
  fun bindLibraryCatalogSyncTrigger(trigger: LibraryCatalogSyncTrigger): RunningComponent
}
