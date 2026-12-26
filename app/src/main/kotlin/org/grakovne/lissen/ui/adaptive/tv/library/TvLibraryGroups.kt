package org.grakovne.lissen.ui.adaptive.tv.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import coil3.ImageLoader
import org.grakovne.lissen.R
import org.grakovne.lissen.domain.Book
import org.grakovne.lissen.domain.LibraryEntry
import org.grakovne.lissen.domain.PlaylistItem
import org.grakovne.lissen.ui.adaptive.tv.TV_CARD_SPACING
import org.grakovne.lissen.ui.navigation.AppNavigationService

/** The id that [org.grakovne.lissen.viewmodel.LibraryViewModel] uses for an expandable group. */
internal fun LibraryEntry.groupKey(): String? =
  when (this) {
    is LibraryEntry.BookEntry -> null
    is LibraryEntry.SeriesEntry -> id
    is LibraryEntry.AuthorEntry -> id
    is LibraryEntry.GenreEntry -> id
    is LibraryEntry.NarratorEntry -> id
    is LibraryEntry.PlaylistEntry -> id
  }

/**
 * One grid card for a library entry. A book opens the player. A group (series, author, genre,
 * narrator, playlist) toggles a shelf of its items below the card, like the phone's expandable rows.
 */
@Composable
internal fun TvLibraryEntryCard(
  entry: LibraryEntry,
  imageLoader: ImageLoader,
  expanded: Boolean,
  onBookClick: (Book) -> Unit,
  onGroupClick: () -> Unit,
  onBookLongClick: (Book) -> Unit = {},
) {
  val context = LocalContext.current

  fun count(value: Int): String {
    val plurals =
      when (entry) {
        is LibraryEntry.PlaylistEntry -> R.plurals.playlist_items_count
        else -> R.plurals.series_books_count
      }
    val text = context.resources.getQuantityString(plurals, value, value)

    return when (expanded) {
      true -> "▾ $text"
      false -> text
    }
  }

  when (entry) {
    is LibraryEntry.BookEntry -> {
      TvBookCard(
        bookId = entry.book.id,
        title = entry.book.title,
        subtitle = entry.book.author,
        imageLoader = imageLoader,
        onClick = { onBookClick(entry.book) },
        onLongClick = { onBookLongClick(entry.book) },
      )
    }

    is LibraryEntry.SeriesEntry -> {
      TvBookCard(
        bookId = entry.coverItemIds.firstOrNull() ?: entry.id,
        title = entry.title,
        subtitle = listOfNotNull(entry.author, count(entry.bookCount)).joinToString(" • "),
        imageLoader = imageLoader,
        onClick = onGroupClick,
      )
    }

    is LibraryEntry.AuthorEntry -> {
      TvBookCard(
        bookId = entry.id,
        title = entry.name,
        subtitle = count(entry.bookCount),
        imageLoader = imageLoader,
        onClick = onGroupClick,
      )
    }

    is LibraryEntry.GenreEntry -> {
      TvBookCard(
        bookId = entry.id,
        title = entry.name,
        subtitle = count(entry.bookCount),
        imageLoader = imageLoader,
        onClick = onGroupClick,
      )
    }

    is LibraryEntry.NarratorEntry -> {
      TvBookCard(
        bookId = entry.id,
        title = entry.name,
        subtitle = count(entry.bookCount),
        imageLoader = imageLoader,
        onClick = onGroupClick,
      )
    }

    is LibraryEntry.PlaylistEntry -> {
      TvBookCard(
        bookId = entry.coverItemIds.firstOrNull() ?: entry.id,
        title = entry.name,
        subtitle = count(entry.itemCount),
        imageLoader = imageLoader,
        onClick = onGroupClick,
      )
    }
  }
}

/** A full-width row with the items of an expanded group. */
@Composable
internal fun TvGroupShelf(
  entry: LibraryEntry,
  books: List<Book>,
  loading: Boolean,
  imageLoader: ImageLoader,
  navController: AppNavigationService,
  onBookLongClick: (Book) -> Unit = {},
) {
  val title =
    when (entry) {
      is LibraryEntry.BookEntry -> entry.book.title
      is LibraryEntry.SeriesEntry -> entry.title
      is LibraryEntry.AuthorEntry -> entry.name
      is LibraryEntry.GenreEntry -> entry.name
      is LibraryEntry.NarratorEntry -> entry.name
      is LibraryEntry.PlaylistEntry -> entry.name
    }

  Column(modifier = Modifier.padding(bottom = TV_CARD_SPACING)) {
    Text(
      text = title,
      style =
        MaterialTheme.typography.titleMedium.copy(
          fontWeight = FontWeight.SemiBold,
          color = MaterialTheme.colorScheme.onBackground,
        ),
      maxLines = 1,
    )

    Spacer(modifier = Modifier.height(8.dp))

    when {
      entry is LibraryEntry.PlaylistEntry -> {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(TV_CARD_SPACING)) {
          items(entry.items, key = { it.key() }) { item ->
            when (item) {
              is PlaylistItem.BookItem -> {
                TvBookCard(
                  bookId = item.book.id,
                  title = item.book.title,
                  subtitle = item.book.author,
                  imageLoader = imageLoader,
                  onClick = { navController.showPlayer(item.book.id, item.book.title, item.book.subtitle) },
                  onLongClick = { onBookLongClick(item.book) },
                )
              }

              is PlaylistItem.EpisodeItem -> {
                TvBookCard(
                  bookId = item.book.id,
                  title = item.title,
                  subtitle = item.book.title,
                  imageLoader = imageLoader,
                  onClick = {
                    navController.showPlayer(
                      item.book.id,
                      item.book.title,
                      item.book.subtitle,
                      chapterId = item.episodeId,
                    )
                  },
                  onLongClick = { onBookLongClick(item.book) },
                )
              }
            }
          }
        }
      }

      loading && books.isEmpty() -> {
        CircularProgressIndicator(
          modifier = Modifier.size(32.dp),
          strokeWidth = 3.dp,
        )
      }

      else -> {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(TV_CARD_SPACING)) {
          items(books, key = { it.id }) { book ->
            TvBookCard(
              bookId = book.id,
              title = book.title,
              subtitle = book.author,
              imageLoader = imageLoader,
              onClick = { navController.showPlayer(book.id, book.title, book.subtitle) },
              onLongClick = { onBookLongClick(book) },
            )
          }
        }
      }
    }
  }
}

private fun PlaylistItem.key(): String =
  when (this) {
    is PlaylistItem.BookItem -> "book_${book.id}"
    is PlaylistItem.EpisodeItem -> "episode_${book.id}_$episodeId"
  }
