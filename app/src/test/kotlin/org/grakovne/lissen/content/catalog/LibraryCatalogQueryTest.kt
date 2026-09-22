package org.grakovne.lissen.content.catalog

import org.grakovne.lissen.common.LibraryGrouping
import org.grakovne.lissen.common.LibraryOrderingConfiguration
import org.grakovne.lissen.common.LibraryOrderingDirection
import org.grakovne.lissen.common.LibraryOrderingDirection.ASCENDING
import org.grakovne.lissen.common.LibraryOrderingDirection.DESCENDING
import org.grakovne.lissen.common.LibraryOrderingOption
import org.grakovne.lissen.domain.CatalogAuthor
import org.grakovne.lissen.domain.CatalogBook
import org.grakovne.lissen.domain.CatalogSeries
import org.grakovne.lissen.domain.LibraryCatalog
import org.grakovne.lissen.domain.LibraryEntry
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test

class LibraryCatalogQueryTest {
  // Dune series (d1, d2) by Herbert, a standalone by Herbert, a Le Guin standalone, and a Le Guin
  // Earthsea series (e1, e2). addedAt / year / duration are spread so each sort is distinguishable.
  private val books =
    listOf(
      book("d1", "Dune", "Frank Herbert", "Herbert, Frank", "Dune #1", added = 10, year = 1965, duration = 300.0),
      book("d2", "Dune Messiah", "Frank Herbert", "Herbert, Frank", "Dune #2", added = 50, year = 1969, duration = 100.0),
      book("h1", "The Dosadi Experiment", "Frank Herbert", "Herbert, Frank", null, added = 30, year = null, duration = 200.0),
      book("l1", "The Lathe of Heaven", "Ursula K. Le Guin", "Le Guin, Ursula K.", null, added = 40, year = 1971, duration = 150.0),
      book(
        "e1",
        "A Wizard of Earthsea",
        "Ursula K. Le Guin",
        "Le Guin, Ursula K.",
        "Earthsea #1",
        added = 20,
        year = 1968,
        duration = 250.0,
      ),
      book("e2", "The Tombs of Atuan", "Ursula K. Le Guin", "Le Guin, Ursula K.", "Earthsea #2", added = 60, year = 1970, duration = 220.0),
    )

  private val catalog =
    LibraryCatalog(
      libraryId = "lib",
      books = books,
      series =
        listOf(
          CatalogSeries("s-dune", "Dune", "Dune", listOf("d1", "d2")),
          CatalogSeries("s-earthsea", "Earthsea", "Earthsea", listOf("e1", "e2")),
        ),
      authors =
        listOf(
          CatalogAuthor("a-leguin", "Ursula K. Le Guin", "Le Guin, Ursula K.", listOf("l1", "e1", "e2")),
          CatalogAuthor("a-herbert", "Frank Herbert", "Herbert, Frank", listOf("d1", "d2", "h1")),
        ),
      finishedBookIds = setOf("d1"),
      fetchedAt = 0L,
    )

  private fun options(
    grouping: LibraryGrouping = LibraryGrouping.NONE,
    option: LibraryOrderingOption = LibraryOrderingOption.TITLE,
    direction: LibraryOrderingDirection = ASCENDING,
    hideCompleted: Boolean = false,
    foldedIds: Set<String> = emptySet(),
    prioritizedIds: Set<String> = emptySet(),
    authorThreshold: Int = 2,
  ) = LibraryCatalogQuery.Options(
    grouping = grouping,
    ordering = LibraryOrderingConfiguration(option, direction),
    hideCompleted = hideCompleted,
    foldedIds = foldedIds,
    prioritizedIds = prioritizedIds,
    authorThreshold = authorThreshold,
  )

  @Nested
  inner class Sorting {
    @Test
    fun `title sort uses the prefix-stripped title`() {
      assertEquals(listOf("h1", "d1", "d2", "l1", "e2", "e1"), ids(options()))
    }

    @Test
    fun `date added descending is recently added`() {
      assertEquals(
        listOf("e2", "d2", "l1", "h1", "e1", "d1"),
        ids(options(option = LibraryOrderingOption.CREATED_AT, direction = DESCENDING)),
      )
    }

    @Test
    fun `published year keeps books without a year last in both directions`() {
      assertEquals("h1", ids(options(option = LibraryOrderingOption.PUBLISHED_YEAR, direction = ASCENDING)).last())
      assertEquals(
        listOf("l1", "e2", "d2", "e1", "d1", "h1"),
        ids(options(option = LibraryOrderingOption.PUBLISHED_YEAR, direction = DESCENDING)),
      )
    }

    @Test
    fun `duration ascending is shortest first`() {
      assertEquals(
        listOf("d2", "l1", "h1", "e2", "e1", "d1"),
        ids(options(option = LibraryOrderingOption.DURATION)),
      )
    }

    @Test
    fun `author sort is by last name then series order`() {
      assertEquals(
        listOf("d1", "d2", "h1", "e1", "e2", "l1"),
        ids(options(option = LibraryOrderingOption.AUTHOR)),
      )
    }
  }

