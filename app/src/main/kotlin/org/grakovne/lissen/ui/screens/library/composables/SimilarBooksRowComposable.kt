package org.grakovne.lissen.ui.screens.library.composables

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.ImageLoader
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.valentinilk.shimmer.shimmer
import org.grakovne.lissen.R
import org.grakovne.lissen.domain.SimilarBook
import org.grakovne.lissen.domain.inLibraryBadge
import org.grakovne.lissen.domain.onWtrBadge
import org.grakovne.lissen.domain.wantButtonVisible
import org.grakovne.lissen.ui.adaptive.recentBookItemWidth
import org.grakovne.lissen.ui.components.AsyncShimmeringImage
import org.grakovne.lissen.viewmodel.SimilarBooksUiState
import org.grakovne.lissen.viewmodel.WantState

/**
 * Horizontal cover row of similar books (plus-fork proxy). Each card shows cover, title, author and
 * star rating; in-library books get an "In library" badge, the rest a "+" want-to-read button.
 */
@Composable
fun SimilarBooksRowComposable(
  title: String,
  state: SimilarBooksUiState,
  wantStates: Map<String, WantState>,
  onWantClick: (SimilarBook) -> Unit,
  imageLoader: ImageLoader,
  modifier: Modifier = Modifier,
) {
  Column(modifier = modifier.fillMaxWidth()) {
    Text(
      text = title,
      style = typography.titleMedium.copy(fontWeight = FontWeight.Bold),
      color = colorScheme.onBackground,
      modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
    )

    when (state) {
      SimilarBooksUiState.Idle -> {}

      SimilarBooksUiState.Loading -> {
        LazyRow(
          contentPadding = PaddingValues(horizontal = 16.dp),
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          items(4) { SimilarBookPlaceholderComposable() }
        }
      }

      is SimilarBooksUiState.Loaded -> {
        LazyRow(
          contentPadding = PaddingValues(horizontal = 16.dp),
          horizontalArrangement = Arrangement.spacedBy(12.dp),
          modifier = Modifier.testTag("similarBooksRow"),
        ) {
          items(state.books, key = { it.hcId }) { book ->
            SimilarBookCardComposable(
              book = book,
              wantState = wantStates[book.hcId] ?: WantState.IDLE,
              onWantClick = { onWantClick(book) },
              imageLoader = imageLoader,
            )
          }
        }
      }

      SimilarBooksUiState.Empty -> {
        Text(
          text = stringResource(R.string.similar_empty),
          style = typography.bodyMedium,
          color = colorScheme.onBackground.copy(alpha = 0.6f),
          modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        )
      }

      is SimilarBooksUiState.Error -> {
        Text(
          text = stringResource(R.string.similar_error),
          style = typography.bodyMedium,
          color = colorScheme.error,
          modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        )
      }
    }
  }
}

