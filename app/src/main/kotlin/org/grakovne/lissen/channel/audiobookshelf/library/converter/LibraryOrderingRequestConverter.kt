package org.grakovne.lissen.channel.audiobookshelf.library.converter

import org.grakovne.lissen.common.LibraryOrderingConfiguration
import org.grakovne.lissen.common.LibraryOrderingDirection
import org.grakovne.lissen.common.LibraryOrderingOption
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class LibraryOrderingRequestConverter
  @Inject
  constructor() {
    fun apply(configuration: LibraryOrderingConfiguration): Pair<String, String> {
      // Rating sorts have no server-side column; the paging source sorts those locally
      // and only needs a stable order, so they fall back to the title sort.
      val option =
        when (configuration.option) {
          LibraryOrderingOption.TITLE -> "media.metadata.title"
          LibraryOrderingOption.AUTHOR -> "media.metadata.authorName"
          LibraryOrderingOption.CREATED_AT -> "addedAt"
          LibraryOrderingOption.UPDATED_AT -> "mtimeMs"
          LibraryOrderingOption.SERVER_RATING -> "media.metadata.title"
          LibraryOrderingOption.AUDIBLE_RATING -> "media.metadata.title"
        }

      val direction =
        when (configuration.direction) {
          LibraryOrderingDirection.ASCENDING -> "0"
          LibraryOrderingDirection.DESCENDING -> "1"
        }

      return option to direction
    }
  }
