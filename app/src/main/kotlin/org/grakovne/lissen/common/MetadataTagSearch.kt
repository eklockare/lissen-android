package org.grakovne.lissen.common

/**
 * Matches a free-text tag search against every tag category at once (genres, moods, content
 * warnings, plain ABS tags). Matching is case-insensitive and slug-normalized: the query is
 * slugified and matched as a substring of the tag slug, with the raw label as a fallback, so
 * "FICTION", "fiction" and "science fiction" (slug "science_fiction") all find their tags.
 */
object MetadataTagSearch {
  fun search(
    query: String,
    available: Map<MetadataFilterGroup, List<MetadataTagValue>>,
  ): Map<MetadataFilterGroup, List<MetadataTagValue>> {
    val trimmed = query.trim()
    if (trimmed.isEmpty()) return emptyMap()

    val querySlug = trimmed.toTagSlug()
    val queryLower = trimmed.lowercase()

    return available
      .mapValues { (_, values) ->
        values.filter { tag ->
          (querySlug.isNotEmpty() && tag.slug.contains(querySlug)) || tag.label.lowercase().contains(queryLower)
        }
      }.filterValues { it.isNotEmpty() }
  }
}
