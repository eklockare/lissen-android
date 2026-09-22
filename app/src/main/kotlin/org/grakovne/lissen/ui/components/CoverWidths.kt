package org.grakovne.lissen.ui.components

/**
 * Requested ABS cover widths by display role, in pixels.
 *
 * ABS can serve a width-bounded cover, which costs far less network, decode, and cache space than
 * the original. Values are generous enough for high-density screens at the size each surface
 * actually draws. The player and book details keep asking for the original, and downloaded covers
 * are always stored at full quality.
 */
object CoverWidths {
  /** Library list rows and other small list thumbnails. */
  const val LIST = 320

  /** Wider cards such as the Continue Listening carousel (~155dp, up to 4x density). */
  const val CARD = 640

  /** Mini player and other tiny thumbnails. */
  const val COMPACT = 192

  /** Member covers composed into a collection mosaic. */
  const val MOSAIC_MEMBER = 512
}
