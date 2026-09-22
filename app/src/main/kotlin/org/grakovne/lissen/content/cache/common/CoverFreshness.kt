package org.grakovne.lissen.content.cache.common

import java.util.concurrent.ConcurrentHashMap
import kotlin.math.min

/**
 * Freshness and failure policy for the short-term artwork caches.
 *
 * Cached artwork is served immediately and only re-fetched once it ages past [ttlMillis], so the UI
 * never blocks on the network for an image it already has. Failed fetches back off exponentially,
 * which keeps a permanently missing cover (or an unreachable server) from turning a scrolling list
 * into a request loop.
 */
class CoverFreshness(
  private val ttlMillis: Long = DEFAULT_TTL_MILLIS,
  private val now: () -> Long = System::currentTimeMillis,
) {
  private val failures = ConcurrentHashMap<String, Failure>()

  /** True once a cached file is older than the TTL and a refresh attempt is allowed. */
  fun isStale(lastModified: Long): Boolean = lastModified <= 0L || now() - lastModified >= ttlMillis

  /** False while a key is inside its backoff window after a failed fetch. */
  fun mayAttempt(key: String): Boolean {
    val failure = failures[key] ?: return true

    return when (now() >= failure.retryAt) {
      true -> true
      false -> false
    }
  }

  fun recordSuccess(key: String) {
    failures.remove(key)
  }

  fun recordFailure(key: String) {
    val attempts = (failures[key]?.attempts ?: 0) + 1
    val delay = min(INITIAL_BACKOFF_MILLIS shl (attempts - 1), MAX_BACKOFF_MILLIS)

    failures[key] = Failure(attempts = attempts, retryAt = now() + delay)
  }

  fun reset() {
    failures.clear()
  }

  private data class Failure(
    val attempts: Int,
    val retryAt: Long,
  )

  companion object {
    const val DEFAULT_TTL_MILLIS: Long = 7L * 24 * 60 * 60 * 1000
    const val INITIAL_BACKOFF_MILLIS: Long = 30_000
    const val MAX_BACKOFF_MILLIS: Long = 15L * 60 * 1000
  }
}
