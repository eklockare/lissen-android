package org.grakovne.lissen.content.catalog

import org.grakovne.lissen.common.LibraryGrouping
import org.grakovne.lissen.common.LibraryOrderingConfiguration
import org.grakovne.lissen.common.LibraryOrderingDirection
import org.grakovne.lissen.common.LibraryOrderingOption
import org.grakovne.lissen.common.mergeAuthorNames
import org.grakovne.lissen.common.seriesName
import org.grakovne.lissen.common.seriesSequence
import org.grakovne.lissen.domain.Book
import org.grakovne.lissen.domain.CatalogBook
import org.grakovne.lissen.domain.LibraryCatalog
import org.grakovne.lissen.domain.LibraryEntry

/**
 * Everything the All Audiobooks tab shows while online, computed in memory from a [LibraryCatalog].
 *
 * Rules shared by every function:
 * - Foldered books never appear (folders are exclusive in All Audiobooks).
 * - With hide-completed on, finished books are removed everywhere except search, and a group whose
 *   books are all finished disappears.
 * - Downloaded-first is a stable partition applied after sorting: rows (or groups) containing a
 *   downloaded book lead, and the chosen order is preserved within each half.
 */
object LibraryCatalogQuery {
  data class Options(
    val grouping: LibraryGrouping,
    val ordering: LibraryOrderingConfiguration,
    val hideCompleted: Boolean,
    val foldedIds: Set<String>,
    /** Empty when downloaded-first is off. */
    val prioritizedIds: Set<String>,
    val authorThreshold: Int,
  )

  fun entries(
    catalog: LibraryCatalog,
    options: Options,
  ): List<LibraryEntry> {
    val visible = visibleBooks(catalog, options)

    return when (options.grouping) {
      LibraryGrouping.NONE -> bookRows(visible.values, options)
      LibraryGrouping.SERIES -> seriesRows(catalog, visible, options)
      LibraryGrouping.AUTHOR -> authorRows(catalog, visible, options, flattenAtOrBelow = 0)
      LibraryGrouping.AUTHOR_SMART -> authorRows(catalog, visible, options, flattenAtOrBelow = options.authorThreshold)
    }
  }

  /** Flat, sorted books — the ungrouped view, also used by Android Auto. */
  fun books(
    catalog: LibraryCatalog,
    options: Options,
  ): List<Book> =
    visibleBooks(catalog, options)
      .values
      .sortedWith(bookComparator(options.ordering))
      .map { it.toBook() }

  fun seriesBooks(
    catalog: LibraryCatalog,
    seriesId: String,
    options: Options,
  ): List<Book>? {
    val series = catalog.series.find { it.id == seriesId } ?: return null
    val visible = visibleBooks(catalog, options)

    return series.bookIds
      .mapNotNull { visible[it] }
      .map { it.toBook() }
      .prioritize(options.prioritizedIds)
  }

  fun authorBooks(
    catalog: LibraryCatalog,
    authorId: String,
    options: Options,
  ): List<Book>? {
    val author = catalog.authors.find { it.id == authorId } ?: return null
    val visible = visibleBooks(catalog, options)

    return author.bookIds
      .mapNotNull { visible[it] }
      .sortedWith(seriesThenPosition)
      .map { it.toBook() }
      .prioritize(options.prioritizedIds)
  }

  /**
   * Every whitespace-separated token must appear in the title, subtitle, author, narrator, or series.
   * Title hits rank ahead of hits that only match other fields. Finished books stay findable.
   */
  fun search(
    catalog: LibraryCatalog,
    query: String,
    options: Options,
  ): List<Book> {
    val tokens =
      query
        .trim()
        .lowercase()
        .split(Regex("\\s+"))
        .filter { it.isNotEmpty() }
    if (tokens.isEmpty()) return emptyList()

    val comparator = bookComparator(options.ordering)
    val matches =
      catalog.books
        .filterNot { it.id in options.foldedIds }
        .filter { book ->
          val haystack = listOfNotNull(book.title, book.subtitle, book.author, book.narrator, book.series).joinToString("\n").lowercase()
          tokens.all { it in haystack }
        }

    val (titleHits, otherHits) = matches.partition { book -> tokens.all { it in book.title.lowercase() } }
    return (titleHits.sortedWith(comparator) + otherHits.sortedWith(comparator)).map { it.toBook() }
  }

  private fun visibleBooks(
    catalog: LibraryCatalog,
    options: Options,
  ): Map<String, CatalogBook> =
    catalog.books
      .asSequence()
      .filterNot { it.id in options.foldedIds }
      .filterNot { options.hideCompleted && it.id in catalog.finishedBookIds }
      .associateByTo(LinkedHashMap()) { it.id }

  private fun bookRows(
    books: Collection<CatalogBook>,
    options: Options,
  ): List<LibraryEntry> =
    books
      .sortedWith(bookComparator(options.ordering))
      .map { Row(LibraryEntry.BookEntry(it.toBook()), listOf(it.id)) }
      .prioritize(options.prioritizedIds)

