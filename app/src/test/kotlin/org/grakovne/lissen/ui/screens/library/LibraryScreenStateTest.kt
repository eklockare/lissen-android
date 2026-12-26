package org.grakovne.lissen.ui.screens.library

import androidx.compose.runtime.saveable.SaverScope
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.grakovne.lissen.content.LissenMediaProvider
import org.grakovne.lissen.domain.LibraryEntry
import org.grakovne.lissen.persistence.preferences.LibraryPreferences
import org.grakovne.lissen.persistence.preferences.SessionPreferences
import org.grakovne.lissen.viewmodel.LibraryViewModel
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

/**
 * State preservation for the library screen: the expanded group ids saver and the view-model
 * restore path that re-applies them after the screen state was lost (process death / cold start).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class LibraryScreenStateTest {
  @BeforeEach
  fun setUp() {
    Dispatchers.setMain(StandardTestDispatcher())
  }

  @AfterEach
  fun tearDown() {
    Dispatchers.resetMain()
  }

  @Test
  fun `stringSetSaver round-trips expanded group ids`() {
    val scope =
      object : SaverScope {
        override fun canBeSaved(value: Any): Boolean = true
      }
    val ids = setOf("genre-Fiction", "series-123")

    val saved: List<String>? = stringSetSaver.run { with(scope) { save(ids) } }
    assertEquals(ids, stringSetSaver.restore(saved!!))

    val savedEmpty: List<String>? = stringSetSaver.run { with(scope) { save(emptySet()) } }
    assertEquals(emptySet<String>(), stringSetSaver.restore(savedEmpty!!))
  }

  @Test
  fun `restoreGroupExpansion re-expands saved ids in a fresh view model`() {
    val viewModel = viewModel()

    assertTrue(
      viewModel.groups.value.expanded
        .isEmpty(),
    )

    viewModel.restoreGroupExpansion(setOf("genre-Fiction", "author-42"))

    assertEquals(setOf("genre-Fiction", "author-42"), viewModel.groups.value.expanded)
  }

  @Test
  fun `restoreGroupExpansion with empty ids is a no-op`() {
    val viewModel = viewModel()

    viewModel.restoreGroupExpansion(emptySet())

    assertTrue(
      viewModel.groups.value.expanded
        .isEmpty(),
    )
  }

  @Test
  fun `restored expansion survives reset and re-restore like the screen does`() {
    val viewModel = viewModel()

    viewModel.restoreGroupExpansion(setOf("genre-Fiction"))
    // collapsing a restored group goes through toggleGroup's remove path (no fetch launched)
    viewModel.toggleGroup(LibraryEntry.GenreEntry(id = "genre-Fiction", name = "Fiction", bookCount = 1))
    assertTrue("genre-Fiction" !in viewModel.groups.value.expanded)

    viewModel.resetGroupExpansion()
    assertTrue(
      viewModel.groups.value.expanded
        .isEmpty(),
    )

    viewModel.restoreGroupExpansion(setOf("genre-Fiction"))
    assertEquals(setOf("genre-Fiction"), viewModel.groups.value.expanded)
  }

  private fun viewModel(): LibraryViewModel =
    LibraryViewModel(
      mediaChannel = mockk(relaxed = true),
      preferences = mockk(relaxed = true),
      session = mockk(relaxed = true),
    )
}
