package org.grakovne.lissen.persistence.preferences

import androidx.annotation.Keep
import com.squareup.moshi.JsonClass

@Keep
@JsonClass(generateAdapter = true)
internal data class TimerOptionDto(
  val type: String,
  val minutes: Int? = null,
  val count: Int? = null,
)
