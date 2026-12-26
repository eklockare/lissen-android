package org.grakovne.lissen.domain

import androidx.annotation.Keep
import com.squareup.moshi.JsonClass

// Populated by audiobookshelf-plus from Hardcover; absent on stock servers and in the offline cache.
@Keep
@JsonClass(generateAdapter = true)
data class ServerRating(
  val averageRating: Double? = null,
  val numRatings: Int? = null,
)

// Audible ratings synced per ASIN by the same plus-fork; same availability rules as ServerRating.
@Keep
@JsonClass(generateAdapter = true)
data class AudibleRating(
  val averageRating: Double? = null,
)

@Keep
data class Book(
  val id: String,
  val subtitle: String?,
  val series: String?,
  val title: String,
  val author: String?,
  val serverRating: ServerRating? = null,
  val audibleRating: AudibleRating? = null,
  val tags: List<String> = emptyList(),
)
