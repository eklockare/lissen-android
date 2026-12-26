package org.grakovne.lissen.ui.adaptive.tv.library

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Card
import androidx.tv.material3.CardDefaults
import androidx.tv.material3.Text
import coil3.ImageLoader
import coil3.request.ImageRequest
import org.grakovne.lissen.R
import org.grakovne.lissen.ui.adaptive.tv.TV_CARD_WIDTH
import org.grakovne.lissen.ui.components.AsyncShimmeringImage
import org.grakovne.lissen.ui.components.BookCoverKey

/**
 * Focusable 10-foot cover card: cover art on top, title and an optional subtitle below.
 * tv-material's [Card] provides the visible focus scale and border out of the box; colors come
 * from the app's material3 theme so the TV screens stay on LissenTheme.
 */
@Composable
fun TvBookCard(
  bookId: String,
  title: String,
  subtitle: String?,
  imageLoader: ImageLoader,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  onLongClick: (() -> Unit)? = null,
) {
  val context = LocalContext.current

  val imageRequest =
    remember(bookId) {
      ImageRequest
        .Builder(context)
        .data(BookCoverKey(bookId))
        .build()
    }

  Card(
    onClick = onClick,
    onLongClick = onLongClick,
    modifier = modifier.width(TV_CARD_WIDTH),
    colors =
      CardDefaults.colors(
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onBackground,
        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        focusedContentColor = MaterialTheme.colorScheme.onBackground,
      ),
  ) {
    AsyncShimmeringImage(
      imageRequest = imageRequest,
      imageLoader = imageLoader,
      contentDescription = null,
      contentScale = ContentScale.FillBounds,
      modifier =
        Modifier
          .fillMaxWidth()
          .aspectRatio(1f),
      error = painterResource(R.drawable.cover_fallback),
    )

    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
      Text(
        text = title,
        style =
          MaterialTheme.typography.bodyMedium.copy(
            fontWeight = FontWeight.SemiBold,
          ),
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
      )

      subtitle
        ?.takeIf { it.isNotBlank() }
        ?.let {
          Text(
            text = it,
            style =
              MaterialTheme.typography.bodySmall.copy(
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f),
              ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
    }
  }
}
