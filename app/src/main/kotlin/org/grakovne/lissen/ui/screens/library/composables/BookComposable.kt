package org.grakovne.lissen.ui.screens.library.composables

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import org.grakovne.lissen.R
import org.grakovne.lissen.common.LibraryGrouping
import org.grakovne.lissen.domain.Book
import org.grakovne.lissen.domain.BookDownloadState
import org.grakovne.lissen.ui.components.AsyncShimmeringImage
import org.grakovne.lissen.ui.components.BookCoverKey
import org.grakovne.lissen.ui.components.CoverWidths
import org.grakovne.lissen.ui.components.DownloadStateIcon
import org.grakovne.lissen.ui.navigation.AppNavigationService

val LibraryItemCoverSize = 64.dp

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun BookComposable(
  book: Book,
  imageLoader: ImageLoader,
  navController: AppNavigationService,
  grouping: LibraryGrouping = LibraryGrouping.NONE,
  leading: (@Composable () -> Unit)? = null,
  downloadState: BookDownloadState = BookDownloadState.NotDownloaded,
  selectionMode: Boolean = false,
  selected: Boolean = false,
  onSelectToggle: () -> Unit = {},
  onLongClick: (() -> Unit)? = null,
) {
  val context = LocalContext.current

  val openLabel = stringResource(R.string.a11y_open)

  val imageRequest =
    remember(book.id) {
      ImageRequest
        .Builder(context)
        .data(BookCoverKey(book.id, CoverWidths.LIST))
        .build()
    }

  Row(
    modifier =
      Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(8.dp))
        .then(
          if (selected) {
            Modifier.background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f))
          } else {
            Modifier
          },
        ).semantics(mergeDescendants = true) {}
        .combinedClickable(
          onClickLabel = openLabel,
          role = Role.Button,
          onClick = {
            if (selectionMode) {
              onSelectToggle()
            } else {
              navController.showPlayer(book.id, book.title, book.subtitle)
            }
          },
          onLongClick = onLongClick,
        ).testTag("bookItem_${book.id}")
        .padding(horizontal = 4.dp, vertical = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    leading?.invoke()

    Box {
      AsyncShimmeringImage(
        imageRequest = imageRequest,
        imageLoader = imageLoader,
        contentDescription = null,
        contentScale = ContentScale.FillBounds,
        modifier =
          Modifier
            .size(LibraryItemCoverSize)
            .aspectRatio(1f)
            .clip(RoundedCornerShape(4.dp)),
        error = painterResource(R.drawable.cover_fallback),
      )

      if (selected) {
        Box(
          modifier =
            Modifier
              .matchParentSize()
              .clip(RoundedCornerShape(4.dp))
              .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.5f)),
          contentAlignment = Alignment.Center,
        ) {
          Box(
            modifier =
              Modifier
                .size(32.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary),
            contentAlignment = Alignment.Center,
          ) {
            Icon(
              imageVector = Icons.Filled.Check,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.onPrimary,
              modifier = Modifier.size(22.dp),
            )
          }
        }
      }
    }

    Spacer(Modifier.width(16.dp))

    Column(
      Modifier
        .weight(1f),
    ) {
      Column {
        Text(
          text = book.title,
          style =
            MaterialTheme.typography.bodyMedium.copy(
              fontWeight = FontWeight.SemiBold,
              color = MaterialTheme.colorScheme.onBackground,
            ),
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
      }

      BookMetadataComposable(book, grouping)
    }

    if (downloadState != BookDownloadState.NotDownloaded) {
      Spacer(Modifier.width(12.dp))
      DownloadStateIcon(
        downloadState = downloadState,
        size = 20.dp,
        contentDescription =
          when (downloadState) {
            is BookDownloadState.Downloaded -> stringResource(R.string.library_item_downloaded_indicator)
            is BookDownloadState.Downloading -> stringResource(R.string.library_item_downloading_indicator)
            is BookDownloadState.NotDownloaded -> null
          },
        modifier = Modifier.testTag("downloadedIndicator_${book.id}"),
      )
    }

    Spacer(Modifier.width(16.dp))
  }
}

@Composable
fun BookMetadataComposable(
  book: Book,
  grouping: LibraryGrouping = LibraryGrouping.NONE,
) {
  val series = book.series?.takeIf { it.isNotBlank() && grouping != LibraryGrouping.SERIES }
  val author = book.author?.takeIf { it.isNotBlank() && grouping != LibraryGrouping.AUTHOR }

  if (series != null || author != null) {
    Spacer(modifier = Modifier.height(2.dp))
  }

  author?.let {
    Text(
      text = it,
      style =
        MaterialTheme.typography.bodyMedium.copy(
          color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f),
        ),
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  }

  series?.let {
    Text(
      text = it,
      style =
        MaterialTheme.typography.bodyMedium.copy(
          color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f),
        ),
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  }
}
