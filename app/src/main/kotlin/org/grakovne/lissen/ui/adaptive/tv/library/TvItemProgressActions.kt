package org.grakovne.lissen.ui.adaptive.tv.library

import androidx.annotation.Keep
import androidx.media3.common.util.UnstableApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.platform.LocalContext
import com.squareup.moshi.JsonClass
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.grakovne.lissen.channel.audiobookshelf.AudiobookshelfHostProvider
import org.grakovne.lissen.channel.audiobookshelf.common.api.AudioBookshelfRepository
import org.grakovne.lissen.channel.common.OperationResult
import org.grakovne.lissen.common.moshi
import org.grakovne.lissen.content.LissenMediaProvider
import org.grakovne.lissen.content.cache.persistent.dao.CachedBookDao
import org.grakovne.lissen.domain.DetailedItem
import org.grakovne.lissen.playback.MediaRepository
import org.grakovne.lissen.playback.service.PlaybackSynchronizationService
import org.grakovne.lissen.ui.adaptive.tv.sync.tvProgressLock
import timber.log.Timber
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/** The server progress of one book, as the library long-press panel needs it. */
@Keep
@JsonClass(generateAdapter = true)
data class TvItemProgress(
  val id: String,
  val currentTime: Double = 0.0,
  val isFinished: Boolean = false,
  val hideFromContinueListening: Boolean = false,
)

/** What the panel shows for the progress actions. */
sealed interface TvProgressState {
  data object Loading : TvProgressState

  data object Unavailable : TvProgressState

  data class Loaded(
    val progress: TvItemProgress?,
  ) : TvProgressState
}

/**
 * TV-only progress actions for the library long-press panel: mark as finished, reset the
 * progress, and remove from continue listening. Lissen's API client has none of these calls,
 * so this file sends them with the app's signed-in HTTP client (the same host, token, custom
 * headers and certificates). No shared file changes.
 *
 * Audiobookshelf endpoints (server/routers/ApiRouter.js, MeController.js):
 * - `GET api/me/progress/{libraryItemId}`: the progress, 404 when there is none.
 * - `PATCH api/me/progress/{libraryItemId}` with `{"isFinished": true}`: mark as finished.
 * - `DELETE api/me/progress/{progressId}`: delete the progress (a reset).
 * - `GET api/me/progress/{progressId}/remove-from-continue-listening`: hide it from the row.
 *
 * Books only: a podcast keeps its progress per episode.
 */
