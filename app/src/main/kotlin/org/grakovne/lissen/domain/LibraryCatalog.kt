package org.grakovne.lissen.domain

import androidx.annotation.Keep
import com.squareup.moshi.JsonClass

/**
 * A complete, locally held snapshot of one ABS library: every book plus the series and author
 * indexes needed to group them. All library browsing, sorting, grouping, and search while online
 * runs against this snapshot instead of paging through the server.
 */
@Keep
@JsonClass(generateAdapter = true)
data class LibraryCatalog(
  val libraryId: String,
  val books: List<CatalogBook>,
  val series: List<CatalogSeries>,
  val authors: List<CatalogAuthor>,
  val finishedBookIds: Set<String>,
  val fetchedAt: Long,
) {
  /** Content equality ignoring [fetchedAt], so an unchanged re-sync does not refresh the UI. */
  fun sameContentAs(other: LibraryCatalog?): Boolean =
    other != null &&
      libraryId == other.libraryId &&
      books == other.books &&
      series == other.series &&
      authors == other.authors &&
      finishedBookIds == other.finishedBookIds
}

@Keep
@JsonClass(generateAdapter = true)
data class CatalogBook(
  val id: String,
  val title: String,
  val titleSort: String,
  val subtitle: String?,
  val author: String?,
  val authorSort: String?,
  val series: String?,
  val narrator: String?,
  val publishedYear: Int?,
  val duration: Double,
  val addedAt: Long,
  val updatedAt: Long,
) {
  fun toBook(): Book =
    Book(
      id = id,
      subtitle = subtitle,
      series = series,
      title = title,
      author = author,
    )
}

/** [bookIds] are in series reading order, as ABS returns them. */
@Keep
@JsonClass(generateAdapter = true)
data class CatalogSeries(
  val id: String,
  val name: String,
  val nameSort: String,
  val bookIds: List<String>,
)

/** [bookIds] are resolved by matching the author's name against each book's joined author string. */
@Keep
@JsonClass(generateAdapter = true)
data class CatalogAuthor(
  val id: String,
  val name: String,
  val nameSort: String,
  val bookIds: List<String>,
)
