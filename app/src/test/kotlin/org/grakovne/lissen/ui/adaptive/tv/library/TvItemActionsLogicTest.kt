package org.grakovne.lissen.ui.adaptive.tv.library

import org.grakovne.lissen.domain.BookAuthor
import org.grakovne.lissen.domain.BookSeries
import org.grakovne.lissen.domain.DetailedItem
import org.grakovne.lissen.domain.LibraryEntry
import org.grakovne.lissen.ui.adaptive.tv.player.TvPendingStart
import org.grakovne.lissen.ui.adaptive.tv.player.formatTvStartTime
import org.grakovne.lissen.ui.adaptive.tv.player.parseTvStartTime
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test

class TvItemActionsLogicTest {
  @Nested
  inner class StartTime {
    @Test
    fun `reads hours and minutes`() {
      assertEquals(5400.0, parseTvStartTime("1:30"))
      assertEquals(5400.0, parseTvStartTime("1.30"))
      assertEquals(5400.0, parseTvStartTime(" 1 30 "))
    }

    @Test
    fun `reads hours, minutes and seconds`() {
      assertEquals(3725.0, parseTvStartTime("1:02:05"))
    }

    @Test
    fun `a single number is minutes`() {
      assertEquals(2700.0, parseTvStartTime("45"))
    }

    @Test
    fun `rejects text that is not a time`() {
      assertNull(parseTvStartTime(""))
      assertNull(parseTvStartTime("abc"))
      assertNull(parseTvStartTime("1:75"))
      assertNull(parseTvStartTime("1:2:3:4"))
      assertNull(parseTvStartTime("-5"))
    }

    @Test
    fun `formats as h mm and reads it back`() {
      assertEquals("1:30", formatTvStartTime(5430.0))
      assertEquals("0:00", formatTvStartTime(-3.0))
      assertEquals(5400.0, parseTvStartTime(formatTvStartTime(5430.0)))
    }
  }

  @Nested
  inner class PendingStart {
    @Test
    fun `is taken once, for the same item only`() {
      TvPendingStart.set("a", 42.0)
      assertNull(TvPendingStart.take("b"))
      assertEquals(42.0, TvPendingStart.take("a"))
      assertNull(TvPendingStart.take("a"))
    }

    @Test
    fun `an old position is dropped`() {
      TvPendingStart.set("a", 42.0, now = 0L)
      assertNull(TvPendingStart.take("a", now = 120_001L))
      assertNull(TvPendingStart.take("a", now = 0L))
    }

    @Test
    fun `a position within two minutes is used`() {
      TvPendingStart.set("a", 42.0, now = 0L)
      assertEquals(42.0, TvPendingStart.take("a", now = 120_000L))
    }
  }

  @Nested
  inner class ShelfState {
    @Test
    fun `fails only after a load that ended without books`() {
      assertEquals(false, tvShelfFailed(loaded = false, sawLoading = false, loading = false))
      assertEquals(false, tvShelfFailed(loaded = false, sawLoading = true, loading = true))
      assertEquals(true, tvShelfFailed(loaded = false, sawLoading = true, loading = false))
      assertEquals(false, tvShelfFailed(loaded = true, sawLoading = true, loading = false))
    }
  }

  @Nested
  inner class ProgressRows {
    private val progress = TvItemProgress(id = "p", currentTime = 10.0)

    @Test
    fun `podcasts get no progress rows`() {
      assertEquals(
        TvProgressRows(markFinished = false, reset = false, removeFromContinue = false),
        tvProgressRows(podcast = true, state = TvProgressState.Loaded(progress)),
      )
    }

    @Test
    fun `no rows while loading or without a server`() {
      val none = TvProgressRows(markFinished = false, reset = false, removeFromContinue = false)
      assertEquals(none, tvProgressRows(podcast = false, state = TvProgressState.Loading))
      assertEquals(none, tvProgressRows(podcast = false, state = TvProgressState.Unavailable))
    }

    @Test
    fun `a book without progress can only be marked finished`() {
      assertEquals(
        TvProgressRows(markFinished = true, reset = false, removeFromContinue = false),
        tvProgressRows(podcast = false, state = TvProgressState.Loaded(null)),
      )
    }

    @Test
    fun `a book in progress gets every row`() {
      assertEquals(
        TvProgressRows(markFinished = true, reset = true, removeFromContinue = true),
        tvProgressRows(podcast = false, state = TvProgressState.Loaded(progress)),
      )
    }

    @Test
    fun `a finished book can only be reset`() {
      assertEquals(
        TvProgressRows(markFinished = false, reset = true, removeFromContinue = false),
        tvProgressRows(podcast = false, state = TvProgressState.Loaded(progress.copy(isFinished = true))),
      )
    }

    @Test
    fun `a hidden book is not offered for hiding again`() {
      assertEquals(
        TvProgressRows(markFinished = true, reset = true, removeFromContinue = false),
        tvProgressRows(podcast = false, state = TvProgressState.Loaded(progress.copy(hideFromContinueListening = true))),
      )
    }
  }

