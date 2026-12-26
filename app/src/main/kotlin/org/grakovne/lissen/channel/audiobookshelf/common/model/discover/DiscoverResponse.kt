package org.grakovne.lissen.channel.audiobookshelf.common.model.discover

import androidx.annotation.Keep
import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

/**
 * One book on the ABS plus-fork's Hardcover proxy endpoints
 * (/api/items/:id/similar, /api/discover/...). Field names follow the proxy contract (snake_case).
 */
@Keep
@JsonClass(generateAdapter = true)
data class SimilarBookResponse(
  @Json(name = "hc_id") val hcId: String,
  val title: String,
  val author: String? = null,
  @Json(name = "cover_url") val coverUrl: String? = null,
  // Cover cached by the proxy itself; preferred over cover_url when present.
  @Json(name = "cached_image") val cachedImage: String? = null,
  val rating: Double? = null,
  @Json(name = "ratings_count") val ratingsCount: Int? = null,
  @Json(name = "users_count") val usersCount: Int? = null,
  @Json(name = "release_year") val releaseYear: Int? = null,
  @Json(name = "in_library") val inLibrary: Boolean = false,
  @Json(name = "on_wtr") val onWtr: Boolean = false,
)

@Keep
@JsonClass(generateAdapter = true)
data class SimilarSourceResponse(
  @Json(name = "hc_id") val hcId: String,
  val title: String? = null,
)

/** GET /api/items/:id/similar?limit=20 */
@Keep
@JsonClass(generateAdapter = true)
data class SimilarItemsResponse(
  val source: SimilarSourceResponse? = null,
  val similar: List<SimilarBookResponse> = emptyList(),
)

/** GET /api/discover/search?q= */
@Keep
@JsonClass(generateAdapter = true)
data class DiscoverSearchResponse(
  val results: List<SimilarBookResponse> = emptyList(),
)

/** GET /api/discover/books/:hcId/similar?limit=20 */
@Keep
@JsonClass(generateAdapter = true)
data class DiscoverSimilarResponse(
  val similar: List<SimilarBookResponse> = emptyList(),
)
