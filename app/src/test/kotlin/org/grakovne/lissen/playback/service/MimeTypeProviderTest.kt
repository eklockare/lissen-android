package org.grakovne.lissen.playback.service

import org.grakovne.lissen.domain.BookFile
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class MimeTypeProviderTest {
  @Test
  fun `stereo AAC MP4 remains eligible for direct play`() {
    val file = bookFile(codec = "aac", channels = 2)

    assertFalse(MimeTypeProvider.requiresServerTranscoding(listOf(file)))
    assertTrue("audio/mp4" in MimeTypeProvider.getSupportedMimeTypes(listOf(file)))
  }

  @Test
  fun `surround EAC3 MP4 requires transcoding and does not advertise its container`() {
    val file = bookFile(codec = "eac3", channels = 6)

    assertTrue(MimeTypeProvider.requiresServerTranscoding(listOf(file)))
    assertFalse("audio/mp4" in MimeTypeProvider.getSupportedMimeTypes(listOf(file)))
  }

  @Test
  fun `multichannel audio is conservatively transcoded even when codec is unknown`() {
    assertTrue(MimeTypeProvider.requiresServerTranscoding(listOf(bookFile(codec = null, channels = 6))))
  }

  private fun bookFile(
    codec: String?,
    channels: Int?,
  ) = BookFile(
    id = "12684",
    name = "Harry Potter and the Chamber of Secrets (Full-Cast Edition)",
    duration = 34_627.612333,
    size = 3_325_413_270,
    mimeType = "audio/mp4",
    codec = codec,
    channels = channels,
  )
}
