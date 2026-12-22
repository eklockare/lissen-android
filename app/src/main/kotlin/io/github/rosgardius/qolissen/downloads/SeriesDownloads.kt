package io.github.rosgardius.qolissen.downloads

import android.content.Context
import androidx.annotation.StringRes
import dagger.hilt.android.qualifiers.ApplicationContext
import org.grakovne.lissen.common.sortedBySeriesPosition
import org.grakovne.lissen.content.LissenMediaProvider
import org.grakovne.lissen.content.cache.persistent.CachingSessionRegistry
import org.grakovne.lissen.content.cache.persistent.LocalCacheRepository
import org.grakovne.lissen.domain.AllItemsDownloadOption
import org.grakovne.lissen.domain.ContentCachingTask
import org.grakovne.lissen.domain.LibraryType
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

/** The whole series, as the player's sheet and the series screen download it. */
@Singleton
class SeriesDownloads
  @Inject
  constructor(
    @param:ApplicationContext private val context: Context,
    private val mediaProvider: LissenMediaProvider,
    private val localCache: LocalCacheRepository,
    private val registry: CachingSessionRegistry,
    private val control: DownloadControl,
  ) {
    sealed interface Outcome {
      data class Queued(
        val books: Int,
      ) : Outcome

      /** The books are already downloading, or finished ([SeriesDownloadSetting] off); [reason] says it to the user. */
      data class NothingToDo(
        @param:StringRes val reason: Int,
      ) : Outcome

      data object Failed : Outcome
    }

    /** The unfinished books of the series (every book with [SeriesDownloadSetting] on), whole, in series order, one at a time. */
    suspend fun download(
      libraryId: String,
      seriesId: String,
      seriesName: String,
    ): Outcome {
      Timber.d("User action: cache series $seriesId")

      val books =
        mediaProvider
          .fetchSeriesItems(libraryId = libraryId, seriesId = seriesId, libraryType = LibraryType.LIBRARY)
          .fold(onSuccess = { it }, onFailure = { null })
          ?.takeIf { it.isNotEmpty() }
          ?: return Outcome.Failed

      val ordered = books.sortedBySeriesPosition(seriesName).map { it.id }.distinct()
      val titles = books.associate { it.id to it.title }
      val skipped =
        when (SeriesDownloadSetting.isWithFinished(context)) {
          true -> emptySet()
          false -> localCache.fetchFinishedBookIds(ordered)
        }
      val queued = ordered.filterNot { it in skipped }.filterNot { registry.isScheduled(it) }

      if (queued.isEmpty()) return Outcome.NothingToDo(SeriesDownloadSetting.nothingToDownload(context))

      val started =
        queued.all { bookId ->
          control.start(
            ContentCachingTask(
              itemId = bookId,
              options = AllItemsDownloadOption,
              currentPosition = 0.0,
              libraryType = LibraryType.LIBRARY,
              sequential = true,
              seriesId = seriesId,
              title = titles[bookId],
            ),
          )
        }

      return if (started) Outcome.Queued(queued.size) else Outcome.Failed
    }
  }
