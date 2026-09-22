package org.grakovne.lissen.ui.components

import coil3.Extras
import coil3.request.Options
import io.mockk.every
import io.mockk.mockk
import org.grakovne.lissen.content.cache.common.CoverIdentity
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Test

class CoverCacheKeyTest {
  private val identity = mockk<CoverIdentity>()

  private fun options(localOnly: Boolean): Options {
    val options = mockk<Options>()
    every { options.extras } returns
      Extras
        .Builder()
        .apply { set(ImageFetcher.LocalOnlyKey, localOnly) }
        .build()
    return options
  }

  private fun key(
    source: String,
    kind: String = "book",
    entityId: String = "item-1",
    width: Int? = null,
    localOnly: Boolean = false,
  ): String {
    every { identity.current() } returns source
    return coverCacheKey(identity, kind, entityId, width, options(localOnly))
  }

  @Test
  fun `the same id on two servers never shares a key`() {
    assertNotEquals(key("server-a"), key("server-b"))
  }

  @Test
  fun `entity kinds with the same id do not collide`() {
    assertNotEquals(key("server-a", kind = "book"), key("server-a", kind = "author"))
  }

  @Test
  fun `requested widths address different entries`() {
    assertNotEquals(key("server-a", width = 320), key("server-a", width = 480))
    assertNotEquals(key("server-a", width = null), key("server-a", width = 320))
  }

  @Test
  fun `downloaded artwork is keyed apart from the served one`() {
    assertNotEquals(key("server-a", localOnly = true), key("server-a", localOnly = false))
  }

  @Test
  fun `identical inputs produce identical keys`() {
    assertEquals(key("server-a", width = 320), key("server-a", width = 320))
  }
}
