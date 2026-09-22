package org.grakovne.lissen.channel.audiobookshelf.common.converter

import org.grakovne.lissen.channel.audiobookshelf.common.model.playback.PlaybackSessionResponse
import org.grakovne.lissen.domain.PlaybackSession
import org.grakovne.lissen.domain.PlaybackTrack
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PlaybackSessionResponseConverter
  @Inject
  constructor() {
    fun apply(response: PlaybackSessionResponse): PlaybackSession =
      PlaybackSession.remote(
        sessionId = response.id,
        itemId = response.libraryItemId,
        tracks =
          response.audioTracks.map {
            PlaybackTrack(
              index = it.index,
              startOffset = it.startOffset,
              duration = it.duration,
              title = it.title,
              contentUrl = it.contentUrl,
              mimeType = it.mimeType,
            )
          },
      )
  }