@Composable
private fun SimilarBookCardComposable(
  book: SimilarBook,
  wantState: WantState,
  onWantClick: () -> Unit,
  imageLoader: ImageLoader,
) {
  val context = LocalContext.current
  val itemWidth = recentBookItemWidth()

  val imageRequest =
    remember(book.hcId, book.coverUrl) {
      ImageRequest
        .Builder(context)
        .data(book.coverUrl)
        .crossfade(300)
        .build()
    }

  Column(
    modifier =
      Modifier
        .width(itemWidth)
        .testTag("similarBook_${book.hcId}"),
  ) {
    Box {
      AsyncShimmeringImage(
        imageRequest = imageRequest,
        imageLoader = imageLoader,
        contentDescription = null,
        contentScale = ContentScale.FillBounds,
        modifier =
          Modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .clip(RoundedCornerShape(8.dp)),
        error = painterResource(R.drawable.cover_fallback),
      )

      when {
        // Owned books carry a badge instead of the "+" button.
        book.inLibraryBadge -> {
          Surface(
            shape = RoundedCornerShape(6.dp),
            color = colorScheme.primaryContainer,
            modifier =
              Modifier
                .align(Alignment.TopEnd)
                .padding(4.dp)
                .testTag("similarInLibrary_${book.hcId}"),
          ) {
            Text(
              text = stringResource(R.string.similar_in_library),
              style = typography.labelSmall,
              color = colorScheme.onPrimaryContainer,
              modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            )
          }
        }

        // Already on the Want to Read list: badge instead of the "+" button.
        book.onWtrBadge -> {
          Surface(
            shape = RoundedCornerShape(6.dp),
            color = colorScheme.primary,
            modifier =
              Modifier
                .align(Alignment.TopEnd)
                .padding(4.dp)
                .testTag("similarOnWtr_${book.hcId}"),
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
            ) {
              Icon(
                imageVector = Icons.Outlined.Check,
                contentDescription = stringResource(R.string.similar_want_to_read),
                tint = colorScheme.onPrimary,
                modifier = Modifier.size(14.dp),
              )
              Spacer(Modifier.width(2.dp))
              Text(
                text = stringResource(R.string.similar_want_to_read),
                style = typography.labelSmall,
                color = colorScheme.onPrimary,
              )
            }
          }
        }

        book.wantButtonVisible -> {
          WantButtonComposable(
            hcId = book.hcId,
            wantState = wantState,
            onWantClick = onWantClick,
            modifier = Modifier.align(Alignment.TopEnd),
          )
        }
      }
    }

    Spacer(Modifier.height(6.dp))

    Text(
      text = book.title,
      style = typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
      maxLines = 2,
      overflow = TextOverflow.Ellipsis,
    )

    book.author?.takeIf { it.isNotBlank() }?.let {
      Text(
        text = it,
        style = typography.bodySmall,
        color = colorScheme.onBackground.copy(alpha = 0.6f),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }

    book.rating?.let { rating ->
      Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(top = 2.dp),
      ) {
        Icon(
          imageVector = Icons.Filled.Star,
          contentDescription = null,
          modifier = Modifier.size(14.dp),
          tint = colorScheme.onBackground.copy(alpha = 0.6f),
        )
        Spacer(Modifier.width(3.dp))
        Text(
          text = "%.1f".format(rating),
          style = typography.bodySmall,
          color = colorScheme.onBackground.copy(alpha = 0.6f),
          maxLines = 1,
        )
      }
    }
  }
}

/** The "+" button and its adding/added/error states, overlaid on the cover's top-end corner. */
@Composable
private fun WantButtonComposable(
  hcId: String,
  wantState: WantState,
  onWantClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  when (wantState) {
    WantState.ADDING -> {
      CircularProgressIndicator(
        modifier =
          modifier
            .padding(4.dp)
            .size(32.dp)
            .testTag("similarWantAdding_$hcId"),
        strokeWidth = 2.dp,
      )
    }

    WantState.ADDED -> {
      Surface(
        shape = RoundedCornerShape(6.dp),
        color = colorScheme.primary,
        modifier =
          modifier
            .padding(4.dp)
            .testTag("similarWantAdded_$hcId"),
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
        ) {
          Icon(
            imageVector = Icons.Outlined.Check,
            contentDescription = stringResource(R.string.similar_want_to_read),
            tint = colorScheme.onPrimary,
            modifier = Modifier.size(14.dp),
          )
          Spacer(Modifier.width(2.dp))
          Text(
            text = stringResource(R.string.similar_want_to_read),
            style = typography.labelSmall,
            color = colorScheme.onPrimary,
          )
        }
      }
    }

    // IDLE, ERROR and NO_WRITE_KEY all offer the "+" again (NO_WRITE_KEY also fires the toast).
    else -> {
      IconButton(
        onClick = onWantClick,
        modifier =
          modifier
            .padding(4.dp)
            .size(32.dp)
            .testTag("similarWantButton_$hcId"),
      ) {
        Icon(
          imageVector = Icons.Filled.Add,
          contentDescription = stringResource(R.string.similar_add_want),
          tint = colorScheme.onSurface,
        )
      }
    }
  }
}

@Composable
private fun SimilarBookPlaceholderComposable() {
  val itemWidth = recentBookItemWidth()

  Column(modifier = Modifier.width(itemWidth)) {
    Spacer(
      modifier =
        Modifier
          .fillMaxWidth()
          .aspectRatio(1f)
          .clip(RoundedCornerShape(8.dp))
          .shimmer()
          .background(Color.Gray),
    )

    Spacer(Modifier.height(6.dp))

    Spacer(
      modifier =
        Modifier
          .fillMaxWidth(0.8f)
          .height(12.dp)
          .clip(RoundedCornerShape(4.dp))
          .shimmer()
          .background(Color.Gray),
    )
  }
}
