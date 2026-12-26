package org.grakovne.lissen.domain

import com.squareup.moshi.Moshi
import org.grakovne.lissen.channel.audiobookshelf.common.model.hardcover.HardcoverActionRequest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** The action -> POST /api/hc/user_book body mapping. */
class HardcoverActionTest {
  private val moshi = Moshi.Builder().build()
  private val adapter = moshi.adapter(HardcoverActionRequest::class.java)

  private fun bodyOf(
    itemId: String,
    action: HardcoverAction,
  ): String =
    adapter.toJson(
      HardcoverActionRequest(
        itemId = itemId,
        action = action.name,
        params = action.params.ifEmpty { null },
      ),
    )

  @Test
  fun `set_status sends the wire status value`() {
    val json = bodyOf("item-1", HardcoverAction.SetStatus(HardcoverStatus.WANT_TO_READ))

    assertTrue(json.contains("\"action\":\"set_status\""))
    assertTrue(json.contains("\"item_id\":\"item-1\""))
    assertTrue(json.contains("\"status\":\"want_to_read\""))
  }

  @Test
  fun `all statuses use the contract wire values`() {
    assertEquals("want_to_read", HardcoverStatus.WANT_TO_READ.wire)
    assertEquals("currently_reading", HardcoverStatus.CURRENTLY_READING.wire)
    assertEquals("read", HardcoverStatus.READ.wire)
    assertEquals("paused", HardcoverStatus.PAUSED.wire)
    assertEquals("did_not_finish", HardcoverStatus.DID_NOT_FINISH.wire)
  }

  @Test
  fun `remove and clear_rating send no params`() {
    assertEquals("remove", HardcoverAction.Remove.name)
    assertTrue(HardcoverAction.Remove.params.isEmpty())
    assertEquals("clear_rating", HardcoverAction.ClearRating.name)
    assertTrue(HardcoverAction.ClearRating.params.isEmpty())

    val json = bodyOf("item-1", HardcoverAction.Remove)
    assertFalse(json.contains("params"))
  }

  @Test
  fun `set_rating sends the rating`() {
    val action = HardcoverAction.SetRating(4)
    assertEquals("set_rating", action.name)
    assertEquals(4, action.params["rating"])
  }

  @Test
  fun `set_review sends the text`() {
    val action = HardcoverAction.SetReview("loved it")
    assertEquals("set_review", action.name)
    assertEquals("loved it", action.params["text"])
  }

  @Test
  fun `set_privacy sends the wire privacy value`() {
    assertEquals("private", HardcoverAction.SetPrivacy(HardcoverPrivacy.PRIVATE).params["privacy"])
    assertEquals("public", HardcoverAction.SetPrivacy(HardcoverPrivacy.PUBLIC).params["privacy"])
    assertEquals("follows", HardcoverAction.SetPrivacy(HardcoverPrivacy.FOLLOWS).params["privacy"])
  }

  @Test
  fun `add_read_date omits null dates`() {
    val onlyStarted = HardcoverAction.AddReadDate("2026-01-01", null)
    assertEquals("2026-01-01", onlyStarted.params["started_at"])
    assertFalse(onlyStarted.params.containsKey("finished_at"))

    val both = HardcoverAction.AddReadDate("2026-01-01", "2026-02-01")
    assertEquals("2026-02-01", both.params["finished_at"])
  }

  @Test
  fun `remove_read_date sends the id`() {
    val action = HardcoverAction.RemoveReadDate("d-7")
    assertEquals("remove_read_date", action.name)
    assertEquals("d-7", action.params["id"])
  }

  @Test
  fun `list actions send list_id`() {
    assertEquals("add_to_list", HardcoverAction.AddToList("l1").name)
    assertEquals("l1", HardcoverAction.AddToList("l1").params["list_id"])
    assertEquals("remove_from_list", HardcoverAction.RemoveFromList("l1").name)
    assertEquals("l1", HardcoverAction.RemoveFromList("l1").params["list_id"])
  }

  @Test
  fun `set_user_tags sends the tag list`() {
    val action = HardcoverAction.SetUserTags(listOf("a", "b"))
    assertEquals("set_user_tags", action.name)
    assertEquals(listOf("a", "b"), action.params["tags"])
  }

  @Test
  fun `request body serializes with snake_case keys and null hc_id omitted`() {
    val json =
      adapter.toJson(
        HardcoverActionRequest(
          itemId = "item-9",
          action = "set_rating",
          params = mapOf("rating" to 3),
        ),
      )

    assertTrue(json.contains("\"item_id\":\"item-9\""))
    assertTrue(json.contains("\"params\":{\"rating\":3}"))
    assertNull(adapter.fromJson(json)!!.hcId)
  }
}
