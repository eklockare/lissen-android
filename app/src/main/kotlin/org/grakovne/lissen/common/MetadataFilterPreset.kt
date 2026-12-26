package org.grakovne.lissen.common

import androidx.annotation.Keep
import com.squareup.moshi.JsonClass

/**
 * A named, saved filter setup: the full [MetadataFilterState] (chip groups with selections and
 * per-group operators, global operator, query text) plus the two min-rating filters, so applying
 * a preset goes through exactly the same prefs the paging source reads as setting them by hand.
 */
@Keep
@JsonClass(generateAdapter = true)
data class MetadataFilterPreset(
  val name: String,
  val filter: MetadataFilterState,
  val minimumRating: Double = 0.0,
  val minimumAudibleRating: Double = 0.0,
)
