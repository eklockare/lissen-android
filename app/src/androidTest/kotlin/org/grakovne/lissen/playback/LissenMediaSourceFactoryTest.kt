package org.grakovne.lissen.playback

import androidx.core.os.bundleOf
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import org.grakovne.lissen.content.ExternalCoverProvider
import org.grakovne.lissen.playback.service.FileClip
import org.grakovne.lissen.playback.service.LissenMediaSourceFactory
import org.grakovne.lissen.playback.service.PlaybackService.Companion.CHAPTER_START_MS
import org.grakovne.lissen.playback.service.PlaybackService.Companion.FILE_SEGMENTS
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LissenMediaSourceFactoryTest {
  private lateinit var mediaSourceFactory: DefaultMediaSourceFactory
  private lateinit var lissenMediaSourceFactory: LissenMediaSourceFactory

  @Before
  fun setUp() {
    mediaSourceFactory = mockk(relaxed = true)
    lissenMediaSourceFactory = LissenMediaSourceFactory(mediaSourceFactory)
  }

  @Test
  fun no_exception_thrown_if_no_files() {
    val mediaSource =
      lissenMediaSourceFactory.createMediaSource(
        MediaItem
          .Builder()
          .setMediaId(LissenMediaSourceFactory.MediaId("book-id", 5).toString())
          .setRequestMetadata(
            MediaItem.RequestMetadata
              .Builder()
              .setExtras(bundleOf(FILE_SEGMENTS to arrayListOf<FileClip>()))
              .build(),
          ).setMediaMetadata(
            MediaMetadata
              .Builder()
              .setAlbumTitle("title")
              .setTitle("chapter")
              .setArtist("book")
              .setIsBrowsable(false)
              .setIsPlayable(true)
              .setArtworkUri(ExternalCoverProvider.coverUri("book-id"))
              .setMediaType(MediaMetadata.MEDIA_TYPE_AUDIO_BOOK_CHAPTER)
              .setExtras(bundleOf(CHAPTER_START_MS to (500 * 1000).toLong()))
              .build(),
          ).build(),
      )
    assertNotNull(mediaSource)
  }

  @Test
  fun negotiated_hls_mime_type_is_preserved_for_media_source_selection() {
    val itemSlot = slot<MediaItem>()
    every { mediaSourceFactory.createMediaSource(capture(itemSlot)) } returns mockk(relaxed = true)

    lissenMediaSourceFactory.createMediaSource(
      MediaItem
        .Builder()
        .setMediaId(LissenMediaSourceFactory.MediaId("book-id", 0).toString())
        .setRequestMetadata(
          MediaItem.RequestMetadata
            .Builder()
            .setExtras(
              bundleOf(
                FILE_SEGMENTS to
                  arrayListOf(
                    FileClip(
                      fileId = "12684",
                      clipStart = 0.0,
                      clipEnd = 60.0,
                      remoteUri = "https://abs.example/hls/session/output.m3u8",
                      remoteMimeType = "application/vnd.apple.mpegurl",
                    ),
                  ),
              ),
            ).build(),
        ).build(),
    )

    assertEquals("application/vnd.apple.mpegurl", itemSlot.captured.localConfiguration?.mimeType)
  }
}
