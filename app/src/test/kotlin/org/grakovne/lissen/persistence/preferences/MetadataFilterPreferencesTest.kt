package org.grakovne.lissen.persistence.preferences

import android.content.Context
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.grakovne.lissen.common.MetadataFilterGroup
import org.grakovne.lissen.common.MetadataFilterOperator
import org.grakovne.lissen.common.MetadataFilterState
import org.grakovne.lissen.common.MetadataGroupSelection
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class MetadataFilterPreferencesTest {
  private val shared = FakeSharedPreferences()
  private val context = mockk<Context> { every { getSharedPreferences(any(), any()) } returns shared }
  private val store = SecurePreferenceStore(context)
  private val preferences = LibraryPreferences(store)

  private val sample =
    MetadataFilterState(
      groups =
        listOf(
          MetadataGroupSelection(MetadataFilterGroup.MOOD, setOf("sad", "tense"), MetadataFilterOperator.AND),
          MetadataGroupSelection(MetadataFilterGroup.GENRE, setOf("fiction", "mystery"), MetadataFilterOperator.OR),
          MetadataGroupSelection(MetadataFilterGroup.CONTENT_WARNING, setOf("violence"), MetadataFilterOperator.OR),
        ),
      groupsOperator = MetadataFilterOperator.AND,
      query = "mood=sad AND (genre=fiction OR genre=mystery)",
    )

  @Test
  fun `defaults to an empty filter and falls back to it for damaged preferences`() {
    assertEquals(MetadataFilterState(), preferences.getMetadataFilter())

    store.putString("metadata_filter", "{")
    assertEquals(MetadataFilterState(), preferences.getMetadataFilter())
  }

  @Test
  fun `round-trips the full filter state through the store`() {
    preferences.saveMetadataFilter(sample)

    val restored = preferences.getMetadataFilter()
    assertEquals(sample, restored)
    assertEquals(sample, LibraryPreferences(store).getMetadataFilter())
  }

  @Test
  fun `changes are emitted on the flow and survive recreating preferences`() =
    runTest {
      val changes = mutableListOf<MetadataFilterState>()
      val job =
        launch(UnconfinedTestDispatcher(testScheduler)) {
          preferences.metadataFilterFlow.collect { changes += it }
        }

      preferences.saveMetadataFilter(sample)
      preferences.saveMetadataFilter(MetadataFilterState())

      assertEquals(listOf(MetadataFilterState(), sample, MetadataFilterState()), changes)
      assertEquals(MetadataFilterState(), LibraryPreferences(store).getMetadataFilter())
      job.cancel()
    }
}
