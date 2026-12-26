package org.grakovne.lissen.persistence.preferences

import com.squareup.moshi.Types
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import org.grakovne.lissen.common.EpisodeOrderingConfiguration
import org.grakovne.lissen.common.LibraryGrouping
import org.grakovne.lissen.common.LibraryOrderingConfiguration
import org.grakovne.lissen.common.MetadataFilterPreset
import org.grakovne.lissen.common.MetadataFilterState
import org.grakovne.lissen.common.moshi
import org.grakovne.lissen.domain.Library
import org.grakovne.lissen.domain.LibraryType
import org.grakovne.lissen.domain.LibraryViewSettings
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class LibraryPreferences
  @Inject
  constructor(
    private val store: SecurePreferenceStore,
  ) {
    val preferredLibraryTypeFlow: Flow<LibraryType> =
      store.asFlow(KEY_PREFERRED_LIBRARY_TYPE, ::getPreferredLibraryType)
    val hideCompletedFlow: Flow<Boolean> = store.asFlow(KEY_HIDE_COMPLETED, ::getHideCompleted)

    val selectedTagFlow: Flow<String?> = store.asFlow(KEY_SELECTED_TAG, ::getSelectedTag)

    val minimumRatingFlow: Flow<Double> = store.asFlow(KEY_MINIMUM_RATING, ::getMinimumRating)

    val minimumAudibleRatingFlow: Flow<Double> = store.asFlow(KEY_MINIMUM_AUDIBLE_RATING, ::getMinimumAudibleRating)

    val metadataFilterFlow: Flow<MetadataFilterState> = store.asFlow(KEY_METADATA_FILTER, ::getMetadataFilter)

    val savedFilterPresetsFlow: Flow<List<MetadataFilterPreset>> = store.asFlow(KEY_SAVED_FILTER_PRESETS, ::getSavedFilterPresets)

    val libraryViewSettingsFlow: Flow<LibraryViewSettings> = store.asFlow(KEY_LIBRARY_VIEW_SETTINGS, ::getLibraryViewSettings)

    val libraryGroupingFlow: Flow<LibraryGrouping> =
      combine(
        store.asFlow(KEY_LIBRARY_GROUPINGS, ::getLibraryGroupings),
        store.asFlow(KEY_PREFERRED_LIBRARY_ID, ::activeLibraryId),
      ) { groupings, libraryId -> groupings.groupingOf(libraryId) }

    val forceCacheFlow: Flow<Boolean> = store.asFlow(CACHE_FORCE_ENABLED, ::isForceCache)
    val episodeOrderingFlow: Flow<Map<String, EpisodeOrderingConfiguration>> =
      store.asFlow(KEY_EPISODE_ORDERING, ::getEpisodeOrderings)

    fun getPreferredLibrary(): Library? {
      val id = activeLibraryId() ?: return null
      val name = getPreferredLibraryName() ?: return null

      return Library(
        id = id,
        title = name,
        type = getPreferredLibraryType(),
      )
    }

    fun savePreferredLibrary(library: Library) {
      store.putString(KEY_PREFERRED_LIBRARY_ID, library.id)
      store.putString(KEY_PREFERRED_LIBRARY_NAME, library.title)
      store.putString(KEY_PREFERRED_LIBRARY_TYPE, library.type.name)
    }

    fun activeLibraryId(): String? = store.getString(KEY_PREFERRED_LIBRARY_ID)

    fun getSelectedTag(): String? = store.getString(KEY_SELECTED_TAG)

    fun saveSelectedTag(tag: String?) {
      when (tag) {
        null -> store.remove(KEY_SELECTED_TAG)
        else -> store.putString(KEY_SELECTED_TAG, tag)
      }
    }

    fun saveLibraryOrdering(configuration: LibraryOrderingConfiguration) {
      val adapter = moshi.adapter(LibraryOrderingConfiguration::class.java)
      store.putString(KEY_PREFERRED_LIBRARY_ORDERING, adapter.toJson(configuration))
    }

    fun getLibraryOrdering(): LibraryOrderingConfiguration {
      val json = store.getString(KEY_PREFERRED_LIBRARY_ORDERING) ?: return LibraryOrderingConfiguration.default
      val adapter = moshi.adapter(LibraryOrderingConfiguration::class.java)
      return adapter.fromJson(json) ?: LibraryOrderingConfiguration.default
    }

    fun getEpisodeOrdering(itemId: String): EpisodeOrderingConfiguration? = getEpisodeOrderings()[itemId]

    fun saveEpisodeOrdering(
      itemId: String,
      configuration: EpisodeOrderingConfiguration,
    ) {
      val updated = getEpisodeOrderings() + (itemId to configuration)
      store.putPerItem(KEY_EPISODE_ORDERING, updated, episodeOrderingEntryAdapter)
    }

    fun clearEpisodeOrdering(itemId: String) {
      val updated = getEpisodeOrderings() - itemId
      store.putPerItem(KEY_EPISODE_ORDERING, updated, episodeOrderingEntryAdapter)
    }

    private fun getEpisodeOrderings(): Map<String, EpisodeOrderingConfiguration> =
      store.getPerItem(KEY_EPISODE_ORDERING, episodeOrderingEntryAdapter)

    fun getHideCompleted(): Boolean = store.getBoolean(KEY_HIDE_COMPLETED, false)

    fun saveHideCompleted(value: Boolean) = store.putBoolean(KEY_HIDE_COMPLETED, value)

    fun getMinimumRating(): Double = store.getFloat(KEY_MINIMUM_RATING, 0f).toDouble()

    fun saveMinimumRating(value: Double) = store.putFloat(KEY_MINIMUM_RATING, value.toFloat())

    fun getMinimumAudibleRating(): Double = store.getFloat(KEY_MINIMUM_AUDIBLE_RATING, 0f).toDouble()

    fun saveMinimumAudibleRating(value: Double) = store.putFloat(KEY_MINIMUM_AUDIBLE_RATING, value.toFloat())

    fun getMetadataFilter(): MetadataFilterState {
      val json = store.getString(KEY_METADATA_FILTER) ?: return MetadataFilterState()
      return runCatching { metadataFilterAdapter.fromJson(json) }.getOrNull() ?: MetadataFilterState()
    }

    fun saveMetadataFilter(filter: MetadataFilterState) = store.putString(KEY_METADATA_FILTER, metadataFilterAdapter.toJson(filter))

    fun getSavedFilterPresets(): List<MetadataFilterPreset> {
      val json = store.getString(KEY_SAVED_FILTER_PRESETS) ?: return emptyList()
      return runCatching { savedFilterPresetsAdapter.fromJson(json) }.getOrNull() ?: emptyList()
    }

    fun saveSavedFilterPresets(presets: List<MetadataFilterPreset>) =
      store.putString(KEY_SAVED_FILTER_PRESETS, savedFilterPresetsAdapter.toJson(presets))

    fun getLibraryViewSettings(): LibraryViewSettings {
      val json = store.getString(KEY_LIBRARY_VIEW_SETTINGS) ?: return LibraryViewSettings()
      return runCatching { libraryViewSettingsAdapter.fromJson(json) }.getOrNull() ?: LibraryViewSettings()
    }

    fun saveLibraryViewSettings(settings: LibraryViewSettings) =
      store.putString(KEY_LIBRARY_VIEW_SETTINGS, libraryViewSettingsAdapter.toJson(settings))

    fun getLibraryGrouping(libraryId: String?): LibraryGrouping = getLibraryGroupings().groupingOf(libraryId)

    fun getLibraryGroupings(): Map<String, LibraryGrouping> = store.getPerItem(KEY_LIBRARY_GROUPINGS, libraryGroupingAdapter)

    fun saveLibraryGrouping(
      libraryId: String,
      value: LibraryGrouping,
    ) = saveLibraryGroupings(getLibraryGroupings() + (libraryId to value))

    fun saveLibraryGroupings(groupings: Map<String, LibraryGrouping>) =
      store.putPerItem(KEY_LIBRARY_GROUPINGS, groupings, libraryGroupingAdapter)

    private fun Map<String, LibraryGrouping>.groupingOf(libraryId: String?): LibraryGrouping =
      libraryId?.let { this[it] }
        ?: store
          .getString(KEY_LEGACY_LIBRARY_GROUPING)
          ?.let { runCatching { LibraryGrouping.valueOf(it) }.getOrNull() }
        ?: LibraryGrouping.NONE

    fun isForceCache(): Boolean = store.getBoolean(CACHE_FORCE_ENABLED, false)

    fun enableForceCache() = store.putBoolean(CACHE_FORCE_ENABLED, true)

    fun disableForceCache() = store.putBoolean(CACHE_FORCE_ENABLED, false)

    fun clearActive() {
      store.remove(
        listOf(
          CACHE_FORCE_ENABLED,
          KEY_PREFERRED_LIBRARY_ID,
          KEY_PREFERRED_LIBRARY_NAME,
          KEY_PREFERRED_LIBRARY_TYPE,
        ),
      )
    }

    private fun getPreferredLibraryName(): String? = store.getString(KEY_PREFERRED_LIBRARY_NAME)

    fun getPreferredLibraryType(): LibraryType =
      store
        .getString(KEY_PREFERRED_LIBRARY_TYPE)
        ?.let { runCatching { LibraryType.valueOf(it) }.getOrNull() }
        ?: LibraryType.LIBRARY

    companion object {
      private const val CACHE_FORCE_ENABLED = "cache_force_enabled"
      private const val KEY_PREFERRED_LIBRARY_ID = "preferred_library_id"
      private const val KEY_PREFERRED_LIBRARY_NAME = "preferred_library_name"
      private const val KEY_PREFERRED_LIBRARY_TYPE = "preferred_library_type"
      private const val KEY_PREFERRED_LIBRARY_ORDERING = "preferred_library_ordering"
      private const val KEY_HIDE_COMPLETED = "hide_completed"
      private const val KEY_SELECTED_TAG = "selected_tag"
      private const val KEY_MINIMUM_RATING = "minimum_rating"
      private const val KEY_MINIMUM_AUDIBLE_RATING = "minimum_audible_rating"
      private const val KEY_METADATA_FILTER = "metadata_filter"
      private const val KEY_SAVED_FILTER_PRESETS = "saved_filter_presets"
      private const val KEY_LIBRARY_VIEW_SETTINGS = "library_view_settings"
      private const val KEY_LEGACY_LIBRARY_GROUPING = "library_grouping"
      private const val KEY_LIBRARY_GROUPINGS = "library_groupings"
      private const val KEY_EPISODE_ORDERING = "episode_ordering"

      private val episodeOrderingEntryAdapter = moshi.adapter(EpisodeOrderingConfiguration::class.java)
      private val libraryGroupingAdapter = moshi.adapter(LibraryGrouping::class.java)
      private val libraryViewSettingsAdapter = moshi.adapter(LibraryViewSettings::class.java)
      private val metadataFilterAdapter = moshi.adapter(MetadataFilterState::class.java)
      private val savedFilterPresetsAdapter =
        moshi.adapter<List<MetadataFilterPreset>>(Types.newParameterizedType(List::class.java, MetadataFilterPreset::class.java))
    }
  }
