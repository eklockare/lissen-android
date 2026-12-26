package org.grakovne.lissen.viewmodel

import android.content.Context
import android.content.Intent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.cachedIn
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.grakovne.lissen.common.sortedBySeriesPosition
import org.grakovne.lissen.content.LissenMediaProvider
import org.grakovne.lissen.content.cache.persistent.CacheState
import org.grakovne.lissen.content.cache.persistent.CachingSessionRegistry
import org.grakovne.lissen.content.cache.persistent.ContentCachingManager
import org.grakovne.lissen.content.cache.persistent.ContentCachingProgress
import org.grakovne.lissen.content.cache.persistent.ContentCachingService
import org.grakovne.lissen.content.cache.persistent.LocalCacheRepository
import org.grakovne.lissen.content.cache.temporary.CachedCoverProvider
import org.grakovne.lissen.content.cache.temporary.GroupCoverProvider
import org.grakovne.lissen.domain.AllItemsDownloadOption
import org.grakovne.lissen.domain.CacheStatus
import org.grakovne.lissen.domain.ContentCachingTask
import org.grakovne.lissen.domain.DetailedItem
import org.grakovne.lissen.domain.DownloadOption
import org.grakovne.lissen.domain.PlayingChapter
import org.grakovne.lissen.domain.downloadableSeries
import org.grakovne.lissen.persistence.preferences.DownloadPreferences
import org.grakovne.lissen.persistence.preferences.LibraryPreferences
import org.grakovne.lissen.ui.screens.settings.advanced.cache.CachedItemsPageSource
import timber.log.Timber
import java.io.Serializable
import javax.inject.Inject

