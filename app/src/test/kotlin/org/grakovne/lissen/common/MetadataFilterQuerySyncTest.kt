package org.grakovne.lissen.common

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class MetadataFilterQuerySyncTest {
  private fun selection(
    group: MetadataFilterGroup,
    vararg values: String,
    operator: MetadataFilterOperator = group.defaultOperator,
  ) = MetadataGroupSelection(group, values.toSet(), operator)

  private fun state(
    groupsOperator: MetadataFilterOperator = MetadataFilterOperator.AND,
    vararg selections: MetadataGroupSelection,
  ) = MetadataFilterState(groups = selections.toList(), groupsOperator = groupsOperator)

  private fun parseSelections(text: String): MetadataQueryParser.FilterStateResult.Valid {
    val result = MetadataQueryParser.parseToFilterState(text)
    assertTrue(result is MetadataQueryParser.FilterStateResult.Valid, "expected '$text' to parse, got $result")
    return result as MetadataQueryParser.FilterStateResult.Valid
  }

  @Test
  fun `chips serialize to eriks example string`() {
    val state =
      state(
        groupsOperator = MetadataFilterOperator.AND,
        selection(MetadataFilterGroup.MOOD, "sad", "tense", operator = MetadataFilterOperator.AND),
        selection(MetadataFilterGroup.GENRE, "fiction", "mystery", operator = MetadataFilterOperator.OR),
      )

    assertEquals(
      "mood=sad AND mood=tense AND (genre=fiction OR genre=mystery)",
      state.toQueryString(),
    )
  }

  @Test
  fun `single value group needs no parens and single term per group serializes plainly`() {
    val state =
      state(
        groupsOperator = MetadataFilterOperator.AND,
        selection(MetadataFilterGroup.MOOD, "sad"),
        selection(MetadataFilterGroup.CONTENT_WARNING, "violence"),
      )

    assertEquals("mood=sad AND cw=violence", state.toQueryString())
  }

  @Test
  fun `and group combined with top-level or gets parentheses`() {
    val state =
      state(
        groupsOperator = MetadataFilterOperator.OR,
        selection(MetadataFilterGroup.MOOD, "sad", "tense", operator = MetadataFilterOperator.AND),
        selection(MetadataFilterGroup.GENRE, "fiction"),
      )

    assertEquals("(mood=sad AND mood=tense) OR genre=fiction", state.toQueryString())
  }

  @Test
  fun `empty selections serialize to empty string`() {
    assertEquals("", MetadataFilterState().toQueryString())
  }

  @Test
  fun `text parses back into the same chips eriks example`() {
    val parsed = parseSelections("mood=sad AND mood=tense AND (genre=fiction OR genre=mystery)")

    assertEquals(MetadataFilterOperator.AND, parsed.groupsOperator)
    assertEquals(
      listOf(
        selection(MetadataFilterGroup.MOOD, "sad", "tense", operator = MetadataFilterOperator.AND),
        selection(MetadataFilterGroup.GENRE, "fiction", "mystery", operator = MetadataFilterOperator.OR),
      ),
      parsed.selections,
    )
  }

  @Test
  fun `chips text round-trip is stable`() {
    val original =
      state(
        groupsOperator = MetadataFilterOperator.AND,
        selection(MetadataFilterGroup.MOOD, "sad", "tense", operator = MetadataFilterOperator.AND),
        selection(MetadataFilterGroup.GENRE, "fiction", "mystery", operator = MetadataFilterOperator.OR),
        selection(MetadataFilterGroup.TAGS, "classic"),
      )

    val text = original.toQueryString()
    val parsed = parseSelections(text)
    val back = MetadataFilterState(groups = parsed.selections, groupsOperator = parsed.groupsOperator)

    assertEquals(text, back.toQueryString())
    assertEquals(original.selections().filter { it.values.isNotEmpty() }, back.selections().filter { it.values.isNotEmpty() })
  }

  @Test
  fun `text to chips is case-insensitive and slug-normalized`() {
    val parsed = parseSelections("MOOD=Sad AND genre=science_fiction")

    assertEquals(setOf("sad"), parsed.selections.first { it.group == MetadataFilterGroup.MOOD }.values)
    assertEquals(setOf("science_fiction"), parsed.selections.first { it.group == MetadataFilterGroup.GENRE }.values)
  }

  @Test
  fun `cw alias maps to the content warning group and serializes back as cw`() {
    val parsed = parseSelections("cw=violence OR contentwarning=gore")

    val cw = parsed.selections.single { it.group == MetadataFilterGroup.CONTENT_WARNING }
    assertEquals(MetadataFilterOperator.OR, cw.operator)
    assertEquals(setOf("violence", "gore"), cw.values)

    val back = MetadataFilterState(groups = parsed.selections, groupsOperator = parsed.groupsOperator)
    assertEquals("(cw=gore OR cw=violence)", back.toQueryString())
  }

  @Test
  fun `not expressions stay free-form with empty chip selections`() {
    val parsed = parseSelections("NOT mood=sad")

    assertTrue(parsed.selections.isEmpty())
    assertEquals(MetadataFilterOperator.AND, parsed.groupsOperator)
  }

  @Test
  fun `mixed operators on one group are not chip-representable`() {
    val parsed = parseSelections("mood=sad OR mood=happy AND genre=fiction")

    assertTrue(parsed.selections.none { it.group == MetadataFilterGroup.MOOD && it.values.size == 2 })
  }

  @Test
  fun `invalid text is reported as invalid`() {
    val result = MetadataQueryParser.parseToFilterState("mood= AND ((")
    assertTrue(result is MetadataQueryParser.FilterStateResult.Invalid)
  }

  @Test
  fun `blank text clears the chips`() {
    val parsed = parseSelections("   ")
    assertTrue(parsed.selections.isEmpty())
  }
}
