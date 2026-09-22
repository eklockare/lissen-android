package org.grakovne.lissen.common

import androidx.annotation.Keep

/** Persisted by name — rename entries only with a preferences migration. */
@Keep
enum class LibraryOrderingOption(
  /** Direction applied when the option is first picked: newest/longest first where that is the useful end. */
  val defaultDirection: LibraryOrderingDirection,
) {
  TITLE(LibraryOrderingDirection.ASCENDING),
  AUTHOR(LibraryOrderingDirection.ASCENDING),

  /** ABS `addedAt` — "recently added" when descending. */
  CREATED_AT(LibraryOrderingDirection.DESCENDING),
  PUBLISHED_YEAR(LibraryOrderingDirection.DESCENDING),
  DURATION(LibraryOrderingDirection.ASCENDING),

  /** ABS `mtimeMs` — when the book's files last changed on disk. */
  UPDATED_AT(LibraryOrderingDirection.DESCENDING),
}
