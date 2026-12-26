package org.grakovne.lissen.common

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class MetadataTagSearchTest {
  private val available =
    mapOf(
      MetadataFilterGroup.MOOD to listOf(MetadataTagValue("sad", "Sad"), MetadataTagValue("tense", "Tense")),
      MetadataFilterGroup.GENRE to listOf(MetadataTagValue("fiction", "Fiction"), MetadataTagValue("science_fiction", "Science Fiction")),
      MetadataFilterGroup.CONTENT_WARNING to listOf(MetadataTagValue("violence", "Violence")),
      MetadataFilterGroup.TAGS to listOf(MetadataTagValue("classic", "classic"), MetadataTagValue("favourite", "Favourite")),
    )

  @Test
  fun `blank query matches nothing`() {
    assertTrue(MetadataTagSearch.search("", available).isEmpty())
    assertTrue(MetadataTagSearch.search("   ", available).isEmpty())
  }

  @Test
  fun `matches across all categories at once`() {
    val results = MetadataTagSearch.search("i", available)

    assertEquals(
      listOf(MetadataTagValue("fiction", "Fiction"), MetadataTagValue("science_fiction", "Science Fiction")),
      results[MetadataFilterGroup.GENRE],
    )
    assertEquals(listOf(MetadataTagValue("violence", "Violence")), results[MetadataFilterGroup.CONTENT_WARNING])
    assertEquals(
      listOf(MetadataTagValue("classic", "classic"), MetadataTagValue("favourite", "Favourite")),
      results[MetadataFilterGroup.TAGS],
    )
    assertTrue(results[MetadataFilterGroup.MOOD].isNullOrEmpty())
  }

  @Test
  fun `matching is case-insensitive on slug and label`() {
    assertEquals(
      listOf(MetadataTagValue("fiction", "Fiction"), MetadataTagValue("science_fiction", "Science Fiction")),
      MetadataTagSearch.search("FICTION", available)[MetadataFilterGroup.GENRE],
    )
    assertEquals(
      listOf(MetadataTagValue("favourite", "Favourite")),
      MetadataTagSearch.search("FAVOURITE", available)[MetadataFilterGroup.TAGS],
    )
    assertEquals(listOf(MetadataTagValue("sad", "Sad")), MetadataTagSearch.search("SAD", available)[MetadataFilterGroup.MOOD])
  }

  @Test
  fun `query is slug-normalized before matching`() {
    // "science fiction" slugifies to science_fiction, matching the Science Fiction tag
    val results = MetadataTagSearch.search("Science Fiction", available)
    assertEquals(listOf(MetadataTagValue("science_fiction", "Science Fiction")), results[MetadataFilterGroup.GENRE])

    // substring of the slug works too
    assertEquals(
      listOf(MetadataTagValue("science_fiction", "Science Fiction")),
      MetadataTagSearch.search("science fict", available)[MetadataFilterGroup.GENRE],
    )
  }

  @Test
  fun `no matches yields an empty map`() {
    assertTrue(MetadataTagSearch.search("nonexistent", available).isEmpty())
  }

  @Test
  fun `punctuation-only query does not match everything`() {
    assertTrue(MetadataTagSearch.search("!!!", available).isEmpty())
  }

  @Test
  fun `tag search results map to the right filter group when applied`() {
    val results = MetadataTagSearch.search("classic", available)
    val group = results.entries.single().key

    val state = MetadataFilterState().withValueAdded(group, results[group]!!.single().slug)

    assertEquals(setOf("classic"), state.selectionOf(MetadataFilterGroup.TAGS).values)
  }
}
