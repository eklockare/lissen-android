package org.grakovne.lissen.channel.audiobookshelf.common.model.playback

import androidx.annotation.Keep
import com.squareup.moshi.JsonClass

@Keep
@JsonClass(generateAdapter = true)
data class PlaybackSessionResponse(
  val id: String,
  val libraryItemId: String,
  val audioTracks: List<PlaybackTrackResponse> = emptyList(),
)

@Keep
@JsonClass(generateAdapter = true)
data class PlaybackTrackResponse(
  val index: Int,
  val startOffset: Double = 0.0,
  val duration: Double,
  val title: String? = null,
  val contentUrl: String,
  val mimeType: String,
)