@OptIn(UnstableApi::class)
@Singleton
class TvItemProgressActions
  @Inject
  constructor(
    private val repository: AudioBookshelfRepository,
    private val hostProvider: AudiobookshelfHostProvider,
    private val mediaProvider: LissenMediaProvider,
    private val cachedBookDao: CachedBookDao,
    private val mediaRepository: MediaRepository,
    private val synchronizationService: PlaybackSynchronizationService,
  ) {
    private val progressAdapter = moshi.adapter(TvItemProgress::class.java)

    suspend fun fetchItem(itemId: String): DetailedItem? =
      when (val result = mediaProvider.fetchBook(itemId)) {
        is OperationResult.Success -> result.data
        is OperationResult.Error -> null
      }

    suspend fun fetchProgress(itemId: String): TvProgressState =
      runCatching {
        val response = send(itemId, "GET", "api/me/progress/$itemId")
        when (response.code) {
          404 -> TvProgressState.Loaded(null)
          in 200..299 -> TvProgressState.Loaded(response.body?.let(progressAdapter::fromJson))
          else -> TvProgressState.Unavailable
        }
      }.getOrElse {
        Timber.w(it, "TV actions: unable to fetch the progress of $itemId")
        TvProgressState.Unavailable
      }

    suspend fun markFinished(itemId: String): Result<Unit> =
      runToEnd {
        // The player would push its old position back and un-finish the book: unload it first.
        if (settleLoadedBook(itemId)) {
          withContext(Dispatchers.Main) { mediaRepository.clearPlayingBook() }
        }

        send(itemId, "PATCH", "api/me/progress/$itemId", FINISHED_BODY).requireSuccess()

        cachedBookDao.fetchMediaProgress(itemId)?.let {
          cachedBookDao.upsertMediaProgress(it.copy(isFinished = true, lastUpdate = System.currentTimeMillis()))
        }
      }

    suspend fun resetProgress(
      itemId: String,
      progressId: String,
    ): Result<Unit> =
      runToEnd {
        val loaded = settleLoadedBook(itemId)

        send(itemId, "DELETE", "api/me/progress/$progressId").requireSuccess()
        cachedBookDao.deleteMediaProgress(itemId)

        // A sync skips position 0, so the player does not bring the old progress back.
        if (loaded) {
          withContext(Dispatchers.Main) { mediaRepository.setTotalPosition(0.0) }
        }
      }

    suspend fun removeFromContinueListening(
      itemId: String,
      progressId: String,
    ): Result<Unit> =
      runToEnd {
        send(itemId, "GET", "api/me/progress/$progressId/remove-from-continue-listening").requireSuccess()
      }

    // A closed panel (Back, or a closed screen) must not stop a change halfway, for example
    // after the loaded book was paused but before the server got the change.
    private suspend fun <T> runToEnd(block: suspend () -> T): Result<T> =
      withContext(NonCancellable) {
        tvProgressLock.withLock { runCatching { block() } }
      }

    /** Pauses the loaded book and pushes its position, so no late sync overwrites the action. */
    private suspend fun settleLoadedBook(itemId: String): Boolean {
      if (mediaRepository.playingBook.value?.id != itemId) return false

      if (mediaRepository.isPlaying.value) {
        withContext(Dispatchers.Main) { mediaRepository.togglePlayPause() }
      }

      runCatching { synchronizationService.forceSync() }
        .onFailure { Timber.w(it, "TV actions: unable to push the position of $itemId") }

      return true
    }

    private suspend fun send(
      itemId: String,
      method: String,
      path: String,
      jsonBody: String? = null,
    ): TvHttpResponse {
      val first = execute(method, path, jsonBody)
      if (first.code != 401) return first

      // An expired token: a regular API call refreshes it, then retry once.
      repository.fetchLibraryItemProgress(itemId)
      return execute(method, path, jsonBody)
    }

    private suspend fun execute(
      method: String,
      path: String,
      jsonBody: String?,
    ): TvHttpResponse =
      withContext(Dispatchers.IO) {
        val client = repository.provideHttpClient() ?: throw IOException("No HTTP client")
        val host = hostProvider.resolveHost()?.url ?: throw IOException("No host")
        val url = tvApiUrl(host, path) ?: throw IOException("Invalid host")

        val request =
          Request
            .Builder()
            .url(url)
            .method(method, jsonBody?.toRequestBody(JSON))
            .build()

        client.newCall(request).execute().use { TvHttpResponse(it.code, it.body.string()) }
      }

    private fun TvHttpResponse.requireSuccess() {
      if (code !in 200..299) throw IOException("HTTP $code")
    }

    private data class TvHttpResponse(
      val code: Int,
      val body: String?,
    )

    companion object {
      private val JSON = "application/json; charset=utf-8".toMediaType()
      private const val FINISHED_BODY = """{"isFinished":true}"""
    }
  }

/** The full URL of an API [path] on [host], with or without a trailing slash or a sub-path. */
internal fun tvApiUrl(
  host: String,
  path: String,
): String? =
  host
    .trimEnd('/')
    .plus("/")
    .plus(path.trimStart('/'))
    .toHttpUrlOrNull()
    ?.toString()

@EntryPoint
@InstallIn(SingletonComponent::class)
interface TvItemProgressActionsEntryPoint {
  fun tvItemProgressActions(): TvItemProgressActions
}

@Composable
@ReadOnlyComposable
fun tvItemProgressActions(): TvItemProgressActions =
  EntryPointAccessors
    .fromApplication(
      LocalContext.current.applicationContext,
      TvItemProgressActionsEntryPoint::class.java,
    ).tvItemProgressActions()
