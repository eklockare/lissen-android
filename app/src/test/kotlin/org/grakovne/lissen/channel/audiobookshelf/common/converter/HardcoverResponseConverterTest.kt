package org.grakovne.lissen.channel.audiobookshelf.common.converter

import com.squareup.moshi.Moshi
import org.grakovne.lissen.channel.audiobookshelf.common.model.hardcover.HardcoverListResponse
import org.grakovne.lissen.channel.audiobookshelf.common.model.hardcover.HardcoverListsResponse
import org.grakovne.lissen.channel.audiobookshelf.common.model.hardcover.HardcoverReadDateResponse
import org.grakovne.lissen.channel.audiobookshelf.common.model.hardcover.HardcoverUserBookResponse
import org.grakovne.lissen.domain.HardcoverPrivacy
import org.grakovne.lissen.domain.HardcoverStatus
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class HardcoverResponseConverterTest {
  private val converter = HardcoverResponseConverter()

  @Test
  fun `full response converts to domain state`() {
    val response =
      HardcoverUserBookResponse(
        hcId = "hc-1",
        title = "The Book",
        author = "The Author",
        cover = "https://hc/cover.jpg",
        statusId = 3,
        status = "currently_reading",
        rating = 4,
        review = "great",
        privacy = "follows",
        datesRead =
          listOf(
            HardcoverReadDateResponse(id = "d1", startedAt = "2026-01-01", finishedAt = "2026-02-01"),
          ),
        lists = listOf(HardcoverListResponse(id = "l1", name = "Favorites")),
        userTags = listOf("fantasy", "grimdark"),
      )

    val state = converter.apply(response)

    assertEquals("hc-1", state.hcId)
    assertEquals("The Book", state.title)
    assertEquals(HardcoverStatus.CURRENTLY_READING, state.status)
    assertEquals(4, state.rating)
    assertEquals("great", state.review)
    assertEquals(HardcoverPrivacy.FOLLOWS, state.privacy)
    assertEquals(1, state.datesRead.size)
    assertEquals("d1", state.datesRead[0].id)
    assertEquals("2026-01-01", state.datesRead[0].startedAt)
    assertEquals("2026-02-01", state.datesRead[0].finishedAt)
    assertEquals(listOf("Favorites"), state.lists.map { it.name })
    assertEquals(listOf("fantasy", "grimdark"), state.userTags)
  }

  @Test
  fun `missing optional fields become null or empty`() {
    val state = converter.apply(HardcoverUserBookResponse(hcId = "hc-2"))

    assertNull(state.status)
    assertNull(state.rating)
    assertNull(state.review)
    assertNull(state.privacy)
    assertEquals(emptyList<Any>(), state.datesRead)
    assertEquals(emptyList<Any>(), state.lists)
    assertEquals(emptyList<Any>(), state.userTags)
  }

  @Test
  fun `unknown status and privacy wire values map to null instead of crashing`() {
    val state =
      converter.apply(
        HardcoverUserBookResponse(hcId = "hc-3", status = "archived", privacy = "everyone"),
      )

    assertNull(state.status)
    assertNull(state.privacy)
  }

  @Test
  fun `community rating fields convert when present`() {
    val state =
      converter.apply(
        HardcoverUserBookResponse(hcId = "hc-4", hcRating = 4.3f, hcRatingsCount = 2460),
      )

    assertEquals(4.3f, state.hcRating)
    assertEquals(2460, state.hcRatingsCount)
  }

  @Test
  fun `missing community rating fields become null and zero`() {
    val state = converter.apply(HardcoverUserBookResponse(hcId = "hc-5"))

    assertNull(state.hcRating)
    assertEquals(0, state.hcRatingsCount)
  }

  @Test
  fun `zero ratings count stays zero so the ui can hide the row`() {
    val state =
      converter.apply(
        HardcoverUserBookResponse(hcId = "hc-6", hcRating = null, hcRatingsCount = 0),
      )

    assertNull(state.hcRating)
    assertEquals(0, state.hcRatingsCount)
  }

  @Test
  fun `out of range community rating is coerced into 0-5`() {
    assertEquals(5f, converter.apply(HardcoverUserBookResponse(hcId = "a", hcRating = 9.9f)).hcRating)
    assertEquals(0f, converter.apply(HardcoverUserBookResponse(hcId = "b", hcRating = -0.5f)).hcRating)
  }

  @Test
  fun `snake_case community rating json parses into the response model`() {
    val moshi = Moshi.Builder().build()
    val adapter = moshi.adapter(HardcoverUserBookResponse::class.java)
    val response =
      adapter.fromJson(
        """{"hc_id":"hc-7","hc_rating":4.25,"hc_ratings_count":123}""",
      )!!

    val state = converter.apply(response)
    assertEquals(4.25f, state.hcRating)
    assertEquals(123, state.hcRatingsCount)
  }

  @Test
  fun `out of range rating is coerced into 1-5`() {
    assertEquals(5, converter.apply(HardcoverUserBookResponse(hcId = "a", rating = 9)).rating)
    assertEquals(1, converter.apply(HardcoverUserBookResponse(hcId = "b", rating = 0)).rating)
  }

  @Test
  fun `every status wire value round-trips`() {
    HardcoverStatus.entries.forEach { status ->
      val wire = status.wire
      val parsed =
        converter.apply(HardcoverUserBookResponse(hcId = "x", status = wire)).status
      assertEquals(status, parsed)
    }
  }

  @Test
  fun `lists response converts`() {
    val lists =
      converter.applyLists(
        listOf(
          HardcoverListResponse("1", "A"),
          HardcoverListResponse("2", "B"),
        ),
      )

    assertEquals(listOf("1", "2"), lists.map { it.id })
    assertEquals(listOf("A", "B"), lists.map { it.name })
  }

  @Test
  fun `snake_case json parses into the response model`() {
    val moshi = Moshi.Builder().build()
    val adapter = moshi.adapter(HardcoverUserBookResponse::class.java)
    val response =
      adapter.fromJson(
        """
        {
          "hc_id": "hc-9",
          "title": "T",
          "status_id": 1,
          "status": "want_to_read",
          "rating": 5,
          "dates_read": [{"id": "d", "started_at": "2026-01-01", "finished_at": null}],
          "lists": [{"id": "l", "name": "L"}],
          "user_tags": ["x"]
        }
        """.trimIndent(),
      )!!

    val state = converter.apply(response)
    assertEquals("hc-9", state.hcId)
    assertEquals(HardcoverStatus.WANT_TO_READ, state.status)
    assertEquals(5, state.rating)
    assertEquals("2026-01-01", state.datesRead[0].startedAt)
    assertNull(state.datesRead[0].finishedAt)
    assertEquals(listOf("x"), state.userTags)
  }

  @Test
  fun `lists endpoint json parses`() {
    val moshi = Moshi.Builder().build()
    val adapter = moshi.adapter(HardcoverListsResponse::class.java)
    val response = adapter.fromJson("""{"lists":[{"id":"1","name":"A"}]}""")!!

    assertEquals(listOf("A"), converter.applyLists(response.lists).map { it.name })
  }
}
