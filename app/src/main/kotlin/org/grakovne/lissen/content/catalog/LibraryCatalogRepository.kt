package org.grakovne.lissen.content.catalog

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.grakovne.lissen.channel.audiobookshelf.AudiobookshelfChannelProvider
import org.grakovne.lissen.channel.common.OperationError
import org.grakovne.lissen.channel.common.OperationResult
import org.grakovne.lissen.common.NetworkService
import org.grakovne.lissen.domain.LibraryCatalog
import org.grakovne.lissen.persistence.preferences.LissenSharedPreferences
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Owns the local [LibraryCatalog] for the current server + library.
 *
 * Reads never touch the network once a snapshot exists (memory, then disk). [sync] replaces the
 * snapshot with a fresh full pull and emits on [changes] only when the content actually differs,
 * so the library list refreshes in place — or not at all — after a background sync.
 */
@Singleton
class LibraryCatalogRepository
  @Inject
  constructor(
    private val channelProvider: AudiobookshelfChannelProvider,
    private val preferences: LissenSharedPreferences,
    private val store: LibraryCatalogStore,
    private val networkService: NetworkService,
  ) {
    private val mutex = Mutex()

    @Volatile
    private var current: Loaded? = null

    private val _changes = MutableSharedFlow<String>(extraBufferCapacity = 8)

    /** Emits a library id whenever that library's catalog content changes. */
    val changes: SharedFlow<String> = _changes.asSharedFlow()

    /** The snapshot for [libraryId] if one is held in memory or on disk; never hits the network. */
    suspend fun cached(libraryId: String): LibraryCatalog? {
      val host = preferences.getHost() ?: return null
      current?.takeIf { it.host == host && it.catalog.libraryId == libraryId }?.let { return it.catalog }

      return mutex.withLock {
        current?.takeIf { it.host == host && it.catalog.libraryId == libraryId }?.let { return@withLock it.catalog }

        store
          .read(host, libraryId)
          ?.also { current = Loaded(host, it, syncedAt = 0L) }
      }
    }

    /** The cached snapshot, or a blocking first sync when none exists yet. */
    suspend fun get(libraryId: String): OperationResult<LibraryCatalog> =
      cached(libraryId)
        ?.let { OperationResult.Success(it) }
        ?: sync(libraryId)

    /**
     * Pulls the full catalog. Skipped (returning the current snapshot) when this session already
     * synced this library less than [minIntervalMillis] ago, so focus-driven syncs don't stack.
     */
    suspend fun sync(
      libraryId: String,
      minIntervalMillis: Long = 0L,
    ): OperationResult<LibraryCatalog> {
      val host = preferences.getHost() ?: return OperationResult.Error(OperationError.InternalError)

      return mutex.withLock {
        val existing = current?.takeIf { it.host == host && it.catalog.libraryId == libraryId }
        if (existing != null && System.currentTimeMillis() - existing.syncedAt < minIntervalMillis) {
          return@withLock OperationResult.Success(existing.catalog)
        }

        val startedAt = System.currentTimeMillis()
        val result = channelProvider.provideMediaChannel().fetchCatalog(libraryId)

        when (result) {
          is OperationResult.Success -> {
            networkService.reportServerReachable()
            val fresh = result.data
            val previous = existing?.catalog ?: store.read(host, libraryId)
            current = Loaded(host, fresh, syncedAt = System.currentTimeMillis())

            Timber.d(
              "Catalog sync for $libraryId: ${fresh.books.size} books, ${fresh.series.size} series, " +
                "${fresh.authors.size} authors in ${System.currentTimeMillis() - startedAt}ms",
            )

            if (!fresh.sameContentAs(previous)) {
              store.write(host, fresh)
              _changes.tryEmit(libraryId)
            }

            OperationResult.Success(fresh)
          }

          is OperationResult.Error -> {
            Timber.w("Catalog sync for $libraryId failed: ${result.code}")
            if (result.code == OperationError.NetworkError) {
              networkService.reportServerUnreachable()
            }
            existing?.let { OperationResult.Success(it.catalog) } ?: result
          }
        }
      }
    }

    /** Drops every catalog snapshot. Called on logout so another account never sees stale state. */
    suspend fun clear() {
      mutex.withLock {
        current = null
        store.clear()
      }
    }

    /** Applies a local finished-state change so hide-completed reacts without waiting for a sync. */
    suspend fun updateFinished(
      bookId: String,
      isFinished: Boolean,
    ) {
      mutex.withLock {
        val loaded = current ?: return@withLock
        if (loaded.catalog.books.none { it.id == bookId }) return@withLock

        val finished =
          when (isFinished) {
            true -> loaded.catalog.finishedBookIds + bookId
            false -> loaded.catalog.finishedBookIds - bookId
          }
        if (finished == loaded.catalog.finishedBookIds) return@withLock

        val updated = loaded.catalog.copy(finishedBookIds = finished)
        current = loaded.copy(catalog = updated)
        store.write(loaded.host, updated)
        _changes.tryEmit(updated.libraryId)
      }
    }

    private data class Loaded(
      val host: String,
      val catalog: LibraryCatalog,
      /** 0 when loaded from disk: a disk snapshot is always eligible for a refresh. */
      val syncedAt: Long,
    )
  }
