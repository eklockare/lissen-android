package org.grakovne.lissen.ui.adaptive.tv.player

/**
 * A start position that the library long-press panel hands to the TV player: "play from the
 * start" and "start from a time". The player route has no position argument, and the route is
 * shared with the phone, so the TV side passes it here instead.
 */
object TvPendingStart {
  /** A position not used by then (for example, the item failed to load) is dropped. */
  private const val MAX_AGE_MS = 120_000L

  private data class Pending(
    val itemId: String,
    val positionSeconds: Double,
    val createdAt: Long,
  )

  private var pending: Pending? = null

  fun set(
    itemId: String,
    positionSeconds: Double,
    now: Long = System.currentTimeMillis(),
  ) {
    pending = Pending(itemId, positionSeconds, now)
  }

  /** The position for [itemId], once; null when there is none or it is too old. */
  fun take(
    itemId: String,
    now: Long = System.currentTimeMillis(),
  ): Double? {
    val current = pending?.takeIf { it.itemId == itemId } ?: return null
    pending = null
    return current.positionSeconds.takeIf { now - current.createdAt <= MAX_AGE_MS }
  }
}

/**
 * Reads "h:mm:ss", "h:mm", or a plain number of minutes. ".", "," and spaces also separate
 * the parts, because a TV number keyboard often has no ":". Returns seconds, or null when the
 * text is not a time.
 */
internal fun parseTvStartTime(text: String): Double? {
  val parts = text.trim().split(':', '.', ',', ' ').filter { it.isNotEmpty() }
  if (parts.isEmpty() || parts.size > 3) return null

  val numbers = parts.map { it.toLongOrNull()?.takeIf { value -> value >= 0 } ?: return null }

  val seconds =
    when (numbers.size) {
      1 -> {
        numbers[0] * 60
      }

      2 -> {
        if (numbers[1] >= 60) return null
        numbers[0] * 3600 + numbers[1] * 60
      }

      else -> {
        if (numbers[1] >= 60 || numbers[2] >= 60) return null
        numbers[0] * 3600 + numbers[1] * 60 + numbers[2]
      }
    }

  return seconds.toDouble()
}

/** Formats [seconds] as "h:mm", the input format of [parseTvStartTime]. */
internal fun formatTvStartTime(seconds: Double): String {
  val total = seconds.toLong().coerceAtLeast(0)
  return "%d:%02d".format(total / 3600, (total % 3600) / 60)
}
