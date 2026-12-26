package org.grakovne.lissen.ui.screens.library.composables

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.ImageLoader
import coil3.request.ImageRequest
import coil3.request.crossfade
import org.grakovne.lissen.R
import org.grakovne.lissen.domain.SimilarBook
import org.grakovne.lissen.ui.components.AsyncShimmeringImage
import org.grakovne.lissen.viewmodel.DiscoverSearchUiState
import org.grakovne.lissen.viewmodel.SimilarBooksUiState
import org.grakovne.lissen.viewmodel.WantState

/**
 * Discover mode of the library search: free-text Hardcover results; picking one shows its similar
 * row below (reusing [SimilarBooksRowComposable]). Built for books the user does not own.
 */
@Composable
fun DiscoverSearchComposable(
  results: DiscoverSearchUiState,
  selectedResult: SimilarBook?,
  similarState: SimilarBooksUiState,
  wantStates: Map<String, WantState>,
  onSelectResult: (SimilarBook) -> Unit,
  onWantClick: (SimilarBook) -> Unit,
  imageLoader: ImageLoader,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier =
      modifier
        .fillMaxWidth()
        .verticalScroll(rememberScrollState())
        .padding(vertical = 8.dp),
  ) {
    when (results) {
      DiscoverSearchUiState.Idle -> {
        Text(
          text = stringResource(R.string.discover_idle_hint),
          style = typography.bodyMedium,
          color = colorScheme.onBackground.copy(alpha = 0.6f),
          modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        )
      }

      DiscoverSearchUiState.Loading -> {
        Row(
          modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          CircularProgressIndicator(modifier = Modifier.size(24.dp))
          Spacer(Modifier.width(12.dp))
          Text(
            text = stringResource(R.string.discover_search_hint),
            style = typography.bodyMedium,
            color = colorScheme.onBackground.copy(alpha = 0.6f),
          )
        }
      }

      is DiscoverSearchUiState.Loaded -> {
        Column(modifier = Modifier.testTag("discoverResults")) {
          results.results.forEach { book ->
            DiscoverResultRowComposable(
              book = book,
              selected = book.hcId == selectedResult?.hcId,
              onClick = { onSelectResult(book) },
              imageLoader = imageLoader,
            )
          }
        }
      }

      DiscoverSearchUiState.Empty -> {
        Text(
          text = stringResource(R.string.discover_results_empty),
          style = typography.bodyMedium,
          color = colorScheme.onBackground.copy(alpha = 0.6f),
          modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        )
      }

      is DiscoverSearchUiState.Error -> {
        Text(
          text = stringResource(R.string.discover_results_error),
          style = typography.bodyMedium,
          color = colorScheme.error,
          modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        )
      }
    }

    selectedResult?.let { selected ->
      Spacer(Modifier.height(8.dp))

      SimilarBooksRowComposable(
        title = stringResource(R.string.discover_similar_title, selected.title),
        state = similarState,
        wantStates = wantStates,
        onWantClick = onWantClick,
        imageLoader = imageLoader,
      )
    }
  }
}

@Composable
private fun DiscoverResultRowComposable(
  book: SimilarBook,
  selected: Boolean,
  onClick: () -> Unit,
  imageLoader: ImageLoader,
) {
  val context = LocalContext.current

  val imageRequest =
    remember(book.hcId, book.coverUrl) {
      ImageRequest
        .Builder(context)
        .data(book.coverUrl)
        .crossfade(300)
        .build()
    }

  Row(
    verticalAlignment = Alignment.CenterVertically,
    modifier =
      Modifier
        .fillMaxWidth()
        .semantics(mergeDescendants = true) {}
        .clickable(role = Role.Button, onClick = onClick)
        .testTag("discoverResult_${book.hcId}")
        .padding(horizontal = 16.dp, vertical = 8.dp),
  ) {
    AsyncShimmeringImage(
      imageRequest = imageRequest,
      imageLoader = imageLoader,
      contentDescription = null,
      contentScale = ContentScale.FillBounds,
      modifier =
        Modifier
          .size(48.dp)
          .clip(RoundedCornerShape(4.dp)),
      error = painterResource(R.drawable.cover_fallback),
    )

    Spacer(Modifier.width(12.dp))

    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = book.title,
        style = typography.bodyMedium.copy(fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold),
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
      )

      val subtitle =
        listOfNotNull(
          book.author,
          book.releaseYear?.toString(),
        ).joinToString(" · ")

      if (subtitle.isNotBlank()) {
        Text(
          text = subtitle,
          style = typography.bodySmall,
          color = colorScheme.onBackground.copy(alpha = 0.6f),
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }

      book.rating?.let { rating ->
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(
            imageVector = Icons.Filled.Star,
            contentDescription = null,
            modifier = Modifier.size(12.dp),
            tint = colorScheme.onBackground.copy(alpha = 0.6f),
          )
          Spacer(Modifier.width(3.dp))
          Text(
            text = "%.1f".format(rating),
            style = typography.bodySmall,
            color = colorScheme.onBackground.copy(alpha = 0.6f),
          )
        }
      }
    }

    when {
      book.inLibrary -> {
        Spacer(Modifier.width(8.dp))
        Text(
          text = stringResource(R.string.similar_in_library),
          style = typography.labelSmall,
          color = colorScheme.primary,
        )
      }

      book.onWtr -> {
        Spacer(Modifier.width(8.dp))
        Text(
          text = stringResource(R.string.similar_want_to_read),
          style = typography.labelSmall,
          color = colorScheme.primary,
        )
      }
    }
  }
}
