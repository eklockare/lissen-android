package org.grakovne.lissen.channel.audiobookshelf.common.model.hardcover

import androidx.annotation.Keep
import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

@Keep
@JsonClass(generateAdapter = true)
data class HardcoverUserBookResponse(
  @Json(name = "hc_id") val hcId: String,
  val title: String? = null,
  val author: String? = null,
  val cover: String? = null,
  @Json(name = "status_id") val statusId: Int? = null,
  val status: String? = null,
  val rating: Int? = null,
  @Json(name = "hc_rating") val hcRating: Float? = null,
  @Json(name = "hc_ratings_count") val hcRatingsCount: Int? = null,
  val review: String? = null,
  val privacy: String? = null,
  @Json(name = "dates_read") val datesRead: List<HardcoverReadDateResponse>? = null,
  val lists: List<HardcoverListResponse>? = null,
  @Json(name = "user_tags") val userTags: List<String>? = null,
)

@Keep
@JsonClass(generateAdapter = true)
data class HardcoverReadDateResponse(
  val id: String? = null,
  @Json(name = "started_at") val startedAt: String? = null,
  @Json(name = "finished_at") val finishedAt: String? = null,
)

@Keep
@JsonClass(generateAdapter = true)
data class HardcoverListResponse(
  val id: String,
  val name: String,
)

@Keep
@JsonClass(generateAdapter = true)
data class HardcoverListsResponse(
  val lists: List<HardcoverListResponse>,
)

@Keep
@JsonClass(generateAdapter = true)
data class HardcoverActionRequest(
  @Json(name = "item_id") val itemId: String? = null,
  @Json(name = "hc_id") val hcId: String? = null,
  val action: String,
  val params: Map<String, Any?>? = null,
)

@Keep
@JsonClass(generateAdapter = true)
data class HardcoverActionResponse(
  val ok: Boolean,
  val action: String? = null,
  val state: HardcoverUserBookResponse? = null,
)
