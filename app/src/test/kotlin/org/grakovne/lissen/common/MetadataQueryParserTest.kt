package org.grakovne.lissen.common

import org.grakovne.lissen.domain.Book
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class MetadataQueryParserTest {
  private val book =
    Book(
      id = "b1",
      subtitle = null,
      series = null,
      title = "Fake",
      author = null,
      moods = listOf("Sad", "Tense"),
      genres = listOf("Fiction", "Mystery"),
      contentWarnings = listOf("Violence"),
      tags = listOf("classic"),
    )

  private fun evaluate(query: String): Boolean? =
    when (val parsed = MetadataQueryParser.parse(query)) {
      is MetadataQueryParser.Valid -> parsed.expression?.evaluate(book)
      is MetadataQueryParser.Invalid -> null
    }

  private fun assertInvalid(query: String) {
    val parsed = MetadataQueryParser.parse(query)
    assertTrue(parsed is MetadataQueryParser.Invalid, "expected '$query' to be invalid, got $parsed")
  }

  @Test
  fun `blank query is valid and matches everything`() {
    val parsed = MetadataQueryParser.parse("   ")
    assertTrue(parsed is MetadataQueryParser.Valid)
    assertEquals(null, (parsed as MetadataQueryParser.Valid).expression)
  }

  @Test
  fun `single term matches case-insensitively against tag slugs`() {
    assertEquals(true, evaluate("mood=sad"))
    assertEquals(true, evaluate("MOOD=SAD"))
    assertEquals(true, evaluate("""mood=" Sad " """))
    assertEquals(false, evaluate("mood=happy"))
    assertEquals(true, evaluate("genre=mystery"))
    assertEquals(true, evaluate("cw=violence"))
    assertEquals(true, evaluate("contentwarning=violence"))
    assertEquals(true, evaluate("tag=classic"))
    assertEquals(true, evaluate("tags=classic"))
  }

  @Test
  fun `slugs normalize spaces and punctuation`() {
    val sciFiBook =
      Book(
        id = "b2",
        subtitle = null,
        series = null,
        title = "SciFi",
        author = null,
        genres = listOf("Science Fiction"),
      )

    val parsed = MetadataQueryParser.parse("genre=science_fiction")
    assertTrue(parsed is MetadataQueryParser.Valid)
    assertEquals(true, (parsed as MetadataQueryParser.Valid).expression!!.evaluate(sciFiBook))

    val quoted = MetadataQueryParser.parse("""genre="Science Fiction"""")
    assertTrue(quoted is MetadataQueryParser.Valid)
    assertEquals(true, (quoted as MetadataQueryParser.Valid).expression!!.evaluate(sciFiBook))
  }

  @Test
  fun `AND binds tighter than OR`() {
    // mood=sad AND mood=tense OR mood=happy  ==  (sad AND tense) OR happy  == true
    assertEquals(true, evaluate("mood=sad AND mood=tense OR mood=happy"))
    // mood=happy OR mood=sad AND mood=tense  ==  happy OR (sad AND tense)  == true
    assertEquals(true, evaluate("mood=happy OR mood=sad AND mood=tense"))
    // mood=sad AND mood=happy OR mood=tense  ==  (sad AND happy) OR tense  == true
    assertEquals(true, evaluate("mood=sad AND mood=happy OR mood=tense"))
    // without precedence (left-to-right) the first would be (happy OR sad) AND tense == false
    assertEquals(true, evaluate("mood=happy OR mood=sad AND mood=tense"))
    assertEquals(false, evaluate("mood=sad AND mood=happy"))
  }

  @Test
  fun `parentheses override precedence`() {
    // happy OR (sad AND happy) == false when parens force the AND
    assertEquals(false, evaluate("mood=happy OR (mood=sad AND mood=happy)"))
    // (happy OR sad) AND tense == true
    assertEquals(true, evaluate("(mood=happy OR mood=sad) AND mood=tense"))
  }

  @Test
  fun `eriks example matches a book with both moods and either genre`() {
    assertEquals(true, evaluate("mood=sad AND mood=tense AND (genre=fiction OR genre=mystery)"))
    assertEquals(false, evaluate("mood=sad AND mood=happy AND (genre=fiction OR genre=mystery)"))
    assertEquals(false, evaluate("mood=sad AND mood=tense AND (genre=horror OR genre=thriller)"))
  }

  @Test
  fun `NOT negates terms and groups`() {
    assertEquals(true, evaluate("NOT mood=happy"))
    assertEquals(false, evaluate("NOT mood=sad"))
    assertEquals(false, evaluate("NOT (mood=sad OR mood=happy)"))
    assertEquals(true, evaluate("NOT (mood=happy OR mood=joyful)"))
    assertEquals(true, evaluate("NOT NOT mood=sad"))
    assertEquals(false, evaluate("NOT NOT mood=happy"))
    // (fiction AND NOT horror) OR mystery == true;  (fiction AND NOT mystery) OR horror == false
    assertEquals(true, evaluate("genre=fiction AND NOT genre=horror OR genre=mystery"))
    assertEquals(false, evaluate("genre=fiction AND NOT genre=mystery OR genre=horror"))
  }

  @Test
  fun `keywords are case-insensitive`() {
    assertEquals(true, evaluate("mood=sad and mood=tense or mood=happy"))
    assertEquals(true, evaluate("not mood=happy"))
  }

  @Test
  fun `invalid queries are rejected with an error`() {
    assertInvalid("mood=")
    assertInvalid("=sad")
    assertInvalid("author=herbert")
    assertInvalid("mood=sad AND")
    assertInvalid("AND mood=sad")
    assertInvalid("mood=sad mood=tense")
    assertInvalid("(mood=sad")
    assertInvalid("mood=sad)")
    assertInvalid("()")
    assertInvalid("mood=sad AND OR mood=tense")
    assertInvalid("NOT")
    assertInvalid("""genre="unterminated""")
    assertInvalid("hello")
  }

  @Test
  fun `error messages are descriptive`() {
    val parsed = MetadataQueryParser.parse("author=herbert")
    assertTrue(parsed is MetadataQueryParser.Invalid)
    assertEquals(true, (parsed as MetadataQueryParser.Invalid).error.contains("unknown property"))
  }
}
