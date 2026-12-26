package org.grakovne.lissen.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.grakovne.lissen.channel.common.OperationResult
import org.grakovne.lissen.common.LibraryGrouping
import org.grakovne.lissen.common.LibraryOrderingConfiguration
import org.grakovne.lissen.common.MetadataFilterGroup
import org.grakovne.lissen.common.MetadataFilterOperator
import org.grakovne.lissen.common.MetadataFilterPreset
import org.grakovne.lissen.common.MetadataFilterState
import org.grakovne.lissen.common.MetadataQueryParser
import org.grakovne.lissen.common.effectiveIn
import org.grakovne.lissen.content.LissenMediaProvider
import org.grakovne.lissen.domain.Library
import org.grakovne.lissen.domain.LibraryType
import org.grakovne.lissen.domain.LibraryViewSettings
import org.grakovne.lissen.persistence.preferences.LibraryPreferences
import timber.log.Timber
import javax.inject.Inject

@HiltViewModel
class LibrarySettingsViewModel
  @Inject
  constructor(
    private val mediaChannel: LissenMediaProvider,
    private val library: LibraryPreferences,
  ) : ViewModel() {
    private val _libraries = MutableStateFlow<List<Library>>(emptyList())
    val libraries: StateFlow<List<Library>> = _libraries.asStateFlow()

    private val _preferredLibrary = MutableStateFlow<Library?>(library.getPreferredLibrary())
    val preferredLibrary: StateFlow<Library?> = _preferredLibrary.asStateFlow()

    private val _preferredLibraryOrdering = MutableStateFlow(library.getLibraryOrdering())
    val preferredLibraryOrdering: StateFlow<LibraryOrderingConfiguration> = _preferredLibraryOrdering.asStateFlow()

    val preferredLibraryType: StateFlow<LibraryType> =
      library.preferredLibraryTypeFlow.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), library.getPreferredLibraryType())

    val hideCompleted = library.hideCompletedFlow

    val minimumRating: StateFlow<Double> =
      library.minimumRatingFlow.stateIn(viewModelScope, SharingStarted.Eagerly, library.getMinimumRating())

    val minimumAudibleRating: StateFlow<Double> =
      library.minimumAudibleRatingFlow.stateIn(viewModelScope, SharingStarted.Eagerly, library.getMinimumAudibleRating())

    val metadataFilter: StateFlow<MetadataFilterState> =
      library.metadataFilterFlow.stateIn(viewModelScope, SharingStarted.Eagerly, library.getMetadataFilter())

    val savedFilterPresets: StateFlow<List<MetadataFilterPreset>> =
      library.savedFilterPresetsFlow.stateIn(viewModelScope, SharingStarted.Eagerly, library.getSavedFilterPresets())

    val libraryViewSettings: StateFlow<LibraryViewSettings> =
      library.libraryViewSettingsFlow.stateIn(viewModelScope, SharingStarted.Eagerly, library.getLibraryViewSettings())

    val libraryGrouping: Flow<LibraryGrouping> =
      combine(library.libraryGroupingFlow, library.preferredLibraryTypeFlow) { grouping, type -> grouping.effectiveIn(type) }

    suspend fun fetchLibraries() {
      when (val response = mediaChannel.fetchLibraries()) {
        is OperationResult.Success -> {
          val libraries = response.data
          _libraries.value = libraries

          val preferredLibrary = library.getPreferredLibrary()

          _preferredLibrary.value =
            when (preferredLibrary) {
              null -> libraries.firstOrNull()
              else -> libraries.find { it.id == preferredLibrary.id }
            }
        }

        is OperationResult.Error -> {
          _libraries.value = library.getPreferredLibrary()?.let { listOf(it) } ?: emptyList()
        }
      }
    }

    fun fetchPreferredLibraryId(): String = library.getPreferredLibrary()?.id ?: ""

    fun fetchLibraryOrdering(): LibraryOrderingConfiguration = library.getLibraryOrdering()

    fun preferLibrary(library: Library) {
      Timber.d("User action: preferLibrary ${library.id} '${library.title}'")
      _preferredLibrary.value = library
      this.library.savePreferredLibrary(library)
    }

    fun preferLibraryOrdering(configuration: LibraryOrderingConfiguration) {
      Timber.d("User action: preferLibraryOrdering $configuration")
      _preferredLibraryOrdering.value = configuration
      library.saveLibraryOrdering(configuration)
    }

    fun toggleHideCompleted() {
      Timber.d("User action: toggleHideCompleted (current=${library.getHideCompleted()})")
      library.saveHideCompleted(library.getHideCompleted().not())
    }

    fun preferMinimumRating(value: Double) {
      Timber.d("User action: preferMinimumRating $value")
      library.saveMinimumRating(value)
    }

    fun preferMinimumAudibleRating(value: Double) {
      Timber.d("User action: preferMinimumAudibleRating $value")
      library.saveMinimumAudibleRating(value)
    }

    fun preferMetadataFilter(filter: MetadataFilterState) {
      Timber.d("User action: preferMetadataFilter $filter")
      library.saveMetadataFilter(filter)
    }

    /**
     * Chip-originated changes also rewrite the query text to the serialized selection, so the
     * query box always reflects the chips (chips and text are two views of the same state).
     */
    private fun preferMetadataFilterFromChips(filter: MetadataFilterState) {
      preferMetadataFilter(filter.copy(query = filter.toQueryString()))
    }

    fun toggleMetadataValue(
      group: MetadataFilterGroup,
      slug: String,
    ) {
      val current = library.getMetadataFilter()
      val selection = current.selectionOf(group)
      val values = if (slug in selection.values) selection.values - slug else selection.values + slug
      preferMetadataFilterFromChips(current.withSelection(group, values))
    }

    /** Applies a tag picked in the tag search: adds it to the group's selection (idempotent). */
    fun applyMetadataValue(
      group: MetadataFilterGroup,
      slug: String,
    ) {
      preferMetadataFilterFromChips(library.getMetadataFilter().withValueAdded(group, slug))
    }

    fun setMetadataGroupOperator(
      group: MetadataFilterGroup,
      operator: MetadataFilterOperator,
    ) {
      preferMetadataFilterFromChips(library.getMetadataFilter().withGroupOperator(group, operator))
    }

    fun setMetadataGroupsOperator(operator: MetadataFilterOperator) {
      preferMetadataFilterFromChips(library.getMetadataFilter().copy(groupsOperator = operator))
    }

    /**
     * Text-originated changes re-parse into the chip selections (hand edits replace the chips);
     * the typed text is kept as the query, and it parses to exactly those selections, so the
     * effective filter is the same either way. Returns false for invalid text, which keeps the
     * previously stored state.
     */
    fun preferMetadataQuery(query: String): Boolean =
      when (val parsed = MetadataQueryParser.parseToFilterState(query)) {
        is MetadataQueryParser.FilterStateResult.Valid -> {
          preferMetadataFilter(
            library.getMetadataFilter().copy(
              groups = parsed.selections,
              groupsOperator = parsed.groupsOperator,
              query = query.trim(),
            ),
          )
          true
        }

        is MetadataQueryParser.FilterStateResult.Invalid -> {
          false
        }
      }

    /**
     * Saves the current filter setup (metadata chips + query + both min ratings) under [name].
     * Empty names are rejected; a duplicate name overwrites the old preset. Returns whether saved.
     */
    fun saveFilterPreset(name: String): Boolean {
      val trimmed = name.trim()
      if (trimmed.isEmpty()) return false

      val preset =
        MetadataFilterPreset(
          name = trimmed,
          filter = library.getMetadataFilter(),
          minimumRating = library.getMinimumRating(),
          minimumAudibleRating = library.getMinimumAudibleRating(),
        )
      val presets = library.getSavedFilterPresets().filterNot { it.name == trimmed } + preset
      Timber.d("User action: saveFilterPreset '$trimmed'")
      library.saveSavedFilterPresets(presets)
      return true
    }

    /** Applies a preset through the same prefs the hand-set filters use, so behavior is identical. */
    fun applyFilterPreset(name: String) {
      val preset = library.getSavedFilterPresets().firstOrNull { it.name == name } ?: return
      Timber.d("User action: applyFilterPreset '${preset.name}'")
      library.saveMetadataFilter(preset.filter)
      library.saveMinimumRating(preset.minimumRating)
      library.saveMinimumAudibleRating(preset.minimumAudibleRating)
    }

    fun deleteFilterPreset(name: String) {
      Timber.d("User action: deleteFilterPreset '$name'")
      library.saveSavedFilterPresets(library.getSavedFilterPresets().filterNot { it.name == name })
    }

    /** Returns false for empty/unchanged names and when the new name is taken by another preset. */
    fun renameFilterPreset(
      oldName: String,
      newName: String,
    ): Boolean {
      val trimmed = newName.trim()
      if (trimmed.isEmpty() || trimmed == oldName) return false

      val presets = library.getSavedFilterPresets()
      if (presets.none { it.name == oldName } || presets.any { it.name == trimmed }) return false

      library.saveSavedFilterPresets(presets.map { if (it.name == oldName) it.copy(name = trimmed) else it })
      return true
    }

    fun preferLibraryViewSettings(settings: LibraryViewSettings) {
      Timber.d("User action: preferLibraryViewSettings $settings")
      library.saveLibraryViewSettings(settings)
    }

    fun preferLibraryGrouping(grouping: LibraryGrouping) {
      val libraryId = library.activeLibraryId() ?: return
      Timber.d("User action: preferLibraryGrouping $grouping for $libraryId")
      library.saveLibraryGrouping(libraryId, grouping)
    }
  }
