package org.grakovne.lissen.viewmodel

import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.grakovne.lissen.channel.common.OperationError
import org.grakovne.lissen.channel.common.OperationResult
import org.grakovne.lissen.content.LissenMediaProvider
import org.grakovne.lissen.content.catalog.LibraryCatalogRepository
import org.grakovne.lissen.content.folder.FolderRepository
import org.grakovne.lissen.domain.Book
import org.grakovne.lissen.domain.Library
import org.grakovne.lissen.domain.LibraryEntry
import org.grakovne.lissen.domain.LibraryType
import org.grakovne.lissen.domain.RecentBook
import org.grakovne.lissen.persistence.preferences.LissenSharedPreferences
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class LibraryViewModelTest {
  private val testDispatcher = UnconfinedTestDispatcher()
  private val preferences = mockk<LissenSharedPreferences>(relaxed = true)
  private val mediaChannel = mockk<LissenMediaProvider>(relaxed = true)
  private val folderRepository = mockk<FolderRepository>(relaxed = true)
  private val catalogRepository = mockk<LibraryCatalogRepository>(relaxed = true)
  private lateinit var viewModel: LibraryViewModel

  @BeforeEach
  fun setup() {
    Dispatchers.setMain(testDispatcher)
    every { catalogRepository.changes } returns MutableSharedFlow()
    viewModel = LibraryViewModel(mediaChannel, preferences, folderRepository, catalogRepository)
    viewModel.dispatcher = testDispatcher
  }

  @AfterEach
  fun teardown() {
    Dispatchers.resetMain()
  }

  @Nested
  inner class SearchState {
    @Test
    fun `requestSearch sets searchRequested to true`() {
      viewModel.requestSearch()
      assertTrue(viewModel.searchRequested.value == true)
    }

    @Test
    fun `dismissSearch sets searchRequested to false`() {
      viewModel.requestSearch()
      viewModel.dismissSearch()
      assertFalse(viewModel.searchRequested.value == true)
    }

    @Test
    fun `searchRequested is initially false`() {
      assertFalse(viewModel.searchRequested.value == true)
    }

    @Test
    fun `searchToken is initially empty`() {
      assertEquals("", viewModel.searchToken.value)
    }

    @Test
    fun `applyLinkedSearch enables search and sets token`() {
      viewModel.applyLinkedSearch("The Stormlight Archive")

      assertTrue(viewModel.searchRequested.value == true)
      assertEquals("The Stormlight Archive", viewModel.searchToken.value)
    }

    @Test
    fun `dismissSearch clears token applied by linked search`() {
      viewModel.applyLinkedSearch("Mistborn")
      viewModel.dismissSearch()

      assertFalse(viewModel.searchRequested.value == true)
      assertEquals("", viewModel.searchToken.value)
    }
  }

  @Nested
  inner class PreferredLibrary {
    @Test
    fun `fetchPreferredLibraryType returns UNKNOWN when no library set`() {
      every { preferences.getPreferredLibrary() } returns null
      assertEquals(LibraryType.UNKNOWN, viewModel.fetchPreferredLibraryType())
    }

    @Test
    fun `fetchPreferredLibraryType returns library type when library exists`() {
      val library = Library(id = "lib-1", title = "Podcasts", type = LibraryType.PODCAST)
      every { preferences.getPreferredLibrary() } returns library
      assertEquals(LibraryType.PODCAST, viewModel.fetchPreferredLibraryType())
    }
  }

  @Nested
  inner class RecentListening {
    @Test
    fun `fetchRecentListening does nothing when no preferred library`() {
      every { preferences.getPreferredLibrary() } returns null

      viewModel.fetchRecentListening()

      assertFalse(viewModel.recentBookUpdating.value == true)
    }

    @Test
    fun `fetchRecentListening updates recentBooks on success`() {
      val library = Library(id = "lib-1", title = "Books", type = LibraryType.LIBRARY)
      every { preferences.getPreferredLibrary() } returns library

      val books =
        listOf(
          RecentBook(
            id = "book-1",
            title = "Book One",
            subtitle = null,
            author = "Author",
            listenedPercentage = 50,
            listenedLastUpdate = null,
          ),
        )
      coEvery { mediaChannel.fetchRecentListenedBooks("lib-1") } returns
        OperationResult.Success(books)

      viewModel.fetchRecentListening()

      assertEquals(books, viewModel.recentBooks.value)
      assertFalse(viewModel.recentBookUpdating.value == true)
    }

    @Test
    fun `fetchRecentListening stops updating on failure`() {
      val library = Library(id = "lib-1", title = "Books", type = LibraryType.LIBRARY)
      every { preferences.getPreferredLibrary() } returns library
      coEvery { mediaChannel.fetchRecentListenedBooks("lib-1") } returns
        OperationResult.Error(OperationError.NetworkError)

      viewModel.fetchRecentListening()

      assertFalse(viewModel.recentBookUpdating.value == true)
    }

    @Test
    fun `refreshRecentListening triggers fetch`() {
      val library = Library(id = "lib-2", title = "Books", type = LibraryType.LIBRARY)
      every { preferences.getPreferredLibrary() } returns library
      coEvery { mediaChannel.fetchRecentListenedBooks("lib-2") } returns
        OperationResult.Success(emptyList())

      viewModel.refreshRecentListening()

      assertNotNull(viewModel.recentBooks.value)
    }
  }

  @Nested
  inner class SeriesExpansion {
    private val library = Library(id = "lib-1", title = "Books", type = LibraryType.LIBRARY)

    private fun series(id: String = "ser-1") =
      LibraryEntry.SeriesEntry(
        id = id,
        title = "Dune",
        author = "Frank Herbert",
        bookCount = 3,
        coverItemIds = listOf("b1", "b2", "b3"),
      )

    private fun author(id: String = "aut-1") = LibraryEntry.AuthorEntry(id = id, name = "Frank Herbert", bookCount = 6)

    private fun book(id: String) = Book(id = id, subtitle = null, series = "Dune", title = "Title $id", author = "Frank Herbert")

    private fun seqBook(sequence: String) =
      Book(id = sequence, subtitle = null, series = "Dune #$sequence", title = "Title $sequence", author = "Frank Herbert")

    @Test
    fun `series books are exposed sorted by ascending series index`() {
      every { preferences.getPreferredLibrary() } returns library
      coEvery { mediaChannel.fetchSeriesItems("lib-1", "ser-1") } returns
        OperationResult.Success(listOf(seqBook("22"), seqBook("2"), seqBook("1")))

      viewModel.toggleGroup(series())

      assertEquals(listOf("1", "2", "22"), viewModel.groupBooks.value["ser-1"]?.map { it.id })
    }

    @Test
    fun `downloaded first preserves provider partitioned series order`() {
      every { preferences.getPreferredLibrary() } returns library
      every { preferences.getDownloadedFirst() } returns true
      every { preferences.isForceCache() } returns false
      coEvery { mediaChannel.fetchSeriesItems("lib-1", "ser-1") } returns
        OperationResult.Success(listOf(seqBook("22"), seqBook("1"), seqBook("2")))

      viewModel.toggleGroup(series())

      assertEquals(listOf("22", "1", "2"), viewModel.groupBooks.value["ser-1"]?.map { it.id })
    }

    @Test
    fun `toggleGroup expands an author and loads via fetchAuthorBooks`() {
      every { preferences.getPreferredLibrary() } returns library
      coEvery { mediaChannel.fetchAuthorBooks("lib-1", "aut-1") } returns
        OperationResult.Success(listOf(book("b1")))

      viewModel.toggleGroup(author())

      assertTrue("aut-1" in viewModel.expandedGroups.value)
      assertEquals(listOf("b1"), viewModel.groupBooks.value["aut-1"]?.map { it.id })
      coVerify(exactly = 1) { mediaChannel.fetchAuthorBooks("lib-1", "aut-1") }
    }

    @Test
    fun `toggleGroup expands and loads the series books`() {
      every { preferences.getPreferredLibrary() } returns library
      coEvery { mediaChannel.fetchSeriesItems("lib-1", "ser-1") } returns
        OperationResult.Success(listOf(book("b1"), book("b2")))

      viewModel.toggleGroup(series())

      assertTrue("ser-1" in viewModel.expandedGroups.value)
      assertEquals(listOf("b1", "b2"), viewModel.groupBooks.value["ser-1"]?.map { it.id })
      assertTrue(viewModel.groupLoading.value.isEmpty())
    }

    @Test
    fun `toggleGroup collapses on the second call`() {
      every { preferences.getPreferredLibrary() } returns library
      coEvery { mediaChannel.fetchSeriesItems("lib-1", "ser-1") } returns
        OperationResult.Success(listOf(book("b1")))

      viewModel.toggleGroup(series())
      viewModel.toggleGroup(series())

      assertFalse("ser-1" in viewModel.expandedGroups.value)
    }

    @Test
    fun `re-expanding a series reuses cached books without refetching`() {
      every { preferences.getPreferredLibrary() } returns library
      coEvery { mediaChannel.fetchSeriesItems("lib-1", "ser-1") } returns
        OperationResult.Success(listOf(book("b1")))

      viewModel.toggleGroup(series())
      viewModel.toggleGroup(series())
      viewModel.toggleGroup(series())

      assertTrue("ser-1" in viewModel.expandedGroups.value)
      coVerify(exactly = 1) { mediaChannel.fetchSeriesItems("lib-1", "ser-1") }
    }

    @Test
    fun `toggleGroup does not fetch when no preferred library`() {
      every { preferences.getPreferredLibrary() } returns null

      viewModel.toggleGroup(series())

      coVerify(exactly = 0) { mediaChannel.fetchSeriesItems(any(), any()) }
    }

    @Test
    fun `prefetchGroup loads books into cache without expanding the row`() {
      every { preferences.getPreferredLibrary() } returns library
      coEvery { mediaChannel.fetchSeriesItems("lib-1", "ser-1") } returns
        OperationResult.Success(listOf(book("b1"), book("b2")))

      viewModel.prefetchGroup(series())

      assertEquals(listOf("b1", "b2"), viewModel.groupBooks.value["ser-1"]?.map { it.id })
      assertFalse("ser-1" in viewModel.expandedGroups.value)
    }

    @Test
    fun `expanding a prefetched series does not trigger a second fetch`() {
      every { preferences.getPreferredLibrary() } returns library
      coEvery { mediaChannel.fetchSeriesItems("lib-1", "ser-1") } returns
        OperationResult.Success(listOf(book("b1")))

      viewModel.prefetchGroup(series())
      viewModel.toggleGroup(series())

      assertTrue("ser-1" in viewModel.expandedGroups.value)
      coVerify(exactly = 1) { mediaChannel.fetchSeriesItems("lib-1", "ser-1") }
    }

    @Test
    fun `prefetchGroup does not fetch when no preferred library`() {
      every { preferences.getPreferredLibrary() } returns null

      viewModel.prefetchGroup(series())

      coVerify(exactly = 0) { mediaChannel.fetchSeriesItems(any(), any()) }
    }

    @Test
    fun `resetGroupExpansion clears expansion state`() {
      every { preferences.getPreferredLibrary() } returns library
      coEvery { mediaChannel.fetchSeriesItems("lib-1", "ser-1") } returns
        OperationResult.Success(listOf(book("b1")))

      viewModel.toggleGroup(series())
      viewModel.resetGroupExpansion()

      assertTrue(viewModel.expandedGroups.value.isEmpty())
      assertTrue(viewModel.groupBooks.value.isEmpty())
      assertTrue(viewModel.groupLoading.value.isEmpty())
    }
  }

  @Nested
  inner class Search {
    @Test
    fun `updateSearch emits the new token`() {
      viewModel.updateSearch("dune")

      assertEquals("dune", viewModel.searchToken.value)
    }
  }

  @Nested
  inner class Selection {
    private fun book(id: String) = Book(id = id, subtitle = null, series = null, title = "Title $id", author = "Author")

    @Test
    fun `markSelectionFinished marks every selected book finished and then clears the selection`() {
      coEvery { mediaChannel.markAsListened(any(), true) } returns OperationResult.Success(Unit)

      viewModel.toggleSelection(book("b1"))
      viewModel.toggleSelection(book("b2"))

      viewModel.markSelectionFinished()
      viewModel.markSelectionFinished()

      coVerify(exactly = 1) { mediaChannel.markAsListened("b1", true) }
      coVerify(exactly = 1) { mediaChannel.markAsListened("b2", true) }
    }

    @Test
    fun `markSelectionFinished emits the count of books that failed`() =
      runTest {
        coEvery { mediaChannel.markAsListened("b1", true) } returns OperationResult.Success(Unit)
        coEvery { mediaChannel.markAsListened("b2", true) } returns OperationResult.Error(OperationError.NetworkError)

        val received = mutableListOf<Int>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
          viewModel.markFinishedFailures.collect { received.add(it) }
        }

        viewModel.toggleSelection(book("b1"))
        viewModel.toggleSelection(book("b2"))
        viewModel.markSelectionFinished()

        assertEquals(listOf(1), received)
      }

    @Test
    fun `markSelectionFinished is a no-op with an empty selection`() {
      viewModel.markSelectionFinished()

      coVerify(exactly = 0) { mediaChannel.markAsListened(any(), any()) }
    }

    @Test
    fun `addSelectionToFolder adds every selected book and then clears the selection`() {
      val b1 = book("b1")
      val b2 = book("b2")
      viewModel.toggleSelection(b1)
      viewModel.toggleSelection(b2)

      viewModel.addSelectionToFolder("folder-1")
      viewModel.addSelectionToFolder("folder-1")

      coVerify(exactly = 1) { folderRepository.addBooks("folder-1", listOf(b1, b2)) }
    }

    @Test
    fun `addSelectionToFolder is a no-op with an empty selection`() {
      viewModel.addSelectionToFolder("folder-1")

      coVerify(exactly = 0) { folderRepository.addBooks(any(), any()) }
    }
  }

  @Nested
  inner class Refresh {
    @Test
    fun `refreshLibrary does not throw when no search is active`() {
      viewModel.refreshLibrary()
    }

    @Test
    fun `refreshLibrary does not throw while search is active`() {
      viewModel.requestSearch()

      viewModel.refreshLibrary()
    }
  }
}
