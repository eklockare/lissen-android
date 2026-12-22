package org.grakovne.lissen.channel.audiobookshelf.common.model.playback

import androidx.annotation.Keep
import com.squareup.moshi.JsonClass

// QoLissen: marks a book as finished, its position stays
@Keep
@JsonClass(generateAdapter = true)
data class FinishedProgressRequest(
  val libraryItemId: String,
  val isFinished: Boolean = true,
)
