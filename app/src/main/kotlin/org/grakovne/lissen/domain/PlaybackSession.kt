package org.grakovne.lissen.domain

import androidx.annotation.Keep
import java.util.UUID

@Keep
enum class PlaybackSessionSource {
  LOCAL,
  REMOTE,
}

@Keep
data class PlaybackSession(
  val sessionId: String,
  val itemId: String,
  val sessionSource: PlaybackSessionSource,
  val tracks: List<PlaybackTrack> = emptyList(),
) {
  companion object {
    fun local(itemId: String): PlaybackSession =
      PlaybackSession(
        sessionId = "local-${UUID.randomUUID()}",
        itemId = itemId,
        sessionSource = PlaybackSessionSource.LOCAL,
      )

    fun remote(
      sessionId: String,
      itemId: String,
      tracks: List<PlaybackTrack> = emptyList(),
    ): PlaybackSession =
      PlaybackSession(
        sessionId = sessionId,
        itemId = itemId,
        sessionSource = PlaybackSessionSource.REMOTE,
        tracks = tracks,
      )
  }
}

@Keep
data class PlaybackTrack(
  val index: Int,
  val startOffset: Double,
  val duration: Double,
  val title: String?,
  val contentUrl: String,
  val mimeType: String,
)
