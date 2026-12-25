package org.grakovne.lissen.common

import androidx.annotation.Keep

@Keep
enum class LibraryOrderingOption {
  TITLE,
  AUTHOR,
  CREATED_AT,
  UPDATED_AT,

  // Plus-fork ratings have no server-side sort column; the paging source sorts these locally.
  SERVER_RATING,
  AUDIBLE_RATING,
}
