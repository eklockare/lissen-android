package org.grakovne.lissen.content.cache.temporary

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.grakovne.lissen.channel.common.MediaChannel
import org.grakovne.lissen.channel.common.OperationError
import org.grakovne.lissen.channel.common.OperationResult
import org.grakovne.lissen.content.cache.common.CoverFreshness
import org.grakovne.lissen.content.cache.common.CoverIdentity
import org.grakovne.lissen.content.cache.common.withBlur
import timber.log.Timber
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class CachedCoverProvider
  @Inject
  constructor(
    @param:ApplicationContext private val context: Context,
    private val properties: ShortTermCacheStorageProperties,
    private val identity: CoverIdentity,
  ) {
    private val locks = ConcurrentHashMap<String, Mutex>()
    private val freshness = CoverFreshness()

    suspend fun provideCover(
      channel: MediaChannel,
      itemId: String,
      width: Int? = null,
    ): OperationResult<File> = provide(cacheKey(BOOK_KIND, itemId, width)) { channel.fetchBookCover(itemId, width) }

    suspend fun provideAuthorCover(
      channel: MediaChannel,
      authorId: String,
      width: Int? = null,
    ): OperationResult<File> = provide(cacheKey(AUTHOR_KIND, authorId, width)) { channel.fetchAuthorCover(authorId, width) }

    /**
     * Cache entries are namespaced by source identity, entity kind, and requested width, so ids
     * that collide across servers (or the same cover at two display sizes) never share a file.
     */
    private fun cacheKey(
      kind: String,
      entityId: String,
      width: Int?,
    ): String = "${identity.current()}|$kind|$entityId|${width ?: "original"}"

    private suspend fun provide(
      cacheKey: String,
      fetch: suspend () -> OperationResult<File>,
    ): OperationResult<File> {
      val lock = locks.computeIfAbsent(cacheKey) { Mutex() }
      return lock.withLock {
        val cover = fetchCachedCover(cacheKey)

        when {
          cover == null -> {
            cacheCover(cacheKey, fetch).also { Timber.d("Caching cover $cacheKey") }
          }

          // Stale but usable: refresh when allowed, and keep serving the old file if that fails.
          freshness.isStale(cover.lastModified()) && freshness.mayAttempt(cacheKey) -> {
            when (val refreshed = cacheCover(cacheKey, fetch)) {
              is OperationResult.Success -> refreshed.also { Timber.d("Refreshed stale cover $cacheKey") }
              is OperationResult.Error -> OperationResult.Success(cover).also { Timber.d("Keeping stale cover $cacheKey") }
            }
          }

          else -> {
            OperationResult.Success(cover).also { Timber.d("Fetched cached $cacheKey") }
          }
        }
      }
    }

    fun clearCache() =
      properties
        .provideCoverCacheFolder()
        .deleteRecursively()
        .also { freshness.reset() }
        .also { Timber.d("Clear cover short-term cache") }

    private suspend fun fetchCachedCover(cacheKey: String): File? =
      withContext(Dispatchers.IO) {
        properties.provideCoverPath(cacheKey).takeIf { it.isFile && it.length() > 0L }
      }

    private suspend fun cacheCover(
      cacheKey: String,
      fetch: suspend () -> OperationResult<File>,
    ): OperationResult<File> {
      if (!freshness.mayAttempt(cacheKey)) {
        Timber.d("Skipping cover fetch for $cacheKey: backing off after a failure")
        return OperationResult.Error(OperationError.InternalError, "Backing off")
      }

      val dest = properties.provideCoverPath(cacheKey)

      return withContext(Dispatchers.IO) {
        fetch()
          .fold(
            onSuccess = { source ->
              val blurred = source.withBlur(context)
              dest.parentFile?.mkdirs()
              blurred.copyTo(dest, overwrite = true)
              if (blurred != source) blurred.delete()
              source.delete()
              freshness.recordSuccess(cacheKey)
              OperationResult.Success(dest)
            },
            onFailure = {
              freshness.recordFailure(cacheKey)
              OperationResult.Error(OperationError.InternalError, it.message)
            },
          )
      }
    }

    private companion object {
      const val BOOK_KIND = "book"
      const val AUTHOR_KIND = "author"
    }
  }
