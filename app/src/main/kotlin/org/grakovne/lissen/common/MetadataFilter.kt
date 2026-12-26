package org.grakovne.lissen.common

import androidx.annotation.Keep
import com.squareup.moshi.JsonClass
import org.grakovne.lissen.domain.Book

/** The metadata tag groups the library can be filtered by. [propertyNames] are the query-box aliases. */
@Keep
enum class MetadataFilterGroup(
  val propertyNames: Set<String>,
  val defaultOperator: MetadataFilterOperator,
) {
  MOOD(setOf("mood"), MetadataFilterOperator.AND),
  GENRE(setOf("genre"), MetadataFilterOperator.OR),
  CONTENT_WARNING(setOf("cw", "contentwarning"), MetadataFilterOperator.OR),
  ;

  companion object {
    fun fromPropertyName(name: String): MetadataFilterGroup? {
      val normalized = name.lowercase().replace("_", "").replace("-", "")
      return entries.firstOrNull { group -> group.propertyNames.any { it.replace("_", "") == normalized } }
    }
  }
}

@Keep
enum class MetadataFilterOperator {
  AND,
  OR,
}

/** Normalizes a tag to the slug used for identity and query matching: lowercase, non-alphanumerics collapsed to "_". */
fun String.toTagSlug(): String = lowercase().replace(Regex("[^\\p{L}\\p{N}]+"), "_").trim('_')

/** The tags of a book that belong to [group]. */
fun Book.tagsOf(group: MetadataFilterGroup): List<String> =
  when (group) {
    MetadataFilterGroup.MOOD -> moods
    MetadataFilterGroup.GENRE -> genres
    MetadataFilterGroup.CONTENT_WARNING -> contentWarnings
  }

/** A slug (identity) plus the label shown on the chip, first seen wins. */
@Keep
@JsonClass(generateAdapter = true)
data class MetadataTagValue(
  val slug: String,
  val label: String,
)

@Keep
@JsonClass(generateAdapter = true)
data class MetadataGroupSelection(
  val group: MetadataFilterGroup,
  val values: Set<String> = emptySet(),
  val operator: MetadataFilterOperator,
) {
  /** AND = the book must have every selected tag of the group, OR = any of them. Empty selection passes everything. */
  fun matches(book: Book): Boolean {
    if (values.isEmpty()) return true
    val bookSlugs = book.tagsOf(group).mapTo(HashSet()) { it.toTagSlug() }
    val selectedSlugs = values.mapTo(HashSet()) { it.toTagSlug() }
    return when (operator) {
      MetadataFilterOperator.AND -> selectedSlugs.all { it in bookSlugs }
      MetadataFilterOperator.OR -> selectedSlugs.any { it in bookSlugs }
    }
  }
}

@Keep
@JsonClass(generateAdapter = true)
data class MetadataFilterState(
  val groups: List<MetadataGroupSelection> = MetadataFilterGroup.entries.map { MetadataGroupSelection(it, emptySet(), it.defaultOperator) },
  val groupsOperator: MetadataFilterOperator = MetadataFilterOperator.AND,
  val query: String = "",
) {
  fun selectionOf(group: MetadataFilterGroup): MetadataGroupSelection =
    groups.firstOrNull { it.group == group } ?: MetadataGroupSelection(group, emptySet(), group.defaultOperator)

  fun withSelection(
    group: MetadataFilterGroup,
    values: Set<String>,
  ): MetadataFilterState = copy(groups = groups.map { if (it.group == group) it.copy(values = values) else it })

  fun withGroupOperator(
    group: MetadataFilterGroup,
    operator: MetadataFilterOperator,
  ): MetadataFilterState = copy(groups = groups.map { if (it.group == group) it.copy(operator = operator) else it })

  fun isEmpty(): Boolean = groups.all { it.values.isEmpty() } && query.isBlank()

  /**
   * Chip groups combine with [groupsOperator]; the query (when it parses) is ANDed on top.
   * An unparsable query is ignored here so a stale invalid value never hides the whole library;
   * the UI refuses to persist invalid queries in the first place.
   */
  fun matches(book: Book): Boolean = compiledPredicate()(book)

  /** Parses the query once and returns the predicate used to filter a whole list of books. */
  fun compiledPredicate(): (Book) -> Boolean {
    val activeGroups = groups.filter { it.values.isNotEmpty() }

    val trimmedQuery = query.trim()
    val queryExpression =
      trimmedQuery.takeIf { it.isNotEmpty() }?.let { q ->
        when (val parsed = MetadataQueryParser.parse(q)) {
          is MetadataQueryParser.Valid -> parsed.expression
          is MetadataQueryParser.Invalid -> null
        }
      }

    return { book ->
      val chipsMatch =
        when {
          activeGroups.isEmpty() -> true
          groupsOperator == MetadataFilterOperator.AND -> activeGroups.all { it.matches(book) }
          else -> activeGroups.any { it.matches(book) }
        }

      chipsMatch && (queryExpression?.evaluate(book) ?: true)
    }
  }

  companion object {
    /** Union of the tag values of [books] per group, as slug/label pairs sorted by label. */
    fun availableValues(books: List<Book>): Map<MetadataFilterGroup, List<MetadataTagValue>> {
      val union = mutableMapOf<MetadataFilterGroup, MutableMap<String, String>>()

      books.forEach { book ->
        MetadataFilterGroup.entries.forEach { group ->
          val slugs = union.getOrPut(group) { linkedMapOf() }
          book.tagsOf(group).forEach { tag -> slugs.putIfAbsent(tag.toTagSlug(), tag) }
        }
      }

      return union.mapValues { (_, slugs) -> slugs.map { MetadataTagValue(it.key, it.value) }.sortedBy { it.label.lowercase() } }
    }
  }
}
