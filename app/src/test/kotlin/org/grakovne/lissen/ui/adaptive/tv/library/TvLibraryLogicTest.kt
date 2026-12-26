package org.grakovne.lissen.ui.adaptive.tv.library

import org.grakovne.lissen.R
import org.grakovne.lissen.domain.Book
import org.grakovne.lissen.domain.LibraryEntry
import org.grakovne.lissen.domain.PlaylistItem
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test

class TvLibraryLogicTest {
  @Nested
  inner class BackAction {
    @Test
    fun `options panel closes first`() {
      assertEquals(
        TvLibraryBackAction.CLOSE_OPTIONS,
        tvLibraryBackAction(optionsVisible = true, searchRequested = true, linkedSearch = true),
      )
    }

    @Test
    fun `linked search goes back to the previous screen`() {
      assertEquals(TvLibraryBackAction.GO_BACK, tvLibraryBackAction(optionsVisible = false, searchRequested = true, linkedSearch = true))
    }

    @Test
    fun `own search is dismissed`() {
      assertEquals(
        TvLibraryBackAction.DISMISS_SEARCH,
        tvLibraryBackAction(optionsVisible = false, searchRequested = true, linkedSearch = false),
      )
    }

    @Test
    fun `root library moves the app to the background`() {
      assertEquals(
        TvLibraryBackAction.MOVE_TO_BACKGROUND,
        tvLibraryBackAction(optionsVisible = false, searchRequested = false, linkedSearch = false),
      )
    }
  }

  @Nested
  inner class EmptyMessage {
    @Test
    fun `search without text shows nothing`() {
      assertNull(
        tvLibraryEmptyMessage(
          searchRequested = true,
          searchBlank = true,
          forceCache = false,
          podcast = false,
          playlists = false,
          hasNetwork = true,
        ),
      )
    }

    @Test
    fun `search with text shows no results`() {
      assertEquals(
        R.string.tv_library_search_no_results,
        tvLibraryEmptyMessage(
          searchRequested = true,
          searchBlank = false,
          forceCache = true,
          podcast = true,
          playlists = false,
          hasNetwork = true,
        ),
      )
    }

    @Test
    fun `online library shows the empty library text`() {
      assertEquals(
        R.string.the_library_is_empty,
        tvLibraryEmptyMessage(
          searchRequested = false,
          searchBlank = true,
          forceCache = false,
          podcast = true,
          playlists = false,
          hasNetwork = true,
        ),
      )
    }

    @Test
    fun `offline podcasts show the saved podcasts text`() {
      assertEquals(
        R.string.the_offline_podcasts_is_empty,
        tvLibraryEmptyMessage(
          searchRequested = false,
          searchBlank = true,
          forceCache = true,
          podcast = true,
          playlists = false,
          hasNetwork = true,
        ),
      )
    }

    @Test
    fun `playlist grouping shows the no playlists text`() {
      assertEquals(
        R.string.no_playlists_yet,
        tvLibraryEmptyMessage(
          searchRequested = false,
          searchBlank = true,
          forceCache = false,
          podcast = false,
          playlists = true,
          hasNetwork = true,
        ),
      )
    }

    @Test
    fun `no network shows the no connection text`() {
      assertEquals(
        R.string.no_internet_connection,
        tvLibraryEmptyMessage(
          searchRequested = false,
          searchBlank = true,
          forceCache = false,
          podcast = false,
          playlists = true,
          hasNetwork = false,
        ),
      )
    }

    @Test
    fun `offline books show the saved books text`() {
      assertEquals(
        R.string.the_offline_library_is_empty,
        tvLibraryEmptyMessage(
          searchRequested = false,
          searchBlank = true,
          forceCache = true,
          podcast = false,
          playlists = false,
          hasNetwork = true,
        ),
      )
    }
  }

  @Nested
  inner class GroupKey {
    private val book = Book(id = "b", subtitle = null, series = null, title = "Title", author = null)

    @Test
    fun `a book is not a group`() {
      assertNull(LibraryEntry.BookEntry(book).groupKey())
    }

    @Test
    fun `every group uses its id`() {
      assertEquals("s", LibraryEntry.SeriesEntry("s", "Series", null, 1, emptyList()).groupKey())
      assertEquals("a", LibraryEntry.AuthorEntry("a", "Author", 1).groupKey())
      assertEquals("g", LibraryEntry.GenreEntry("g", "Genre", 1).groupKey())
      assertEquals("n", LibraryEntry.NarratorEntry("n", "Narrator", 1).groupKey())
      assertEquals("p", LibraryEntry.PlaylistEntry("p", "Playlist", listOf(PlaylistItem.BookItem(book))).groupKey())
    }
  }
}