  @Nested
  inner class Filtering {
    @Test
    fun `folded books never appear`() {
      assertEquals(listOf("d1", "d2", "l1", "e2", "e1"), ids(options(foldedIds = setOf("h1"))))
    }

    @Test
    fun `hide completed drops finished books`() {
      assertEquals(listOf("h1", "d2", "l1", "e2", "e1"), ids(options(hideCompleted = true)))
    }

    @Test
    fun `downloaded first is a stable partition`() {
      assertEquals(
        listOf("h1", "e2", "d1", "d2", "l1", "e1"),
        LibraryCatalogQuery.entries(catalog, options(prioritizedIds = setOf("e2", "h1"))).map { it.key() },
      )
    }
  }

  @Nested
  inner class SeriesGrouping {
    @Test
    fun `series collapse into one row and sort by series name for title ordering`() {
      val entries = LibraryCatalogQuery.entries(catalog, options(grouping = LibraryGrouping.SERIES))

      assertEquals(listOf("h1", "series:s-dune", "series:s-earthsea", "l1"), entries.map { it.key() })
      val dune = entries[1] as LibraryEntry.SeriesEntry
      assertEquals(2, dune.bookCount)
      assertEquals(listOf("d1", "d2"), dune.coverItemIds)
      assertEquals("Frank Herbert", dune.author)
    }

    @Test
    fun `series rank by their newest book for recently added`() {
      val entries =
        LibraryCatalogQuery.entries(
          catalog,
          options(grouping = LibraryGrouping.SERIES, option = LibraryOrderingOption.CREATED_AT, direction = DESCENDING),
        )

      assertEquals(listOf("series:s-earthsea", "series:s-dune", "l1", "h1"), entries.map { it.key() })
    }

    @Test
    fun `a series with every book hidden disappears`() {
      val entries =
        LibraryCatalogQuery.entries(
          catalog,
          options(grouping = LibraryGrouping.SERIES, hideCompleted = true, foldedIds = setOf("d2")),
        )

      assertEquals(listOf("h1", "series:s-earthsea", "l1"), entries.map { it.key() })
    }

    @Test
    fun `series children keep reading order and honour folders`() {
      assertEquals(
        listOf("e2"),
        LibraryCatalogQuery.seriesBooks(catalog, "s-earthsea", options(foldedIds = setOf("e1")))?.map { it.id },
      )
    }
  }

  @Nested
  inner class AuthorGrouping {
    @Test
    fun `authors sort by last name`() {
      val entries = LibraryCatalogQuery.entries(catalog, options(grouping = LibraryGrouping.AUTHOR))

      assertEquals(listOf("author:a-herbert", "author:a-leguin"), entries.map { it.key() })
      assertEquals(3, (entries.first() as LibraryEntry.AuthorEntry).bookCount)
    }

    @Test
    fun `smart grouping flattens authors at or below the threshold in series order`() {
      val entries =
        LibraryCatalogQuery.entries(
          catalog,
          options(grouping = LibraryGrouping.AUTHOR_SMART, foldedIds = setOf("l1"), authorThreshold = 2),
        )

      assertEquals(listOf("author:a-herbert", "e1", "e2"), entries.map { it.key() })
    }

    @Test
    fun `books matching no author are kept as plain rows`() {
      val orphan = book("x1", "Anonymous Tales", null, null, null, added = 1, year = null, duration = 1.0)
      val entries =
        LibraryCatalogQuery.entries(
          catalog.copy(books = catalog.books + orphan),
          options(grouping = LibraryGrouping.AUTHOR),
        )

      assertEquals("x1", entries.last().key())
    }
  }

  @Nested
  inner class Search {
    @Test
    fun `matches every token across fields and ranks title hits first`() {
      val result = LibraryCatalogQuery.search(catalog, "earthsea", options())

      assertEquals(listOf("e1", "e2"), result.map { it.id })
    }

    @Test
    fun `finds finished books but not folded ones`() {
      val result = LibraryCatalogQuery.search(catalog, "herbert dune", options(hideCompleted = true, foldedIds = setOf("d2")))

      assertEquals(listOf("d1"), result.map { it.id })
    }
  }

  private fun ids(options: LibraryCatalogQuery.Options) = LibraryCatalogQuery.books(catalog, options).map { it.id }

  private fun LibraryEntry.key(): String =
    when (this) {
      is LibraryEntry.BookEntry -> book.id
      is LibraryEntry.SeriesEntry -> "series:$id"
      is LibraryEntry.AuthorEntry -> "author:$id"
      is LibraryEntry.FolderEntry -> "folder:$id"
    }

  private fun book(
    id: String,
    title: String,
    author: String?,
    authorSort: String?,
    series: String?,
    added: Long,
    year: Int?,
    duration: Double,
  ) = CatalogBook(
    id = id,
    title = title,
    titleSort = title.removePrefix("The ").removePrefix("A "),
    subtitle = null,
    author = author,
    authorSort = authorSort,
    series = series,
    narrator = null,
    publishedYear = year,
    duration = duration,
    addedAt = added,
    updatedAt = added,
  )
}
