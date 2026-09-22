package org.grakovne.lissen.channel.audiobookshelf.library.converter

import org.grakovne.lissen.channel.audiobookshelf.common.model.MediaProgressResponse
import org.grakovne.lissen.channel.audiobookshelf.library.model.LibraryAuthorItem
import org.grakovne.lissen.channel.audiobookshelf.library.model.LibraryItem
import org.grakovne.lissen.channel.audiobookshelf.library.model.LibrarySeriesItem
import org.grakovne.lissen.domain.CatalogAuthor
import org.grakovne.lissen.domain.CatalogBook
import org.grakovne.lissen.domain.CatalogSeries
import org.grakovne.lissen.domain.LibraryCatalog
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class LibraryCatalogConverter
  @Inject
  constructor() {
    fun apply(
      libraryId: String,
      items: List<LibraryItem>,
      series: List<LibrarySeriesItem>,
      authors: List<LibraryAuthorItem>,
      progress: List<MediaProgressResponse>,
      fetchedAt: Long,
    ): LibraryCatalog {
      val books = items.mapNotNull { it.toCatalogBook() }
      val bookIds = books.mapTo(HashSet()) { it.id }

      return LibraryCatalog(
        libraryId = libraryId,
        books = books,
        series =
          series.map { item ->
            CatalogSeries(
              id = item.id,
              name = item.name,
              nameSort = item.nameIgnorePrefix ?: item.name,
              bookIds = item.books.map { it.id }.filter { it in bookIds },
            )
          },
        authors = resolveAuthors(authors, books),
        finishedBookIds =
          progress
            .filter { it.isFinished && it.episodeId == null && it.libraryItemId in bookIds }
            .mapTo(HashSet()) { it.libraryItemId },
        fetchedAt = fetchedAt,
      )
    }

    /**
     * The minified item list carries only ABS's joined `authorName` ("A, B"), not author ids, so
     * books are attached to authors by exact name match against the comma-delimited string.
     * Matching the full padded name (rather than splitting on commas) keeps names that themselves
     * contain a comma, such as "Martin Luther King, Jr.", intact.
     */
    private fun resolveAuthors(
      authors: List<LibraryAuthorItem>,
      books: List<CatalogBook>,
    ): List<CatalogAuthor> {
      val padded = books.map { book -> book.id to book.author?.let { ", $it, " } }

      return authors.map { author ->
        val needle = ", ${author.name}, "
        CatalogAuthor(
          id = author.id,
          name = author.name,
          nameSort = author.lastFirst?.takeIf { it.isNotBlank() } ?: author.name,
          bookIds = padded.filter { (_, names) -> names?.contains(needle) == true }.map { it.first },
        )
      }
    }

    private fun LibraryItem.toCatalogBook(): CatalogBook? {
      val metadata = media.metadata
      val title = metadata.title ?: return null

      return CatalogBook(
        id = id,
        title = title,
        titleSort = metadata.titleIgnorePrefix ?: title,
        subtitle = metadata.subtitle,
        author = metadata.authorName,
        authorSort = metadata.authorNameLF ?: metadata.authorName,
        series = metadata.seriesName?.takeIf { it.isNotBlank() },
        narrator = metadata.narratorName?.takeIf { it.isNotBlank() },
        publishedYear =
          metadata.publishedYear
            ?.trim()
            ?.take(4)
            ?.toIntOrNull(),
        duration = media.duration ?: 0.0,
        addedAt = addedAt ?: 0L,
        updatedAt = mtimeMs ?: addedAt ?: 0L,
      )
    }
  }
