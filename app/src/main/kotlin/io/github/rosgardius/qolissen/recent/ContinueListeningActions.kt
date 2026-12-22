package io.github.rosgardius.qolissen.recent

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.rosgardius.qolissen.a11y.rememberFocusAfterRemoval
import io.github.rosgardius.qolissen.downloads.ui.ActionSubject
import io.github.rosgardius.qolissen.downloads.ui.BookActions
import io.github.rosgardius.qolissen.downloads.ui.BookActionsViewModel
import io.github.rosgardius.qolissen.downloads.ui.RowActions
import io.github.rosgardius.qolissen.downloads.ui.continueListeningTag
import io.github.rosgardius.qolissen.downloads.ui.rememberBookActions
import io.github.rosgardius.qolissen.ui.LocalHiltAvailable

/**
 * The actions of the cards of "Continue listening", [bookIds] in their order. A book whose progress was reset
 * or that was marked as finished goes to [onRemoved], as its card leaves the list, and the screen reader's focus goes to
 * the card that takes its place. A book marked elsewhere leaves without moving the focus.
 */
@Composable
fun rememberContinueListeningActions(
  bookIds: List<String>,
  onRemoved: (String) -> Unit,
): BookActions? {
  val focusAfter = rememberFocusAfterRemoval(bookIds.toSet())
  val shown by rememberUpdatedState(bookIds)

  DropMarkedElsewhere(onRemoved)

  return rememberBookActions { subject ->
    val removed = (subject as? ActionSubject.Book)?.itemId ?: return@rememberBookActions
    neighbour(shown, removed)?.let { focusAfter(removed, continueListeningTag(it)) }
    onRemoved(removed)
  }
}

@Composable
private fun DropMarkedElsewhere(onRemoved: (String) -> Unit) {
  if (LocalHiltAvailable.current.not()) return

  val viewModel: BookActionsViewModel = hiltViewModel()
  val left by viewModel.leftRecent.collectAsStateWithLifecycle()
  val drop by rememberUpdatedState(onRemoved)

  LaunchedEffect(left) {
    if (left.isEmpty()) return@LaunchedEffect
    left.forEach(drop)
    viewModel.onRecentDropped(left)
  }
}

fun BookActions.continueListening(
  itemId: String,
  title: String,
): RowActions? = row(ActionSubject.Book(itemId, title, inSeries = null, continueListening = true))

/** The card after [removed], or before it when it is the last. */
internal fun neighbour(
  ids: List<String>,
  removed: String,
): String? {
  val index = ids.indexOf(removed)
  if (index < 0) return null

  return ids.getOrNull(index + 1) ?: ids.getOrNull(index - 1)
}