  @Nested
  inner class ShelfEntry {
    private val item =
      DetailedItem(
        id = "b",
        title = "Title",
        subtitle = null,
        author = "Author",
        authors = listOf(BookAuthor("au", "Author")),
        narrator = "First Narrator, Second",
        publisher = null,
        series = listOf(BookSeries(serialNumber = "1", name = "No id"), BookSeries(serialNumber = "2", name = "Saga", id = "s")),
        year = null,
        abstract = null,
        files = emptyList(),
        chapters = emptyList(),
        progress = null,
        libraryId = "l",
        localProvided = false,
        createdAt = 0,
        updatedAt = 0,
      )

    @Test
    fun `series uses the first series with an id`() {
      val entry = TvActionsPage.SERIES.shelfEntry(item) as LibraryEntry.SeriesEntry
      assertEquals("s", entry.id)
      assertEquals("Saga", entry.title)
    }

    @Test
    fun `author uses the first author`() {
      assertEquals("au", (TvActionsPage.AUTHOR.shelfEntry(item) as LibraryEntry.AuthorEntry).id)
    }

    @Test
    fun `narrator uses the first name`() {
      assertEquals("First Narrator", (TvActionsPage.NARRATOR.shelfEntry(item) as LibraryEntry.NarratorEntry).name)
    }

    @Test
    fun `missing data gives no shelf`() {
      val bare = item.copy(series = emptyList(), authors = emptyList(), narrator = " ")
      assertNull(TvActionsPage.SERIES.shelfEntry(bare))
      assertNull(TvActionsPage.AUTHOR.shelfEntry(bare))
      assertNull(TvActionsPage.NARRATOR.shelfEntry(bare))
      assertNull(TvActionsPage.INFO.shelfEntry(item))
    }
  }

  @Nested
  inner class ApiUrl {
    @Test
    fun `joins the host and the path`() {
      assertEquals("https://abs.example.com/api/me/progress/x", tvApiUrl("https://abs.example.com", "api/me/progress/x"))
      assertEquals("https://abs.example.com/api/me/progress/x", tvApiUrl("https://abs.example.com/", "/api/me/progress/x"))
    }

    @Test
    fun `keeps a sub-path of the host`() {
      assertEquals("https://example.com/abs/api/me", tvApiUrl("https://example.com/abs", "api/me"))
    }

    @Test
    fun `rejects a host that is not a URL`() {
      assertNull(tvApiUrl("not a host", "api/me"))
    }
  }

  @Nested
  inner class LongPressRelease {
    @Test
    fun `held OK repeats are swallowed`() {
      assertEquals(TvSelectGuard.SWALLOW, tvSelectGuard(armed = false, selectKey = true, keyUp = false, repeatCount = 5))
    }

    @Test
    fun `the release is swallowed and arms the panel`() {
      assertEquals(TvSelectGuard.ARM_AND_SWALLOW, tvSelectGuard(armed = false, selectKey = true, keyUp = true, repeatCount = 0))
    }

    @Test
    fun `a fresh press arms and clicks`() {
      assertEquals(TvSelectGuard.ARM_AND_PASS, tvSelectGuard(armed = false, selectKey = true, keyUp = false, repeatCount = 0))
    }

    @Test
    fun `other keys and an armed panel pass`() {
      assertEquals(TvSelectGuard.PASS, tvSelectGuard(armed = false, selectKey = false, keyUp = false, repeatCount = 3))
      assertEquals(TvSelectGuard.PASS, tvSelectGuard(armed = true, selectKey = true, keyUp = false, repeatCount = 3))
    }
  }
}
