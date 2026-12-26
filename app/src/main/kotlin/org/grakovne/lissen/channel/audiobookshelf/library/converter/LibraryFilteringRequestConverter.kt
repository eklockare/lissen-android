package org.grakovne.lissen.channel.audiobookshelf.library.converter

import android.util.Base64
import org.grakovne.lissen.channel.audiobookshelf.common.api.encodeLibraryFilter
import org.grakovne.lissen.channel.common.LibraryFilters
import org.grakovne.lissen.persistence.preferences.LibraryPreferences
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class LibraryFilteringRequestConverter
  @Inject
  constructor() {
    fun apply(preferences: LibraryPreferences): String? {
      val selectedTag = preferences.getSelectedTag()?.takeIf { it.isNotBlank() }
      if (selectedTag != null) {
        val encoded = Base64.encodeToString(selectedTag.toByteArray(), Base64.NO_WRAP)
        return "tags.$encoded"
      }

      return when (preferences.getHideCompleted()) {
        true -> encodeLibraryFilter(LibraryFilters.PROGRESS, LibraryFilters.NOT_FINISHED)
        false -> null
      }
    }
  }
