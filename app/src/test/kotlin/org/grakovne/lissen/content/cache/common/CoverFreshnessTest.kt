package org.grakovne.lissen.content.cache.common

import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class CoverFreshnessTest {
  private var now = 1_000_000L
  private val freshness = CoverFreshness(ttlMillis = 1_000, now = { now })

  @Test
  fun `cached artwork is fresh until the ttl elapses`() {
    assertFalse(freshness.isStale(now - 999))
    assertTrue(freshness.isStale(now - 1_000))
  }

  @Test
  fun `artwork with no timestamp is always stale`() {
    assertTrue(freshness.isStale(0))
  }

  @Test
  fun `a failure blocks further attempts until the backoff elapses`() {
    freshness.recordFailure("book-1")
    assertFalse(freshness.mayAttempt("book-1"))

    now += CoverFreshness.INITIAL_BACKOFF_MILLIS
    assertTrue(freshness.mayAttempt("book-1"))
  }

  @Test
  fun `backoff grows with consecutive failures and is capped`() {
    repeat(3) { freshness.recordFailure("book-1") }

    now += CoverFreshness.INITIAL_BACKOFF_MILLIS
    assertFalse(freshness.mayAttempt("book-1"), "third failure must back off longer than the first")

    repeat(30) { freshness.recordFailure("book-1") }
    now += CoverFreshness.MAX_BACKOFF_MILLIS
    assertTrue(freshness.mayAttempt("book-1"), "backoff is capped")
  }

  @Test
  fun `backoff is per key`() {
    freshness.recordFailure("book-1")

    assertFalse(freshness.mayAttempt("book-1"))
    assertTrue(freshness.mayAttempt("book-2"))
  }

  @Test
  fun `success clears the backoff`() {
    freshness.recordFailure("book-1")
    freshness.recordSuccess("book-1")

    assertTrue(freshness.mayAttempt("book-1"))
  }

  @Test
  fun `reset clears every backoff`() {
    freshness.recordFailure("book-1")
    freshness.recordFailure("book-2")

    freshness.reset()

    assertTrue(freshness.mayAttempt("book-1"))
    assertTrue(freshness.mayAttempt("book-2"))
  }
}
