package org.grakovne.lissen.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.PagingSource
import androidx.paging.cachedIn
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.grakovne.lissen.channel.common.OperationResult
import org.grakovne.lissen.common.sortedBySeriesPosition
import org.grakovne.lissen.common.sortedBySeriesThenPosition
import org.grakovne.lissen.content.LissenMediaProvider
import org.grakovne.lissen.content.catalog.LibraryCatalogRepository
import org.grakovne.lissen.content.catalog.LibraryCatalogSyncTrigger
import org.grakovne.lissen.content.folder.FolderRepository
import org.grakovne.lissen.domain.Book
import org.grakovne.lissen.domain.LibraryEntry
import org.grakovne.lissen.domain.LibraryType
import org.grakovne.lissen.domain.RecentBook
import org.grakovne.lissen.persistence.preferences.LissenSharedPreferences
import org.grakovne.lissen.ui.screens.library.paging.LibraryDefaultPagingSource
import org.grakovne.lissen.ui.screens.library.paging.LibrarySearchPagingSource
import timber.log.Timber
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject

@HiltViewModel
@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
class LibraryViewModel
  @Inject
  constructor(
    private val mediaChannel: LissenMediaProvider,
    private val preferences: LissenSharedPreferences,
    private val folderRepository: FolderRepository,
    private val catalogRepository: LibraryCatalogRepository,
  ) : ViewModel() {
    internal var dispatcher: CoroutineDispatcher = Dispatchers.IO

    /** Pull-to-refresh: re-pull the whole catalog regardless of when it last synced. */
    suspend fun syncCatalog() {
      val libraryId = preferences.getPreferredLibrary()?.id ?: return
      withContext(dispatcher) { mediaChannel.syncCatalog(libraryId) }
    }

    val folders: StateFlow<List<LibraryEntry.FolderEntry>> =
      folderRepository
        .observeFolders()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _selectedBooks = MutableStateFlow<Map<String, Book>>(emptyMap())

    val selectedBookIds: StateFlow<Set<String>> =
      _selectedBooks
        .map { it.keys }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    val selectionActive: StateFlow<Boolean> =
      _selectedBooks
        .map { it.isNotEmpty() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    private val _recentBooks = MutableStateFlow<List<RecentBook>>(emptyList())
    val recentBooks: StateFlow<List<RecentBook>> = _recentBooks.asStateFlow()

    private val _recentBookUpdating = MutableStateFlow(false)
    val recentBookUpdating: StateFlow<Boolean> = _recentBookUpdating.asStateFlow()

    private val _searchRequested = MutableStateFlow(false)
    val searchRequested: StateFlow<Boolean> = _searchRequested.asStateFlow()

    private val _searchToken = MutableStateFlow(EMPTY_SEARCH)
    val searchToken: StateFlow<String> = _searchToken.asStateFlow()

    private var defaultPagingSource: PagingSource<Int, LibraryEntry>? = null
    private var searchPagingSource: PagingSource<Int, LibraryEntry>? = null

    private val _totalCount = MutableStateFlow(0)
    val totalCount: StateFlow<Int> = _totalCount.asStateFlow()

    private val _expandedGroups = MutableStateFlow<Set<String>>(emptySet())
    val expandedGroups: StateFlow<Set<String>> = _expandedGroups.asStateFlow()

    private val _groupBooks = MutableStateFlow<Map<String, List<Book>>>(emptyMap())
    val groupBooks: StateFlow<Map<String, List<Book>>> = _groupBooks.asStateFlow()

    private val _groupLoading = MutableStateFlow<Set<String>>(emptySet())
    val groupLoading: StateFlow<Set<String>> = _groupLoading.asStateFlow()

    private val prefetchSemaphore = Semaphore(MAX_CONCURRENT_PREFETCH)

    private val resolvedGroupEntries = ConcurrentHashMap<String, LibraryEntry>()

    private val pageConfig =
      PagingConfig(
        pageSize = PAGE_SIZE,
        initialLoadSize = PAGE_SIZE,
        prefetchDistance = PAGE_SIZE,
      )

    // Library pages are slices of the in-memory catalog, so large pages cost nothing and keep a
    // fast fling from ever outrunning the loader.
    private val libraryPageConfig =
      PagingConfig(
        pageSize = LIBRARY_PAGE_SIZE,
        initialLoadSize = LIBRARY_PAGE_SIZE,
        prefetchDistance = LIBRARY_PAGE_SIZE,
      )

    fun getPager(isSearchRequested: Boolean) =
      when (isSearchRequested) {
        true -> searchPager
        false -> libraryPager
      }

    private val searchPager: Flow<PagingData<LibraryEntry>> =
      combine(
        _searchToken.debounce(SEARCH_DEBOUNCE_MILLIS),
        _searchRequested,
      ) { token, requested ->
        Pair(token, requested)
      }.flatMapLatest { (token, _) ->
        Pager(
          config = pageConfig,
          pagingSourceFactory = {
            val source =
              LibrarySearchPagingSource(
                preferences = preferences,
                mediaChannel = mediaChannel,
                searchToken = token,
                limit = PAGE_SEARCH_SIZE,
              ) { _totalCount.value = it }

            searchPagingSource = source
            source
          },
        ).flow
      }.cachedIn(viewModelScope)

    private val libraryPager: Flow<PagingData<LibraryEntry>> by lazy {
      Pager(
        config = libraryPageConfig,
        pagingSourceFactory = {
          val source = LibraryDefaultPagingSource(preferences, mediaChannel) { _totalCount.value = it }
          defaultPagingSource = source

          source
        },
      ).flow.cachedIn(viewModelScope)
    }

    fun toggleSelection(book: Book) {
      _selectedBooks.value =
        _selectedBooks.value.toMutableMap().apply {
          if (containsKey(book.id)) remove(book.id) else put(book.id, book)
        }
    }

    fun clearSelection() {
      _selectedBooks.value = emptyMap()
    }

    /**
     * One-shot count of books that failed to mark finished, surfaced as a single snackbar/toast so
     * a partial failure doesn't abort the rest of the batch.
     */
    private val _markFinishedFailures = MutableSharedFlow<Int>(extraBufferCapacity = 1)
    val markFinishedFailures: SharedFlow<Int> = _markFinishedFailures

    fun markSelectionFinished() {
      val ids = _selectedBooks.value.keys.toList()
      if (ids.isEmpty()) {
        return
      }

      Timber.d("User action: markSelectionFinished ${ids.size} items")
      viewModelScope.launch {
        val failures = ids.count { mediaChannel.markAsListened(it, true) is OperationResult.Error }
        clearSelection()
        refreshLibrary()
        if (failures > 0) {
          _markFinishedFailures.emit(failures)
        }
      }
    }

    fun addSelectionToFolder(folderId: String) {
      val books = _selectedBooks.value.values.toList()
      if (books.isEmpty()) {
        return
      }

      Timber.d("User action: addSelectionToFolder $folderId (${books.size} items)")
      viewModelScope.launch {
        folderRepository.addBooks(folderId, books)
        clearSelection()
        refreshLibrary()
      }
    }

    fun createFolder(name: String) {
      val books = _selectedBooks.value.values.toList()
      if (name.isBlank() || books.isEmpty()) {
        return
      }

      Timber.d("User action: createFolder '$name' with ${books.size} items")
      viewModelScope.launch {
        folderRepository.createFolder(name, books)
        clearSelection()
        refreshLibrary()
      }
    }

    fun deleteFolder(folderId: String) {
      Timber.d("User action: deleteFolder $folderId")
      viewModelScope.launch {
        folderRepository.deleteFolder(folderId)
        refreshLibrary()
      }
    }

    fun requestSearch() {
      Timber.d("User action: requestSearch")
      _searchRequested.value = true
    }

    fun dismissSearch() {
      Timber.d("User action: dismissSearch")
      _searchRequested.value = false
      _searchToken.value = EMPTY_SEARCH
    }

    fun updateSearch(token: String) {
      viewModelScope.launch { _searchToken.emit(token) }
    }

    fun toggleGroup(entry: LibraryEntry) {
      val groupId = entry.groupId() ?: return
      Timber.d("User action: toggleGroup $groupId")

      when (groupId in _expandedGroups.value) {
        true -> {
          _expandedGroups.value = _expandedGroups.value - groupId
        }

        false -> {
          _expandedGroups.value = _expandedGroups.value + groupId
          viewModelScope.launch { fetchGroupBooks(entry) }
        }
      }
    }

    fun prefetchGroup(entry: LibraryEntry) {
      val groupId = entry.groupId() ?: return
      if (alreadyResolved(groupId)) {
        return
      }

      viewModelScope.launch {
        prefetchSemaphore.withPermit {
          fetchGroupBooks(entry)
        }
      }
    }

    /** Series/author children came from the previous snapshot: drop them and re-resolve the open ones. */
    private fun reloadResolvedGroups() {
      val stale = resolvedGroupEntries.filterValues { it !is LibraryEntry.FolderEntry }
      _groupBooks.value = _groupBooks.value - stale.keys
      stale
        .filterKeys { it in _expandedGroups.value }
        .values
        .forEach { entry -> viewModelScope.launch { fetchGroupBooks(entry) } }
    }

    fun resetGroupExpansion() {
      resolvedGroupEntries.clear()
      _expandedGroups.value = emptySet()
      _groupBooks.value = emptyMap()
      _groupLoading.value = emptySet()
    }

    private fun LibraryEntry.groupId(): String? =
      when (this) {
        is LibraryEntry.SeriesEntry -> id
        is LibraryEntry.AuthorEntry -> id
        is LibraryEntry.FolderEntry -> id
        is LibraryEntry.BookEntry -> null
      }

    private fun alreadyResolved(groupId: String): Boolean = _groupBooks.value.containsKey(groupId) || groupId in _groupLoading.value

    private suspend fun fetchGroupBooks(entry: LibraryEntry) {
      val groupId = entry.groupId() ?: return
      if (alreadyResolved(groupId)) {
        return
      }
      resolvedGroupEntries[groupId] = entry

      if (entry is LibraryEntry.FolderEntry) {
        _groupLoading.value = _groupLoading.value + groupId
        val books = folderRepository.folderBooks(entry.id)
        _groupBooks.value = _groupBooks.value + (groupId to books)
        _groupLoading.value = _groupLoading.value - groupId
        return
      }

      val libraryId = preferences.getPreferredLibrary()?.id ?: return

      _groupLoading.value = _groupLoading.value + groupId
      val result =
        when (entry) {
          is LibraryEntry.SeriesEntry -> mediaChannel.fetchSeriesItems(libraryId = libraryId, seriesId = entry.id)
          is LibraryEntry.AuthorEntry -> mediaChannel.fetchAuthorBooks(libraryId = libraryId, authorId = entry.id)
          is LibraryEntry.BookEntry, is LibraryEntry.FolderEntry -> null
        }

      result?.fold(
        onSuccess = { books ->
          val ordered =
            when {
              preferences.getDownloadedFirst() && preferences.isForceCache().not() -> books
              entry is LibraryEntry.SeriesEntry -> books.sortedBySeriesPosition()
              entry is LibraryEntry.AuthorEntry -> books.sortedBySeriesThenPosition()
              else -> books
            }
          _groupBooks.value = _groupBooks.value + (groupId to ordered)
        },
        onFailure = { },
      )
      _groupLoading.value = _groupLoading.value - groupId
    }

    fun applyLinkedSearch(token: String) {
      Timber.d("User action: applyLinkedSearch")
      _searchToken.value = token
      _searchRequested.value = true
    }

    val preferredLibraryType: StateFlow<LibraryType> =
      preferences
        .preferredLibraryTypeFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), fetchPreferredLibraryType())

    fun fetchPreferredLibraryType() =
      preferences
        .getPreferredLibrary()
        ?.type
        ?: LibraryType.UNKNOWN

    fun refreshRecentListening() {
      Timber.d("User action: refreshRecentListening")
      viewModelScope.launch {
        withContext(dispatcher) {
          fetchRecentListening()
        }
      }
    }

    fun refreshLibrary() {
      Timber.d("User action: refreshLibrary")
      viewModelScope.launch {
        withContext(dispatcher) {
          when (searchRequested.value) {
            true -> searchPagingSource?.invalidate()
            else -> defaultPagingSource?.invalidate()
          }
        }
      }
    }

    fun fetchRecentListening() {
      _recentBookUpdating.value = true

      val preferredLibrary =
        preferences.getPreferredLibrary()?.id ?: run {
          _recentBookUpdating.value = false
          return
        }

      viewModelScope.launch {
        mediaChannel
          .fetchRecentListenedBooks(preferredLibrary)
          .fold(
            onSuccess = {
              _recentBooks.value = it
              _recentBookUpdating.value = false
            },
            onFailure = {
              _recentBookUpdating.value = false
            },
          )
      }
    }

    init {
      // A background catalog sync that changed something refreshes the list in place; Paging's
      // diffing keeps the scroll position. Expanded groups re-resolve against the new snapshot.
      viewModelScope.launch {
        catalogRepository.changes.collect { libraryId ->
          if (libraryId != preferences.getPreferredLibrary()?.id) return@collect
          reloadResolvedGroups()
          refreshLibrary()
        }
      }

      // Covers screens that open without a fresh process start (e.g. right after login).
      viewModelScope.launch(dispatcher) {
        preferences.getPreferredLibrary()?.id?.let {
          mediaChannel.syncCatalog(it, minIntervalMillis = LibraryCatalogSyncTrigger.FOCUS_SYNC_MIN_INTERVAL_MILLIS)
        }
      }
    }

    companion object {
      private const val EMPTY_SEARCH = ""
      private const val PAGE_SIZE = 20
      private const val LIBRARY_PAGE_SIZE = 200
      private const val PAGE_SEARCH_SIZE = 50
      private const val SEARCH_DEBOUNCE_MILLIS = 300L
      private const val MAX_CONCURRENT_PREFETCH = 3
    }
  }
