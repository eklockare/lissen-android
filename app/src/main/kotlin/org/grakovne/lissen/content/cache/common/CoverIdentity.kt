package org.grakovne.lissen.content.cache.common

import org.grakovne.lissen.persistence.preferences.LissenSharedPreferences
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Canonical identity of the artwork source: the ABS host plus the signed-in account.
 *
 * Entity ids are only unique within one server, so every artwork cache key and cached file name
 * carries this identity. Switching server or account therefore addresses a different cache entry
 * instead of reusing the previous owner's image.
 */
@Singleton
class CoverIdentity
  @Inject
  constructor(
    private val preferences: LissenSharedPreferences,
  ) {
    fun current(): String {
      val host = preferences.getHost()?.trimEnd('/').orEmpty()
      val account = preferences.getUsername().orEmpty()

      return when {
        host.isEmpty() && account.isEmpty() -> ANONYMOUS
        else -> digest("$host|$account")
      }
    }

    private companion object {
      const val ANONYMOUS = "anonymous"

      fun digest(value: String): String =
        MessageDigest
          .getInstance("SHA-256")
          .digest(value.toByteArray(Charsets.UTF_8))
          .joinToString("") { "%02x".format(it) }
          .take(16)
    }
  }
