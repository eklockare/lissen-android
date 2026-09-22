package org.grakovne.lissen.content.catalog

import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.grakovne.lissen.common.NetworkService
import org.grakovne.lissen.common.RunningComponent
import org.grakovne.lissen.persistence.preferences.LissenSharedPreferences
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Re-pulls the library catalog whenever the app comes to the foreground. A sync that finds no
 * changes is invisible; one that does refreshes the library list in place.
 *
 * Skipped in the user-selected Downloads mode (reads stay local there) and when Android reports no
 * network. A focus sync that reaches the server also clears automatic offline mode.
 */
@Singleton
class LibraryCatalogSyncTrigger
  @Inject
  constructor(
    private val catalogRepository: LibraryCatalogRepository,
    private val preferences: LissenSharedPreferences,
    private val networkService: NetworkService,
  ) : RunningComponent,
    DefaultLifecycleObserver {
    private val scope =
      CoroutineScope(
        SupervisorJob() + Dispatchers.IO +
          CoroutineExceptionHandler { _, throwable ->
            Timber.e(throwable, "Catalog focus sync failed, ignoring")
          },
      )

    override fun onCreate() {
      ProcessLifecycleOwner.get().lifecycle.addObserver(this)
    }

    override fun onStart(owner: LifecycleOwner) {
      if (preferences.isForceCache() || !networkService.isNetworkAvailable()) return
      val libraryId = preferences.getPreferredLibrary()?.id ?: return

      scope.launch { catalogRepository.sync(libraryId, minIntervalMillis = FOCUS_SYNC_MIN_INTERVAL_MILLIS) }
    }

    companion object {
      /** Rapid app switching shouldn't re-download the whole catalog each time. */
      const val FOCUS_SYNC_MIN_INTERVAL_MILLIS = 60_000L
    }
  }
