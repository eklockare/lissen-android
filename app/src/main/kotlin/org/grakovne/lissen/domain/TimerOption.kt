package org.grakovne.lissen.domain

import androidx.annotation.Keep
import java.io.Serializable

sealed interface TimerOption : Serializable

class DurationTimerOption(
  val duration: Int,
) : TimerOption

data class ChaptersTimerOption(
  val chapters: Int,
) : TimerOption {
  init {
    require(chapters >= 1) { "Chapters timer must cover at least one chapter" }
  }
}

data object SmartTimerOption : TimerOption

@Keep
enum class TimerActivationSource {
  MANUAL,

  // auto-armed by the default timer, not necessarily at the bedtime boundary
  SCHEDULED,
}
