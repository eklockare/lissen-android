package org.grakovne.lissen.common

import org.grakovne.lissen.domain.Book
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class MetadataFilterTest {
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
    )

  private fun filter(
    moods: Set<String> = emptySet(),
    moodOperator: MetadataFilterOperator = MetadataFilterOperator.AND,
    genres: Set<String> = emptySet(),
    genreOperator: MetadataFilterOperator = MetadataFilterOperator.OR,
    cws: Set<String> = emptySet(),
    cwOperator: MetadataFilterOperator = MetadataFilterOperator.OR,
    groupsOperator: MetadataFilterOperator = MetadataFilterOperator.AND,
    query: String = "",
  ): MetadataFilterState =
    MetadataFilterState(
      groups =
        listOf(
          MetadataGroupSelection(MetadataFilterGroup.MOOD, moods, moodOperator),
          MetadataGroupSelection(MetadataFilterGroup.GENRE, genres, genreOperator),
          MetadataGroupSelection(MetadataFilterGroup.CONTENT_WARNING, cws, cwOperator),
        ),
      groupsOperator = groupsOperator,
      query = query,
    )

  @Test
  fun `defaults match eriks example mood AND genre OR cw OR tags OR and groups AND`() {
    val state = MetadataFilterState()
    assertEquals(MetadataFilterOperator.AND, state.selectionOf(MetadataFilterGroup.MOOD).operator)
    assertEquals(MetadataFilterOperator.OR, state.selectionOf(MetadataFilterGroup.GENRE).operator)
    assertEquals(MetadataFilterOperator.OR, state.selectionOf(MetadataFilterGroup.CONTENT_WARNING).operator)
    assertEquals(MetadataFilterOperator.OR, state.selectionOf(MetadataFilterGroup.TAGS).operator)
    assertEquals(MetadataFilterOperator.AND, state.groupsOperator)
    assertEquals(true, state.isEmpty())
    assertEquals(true, state.matches(book))
  }

  @Test
  fun `plain abs tags filter through the TAGS group`() {
    val tagged = book.copy(tags = listOf("classic", "Favourite"))
    val untagged = book.copy(tags = emptyList())

    val state = MetadataFilterState().withValueAdded(MetadataFilterGroup.TAGS, "classic")
    assertEquals(true, state.matches(tagged))
    assertEquals(false, state.matches(untagged))

    // case-insensitive via slug normalization
    assertEquals(true, MetadataFilterState().withValueAdded(MetadataFilterGroup.TAGS, "FAVOURITE").matches(tagged))
  }

  @Test
  fun `state persisted before TAGS existed still applies a tag selection`() {
    val legacy =
      MetadataFilterState(
        groups =
          listOf(
            MetadataGroupSelection(MetadataFilterGroup.MOOD, emptySet(), MetadataFilterOperator.AND),
            MetadataGroupSelection(MetadataFilterGroup.GENRE, emptySet(), MetadataFilterOperator.OR),
            MetadataGroupSelection(MetadataFilterGroup.CONTENT_WARNING, emptySet(), MetadataFilterOperator.OR),
          ),
      )

    val applied = legacy.withValueAdded(MetadataFilterGroup.TAGS, "classic")

    assertEquals(setOf("classic"), applied.selectionOf(MetadataFilterGroup.TAGS).values)
    assertEquals(true, applied.matches(book.copy(tags = listOf("Classic"))))
    assertEquals(4, applied.selections().size)
  }

  @Test
  fun `withValueAdded is idempotent`() {
    val once = MetadataFilterState().withValueAdded(MetadataFilterGroup.GENRE, "fiction")
    val twice = once.withValueAdded(MetadataFilterGroup.GENRE, "fiction")
    assertEquals(once, twice)
  }

  @Test
  fun `group AND requires all selected values`() {
    val both = filter(moods = setOf("sad", "tense"))
    val oneMissing = filter(moods = setOf("sad", "happy"))
    assertEquals(true, both.matches(book))
    assertEquals(false, oneMissing.matches(book))
  }

  @Test
  fun `group OR requires any selected value`() {
    assertEquals(true, filter(genres = setOf("fiction", "horror")).matches(book))
    assertEquals(false, filter(genres = setOf("horror", "thriller")).matches(book))
  }

  @Test
  fun `selections match slugs case-insensitively`() {
    assertEquals(true, filter(moods = setOf("SAD")).matches(book))

    val sciFiBook = book.copy(genres = listOf("Science Fiction"))
    assertEquals(true, filter(genres = setOf("Science Fiction".toTagSlug())).matches(sciFiBook))
  }

  @Test
  fun `groups ANDed combine across groups`() {
    // mood=sad AND mood=tense AND (genre=fiction OR genre=mystery)
    val state = filter(moods = setOf("sad", "tense"), genres = setOf("fiction", "mystery"))
    assertEquals(true, state.matches(book))

    val failingGenre = filter(moods = setOf("sad", "tense"), genres = setOf("horror"))
    assertEquals(false, failingGenre.matches(book))
  }

  @Test
  fun `groups ORed pass when any group matches`() {
    val state =
      filter(
        moods = setOf("happy"), // fails
        genres = setOf("fiction"), // passes
        groupsOperator = MetadataFilterOperator.OR,
      )
    assertEquals(true, state.matches(book))
  }

  @Test
  fun `empty groups are ignored when combining`() {
    val state = filter(genres = setOf("fiction"), groupsOperator = MetadataFilterOperator.AND)
    assertEquals(true, state.matches(book))
  }

  @Test
  fun `query is ANDed with the chip selection`() {
    val chipsOnly = filter(genres = setOf("fiction"))
    assertEquals(true, chipsOnly.copy(query = "mood=sad").matches(book))
    assertEquals(false, chipsOnly.copy(query = "mood=happy").matches(book))
    assertEquals(false, chipsOnly.copy(query = "cw=romance").matches(book))
  }

  @Test
  fun `invalid stored query is ignored instead of hiding everything`() {
    val state = filter(query = "mood= AND ((")
    assertEquals(true, state.matches(book))
  }

  @Test
  fun `availableValues unions tags over books as slug and label`() {
    val other =
      Book(
        id = "b2",
        subtitle = null,
        series = null,
        title = "Other",
        author = null,
        moods = listOf("Happy"),
        genres = listOf("Science Fiction", "Fiction"),
      )

    val values = MetadataFilterState.availableValues(listOf(book, other))

    assertEquals(
      listOf(
        MetadataTagValue("happy", "Happy"),
        MetadataTagValue("sad", "Sad"),
        MetadataTagValue("tense", "Tense"),
      ),
      values[MetadataFilterGroup.MOOD],
    )
    assertEquals(
      listOf(
        MetadataTagValue("fiction", "Fiction"),
        MetadataTagValue("mystery", "Mystery"),
        MetadataTagValue("science_fiction", "Science Fiction"),
      ),
      values[MetadataFilterGroup.GENRE],
    )
    assertEquals(listOf(MetadataTagValue("violence", "Violence")), values[MetadataFilterGroup.CONTENT_WARNING])
  }

  @Test
  fun `withSelection and withGroupOperator update only their group`() {
    val state = MetadataFilterState().withSelection(MetadataFilterGroup.MOOD, setOf("sad"))
    assertEquals(setOf("sad"), state.selectionOf(MetadataFilterGroup.MOOD).values)
    assertEquals(emptySet<String>(), state.selectionOf(MetadataFilterGroup.GENRE).values)

    val flipped = state.withGroupOperator(MetadataFilterGroup.GENRE, MetadataFilterOperator.AND)
    assertEquals(MetadataFilterOperator.AND, flipped.selectionOf(MetadataFilterGroup.GENRE).operator)
    assertEquals(MetadataFilterOperator.AND, flipped.selectionOf(MetadataFilterGroup.MOOD).operator)
  }
}