  /**
   * ABS "collapse series" semantics: every book that belongs to a series is replaced by one row per
   * series. A series row sorts by its name for title ordering, otherwise by whichever of its books
   * sorts first (e.g. its newest book for "date added, descending").
   */
  private fun seriesRows(
    catalog: LibraryCatalog,
    visible: Map<String, CatalogBook>,
    options: Options,
  ): List<LibraryEntry> {
    val comparator = bookComparator(options.ordering)
    val inSeries = HashSet<String>()

    val seriesRows =
      catalog.series.mapNotNull { series ->
        val members = series.bookIds.mapNotNull { visible[it] }
        if (members.isEmpty()) return@mapNotNull null
        members.forEach { inSeries += it.id }

        val lead = members.minWith(comparator)
        val sortKey =
          when (options.ordering.option) {
            LibraryOrderingOption.TITLE -> lead.copy(titleSort = series.nameSort)
            else -> lead
          }

        SortedRow(
          entry =
            LibraryEntry.SeriesEntry(
              id = series.id,
              title = series.name,
              author = mergeAuthorNames(members.map { it.author }),
              bookCount = members.size,
              coverItemIds = members.take(MAX_COVER_ITEMS).map { it.id },
            ),
          bookIds = members.map { it.id },
          sortKey = sortKey,
        )
      }

    val standaloneRows =
      visible.values
        .filterNot { it.id in inSeries }
        .map { SortedRow(LibraryEntry.BookEntry(it.toBook()), listOf(it.id), it) }

    return (seriesRows + standaloneRows)
      .sortedWith(compareBy(comparator) { it.sortKey })
      .map { Row(it.entry, it.bookIds) }
      .prioritize(options.prioritizedIds)
  }

  /**
   * Authors sort by last name. Authors with at most [flattenAtOrBelow] visible books are expanded
   * inline as book rows (series order); a book is flattened only once even if it has several small
   * authors. Books that match no ABS author (missing or unparseable author string) are appended as
   * plain rows so they are never lost.
   */
  private fun authorRows(
    catalog: LibraryCatalog,
    visible: Map<String, CatalogBook>,
    options: Options,
    flattenAtOrBelow: Int,
  ): List<LibraryEntry> {
    val attributed = HashSet<String>()
    val flattened = HashSet<String>()

    val rows =
      catalog.authors
        .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.nameSort })
        .flatMap { author ->
          val members = author.bookIds.mapNotNull { visible[it] }
          members.forEach { attributed += it.id }

          when {
            members.isEmpty() -> {
              emptyList()
            }

            members.size <= flattenAtOrBelow -> {
              members
                .sortedWith(seriesThenPosition)
                .filter { flattened.add(it.id) }
                .map { Row(LibraryEntry.BookEntry(it.toBook()), listOf(it.id)) }
            }

            else -> {
              listOf(Row(LibraryEntry.AuthorEntry(author.id, author.name, members.size), members.map { it.id }))
            }
          }
        }

    val unattributed =
      visible.values
        .filterNot { it.id in attributed }
        .sortedWith(bookComparator(LibraryOrderingConfiguration.default))
        .map { Row(LibraryEntry.BookEntry(it.toBook()), listOf(it.id)) }

    return (rows + unattributed).prioritize(options.prioritizedIds)
  }

  internal fun bookComparator(ordering: LibraryOrderingConfiguration): Comparator<CatalogBook> {
    val descending = ordering.direction == LibraryOrderingDirection.DESCENDING
    val text = String.CASE_INSENSITIVE_ORDER

    val primary: Comparator<CatalogBook> =
      when (ordering.option) {
        LibraryOrderingOption.TITLE -> compareBy(text) { it.titleSort }
        LibraryOrderingOption.AUTHOR -> compareBy(nullsLast(text)) { it.authorSort }
        LibraryOrderingOption.CREATED_AT -> compareBy { it.addedAt }
        LibraryOrderingOption.PUBLISHED_YEAR -> compareBy { it.publishedYear }
        LibraryOrderingOption.DURATION -> compareBy { it.duration }
        LibraryOrderingOption.UPDATED_AT -> compareBy { it.updatedAt }
      }

    val directed = if (descending) primary.reversed() else primary

    // Missing values (no author, no year) always sink to the bottom regardless of direction.
    val missingLast: Comparator<CatalogBook> =
      when (ordering.option) {
        LibraryOrderingOption.AUTHOR -> compareBy { it.authorSort == null }
        LibraryOrderingOption.PUBLISHED_YEAR -> compareBy { it.publishedYear == null }
        else -> Comparator { _, _ -> 0 }
      }

    // Within one author, books read in series order whichever way the authors themselves run.
    val withinAuthor: Comparator<CatalogBook> =
      when (ordering.option) {
        LibraryOrderingOption.AUTHOR -> seriesThenPosition
        else -> Comparator { _, _ -> 0 }
      }

    return missingLast
      .then(directed)
      .then(withinAuthor)
      .thenBy(text) { it.titleSort }
      .thenBy { it.id }
  }

  private val seriesThenPosition: Comparator<CatalogBook> =
    compareBy<CatalogBook, String?>(nullsLast(String.CASE_INSENSITIVE_ORDER)) { it.toBook().seriesName() }
      .thenBy(nullsLast()) { it.toBook().seriesSequence()?.toDoubleOrNull() }
      .thenBy(String.CASE_INSENSITIVE_ORDER) { it.titleSort }

  private data class Row(
    val entry: LibraryEntry,
    val bookIds: List<String>,
  )

  private data class SortedRow(
    val entry: LibraryEntry,
    val bookIds: List<String>,
    val sortKey: CatalogBook,
  )

  private fun List<Row>.prioritize(prioritizedIds: Set<String>): List<LibraryEntry> {
    if (prioritizedIds.isEmpty()) return map { it.entry }
    val (lead, rest) = partition { row -> row.bookIds.any { it in prioritizedIds } }
    return (lead + rest).map { it.entry }
  }

  @JvmName("prioritizeBooks")
  private fun List<Book>.prioritize(prioritizedIds: Set<String>): List<Book> {
    if (prioritizedIds.isEmpty()) return this
    val (lead, rest) = partition { it.id in prioritizedIds }
    return lead + rest
  }

  private const val MAX_COVER_ITEMS = 4
}
