package io.github.rosgardius.qolissen.recent

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.grakovne.lissen.playback.MediaRepository

/** Closes the book in the player when it is one of [itemIds], and waits for its last report of the position. */
internal suspend fun MediaRepository.closeBook(itemIds: Collection<String>) {
  if (playingBook.value?.id !in itemIds) return

  withContext(Dispatchers.Main) { clearPlayingBook() }
  // the player reports its position once more as it stops
  delay(PLAYER_SETTLE_MS)
}

private const val PLAYER_SETTLE_MS = 1_500L
