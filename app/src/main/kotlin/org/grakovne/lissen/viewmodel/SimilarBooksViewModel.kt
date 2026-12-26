package org.grakovne.lissen.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.grakovne.lissen.channel.common.MediaChannel
import org.grakovne.lissen.channel.common.OperationError
import org.grakovne.lissen.content.LissenMediaProvider
import org.grakovne.lissen.domain.SimilarBook
import timber.log.Timber
import javax.inject.Inject

/** UI state of a similar-books row: idle, loading, loaded, empty, or failed. */
sealed interface SimilarBooksUiState {
  data object Idle : SimilarBooksUiState

  data object Loading : SimilarBooksUiState

  data class Loaded(
    val books: List<SimilarBook>,
  ) : SimilarBooksUiState

  data object Empty : SimilarBooksUiState

  data class Error(
    val code: OperationError,
  ) : SimilarBooksUiState
}

/** UI state of the discover (Hardcover free-text) search results. */
sealed interface DiscoverSearchUiState {
  data object Idle : DiscoverSearchUiState

  data object Loading : DiscoverSearchUiState

  data class Loaded(
    val results: List<SimilarBook>,
  ) : DiscoverSearchUiState

  data object Empty : DiscoverSearchUiState

  data class Error(
    val code: OperationError,
  ) : DiscoverSearchUiState
}

/** Per-book state of the "+" want-to-read button. */
enum class WantState {
  IDLE,
  ADDING,
  ADDED,
  ERROR,

  /** The server answered 503: it has no Hardcover write key. */
  NO_WRITE_KEY,
}

/** One-shot UI events (toasts). */
sealed interface SimilarBooksEvent {
  data object NoWriteKey : SimilarBooksEvent
}

