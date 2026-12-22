package io.github.rosgardius.qolissen.widget

import android.content.Context
import org.grakovne.lissen.R

/** What a screen reader says on a widget: it stands on the home screen among those of other apps, so the app comes first. */
object WidgetLabels {
  /** The part of a widget that opens the app: "QoLissen, Book". */
  fun app(
    context: Context,
    bookTitle: String = "",
  ): String = appLabel(context.getString(R.string.app_name), bookTitle)

  /** A widget that is one button: "QoLissen: Pause, Book". */
  fun button(
    context: Context,
    action: String,
    bookTitle: String,
  ): String = appLabel("${context.getString(R.string.app_name)}: $action", bookTitle)

  private fun appLabel(
    start: String,
    bookTitle: String,
  ) = listOf(start, bookTitle).filter { it.isNotBlank() }.joinToString(", ")
}
