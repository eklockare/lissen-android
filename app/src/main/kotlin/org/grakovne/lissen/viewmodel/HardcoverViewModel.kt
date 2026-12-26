package org.grakovne.lissen.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.grakovne.lissen.channel.audiobookshelf.common.api.AudioBookshelfRepository
import org.grakovne.lissen.channel.common.OperationError
import org.grakovne.lissen.channel.common.OperationResult
import org.grakovne.lissen.domain.HardcoverAction
import org.grakovne.lissen.domain.HardcoverBookState
import org.grakovne.lissen.domain.HardcoverList
import timber.log.Timber
import javax.inject.Inject

@HiltViewModel
class HardcoverViewModel
  @Inject
  constructor(
    private val repository: AudioBookshelfRepository,
  ) : ViewModel() {
    sealed interface UiState {
      data object Idle : UiState

      data object Loading : UiState

      /** The server answered 404: no Hardcover match for this item, hide the whole section. */
      data object NotMatched : UiState

      data class Ready(
        val state: HardcoverBookState,
        val availableLists: List<HardcoverList> = emptyList(),
        val unsupportedActions: Set<String> = emptySet(),
        val error: OperationError? = null,
      ) : UiState
    }

    private val _uiState = MutableStateFlow<UiState>(UiState.Idle)
    val uiState: StateFlow<UiState> = _uiState.asStateFlow()

    fun load(itemId: String) {
      if (_uiState.value != UiState.Idle) return
      _uiState.value = UiState.Loading

      viewModelScope.launch {
        when (val result = repository.fetchHardcoverUserBook(itemId)) {
          is OperationResult.Success -> {
            val lists = fetchListsBestEffort()
            _uiState.value = UiState.Ready(state = result.data, availableLists = lists)
          }

          is OperationResult.Error -> {
            when (result.code) {
              // no Hardcover match for this book: the section stays hidden
              OperationError.NotFoundError -> {
                _uiState.value = UiState.NotMatched
              }

              else -> {
                Timber.w("Hardcover state for $itemId failed: ${result.code} ${result.message}")
                _uiState.value = UiState.NotMatched
              }
            }
          }
        }
      }
    }

    fun perform(
      itemId: String,
      action: HardcoverAction,
    ) {
      val current = _uiState.value as? UiState.Ready ?: return
      viewModelScope.launch {
        when (val result = repository.performHardcoverAction(itemId, action)) {
          is OperationResult.Success -> {
            _uiState.value = current.copy(state = result.data, unsupportedActions = emptySet(), error = null)
          }

          is OperationResult.Error -> {
            when (result.code) {
              // schema cannot do this action: grey the row out, keep the rest working
              OperationError.UnsupportedError -> {
                _uiState.value = current.copy(unsupportedActions = current.unsupportedActions + action.name)
              }

              else -> {
                Timber.w("Hardcover action ${action.name} on $itemId failed: ${result.code} ${result.message}")
                _uiState.value = current.copy(error = result.code)
              }
            }
          }
        }
      }
    }

    private suspend fun fetchListsBestEffort(): List<HardcoverList> =
      when (val result = repository.fetchHardcoverLists()) {
        is OperationResult.Success -> {
          result.data
        }

        is OperationResult.Error -> {
          Timber.w("Hardcover lists failed: ${result.code} ${result.message}")
          emptyList()
        }
      }
  }
