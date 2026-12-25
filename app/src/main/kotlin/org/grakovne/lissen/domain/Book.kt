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

@Keep
data class Book(
  val id: String,
  val subtitle: String?,
  val series: String?,
  val title: String,
  val author: String?,
  val serverRating: ServerRating? = null,
)
