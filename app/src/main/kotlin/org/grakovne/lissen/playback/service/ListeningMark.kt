package org.grakovne.lissen.playback.service

import androidx.annotation.Keep

/**
 * Wall-clock listening accumulator (ported from upstream 930f9cb9). ABS `timeListened` feeds its
 * listening stats; a position delta over-counts at >1x speed and counts seeks as listening.
 */
@Keep
data class ListeningMark(
  val playingSince: Long?,
  val unsyncedMs: Long,
)

fun accumulateListening(
  mark: ListeningMark,
  isPlaying: Boolean,
  now: Long,
): ListeningMark =
  ListeningMark(
    playingSince = now.takeIf { isPlaying },
    unsyncedMs = mark.unsyncedMs + (mark.playingSince?.let { now - it } ?: 0),
  )
