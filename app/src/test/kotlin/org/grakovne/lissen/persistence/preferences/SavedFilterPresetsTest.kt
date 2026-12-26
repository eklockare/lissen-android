package org.grakovne.lissen.persistence.preferences

import android.content.Context
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.grakovne.lissen.common.MetadataFilterGroup
import org.grakovne.lissen.common.MetadataFilterOperator
import org.grakovne.lissen.common.MetadataFilterPreset
import org.grakovne.lissen.common.MetadataFilterState
import org.grakovne.lissen.common.MetadataGroupSelection
import org.grakovne.lissen.content.LissenMediaProvider
import org.grakovne.lissen.viewmodel.LibrarySettingsViewModel
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SavedFilterPresetsTest {
  private val shared = FakeSharedPreferences()
  private val context = mockk<Context> { every { getSharedPreferences(any(), any()) } returns shared }
  private val store = SecurePreferenceStore(context)
  private val preferences = LibraryPreferences(store)

  @BeforeEach
  fun setUp() {
    Dispatchers.setMain(StandardTestDispatcher())
  }

  @AfterEach
  fun tearDown() {
    Dispatchers.resetMain()
  }

  private fun viewModel() = LibrarySettingsViewModel(mockk<LissenMediaProvider>(relaxed = true), preferences)

  private val sampleFilter =
    MetadataFilterState(
      groups =
        listOf(
          MetadataGroupSelection(MetadataFilterGroup.MOOD, setOf("sad", "tense"), MetadataFilterOperator.AND),
          MetadataGroupSelection(MetadataFilterGroup.GENRE, setOf("fiction"), MetadataFilterOperator.OR),
        ),
      groupsOperator = MetadataFilterOperator.AND,
      query = "mood=sad AND mood=tense AND genre=fiction",
    )

  private val samplePreset = MetadataFilterPreset("Evening", sampleFilter, minimumRating = 4.0, minimumAudibleRating = 3.5)

  @Test
  fun `presets round-trip through the store and survive recreating preferences`() {
    assertEquals(emptyList<MetadataFilterPreset>(), preferences.getSavedFilterPresets())

    preferences.saveSavedFilterPresets(listOf(samplePreset, samplePreset.copy(name = "Kids")))

    val restored = preferences.getSavedFilterPresets()
    assertEquals(listOf(samplePreset, samplePreset.copy(name = "Kids")), restored)
    assertEquals(restored, LibraryPreferences(store).getSavedFilterPresets())
  }

  @Test
  fun `damaged preset preferences fall back to empty list`() {
    store.putString("saved_filter_presets", "{")
    assertEquals(emptyList<MetadataFilterPreset>(), preferences.getSavedFilterPresets())
  }

  @Test
  fun `saveFilterPreset snapshots chips query and both rating filters`() {
    val vm = viewModel()
    preferences.saveMetadataFilter(sampleFilter)
    preferences.saveMinimumRating(4.0)
    preferences.saveMinimumAudibleRating(3.5)

    assertTrue(vm.saveFilterPreset("Evening"))

    val saved = preferences.getSavedFilterPresets().single()
    assertEquals("Evening", saved.name)
    assertEquals(sampleFilter, saved.filter)
    assertEquals(4.0, saved.minimumRating)
    assertEquals(3.5, saved.minimumAudibleRating)
  }

  @Test
  fun `empty preset name is rejected`() {
    val vm = viewModel()
    assertFalse(vm.saveFilterPreset("   "))
    assertTrue(preferences.getSavedFilterPresets().isEmpty())
  }

  @Test
  fun `duplicate preset name overwrites the old one`() {
    val vm = viewModel()
    preferences.saveMetadataFilter(sampleFilter)

    assertTrue(vm.saveFilterPreset("Evening"))
    preferences.saveMetadataFilter(MetadataFilterState())
    assertTrue(vm.saveFilterPreset("Evening"))

    val saved = preferences.getSavedFilterPresets()
    assertEquals(1, saved.size)
    assertEquals(MetadataFilterState(), saved.single().filter)
  }

  @Test
  fun `applyFilterPreset restores the exact state through the same prefs as hand-set filters`() {
    val vm = viewModel()
    preferences.saveSavedFilterPresets(listOf(samplePreset))

    // scramble the current state, then apply
    preferences.saveMetadataFilter(MetadataFilterState())
    preferences.saveMinimumRating(0.0)
    preferences.saveMinimumAudibleRating(0.0)

    vm.applyFilterPreset("Evening")

    assertEquals(sampleFilter, preferences.getMetadataFilter())
    assertEquals(4.0, preferences.getMinimumRating())
    assertEquals(3.5, preferences.getMinimumAudibleRating())
  }

  @Test
  fun `rename and delete round-trip`() {
    val vm = viewModel()
    preferences.saveSavedFilterPresets(listOf(samplePreset, samplePreset.copy(name = "Kids")))

    assertTrue(vm.renameFilterPreset("Evening", "Night"))
    assertFalse(vm.renameFilterPreset("Night", "Kids")) // name taken
    assertFalse(vm.renameFilterPreset("Night", "  ")) // empty
    assertFalse(vm.renameFilterPreset("Missing", "X")) // no such preset

    assertEquals(listOf("Night", "Kids"), preferences.getSavedFilterPresets().map { it.name })

    vm.deleteFilterPreset("Kids")
    assertEquals(listOf("Night"), preferences.getSavedFilterPresets().map { it.name })
  }

  @Test
  fun `chip edits rewrite the query text and text edits rewrite the chips`() {
    val vm = viewModel()

    vm.toggleMetadataValue(MetadataFilterGroup.MOOD, "sad")
    vm.toggleMetadataValue(MetadataFilterGroup.MOOD, "tense")
    vm.toggleMetadataValue(MetadataFilterGroup.GENRE, "fiction")
    vm.toggleMetadataValue(MetadataFilterGroup.GENRE, "mystery")
    vm.setMetadataGroupOperator(MetadataFilterGroup.GENRE, MetadataFilterOperator.OR)

    val afterChips = preferences.getMetadataFilter()
    assertEquals("mood=sad AND mood=tense AND (genre=fiction OR genre=mystery)", afterChips.query)
    assertEquals(setOf("sad", "tense"), afterChips.selectionOf(MetadataFilterGroup.MOOD).values)

    // hand-edit the text: chips are replaced by the parsed selections, text kept as typed
    assertTrue(vm.preferMetadataQuery("genre=horror OR tag=classic"))
    val afterText = preferences.getMetadataFilter()
    assertEquals("genre=horror OR tag=classic", afterText.query)
    assertEquals(setOf("horror"), afterText.selectionOf(MetadataFilterGroup.GENRE).values)
    assertEquals(setOf("classic"), afterText.selectionOf(MetadataFilterGroup.TAGS).values)
    assertEquals(MetadataFilterOperator.OR, afterText.groupsOperator)
    assertTrue(afterText.selectionOf(MetadataFilterGroup.MOOD).values.isEmpty())
  }

  @Test
  fun `invalid query text is rejected and keeps the previous state`() {
    val vm = viewModel()
    preferences.saveMetadataFilter(sampleFilter)

    assertFalse(vm.preferMetadataQuery("mood= AND (("))

    assertEquals(sampleFilter, preferences.getMetadataFilter())
  }
}
