package io.github.rosgardius.qolissen.covers

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.valentinilk.shimmer.shimmer

/*
 * A carousel book without its cover is a few lines of text, too low for a finger. It becomes a filled card with
 * space around the text, all of it the touch target. With covers on, the modifiers here do nothing.
 */

/** The row of cards: all as high as the highest one. */
@Composable
fun Modifier.textCardRow(): Modifier = if (coversShown()) this else height(IntrinsicSize.Max)

/** The card itself; goes before the click, so that the ripple keeps to its shape. */
@Composable
fun Modifier.textCard(): Modifier =
  if (coversShown()) this else fillMaxHeight().clip(TextCardShape).background(colorScheme.surfaceContainer)

/** The space around the text, even to the eye; goes after the click, so that it belongs to the touch target. */
@Composable
fun Modifier.textCardPadding(): Modifier = if (coversShown()) this else padding(start = 8.dp, top = 14.dp, end = 8.dp, bottom = 18.dp)

/** A card while the books load. */
@Composable
fun TextCardPlaceholder(width: Dp) {
  Spacer(
    Modifier
      .width(width)
      .height(TextCardPlaceholderHeight)
      .clip(TextCardShape)
      .shimmer()
      .background(Color.Gray),
  )
}

private val TextCardShape = RoundedCornerShape(8.dp)

/** A card with one line for the title and one for the author. */
private val TextCardPlaceholderHeight = 96.dp
