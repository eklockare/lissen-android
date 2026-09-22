package org.grakovne.lissen.channel.audiobookshelf.common.converter

import org.grakovne.lissen.channel.audiobookshelf.common.model.playback.PlaybackSessionResponse
import org.grakovne.lissen.channel.audiobookshelf.common.model.playback.PlaybackTrackResponse
import org.grakovne.lissen.domain.PlaybackSessionSource
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class PlaybackSessionResponseConverterTest {
  private val converter = PlaybackSessionResponseConverter()

  @Test
  fun `maps response fields and marks the session as remote`() {
    val result = converter.apply(PlaybackSessionResponse(id = "session-1", libraryItemId = "item-1"))

    assertEquals("session-1", result.sessionId)
    assertEquals("item-1", result.itemId)
    assertEquals(PlaybackSessionSource.REMOTE, result.sessionSource)
  }

  @Test
  fun `maps negotiated audio tracks`() {
    val result =
      converter.apply(
        PlaybackSessionResponse(
          id = "session-1",
          libraryItemId = "item-1",
          audioTracks =
            listOf(
              PlaybackTrackResponse(
                index = 1,
                startOffset = 0.0,
                duration = 3600.0,
                title = "Dramatized Part 1",
                contentUrl = "/s/item/item-1/transcoded.m4b",
                mimeType = "audio/mp4",
              ),
            ),
        ),
      )

    assertEquals(1, result.tracks.size)
    assertEquals("/s/item/item-1/transcoded.m4b", result.tracks.single().contentUrl)
    assertEquals("audio/mp4", result.tracks.single().mimeType)
  }
}
