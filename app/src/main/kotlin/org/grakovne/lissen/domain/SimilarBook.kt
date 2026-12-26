package org.grakovne.lissen.domain

import androidx.annotation.Keep

/**
 * A book suggested by the ABS plus-fork's Hardcover proxy (similar books / discover).
 * Not an ABS library item: [hcId] is a Hardcover id, and the cover is a plain URL.
 */
@Keep
data class SimilarBook(
  val hcId: String,
  val title: String,
  val author: String? = null,
  val coverUrl: String? = null,
  val rating: Double? = null,
  val ratingsCount: Int? = null,
  val usersCount: Int? = null,
  val releaseYear: Int? = null,
  val inLibrary: Boolean = false,
  val onWtr: Boolean = false,
)

/** The "In library" badge replaces the "+" button: owned books need no want-to-read action. */
val SimilarBook.inLibraryBadge: Boolean
  get() = inLibrary

/** Already on the Hardcover Want to Read list: badge instead of the "+" button. */
val SimilarBook.onWtrBadge: Boolean
  get() = onWtr

/** The "+" (want to read) button is offered exactly when the book is neither owned nor on the WTR list. */
val SimilarBook.wantButtonVisible: Boolean
  get() = inLibrary.not() && onWtr.not()
