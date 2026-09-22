package org.grakovne.lissen.playback.service

import org.grakovne.lissen.domain.BookFile

class MimeTypeProvider {
  companion object {
    private val supportedMimeTypes =
      setOf(
        "audio/flac",
        "audio/mp4",
        "audio/aac",
        "audio/mpeg",
        "audio/mp3",
        "audio/webm",
        "audio/opus",
        "audio/ogg",
        "audio/vorbis",
        "audio/x-matroska",
      )

    private val serverTranscodeCodecs =
      setOf(
        "ac3",
        "ac-3",
        "eac3",
        "ec-3",
        "truehd",
        "dts",
        "dca",
      )

    fun getSupportedMimeTypes(files: List<BookFile> = emptyList()): List<String> {
      val unsupportedContainers =
        files
          .filter(::requiresServerTranscoding)
          .mapTo(mutableSetOf()) { it.mimeType.lowercase() }

      return supportedMimeTypes.filterNot { it in unsupportedContainers }
    }

    fun requiresServerTranscoding(files: List<BookFile>): Boolean = files.any(::requiresServerTranscoding)

    private fun requiresServerTranscoding(file: BookFile): Boolean =
      file.channels?.let { it > MAX_DIRECT_PLAY_CHANNELS } == true ||
        (file.codec?.lowercase() ?: "") in serverTranscodeCodecs

    private const val MAX_DIRECT_PLAY_CHANNELS = 2
  }
}
