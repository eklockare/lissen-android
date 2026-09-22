package org.grakovne.lissen.content.cache.common

import io.mockk.every
import io.mockk.mockk
import org.grakovne.lissen.persistence.preferences.LissenSharedPreferences
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Test

class CoverIdentityTest {
  private val preferences = mockk<LissenSharedPreferences>(relaxed = true)
  private val identity = CoverIdentity(preferences)

  private fun identityOf(
    host: String?,
    username: String?,
  ): String {
    every { preferences.getHost() } returns host
    every { preferences.getUsername() } returns username
    return identity.current()
  }

  @Test
  fun `different servers produce different identities`() {
    assertNotEquals(
      identityOf("https://abs.ni7o.com", "kyle"),
      identityOf("https://other.example", "kyle"),
    )
  }

  @Test
  fun `different accounts on one server produce different identities`() {
    assertNotEquals(
      identityOf("https://abs.ni7o.com", "kyle"),
      identityOf("https://abs.ni7o.com", "guest"),
    )
  }

  @Test
  fun `the same server and account is stable across calls`() {
    assertEquals(
      identityOf("https://abs.ni7o.com", "kyle"),
      identityOf("https://abs.ni7o.com", "kyle"),
    )
  }

  @Test
  fun `a trailing slash does not change the identity`() {
    assertEquals(
      identityOf("https://abs.ni7o.com", "kyle"),
      identityOf("https://abs.ni7o.com/", "kyle"),
    )
  }

  @Test
  fun `signed out state has its own identity and leaks no credentials`() {
    val anonymous = identityOf(null, null)

    assertEquals("anonymous", anonymous)
    assertNotEquals(anonymous, identityOf("https://abs.ni7o.com", "kyle"))
  }

  @Test
  fun `the identity does not contain the raw host or account`() {
    val value = identityOf("https://abs.ni7o.com", "kyle")

    assertEquals(false, value.contains("ni7o"))
    assertEquals(false, value.contains("kyle"))
  }
}