@HiltViewModel
class SimilarBooksViewModel
  @Inject
  constructor(
    private val mediaChannel: LissenMediaProvider,
  ) : ViewModel() {
    private val _similarForItem = MutableStateFlow<SimilarBooksUiState>(SimilarBooksUiState.Idle)
    val similarForItem: StateFlow<SimilarBooksUiState> = _similarForItem.asStateFlow()

    private val _discoverMode = MutableStateFlow(false)
    val discoverMode: StateFlow<Boolean> = _discoverMode.asStateFlow()

    private val _discoverQuery = MutableStateFlow("")
    val discoverQuery: StateFlow<String> = _discoverQuery.asStateFlow()

    private val _discoverResults = MutableStateFlow<DiscoverSearchUiState>(DiscoverSearchUiState.Idle)
    val discoverResults: StateFlow<DiscoverSearchUiState> = _discoverResults.asStateFlow()

    private val _selectedDiscoverResult = MutableStateFlow<SimilarBook?>(null)
    val selectedDiscoverResult: StateFlow<SimilarBook?> = _selectedDiscoverResult.asStateFlow()

    private val _discoverSimilar = MutableStateFlow<SimilarBooksUiState>(SimilarBooksUiState.Idle)
    val discoverSimilar: StateFlow<SimilarBooksUiState> = _discoverSimilar.asStateFlow()

    private val _wantStates = MutableStateFlow<Map<String, WantState>>(emptyMap())
    val wantStates: StateFlow<Map<String, WantState>> = _wantStates.asStateFlow()

    private val _events = MutableSharedFlow<SimilarBooksEvent>(extraBufferCapacity = 1)
    val events: SharedFlow<SimilarBooksEvent> = _events.asSharedFlow()

    private var loadedForItemId: String? = null

    /** Test hook: the discover query debounce; 0 makes searches run eagerly. */
    internal var discoverDebounceMillis = SEARCH_DEBOUNCE_MILLIS

    fun loadSimilarForItem(
      itemId: String,
      limit: Int = MediaChannel.SIMILAR_DEFAULT_LIMIT,
    ) {
      if (itemId.isBlank() || itemId == loadedForItemId) return
      loadedForItemId = itemId

      Timber.d("User action: loadSimilarForItem itemId=$itemId")
      viewModelScope.launch {
        _similarForItem.value = SimilarBooksUiState.Loading
        mediaChannel
          .fetchSimilarBooks(itemId = itemId, limit = limit)
          .fold(
            onSuccess = { books -> _similarForItem.value = books.toSimilarState() },
            onFailure = { error -> _similarForItem.value = SimilarBooksUiState.Error(error.code) },
          )
      }
    }

    fun setDiscoverMode(enabled: Boolean) {
      Timber.d("User action: setDiscoverMode $enabled")
      _discoverMode.value = enabled
      if (enabled.not()) resetDiscover()
    }

    fun updateDiscoverQuery(query: String) {
      _discoverQuery.value = query

      viewModelScope.launch {
        delay(discoverDebounceMillis)
        // a newer keystroke arrived while debouncing: that request owns the results
        if (query != _discoverQuery.value) return@launch

        if (query.isBlank()) {
          _discoverResults.value = DiscoverSearchUiState.Idle
          return@launch
        }

        _discoverResults.value = DiscoverSearchUiState.Loading
        mediaChannel
          .discoverSearch(query = query)
          .fold(
            onSuccess = { results -> _discoverResults.value = results.toDiscoverState() },
            onFailure = { error -> _discoverResults.value = DiscoverSearchUiState.Error(error.code) },
          )
      }
    }

    /** Picks a discover result and loads its similar row. */
    fun selectDiscoverResult(book: SimilarBook) {
      Timber.d("User action: selectDiscoverResult hcId=${book.hcId}")
      _selectedDiscoverResult.value = book

      viewModelScope.launch {
        _discoverSimilar.value = SimilarBooksUiState.Loading
        mediaChannel
          .fetchDiscoverSimilar(hcId = book.hcId)
          .fold(
            onSuccess = { books -> _discoverSimilar.value = books.toSimilarState() },
            onFailure = { error -> _discoverSimilar.value = SimilarBooksUiState.Error(error.code) },
          )
      }
    }

    fun resetDiscover() {
      _discoverQuery.value = ""
      _discoverResults.value = DiscoverSearchUiState.Idle
      _selectedDiscoverResult.value = null
      _discoverSimilar.value = SimilarBooksUiState.Idle
    }

    /** POSTs the want endpoint; drives the + button through ADDING -> ADDED / ERROR / NO_WRITE_KEY. */
    fun markWantToRead(hcId: String) {
      val current = _wantStates.value[hcId] ?: WantState.IDLE
      if (current == WantState.ADDING || current == WantState.ADDED) return

      Timber.d("User action: markWantToRead hcId=$hcId")
      viewModelScope.launch {
        setWantState(hcId, WantState.ADDING)

        mediaChannel
          .wantToRead(hcId = hcId)
          .fold(
            onSuccess = { setWantState(hcId, WantState.ADDED) },
            onFailure = { error ->
              when (error.code) {
                OperationError.ServiceUnavailable -> {
                  setWantState(hcId, WantState.NO_WRITE_KEY)
                  _events.tryEmit(SimilarBooksEvent.NoWriteKey)
                }

                else -> {
                  setWantState(hcId, WantState.ERROR)
                }
              }
            },
          )
      }
    }

    fun wantStateOf(hcId: String): WantState = _wantStates.value[hcId] ?: WantState.IDLE

    private fun setWantState(
      hcId: String,
      state: WantState,
    ) {
      _wantStates.update { it + (hcId to state) }
    }

    private fun List<SimilarBook>.toSimilarState(): SimilarBooksUiState =
      when {
        isEmpty() -> SimilarBooksUiState.Empty
        else -> SimilarBooksUiState.Loaded(this)
      }

    private fun List<SimilarBook>.toDiscoverState(): DiscoverSearchUiState =
      when {
        isEmpty() -> DiscoverSearchUiState.Empty
        else -> DiscoverSearchUiState.Loaded(this)
      }

    companion object {
      private const val SEARCH_DEBOUNCE_MILLIS = 400L
    }
  }