@HiltViewModel
class CachingModelView
  @Inject
  constructor(
    @param:ApplicationContext private val context: Context,
    private val localCacheRepository: LocalCacheRepository,
    private val contentCachingProgress: ContentCachingProgress,
    private val contentCachingManager: ContentCachingManager,
    private val cachingSessionRegistry: CachingSessionRegistry,
    private val libraryPreferences: LibraryPreferences,
    private val downloadPreferences: DownloadPreferences,
    private val cachedCoverProvider: CachedCoverProvider,
    private val groupCoverProvider: GroupCoverProvider,
    private val mediaProvider: LissenMediaProvider,
  ) : ViewModel() {
    private val _totalCount = MutableStateFlow(0)
    val totalCount: StateFlow<Int> = _totalCount.asStateFlow()

    val forceCache = libraryPreferences.forceCacheFlow

    private val _bookCachingProgress = mutableMapOf<String, MutableStateFlow<CacheState>>()

    data class DownloadAllState(
      val active: Boolean = false,
      val total: Int = 0,
      val alreadyCached: Int = 0,
      val scheduled: Int = 0,
      val downloading: Int = 0,
      val completed: Int = 0,
      val failed: Int = 0,
      val currentTitle: String? = null,
    ) {
      val progress: Float
        get() = if (total > 0) (alreadyCached + completed).toFloat() / total else 0f
    }

    private val _downloadAllState = MutableStateFlow(DownloadAllState())
    val downloadAllState: StateFlow<DownloadAllState> = _downloadAllState.asStateFlow()

    private val pageConfig =
      PagingConfig(
        pageSize = PAGE_SIZE,
        initialLoadSize = PAGE_SIZE,
        prefetchDistance = PAGE_SIZE,
      )

    val libraryPager: Flow<PagingData<DetailedItem>> by lazy {
      Pager(
        config = pageConfig,
        pagingSourceFactory = {
          CachedItemsPageSource(localCacheRepository) { _totalCount.value = it }
        },
      ).flow.cachedIn(viewModelScope)
    }

    init {
      viewModelScope.launch {
        contentCachingProgress.statusFlow.collect { (itemId, progress) ->
          val flow =
            _bookCachingProgress.getOrPut(itemId) {
              MutableStateFlow(progress)
            }
          flow.value = progress
        }
      }
    }

    suspend fun clearShortTermCache() {
      withContext(Dispatchers.IO) {
        cachedCoverProvider.clearCache()
        groupCoverProvider.clearCache()
      }
    }

    fun downloadAll() {
      Timber.d("DownloadAll: triggered")
      val libraryId =
        libraryPreferences.getPreferredLibrary()?.id ?: run {
          Timber.e("DownloadAll: no preferred library, aborting")
          return
        }
      _downloadAllState.value = DownloadAllState(active = true)

      viewModelScope.launch {
        withContext(Dispatchers.IO) {
          val allBooks = mutableListOf<org.grakovne.lissen.domain.Book>()
          var page = 0
          val pageSize = 50
          while (true) {
            val books =
              mediaProvider.fetchBooks(libraryId, pageSize, page).fold(
                onSuccess = { it.items },
                onFailure = { emptyList() },
              )
            if (books.isEmpty()) break
            allBooks.addAll(books)
            page++
          }

          Timber.d("DownloadAll: fetched ${allBooks.size} books from server")

          val cachedBookIds =
            localCacheRepository
              .fetchDetailedItems(pageSize = 1000, pageNumber = 0)
              .fold(
                onSuccess = { items -> items.items.map { item -> item.id }.toSet() },
                onFailure = { emptySet() },
              )

          val alreadyCached = allBooks.count { it.id in cachedBookIds }
          val toDownload = allBooks.filter { it.id !in cachedBookIds }
          Timber.d("DownloadAll: $alreadyCached cached, ${toDownload.size} to download")

          _downloadAllState.value =
            DownloadAllState(
              active = true,
              total = allBooks.size,
              alreadyCached = alreadyCached,
              scheduled = toDownload.size,
            )

          for ((index, book) in toDownload.withIndex()) {
            _downloadAllState.value =
              _downloadAllState.value.copy(
                scheduled = toDownload.size - index - 1,
                downloading = 1,
                currentTitle = book.title,
              )

            val detailed =
              mediaProvider.fetchBook(book.id).fold(
                onSuccess = { it },
                onFailure = { null },
              )

            if (detailed != null) {
              cache(detailed, 0.0, AllItemsDownloadOption)
              _downloadAllState.value =
                _downloadAllState.value.copy(
                  completed = _downloadAllState.value.completed + 1,
                  downloading = 0,
                )
            } else {
              _downloadAllState.value =
                _downloadAllState.value.copy(
                  failed = _downloadAllState.value.failed + 1,
                  downloading = 0,
                )
            }
          }

          _downloadAllState.value = _downloadAllState.value.copy(active = false, scheduled = 0, downloading = 0)
          Timber.d("DownloadAll: finished. State: ${_downloadAllState.value}")
        }
      }
    }

    fun cache(
      mediaItem: DetailedItem,
      currentPosition: Double,
      option: DownloadOption,
    ) {
      Timber.d("User action: cache ${mediaItem.id}, option=$option, position=${currentPosition.toInt()}s")
      val task =
        ContentCachingTask(
          itemId = mediaItem.id,
          options = option,
          currentPosition = currentPosition,
          libraryType = mediaItem.libraryType,
        )

      enqueue(task)
    }

    /**
     * Downloads every unfinished book of the item's series in full, in series order and one book at a time.
     * Chapters already on the device are skipped by the caching manager, so re-running it only fetches what is missing.
     */
    fun cacheSeries(mediaItem: DetailedItem) {
      val series = mediaItem.downloadableSeries() ?: return
      val seriesId = series.id ?: return
      val libraryId = mediaItem.libraryId ?: return

      Timber.d("User action: cache series $seriesId of ${mediaItem.id}")

      viewModelScope.launch {
        mediaProvider
          .fetchSeriesItems(
            libraryId = libraryId,
            seriesId = seriesId,
            libraryType = mediaItem.libraryType,
          ).foldAsync(
            onSuccess = { books ->
              if (books.isEmpty()) {
                Timber.w("Series $seriesId returned no books, nothing to cache")
                contentCachingProgress.emit(mediaItem.id, CacheState(CacheStatus.Error))
                return@foldAsync
              }

              val ordered = books.sortedBySeriesPosition(series.name).map { it.id }.distinct()
              val finished = localCacheRepository.fetchFinishedBookIds(ordered)

              val queued =
                ordered
                  .filterNot { it in finished }
                  .filterNot { cachingSessionRegistry.isScheduled(it) }

              Timber.d("Series $seriesId: caching ${queued.size} of ${ordered.size} books, ${finished.size} finished")

              queued.forEach { bookId ->
                enqueue(
                  ContentCachingTask(
                    itemId = bookId,
                    options = AllItemsDownloadOption,
                    currentPosition = 0.0,
                    libraryType = mediaItem.libraryType,
                    sequential = true,
                    seriesId = seriesId,
                  ),
                )
              }
            },
            onFailure = {
              Timber.e("Unable to fetch series $seriesId for caching: ${it.code}")
              contentCachingProgress.emit(mediaItem.id, CacheState(CacheStatus.Error))
            },
          )
      }
    }

    private fun enqueue(task: ContentCachingTask) {
      val intent =
        Intent(context, ContentCachingService::class.java).apply {
          action = ContentCachingService.CACHE_ITEM_ACTION
          putExtra(ContentCachingService.CACHING_TASK_EXTRA, task as Serializable)
        }

      if (ContentCachingService.requestStart(context, intent).not()) {
        viewModelScope.launch {
          contentCachingProgress.emit(task.itemId, CacheState(CacheStatus.Error))
        }
      }
    }

    fun getProgress(bookId: String) =
      _bookCachingProgress
        .getOrPut(bookId) { MutableStateFlow(CacheState(CacheStatus.Idle)) }

    suspend fun dropCache(bookId: String) {
      Timber.d("User action: dropCache $bookId")
      contentCachingManager.dropCache(bookId)
    }

    fun stopCaching(item: DetailedItem) {
      Timber.d("User action: stopCaching ${item.id}")

      val stopped = cachingSessionRegistry.cancelGroupOf(item.id)

      viewModelScope.launch {
        stopped.forEach { contentCachingProgress.emit(it, CacheState(CacheStatus.Idle)) }
      }
    }

    suspend fun dropCache(
      item: DetailedItem,
      chapter: PlayingChapter,
    ) {
      Timber.d("User action: dropCache ${item.id}, chapter=${chapter.id}")
      contentCachingManager.dropCache(item, chapter)
    }

    fun toggleCacheForce() {
      Timber.d("User action: toggleCacheForce (current=${localCacheUsing()})")
      when (localCacheUsing()) {
        true -> libraryPreferences.disableForceCache()
        false -> libraryPreferences.enableForceCache()
      }
    }

    fun localCacheUsing() = libraryPreferences.isForceCache()

    fun getDownloadChaptersCount() = downloadPreferences.getDownloadChaptersCount()

    fun saveDownloadChaptersCount(count: Int) = downloadPreferences.saveDownloadChaptersCount(count)

    fun provideCacheState(bookId: String): Flow<Boolean> = contentCachingManager.hasMetadataCached(bookId)

    fun provideCacheState(
      bookId: String,
      chapterId: String,
    ): Flow<Boolean> = contentCachingManager.hasMetadataCached(bookId, chapterId)

    fun provideCachedChapterIds(bookId: String): Flow<List<String>> = contentCachingManager.provideCachedChapterIds(bookId)

    suspend fun fetchLatestUpdate(libraryId: String) = localCacheRepository.fetchLatestUpdate(libraryId)

    companion object {
      private const val PAGE_SIZE = 20
    }
  }
