package org.grakovne.lissen.content.catalog

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.grakovne.lissen.common.moshi
import org.grakovne.lissen.domain.LibraryCatalog
import timber.log.Timber
import java.io.File
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton

/**
 * One JSON file per (server host, library) under `filesDir/catalog/`. Keying by host keeps a
 * catalog from one server from ever being shown against another. Writes go to a temporary sibling
 * and are renamed into place, so a crash mid-write leaves the previous snapshot intact.
 */
@Singleton
class LibraryCatalogStore
  @Inject
  constructor(
    @param:ApplicationContext private val context: Context,
  ) {
    private val adapter = moshi.adapter(LibraryCatalog::class.java)
    private val directory: File get() = File(context.filesDir, DIRECTORY)

    suspend fun read(
      host: String,
      libraryId: String,
    ): LibraryCatalog? =
      withContext(Dispatchers.IO) {
        val file = fileFor(host, libraryId)
        if (!file.exists()) return@withContext null

        runCatching { adapter.fromJson(file.readText()) }
          .onFailure { Timber.w(it, "Discarding unreadable library catalog ${file.name}") }
          .getOrNull()
          ?.takeIf { it.libraryId == libraryId }
      }

    suspend fun write(
      host: String,
      catalog: LibraryCatalog,
    ) = withContext(Dispatchers.IO) {
      val file = fileFor(host, catalog.libraryId)
      file.parentFile?.mkdirs()

      val temp = File(file.parentFile, "${file.name}.tmp")
      runCatching {
        temp.writeText(adapter.toJson(catalog))
        if (!temp.renameTo(file)) error("rename failed")
      }.onFailure {
        Timber.w(it, "Failed to persist library catalog ${file.name}")
        temp.delete()
      }
    }

    suspend fun clear() =
      withContext(Dispatchers.IO) {
        directory.deleteRecursively()
      }

    private fun fileFor(
      host: String,
      libraryId: String,
    ): File {
      val digest =
        MessageDigest
          .getInstance("SHA-256")
          .digest("$host|$libraryId".toByteArray())
          .joinToString("") { "%02x".format(it) }
          .take(32)

      return File(directory, "$digest.json")
    }

    private companion object {
      const val DIRECTORY = "catalog"
    }
  }
