package io.github.rosgardius.qolissen.player

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import coil3.ImageLoader
import io.github.rosgardius.qolissen.covers.coversShown
import org.grakovne.lissen.domain.DetailedItem
import org.grakovne.lissen.domain.LibraryType
import org.grakovne.lissen.domain.SeekTime
import org.grakovne.lissen.ui.navigation.AppNavigationService
import org.grakovne.lissen.ui.screens.player.composable.BookCover
import org.grakovne.lissen.ui.screens.player.composable.TrackControlComposable
import org.grakovne.lissen.ui.screens.player.composable.TrackDetailsComposable
import org.grakovne.lissen.ui.screens.player.composable.placeholder.BookCoverPlaceholder
import org.grakovne.lissen.ui.screens.player.composable.placeholder.TrackControlPlaceholderComposable
import org.grakovne.lissen.ui.screens.player.composable.placeholder.TrackDetailsPlaceholderComposable
import org.grakovne.lissen.viewmodel.PlayerViewModel

private val MinCover = 110.dp
private val MaxCover = 480.dp
private val MaxControlsWidth = 600.dp

/** Under it (a phone on its side) the title takes one line, as in the two-pane player. */
private val LowHeight = 320.dp
private val BottomGap = 24.dp

/** Title, chapter, series and the controls: the height that is centred when there is no cover. */
private val UsualTextAndControls = 225.dp

/** What the player shows: the playing book, or placeholders of the same size until it is ready. */
class PlayerParts(
  val ready: Boolean,
  val book: DetailedItem?,
  val title: String,
  val subtitle: String?,
  val libraryType: LibraryType,
  val seekTime: SeekTime,
  val viewModel: PlayerViewModel,
  val imageLoader: ImageLoader,
  val navigation: AppNavigationService,
)

/**
 * The player with the chapters hidden, on the whole screen. Upright with a cover, the controls stand at the bottom,
 * the text and the cover fill the space above. Without covers the text and the controls are one group in the middle of
 * the height; the controls keep their place whatever the number of text lines, which grow upwards. On a wide screen
 * the cover is on the left, the text and the controls on the right; without covers they are one centred column.
 */
@Composable
fun PlayerWithoutChapters(
  parts: PlayerParts,
  wide: Boolean,
  modifier: Modifier = Modifier,
) {
  val covers = coversShown()

  BoxWithConstraints(
    contentAlignment = Alignment.Center,
    modifier = modifier.fillMaxSize(),
  ) {
    val bottomGap = if (covers) BottomGap else maxOf(BottomGap, (maxHeight - UsualTextAndControls) / 2)
    val sideways = wide && maxWidth > maxHeight
    val compact = maxHeight < LowHeight

    when {
      sideways && covers -> {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp),
        ) {
          Cover(parts, Modifier.weight(0.45f).fillMaxHeight().padding(vertical = 12.dp))
          DetailsAndControls(parts, compact, Modifier.weight(0.55f))
        }
      }

      sideways -> {
        DetailsAndControls(parts, compact, Modifier.widthIn(max = MaxControlsWidth))
      }

      else -> {
        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          modifier = Modifier.widthIn(max = MaxControlsWidth).fillMaxSize().padding(bottom = bottomGap),
        ) {
          Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = if (covers) Arrangement.Center else Arrangement.Bottom,
            modifier = Modifier.weight(1f).fillMaxWidth(),
          ) {
            if (covers) {
              Cover(parts, Modifier.weight(1f, fill = false).fillMaxWidth().padding(start = 24.dp, end = 24.dp, bottom = 16.dp))
            }

            Details(parts)
          }

          Spacer(Modifier.height(8.dp))
          Controls(parts)
        }
      }
    }
  }
}

/** The text over the controls, together in the middle of the height. */
@Composable
private fun DetailsAndControls(
  parts: PlayerParts,
  compact: Boolean,
  modifier: Modifier = Modifier,
) {
  Column(
    horizontalAlignment = Alignment.CenterHorizontally,
    modifier = modifier,
  ) {
    Column(Modifier.weight(1f, fill = false)) { Details(parts, compact) }
    Spacer(Modifier.height(8.dp))
    Controls(parts)
  }
}

@Composable
private fun Cover(
  parts: PlayerParts,
  modifier: Modifier = Modifier,
) {
  BoxWithConstraints(
    contentAlignment = Alignment.Center,
    modifier = modifier,
  ) {
    val side = minOf(maxWidth, maxHeight, MaxCover)

    when {
      side < MinCover -> Unit
      parts.ready -> BookCover(parts.book, parts.imageLoader, Modifier.size(side))
      else -> BookCoverPlaceholder(Modifier.size(side))
    }
  }
}

/** Scrolls when a low screen or a large font leaves it less than it needs. */
@Composable
private fun Details(
  parts: PlayerParts,
  compact: Boolean = false,
) {
  Column(
    horizontalAlignment = Alignment.CenterHorizontally,
    modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
  ) {
    if (parts.ready) {
      TrackDetailsComposable(
        libraryType = parts.libraryType,
        viewModel = parts.viewModel,
        imageLoader = parts.imageLoader,
        showCover = false,
        compact = compact,
      )
      PlayerProgressLines(parts.viewModel, parts.libraryType, parts.navigation)
    } else {
      TrackDetailsPlaceholderComposable(parts.title, parts.subtitle, showCover = false, compact = compact)
    }
  }
}

@Composable
private fun Controls(parts: PlayerParts) {
  if (parts.ready) {
    TrackControlComposable(viewModel = parts.viewModel, seekTime = parts.seekTime)
  } else {
    TrackControlPlaceholderComposable(seekTime = parts.seekTime)
  }
}

/** Without a cover the text and the controls of the upright player get some air above and below. */
@Composable
fun Modifier.coverlessSpacing(): Modifier = if (coversShown()) this else padding(top = 16.dp, bottom = 14.dp)
