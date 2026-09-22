package org.grakovne.lissen.channel.audiobookshelf.library.model

import androidx.annotation.Keep
import com.squareup.moshi.JsonClass

@Keep
@JsonClass(generateAdapter = true)
data class LibrarySeriesPageResponse(
  val results: List<LibrarySeriesItem>,
  val total: Int,
)

@Keep
@JsonClass(generateAdapter = true)
data class LibrarySeriesItem(
  val id: String,
  val name: String,
  val nameIgnorePrefix: String? = null,
  val books: List<LibrarySeriesBook> = emptyList(),
)

@Keep
@JsonClass(generateAdapter = true)
data class LibrarySeriesBook(
  val id: String,
)
