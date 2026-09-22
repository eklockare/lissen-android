package org.grakovne.lissen.content.cache.temporary

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okio.Buffer
import org.grakovne.lissen.channel.common.OperationError
import org.grakovne.lissen.channel.common.OperationResult
import org.grakovne.lissen.content.LissenMediaProvider
import org.grakovne.lissen.content.cache.common.CoverFreshness
import org.grakovne.lissen.content.cache.common.CoverIdentity
import org.grakovne.lissen.content.cache.common.SeriesCoverComposer
import org.grakovne.lissen.content.cache.common.writeToFile
import timber.log.Timber
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SeriesCoverProvider
  @Inject
  constructor(
    private val mediaProvider: LissenMediaProvider,
    private val composer: SeriesCoverComposer,
    private val properties: ShortTermCacheStorageProperties,
    private val identity: CoverIdentity,
  ) {
    private val locks = ConcurrentHashMap<String, Mutex>()
    private val freshness = CoverFreshness()

    suspend fun provideSeriesCover(
      seriesId: String,
      coverItemIds: List<String>,
    ): OperationResult<File> {
      val key = cacheKey(seriesId, coverItemIds)
      val lock = locks.computeIfAbsent(key) { Mutex() }

      return lock.withLock {
        val cover = fetchCached(key)

        when {
          cover == null -> {
            cache(key, coverItemIds).also { Timber.d("Composing series cover $seriesId") }
          }

          // A composite can be stale because a member cover changed; refresh, but keep the old
          // mosaic when recomposing fails so the row never falls back to a placeholder.
          freshness.isStale(cover.lastModified()) && freshness.mayAttempt(key) -> {
            when (val recomposed = cache(key, coverItemIds)) {
              is OperationResult.Success -> recomposed.also { Timber.d("Recomposed stale series cover $seriesId") }
              is OperationResult.Error -> OperationResult.Success(cover)
            }
          }

          else -> {
            OperationResult.Success(cover).also { Timber.d("Fetched cached series cover $seriesId") }
          }
        }
      }
    }

    fun clearCache() =
      properties
        .provideSeriesCoverCacheFolder()
        .deleteRecursively()
        .also { freshness.reset() }
        .also { Timber.d("Clear series cover short-term cache") }

    private suspend fun fetchCached(key: String): File? =
      withContext(Dispatchers.IO) {
        properties
          .provideSeriesCoverPath(key)
          .let { cached ->
            when {
              cached.isFile && cached.length() > 0L -> {
                cached
              }

              else -> {
                cached.delete()
                null
              }
            }
          }
      }

    private suspend fun cache(
      key: String,
      coverItemIds: List<String>,
    ): OperationResult<File> {
      if (!freshness.mayAttempt(key)) {
        Timber.d("Skipping series cover compose for $key: backing off after a failure")
        return OperationResult.Error(OperationError.InternalError, "Backing off")
      }

      val covers =
        coroutineScope {
          coverItemIds
            .map { itemId ->
              async {
                mediaProvider
                  .fetchBookCover(itemId, MOSAIC_MEMBER_WIDTH)
                  .fold(onSuccess = { it }, onFailure = { null })
              }
            }.awaitAll()
            .filterNotNull()
        }

      val composed =
        composer.compose(covers)
          ?: return OperationResult
            .Error<File>(OperationError.InternalError)
            .also { freshness.recordFailure(key) }

      return withContext(Dispatchers.IO) {
        val dest = properties.provideSeriesCoverPath(key)
        dest.parentFile?.mkdirs()

        if (covers.size != coverItemIds.size) {
          Timber.w("Caching partial series cover for $key (${covers.size}/${coverItemIds.size})")
        }

        persist(composed, dest).also { result ->
          when (result) {
            is OperationResult.Success -> freshness.recordSuccess(key)
            is OperationResult.Error -> freshness.recordFailure(key)
          }
        }
      }
    }

    private fun persist(
      composed: Buffer,
      dest: File,
    ): OperationResult<File> {
      val temp = File.createTempFile("${dest.name}.", ".tmp", dest.parentFile)

      return try {
        composed.writeToFile(temp)
        check(temp.renameTo(dest)) { "Unable to move composed cover into cache" }
        OperationResult.Success(dest)
      } catch (ex: Exception) {
        Timber.e(ex, "Unable to cache composed cover ${dest.name}")
        OperationResult.Error(OperationError.InternalError, ex.message)
      } finally {
        temp.delete()
      }
    }

    private fun cacheKey(
      seriesId: String,
      coverItemIds: List<String>,
    ): String =
      MessageDigest
        .getInstance("SHA-256")
        .digest(("${identity.current()}:$COMPOSITE_LAYOUT_VERSION:$seriesId:${coverItemIds.joinToString(",")}").toByteArray())
        .joinToString("") { "%02x".format(it) }

    companion object {
      // Bump to invalidate on-disk composites when the mosaic layout changes (e.g. fanned → 2×2 grid).
      private const val COMPOSITE_LAYOUT_VERSION = "v2-grid"

      // Members are drawn into a 512px square; asking ABS for more is wasted bytes.
      private const val MOSAIC_MEMBER_WIDTH = 512
    }
  }
