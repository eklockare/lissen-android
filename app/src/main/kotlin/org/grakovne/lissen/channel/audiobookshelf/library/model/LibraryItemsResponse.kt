package org.grakovne.lissen.channel.audiobookshelf.library.model

import androidx.annotation.Keep
import com.squareup.moshi.JsonClass
import org.grakovne.lissen.domain.AudibleRating
import org.grakovne.lissen.domain.ServerRating

@Keep
@JsonClass(generateAdapter = true)
data class LibraryItemsResponse(
  val results: List<LibraryItem>,
  val page: Int,
  val total: Int,
)

@Keep
@JsonClass(generateAdapter = true)
data class LibraryItem(
  val id: String,
  val media: Media,
  val collapsedSeries: CollapsedSeries? = null,
  val serverRating: ServerRating? = null,
  val audibleRating: AudibleRating? = null,
)

@Keep
@JsonClass(generateAdapter = true)
data class CollapsedSeries(
  val id: String,
  val name: String,
  val numBooks: Int?,
  val libraryItemIds: List<String>? = null,
)

@Keep
@JsonClass(generateAdapter = true)
data class Media(
  val numChapters: Int?,
  val metadata: LibraryMetadata,
  val tags: List<String>? = null,
)

@Keep
@JsonClass(generateAdapter = true)
data class LibraryMetadata(
  val title: String?,
  val subtitle: String?,
  val seriesName: String?,
  val authorName: String?,
  val genres: List<String>? = null,
  val moods: List<String>? = null,
  val contentWarnings: List<String>? = null,
  val tags: List<String>? = null,
)
