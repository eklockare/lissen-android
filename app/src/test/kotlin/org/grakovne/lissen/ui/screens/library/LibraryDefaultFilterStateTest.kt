package org.grakovne.lissen.ui.screens.library

import android.content.Context
import androidx.paging.PagingSource.LoadParams
import androidx.paging.PagingSource.LoadResult
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.grakovne.lissen.channel.audiobookshelf.library.converter.LibraryFilteringRequestConverter
import org.grakovne.lissen.channel.common.OperationResult
import org.grakovne.lissen.content.LissenMediaProvider
import org.grakovne.lissen.domain.Book
import org.grakovne.lissen.domain.Library
import org.grakovne.lissen.domain.LibraryEntry
import org.grakovne.lissen.domain.LibraryType
import org.grakovne.lissen.domain.PagedItems
import org.grakovne.lissen.persistence.preferences.FakeSharedPreferences
import org.grakovne.lissen.persistence.preferences.LibraryPreferences
import org.grakovne.lissen.persistence.preferences.SecurePreferenceStore
import org.grakovne.lissen.persistence.preferences.SessionPreferences
import org.grakovne.lissen.ui.screens.library.paging.LibraryDefaultPagingSource
import org.grakovne.lissen.viewmodel.LibraryViewModel
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * The library's default filter state must mean "no filter = show all": a fresh install sends no
 * server-side filter and the paging source passes every book through. Also guards the tag
 * reconciliation that drops a stale selected tag instead of filtering the library into empty.
 */
class LibraryDefaultFilterStateTest {
  private fun freshPreferences(): LibraryPreferences {
    val shared = FakeSharedPreferences()
    val context = mockk<Context> { every { getSharedPreferences(any(), any()) } returns shared }
    val preferences = LibraryPreferences(SecurePreferenceStore(context))
    preferences.savePreferredLibrary(Library("lib-1", "Books", LibraryType.LIBRARY))
    return preferences
  }

  private fun book(id: String) =
    Book(
      id = id,
      subtitle = null,
      series = null,
      title = "Title $id",
      author = "Author",
      moods = listOf("sad"),
      genres = listOf("Fiction"),
      contentWarnings = listOf("violence"),
      tags = listOf("classic"),
    )

  @Test
  fun `fresh preferences send no server-side library filter`() {
    val preferences = freshPreferences()

    assertNull(LibraryFilteringRequestConverter().apply(preferences))
  }

  @Test
  fun `fresh preferences keep the default metadata filter empty`() {
    val preferences = freshPreferences()

    assertTrue(preferences.getMetadataFilter().isEmpty())
    assertNull(preferences.getSelectedTag())
  }

  @Test
  fun `default state passes every book through the paging source`() =
    runTest {
      val preferences = freshPreferences()
      val books = (1..5).map { LibraryEntry.BookEntry(book("b$it")) }
      val media = mockk<LissenMediaProvider>()
      coEvery { media.fetchLibrary(any(), any(), any()) } returns
        OperationResult.Success(PagedItems(items = books, currentPage = 0, totalItems = books.size))

      val source = LibraryDefaultPagingSource(preferences, media) {}
      val result = source.load(LoadParams.Refresh(key = null, loadSize = 20, placeholdersEnabled = false)) as LoadResult.Page

      assertEquals(books.size, result.data.size)
    }

  @Test
  fun `reconcileSelectedTag keeps a tag that exists in the current library`() {
    var cleared = false
    val viewModel = viewModel(tagPreferences("classic") { cleared = true })

    assertFalse(viewModel.reconcileSelectedTag(listOf("classic", "favourite")))
    assertFalse(cleared)
  }

  @Test
  fun `reconcileSelectedTag drops a stale tag that is not in the current library`() {
    var cleared = false
    val viewModel = viewModel(tagPreferences("old-library-tag") { cleared = true })

    assertTrue(viewModel.reconcileSelectedTag(listOf("classic", "favourite")))
    assertTrue(cleared)
  }

  @Test
  fun `reconcileSelectedTag drops a blank tag`() {
    var cleared = false
    val viewModel = viewModel(tagPreferences("   ") { cleared = true })

    assertTrue(viewModel.reconcileSelectedTag(listOf("classic")))
    assertTrue(cleared)
  }

  @Test
  fun `reconcileSelectedTag is a no-op when no tag is selected`() {
    var cleared = false
    val viewModel = viewModel(tagPreferences(null) { cleared = true })

    assertFalse(viewModel.reconcileSelectedTag(listOf("classic")))
    assertFalse(viewModel.reconcileSelectedTag(emptyList()))
    assertFalse(cleared)
  }

  @Test
  fun `reconcileSelectedTag keeps the tag while the available tags are still loading`() {
    var cleared = false
    val viewModel = viewModel(tagPreferences("classic") { cleared = true })

    assertFalse(viewModel.reconcileSelectedTag(emptyList()))
    assertFalse(cleared)
  }

  private fun viewModel(preferences: LibraryPreferences) =
    LibraryViewModel(
      mediaChannel = mockk(relaxed = true),
      preferences = preferences,
      session = mockk<SessionPreferences>(),
    )

  private fun tagPreferences(
    selectedTag: String?,
    onCleared: () -> Unit = {},
  ): LibraryPreferences =
    mockk<LibraryPreferences>(relaxed = true) {
      every { selectedTagFlow } returns kotlinx.coroutines.flow.MutableStateFlow(selectedTag)
      every { getSelectedTag() } returns selectedTag
      every { saveSelectedTag(null) } answers {
        onCleared()
        Unit
      }
    }
}
