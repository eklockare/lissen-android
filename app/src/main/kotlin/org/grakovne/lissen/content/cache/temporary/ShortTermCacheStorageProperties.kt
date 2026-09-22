package org.grakovne.lissen.content.cache.temporary

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ShortTermCacheStorageProperties
  @Inject
  constructor(
    @param:ApplicationContext private val context: Context,
  ) {
    fun provideCoverCacheFolder(): File = coverCacheFolder()

    /** Hashed so an item id can never create subfolders or escape the cache folder. */
    fun provideCoverPath(itemId: String): File = coverCacheFolder().resolve(itemId.sha256Hex())

    fun provideSeriesCoverCacheFolder(): File = seriesCoverCacheFolder()

    fun provideSeriesCoverPath(key: String): File = seriesCoverCacheFolder().resolve(key)

    private fun coverCacheFolder(): File =
      baseFolder()
        .resolve(SHORT_TERM_CACHE_FOLDER)
        .resolve(COVER_CACHE_FOLDER_NAME)

    private fun seriesCoverCacheFolder(): File =
      baseFolder()
        .resolve(SHORT_TERM_CACHE_FOLDER)
        .resolve(SERIES_COVER_CACHE_FOLDER_NAME)

    private fun baseFolder(): File =
      context
        .externalCacheDir
        ?.takeIf { it.exists() && it.canWrite() }
        ?: context.cacheDir

    private fun String.sha256Hex(): String =
      MessageDigest
        .getInstance("SHA-256")
        .digest(toByteArray(Charsets.UTF_8))
        .joinToString("") { "%02x".format(it) }

    companion object {
      const val SHORT_TERM_CACHE_FOLDER = "short_term_cache"
      const val COVER_CACHE_FOLDER_NAME = "cover_cache"
      const val SERIES_COVER_CACHE_FOLDER_NAME = "series_cover_cache"
    }
  }
