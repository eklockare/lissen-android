package org.grakovne.lissen.ui.adaptive.tv.player

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.text.HtmlCompat
import androidx.tv.material3.Icon
import androidx.tv.material3.IconButton
import androidx.tv.material3.ListItem
import androidx.tv.material3.ListItemDefaults
import androidx.tv.material3.Text
import coil3.ImageLoader
import org.grakovne.lissen.R
import org.grakovne.lissen.common.EpisodeOrderingConfiguration
import org.grakovne.lissen.common.EpisodeOrderingOption
import org.grakovne.lissen.common.LibraryOrderingDirection
import org.grakovne.lissen.common.buildBookmarkTitle
import org.grakovne.lissen.domain.AllItemsDownloadOption
import org.grakovne.lissen.domain.Book
import org.grakovne.lissen.domain.CurrentItemDownloadOption
import org.grakovne.lissen.domain.DetailedItem
import org.grakovne.lissen.domain.DownloadOption
import org.grakovne.lissen.domain.FinishedSuggestion
import org.grakovne.lissen.domain.FinishedSuggestionSource
import org.grakovne.lissen.domain.LibraryType
import org.grakovne.lissen.domain.NumberItemDownloadOption
import org.grakovne.lissen.domain.RemainingItemsDownloadOption
import org.grakovne.lissen.playback.autoskip.AutoSkipConfiguration
import org.grakovne.lissen.ui.adaptive.tv.TV_CARD_SPACING
import org.grakovne.lissen.ui.adaptive.tv.TV_PANEL_TEXT_INSET
import org.grakovne.lissen.ui.adaptive.tv.library.TvBookCard
import org.grakovne.lissen.ui.adaptive.tv.tvSidePanel
import org.grakovne.lissen.ui.extensions.formatTime
import org.grakovne.lissen.ui.screens.common.makeText
import org.grakovne.lissen.ui.screens.player.composable.primaryAuthorName
import org.grakovne.lissen.ui.screens.player.composable.seriesName
import org.grakovne.lissen.viewmodel.PlayerViewModel

/** The side panels of the TV player. Only one is open at a time; they replace the phone's bottom sheets. */
internal enum class TvPlayerPanel {
  CHAPTERS,
  BOOKMARKS,
  OPTIONS,
  DOWNLOADS,
  INFO,
}

@Composable
internal fun tvPanelItemColors() =
  ListItemDefaults.colors(
    containerColor = Color.Transparent,
    contentColor = MaterialTheme.colorScheme.onBackground,
    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    focusedContentColor = MaterialTheme.colorScheme.onBackground,
    selectedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
    selectedContentColor = MaterialTheme.colorScheme.primary,
  )

@Composable
internal fun TvPanelTitle(text: String) {
  Text(
    text = text,
    style =
      MaterialTheme.typography.titleMedium.copy(
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onBackground,
      ),
    modifier = Modifier.padding(horizontal = TV_PANEL_TEXT_INSET, vertical = 8.dp),
  )
}

/** Bookmarks: create one at the current position, jump to one, or delete one. */
@Composable
internal fun TvBookmarksPanel(playerViewModel: PlayerViewModel) {
  val bookmarks by playerViewModel.bookmarks.collectAsState()
  val book by playerViewModel.book.collectAsState()
  val chapterIndex by playerViewModel.currentChapterIndex.collectAsState()
  val chapterPosition by playerViewModel.currentChapterPosition.collectAsState()

  val firstItemFocus = remember { FocusRequester() }
  val saveFocus = remember { FocusRequester() }
  val focusManager = LocalFocusManager.current

  // Null while not editing. Holds the title the user can accept or replace.
  var draftTitle by remember { mutableStateOf<TextFieldValue?>(null) }

  fun startDraft() {
    val chapterTitle =
      book
        ?.chapters
        ?.getOrNull(chapterIndex)
        ?.title
        .orEmpty()
    val title = buildBookmarkTitle(chapterTitle, chapterPosition)
    // Select the whole default title, so typing replaces it.
    draftTitle = TextFieldValue(text = title, selection = TextRange(0, title.length))
  }

  fun finishDraft(save: Boolean) {
    val title = draftTitle?.text?.trim()
    if (save) {
      playerViewModel.createBookmark(title?.takeIf { it.isNotEmpty() })
    }
    draftTitle = null
    runCatching { firstItemFocus.requestFocus() }
  }

  LaunchedEffect(draftTitle != null) {
    // Focus Save, not the field: one click accepts the default title without the keyboard.
    if (draftTitle != null) runCatching { saveFocus.requestFocus() }
  }

  LaunchedEffect(Unit) {
    playerViewModel.updateBookmarks()
    runCatching { firstItemFocus.requestFocus() }
  }

  LazyColumn(
    modifier =
      Modifier
        .tvSidePanel(),
    verticalArrangement = Arrangement.spacedBy(4.dp),
  ) {
    item(key = "title") { TvPanelTitle(stringResource(R.string.bookmarks_title)) }

    item(key = "create") {
      ListItem(
        selected = false,
        onClick = { if (draftTitle == null) startDraft() },
        colors = tvPanelItemColors(),
        modifier = Modifier.focusRequester(firstItemFocus),
        headlineContent = {
          Text(
            text = stringResource(R.string.bookmarks_create_bookmark),
            color = MaterialTheme.colorScheme.primary,
          )
        },
      )
    }

    draftTitle?.let { draft ->
      item(key = "draft_field") {
        OutlinedTextField(
          value = draft,
          onValueChange = { draftTitle = it },
          singleLine = true,
          keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
          keyboardActions = KeyboardActions(onDone = { finishDraft(save = true) }),
          modifier =
            Modifier
              .fillMaxWidth()
              .onPreviewKeyEvent { event ->
                // Compose text fields keep d-pad focus on TV; move it out explicitly.
                when {
                  event.type != KeyEventType.KeyDown -> false
                  event.key == Key.DirectionDown -> focusManager.moveFocus(FocusDirection.Down)
                  event.key == Key.DirectionUp -> focusManager.moveFocus(FocusDirection.Up)
                  else -> false
                }
              },
        )
      }

      item(key = "draft_save") {
        ListItem(
          selected = false,
          onClick = { finishDraft(save = true) },
          colors = tvPanelItemColors(),
          modifier = Modifier.focusRequester(saveFocus),
          headlineContent = {
            Text(
              text = stringResource(R.string.bookmarks_create_bookmark),
              color = MaterialTheme.colorScheme.primary,
            )
          },
        )
      }

      item(key = "draft_cancel") {
        ListItem(
          selected = false,
          onClick = { finishDraft(save = false) },
          colors = tvPanelItemColors(),
          headlineContent = { Text(stringResource(R.string.mini_player_action_close)) },
        )
      }
    }

    items(bookmarks, key = { "${it.libraryItemId}_${it.totalPosition}_${it.createdAt}" }) { bookmark ->
      Row(verticalAlignment = Alignment.CenterVertically) {
        ListItem(
          selected = false,
          onClick = { playerViewModel.setTotalPosition(bookmark.totalPosition) },
          colors = tvPanelItemColors(),
          modifier = Modifier.weight(1f),
          headlineContent = {
            Text(
              text = bookmark.title,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          },
          supportingContent = { Text(text = bookmark.totalPosition.toInt().formatTime(true)) },
        )

        IconButton(onClick = { playerViewModel.dropBookmark(bookmark) }) {
          Icon(
            imageVector = Icons.Outlined.DeleteOutline,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.error,
          )
        }
      }
    }
  }
}

/**
 * Per-item player options, like the phone's player settings sheet: auto-skip of the intro and
 * outro, and the episode order of a podcast. Each row cycles through presets on click.
 */
@Composable
internal fun TvPlayerOptionsPanel(
  ordering: EpisodeOrderingConfiguration?,
  orderingVisible: Boolean,
  orderingEnabled: Boolean,
  onOrderingChanged: (EpisodeOrderingConfiguration) -> Unit,
  autoSkip: AutoSkipConfiguration,
  onAutoSkipChanged: (AutoSkipConfiguration) -> Unit,
  onOpenSettings: () -> Unit,
) {
  val currentOrdering = ordering ?: EpisodeOrderingConfiguration.default
  val firstItemFocus = remember { FocusRequester() }

  LaunchedEffect(Unit) { runCatching { firstItemFocus.requestFocus() } }

  LazyColumn(
    modifier =
      Modifier
        .tvSidePanel(),
    verticalArrangement = Arrangement.spacedBy(4.dp),
  ) {
    item(key = "skip_title") { TvPanelTitle(stringResource(R.string.player_settings_auto_skip)) }

    item(key = "intro") {
      ListItem(
        selected = false,
        onClick = { onAutoSkipChanged(autoSkip.copy(introSeconds = nextSkip(autoSkip.introSeconds))) },
        colors = tvPanelItemColors(),
        modifier = Modifier.focusRequester(firstItemFocus),
        headlineContent = {
          Text(stringResource(R.string.player_settings_intro_value, skipLabel(autoSkip.introSeconds)))
        },
      )
    }

    item(key = "outro") {
      ListItem(
        selected = false,
        onClick = { onAutoSkipChanged(autoSkip.copy(outroSeconds = nextSkip(autoSkip.outroSeconds))) },
        colors = tvPanelItemColors(),
        headlineContent = {
          Text(stringResource(R.string.player_settings_outro_value, skipLabel(autoSkip.outroSeconds)))
        },
      )
    }

    if (orderingVisible) {
      item(key = "sort_title") { TvPanelTitle(stringResource(R.string.library_quick_settings_sort_title)) }

      item(key = "sort_option") {
        ListItem(
          selected = false,
          enabled = orderingEnabled,
          onClick = {
            val options = EpisodeOrderingOption.entries
            val next = options[(options.indexOf(currentOrdering.option) + 1) % options.size]
            onOrderingChanged(currentOrdering.copy(option = next))
          },
          colors = tvPanelItemColors(),
          headlineContent = { Text(episodeOrderingName(currentOrdering.option)) },
        )
      }

      item(key = "sort_direction") {
        ListItem(
          selected = false,
          enabled = orderingEnabled,
          onClick = {
            val next =
              when (currentOrdering.direction) {
                LibraryOrderingDirection.ASCENDING -> LibraryOrderingDirection.DESCENDING
                LibraryOrderingDirection.DESCENDING -> LibraryOrderingDirection.ASCENDING
              }
            onOrderingChanged(currentOrdering.copy(direction = next))
          },
          colors = tvPanelItemColors(),
          headlineContent = {
            Text(
              when (currentOrdering.direction) {
                LibraryOrderingDirection.ASCENDING -> stringResource(R.string.episode_ordering_ascending)
                LibraryOrderingDirection.DESCENDING -> stringResource(R.string.episode_ordering_descending)
              },
            )
          },
        )
      }
    }

    item(key = "settings") {
      ListItem(
        selected = false,
        onClick = onOpenSettings,
        colors = tvPanelItemColors(),
        headlineContent = { Text(stringResource(R.string.settings_screen_title)) },
      )
    }
  }
}

/**
 * Shown when a book finishes, like the phone's suggestion sheet: what to listen to next, from
 * the same series, the same author, or the library.
 */
@Composable
internal fun TvFinishedSuggestionPanel(
  book: DetailedItem,
  suggestion: FinishedSuggestion,
  imageLoader: ImageLoader,
  onCandidateClick: (Book) -> Unit,
  onSeeAll: () -> Unit,
  onDismiss: () -> Unit,
) {
  val firstItemFocus = remember { FocusRequester() }

  LaunchedEffect(Unit) { runCatching { firstItemFocus.requestFocus() } }

  LazyColumn(
    modifier =
      Modifier
        .tvSidePanel(),
    verticalArrangement = Arrangement.spacedBy(4.dp),
  ) {
    item(key = "title") { TvPanelTitle(stringResource(R.string.playing_finished_title)) }

    item(key = "more") {
      Text(
        text =
          when (suggestion.source) {
            FinishedSuggestionSource.SERIES -> stringResource(R.string.playing_finished_more_series, book.seriesName())
            FinishedSuggestionSource.AUTHOR -> stringResource(R.string.playing_finished_more_author, book.primaryAuthorName())
            FinishedSuggestionSource.LIBRARY -> stringResource(R.string.playing_finished_more_library)
          },
        style =
          MaterialTheme.typography.bodyMedium.copy(
            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f),
          ),
      )
    }

    item(key = "candidates") {
      LazyRow(
        horizontalArrangement = Arrangement.spacedBy(TV_CARD_SPACING),
        modifier = Modifier.padding(horizontal = TV_PANEL_TEXT_INSET, vertical = 8.dp),
      ) {
        items(suggestion.candidates, key = { it.id }) { candidate ->
          TvBookCard(
            bookId = candidate.id,
            title = candidate.title,
            subtitle = candidate.author,
            imageLoader = imageLoader,
            onClick = { onCandidateClick(candidate) },
            modifier =
              when (candidate == suggestion.candidates.first()) {
                true -> Modifier.focusRequester(firstItemFocus)
                false -> Modifier
              },
          )
        }
      }
    }

    item(key = "see_all") {
      ListItem(
        selected = false,
        onClick = onSeeAll,
        colors = tvPanelItemColors(),
        headlineContent = {
          Text(
            when (suggestion.source) {
              FinishedSuggestionSource.SERIES -> stringResource(R.string.playing_finished_see_all_series)
              FinishedSuggestionSource.AUTHOR -> stringResource(R.string.playing_finished_see_all_author)
              FinishedSuggestionSource.LIBRARY -> stringResource(R.string.playing_finished_see_all_library)
            },
          )
        },
      )
    }

    item(key = "dismiss") {
      ListItem(
        selected = false,
        onClick = onDismiss,
        colors = tvPanelItemColors(),
        headlineContent = { Text(stringResource(R.string.mini_player_action_close)) },
      )
    }
  }
}

/**
 * Downloads of the open item, like the phone's downloads sheet. The "next N" row uses the
 * chapter count saved in the download settings.
 */
@Composable
internal fun TvDownloadsPanel(
  libraryType: LibraryType,
  isForceCache: Boolean,
  hasCachedItems: Boolean,
  cachingInProgress: Boolean,
  initialNextCount: Int,
  maxNextCount: Int,
  onNextCountChanged: (Int) -> Unit,
  seriesAvailable: Boolean,
  onDownload: (DownloadOption) -> Unit,
  onDownloadSeries: () -> Unit,
  onStop: () -> Unit,
  onDrop: () -> Unit,
) {
  val context = LocalContext.current
  val firstItemFocus = remember { FocusRequester() }
  val downloadEnabled = isForceCache.not()
  val maxCount = maxNextCount.coerceAtLeast(1)
  var nextCount by remember { mutableStateOf(initialNextCount.coerceIn(1, maxCount)) }

  LaunchedEffect(Unit) { runCatching { firstItemFocus.requestFocus() } }

  LazyColumn(
    modifier =
      Modifier
        .tvSidePanel(),
    verticalArrangement = Arrangement.spacedBy(4.dp),
  ) {
    item(key = "title") {
      TvPanelTitle(
        when (libraryType) {
          LibraryType.LIBRARY -> stringResource(R.string.downloads_menu_download_book)
          LibraryType.PODCAST -> stringResource(R.string.downloads_menu_download_podcast)
        },
      )
    }

    val options =
      listOf(
        CurrentItemDownloadOption,
        NumberItemDownloadOption(nextCount),
        RemainingItemsDownloadOption,
        AllItemsDownloadOption,
      )

    item(key = "next_count") {
      ListItem(
        selected = false,
        enabled = downloadEnabled,
        onClick = {
          nextCount = nextDownloadCount(nextCount, maxCount)
          onNextCountChanged(nextCount)
        },
        colors = tvPanelItemColors(),
        headlineContent = {
          Text(
            when (libraryType) {
              LibraryType.LIBRARY -> stringResource(R.string.downloads_menu_download_option_next_chapters_label)
              LibraryType.PODCAST -> stringResource(R.string.downloads_menu_download_option_next_episodes_label)
            },
          )
        },
        supportingContent = { Text(nextCount.toString()) },
      )
    }

    options.forEachIndexed { index, option ->
      item(key = "option_$index") {
        ListItem(
          selected = false,
          enabled = downloadEnabled,
          onClick = { onDownload(option) },
          colors = tvPanelItemColors(),
          modifier =
            when (index) {
              0 -> Modifier.focusRequester(firstItemFocus)
              else -> Modifier
            },
          headlineContent = { Text(option.makeText(context, libraryType)) },
        )
      }
    }

    if (seriesAvailable && libraryType == LibraryType.LIBRARY) {
      item(key = "series") {
        ListItem(
          selected = false,
          enabled = downloadEnabled,
          onClick = onDownloadSeries,
          colors = tvPanelItemColors(),
          headlineContent = { Text(stringResource(R.string.downloads_menu_download_option_entire_series)) },
        )
      }
    }

    if (cachingInProgress) {
      item(key = "stop") {
        ListItem(
          selected = false,
          onClick = onStop,
          colors = tvPanelItemColors(),
          headlineContent = {
            Text(
              text = stringResource(R.string.downloads_menu_download_option_stop_downloads),
              color = MaterialTheme.colorScheme.error,
            )
          },
        )
      }
    }

    if (hasCachedItems) {
      item(key = "drop") {
        ListItem(
          selected = false,
          onClick = onDrop,
          colors = tvPanelItemColors(),
          headlineContent = {
            Text(
              text =
                when (libraryType) {
                  LibraryType.LIBRARY -> stringResource(R.string.downloads_menu_download_option_clear_chapters)
                  LibraryType.PODCAST -> stringResource(R.string.downloads_menu_download_option_clear_episodes)
                },
              color = MaterialTheme.colorScheme.error,
            )
          },
        )
      }
    }
  }
}

/**
 * Item details, like the phone's details sheet. Every row is focusable so the d-pad can
 * scroll the whole panel; series and author rows open a library search.
 */
@Composable
internal fun TvItemInfoPanel(
  book: DetailedItem?,
  libraryType: LibraryType,
  totalPosition: Double,
  onLinkedSearch: (String) -> Unit,
) {
  val firstItemFocus = remember { FocusRequester() }
  LaunchedEffect(Unit) { runCatching { firstItemFocus.requestFocus() } }

  val totalDuration = book?.chapters?.sumOf { it.duration }
  val paragraphs =
    remember(book?.abstract) {
      book
        ?.abstract
        ?.takeIf { it.isNotBlank() }
        ?.let { HtmlCompat.fromHtml(it.replace("\n", "<br>"), HtmlCompat.FROM_HTML_MODE_LEGACY).toString() }
        ?.split("\n")
        ?.map { it.trim() }
        ?.filter { it.isNotEmpty() }
        .orEmpty()
    }

  val rows =
    buildList {
      book?.series.orEmpty().forEach { series ->
        val label = series.name + (series.serialNumber?.takeIf { it.isNotBlank() }?.let { " #$it" } ?: "")
        add(TvInfoRow(null, label) { onLinkedSearch(series.name) })
      }
      book?.author?.takeIf { it.isNotEmpty() }?.let {
        add(TvInfoRow(R.string.playing_item_details_author, it) { onLinkedSearch(it) })
      }
      book?.narrator?.takeIf { it.isNotEmpty() }?.let { add(TvInfoRow(R.string.playing_item_details_narrator, it, null)) }
      if (libraryType == LibraryType.LIBRARY && totalDuration != null) {
        add(TvInfoRow(R.string.playing_item_details_duration, totalDuration.toInt().formatTime(), null))
        add(
          TvInfoRow(
            R.string.playing_item_details_time_remaining,
            (totalDuration - totalPosition).coerceAtLeast(0.0).toInt().formatTime(),
            null,
          ),
        )
      }
      book?.publisher?.takeIf { it.isNotEmpty() }?.let { add(TvInfoRow(R.string.playing_item_details_publisher, it, null)) }
      book?.year?.takeIf { it.isNotEmpty() }?.let { add(TvInfoRow(R.string.playing_item_details_year, it, null)) }
    }

  LazyColumn(
    modifier =
      Modifier
        .tvSidePanel(),
    verticalArrangement = Arrangement.spacedBy(4.dp),
  ) {
    item(key = "title") { TvPanelTitle(book?.title.orEmpty()) }

    rows.forEachIndexed { index, (labelRes, value, onClick) ->
      item(key = "row_$index") {
        ListItem(
          selected = false,
          onClick = { onClick?.invoke() },
          colors = tvPanelItemColors(),
          modifier =
            when (index) {
              0 -> Modifier.focusRequester(firstItemFocus)
              else -> Modifier
            },
          overlineContent = labelRes?.let { { Text(stringResource(it)) } },
          headlineContent = { Text(text = value, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        )
      }
    }

    paragraphs.forEachIndexed { index, paragraph ->
      item(key = "abstract_$index") {
        // Focusable, so the d-pad can scroll through a long description.
        ListItem(
          selected = false,
          onClick = {},
          colors = tvPanelItemColors(),
          modifier =
            when (rows.isEmpty() && index == 0) {
              true -> Modifier.focusRequester(firstItemFocus)
              false -> Modifier
            },
          headlineContent = { Text(text = paragraph, style = MaterialTheme.typography.bodyMedium) },
        )
      }
    }
  }
}

private data class TvInfoRow(
  val labelRes: Int?,
  val value: String,
  val onClick: (() -> Unit)? = null,
)

// Cycles 1, 2, 3, 5, 10, 20, 50, then the maximum, then back to 1.
internal fun nextDownloadCount(
  current: Int,
  max: Int,
): Int {
  val steps = (DOWNLOAD_COUNT_PRESETS.filter { it < max } + max).distinct()
  return steps.firstOrNull { it > current } ?: steps.first()
}

private val DOWNLOAD_COUNT_PRESETS = listOf(1, 2, 3, 5, 10, 20, 50)

@Composable
private fun skipLabel(seconds: Int): String =
  when (seconds) {
    0 -> stringResource(R.string.player_settings_skip_disabled)
    else -> seconds.formatTime()
  }

internal fun nextSkip(current: Int): Int {
  val index = SKIP_PRESETS_SECONDS.indexOfFirst { it > current }
  return if (index == -1) 0 else SKIP_PRESETS_SECONDS[index]
}

@Composable
private fun episodeOrderingName(option: EpisodeOrderingOption): String =
  when (option) {
    EpisodeOrderingOption.PUBLISHED_AT -> stringResource(R.string.episode_ordering_published_at_option)
    EpisodeOrderingOption.TITLE -> stringResource(R.string.settings_screen_library_ordering_title_option)
    EpisodeOrderingOption.SEASON -> stringResource(R.string.episode_ordering_season_option)
    EpisodeOrderingOption.EPISODE -> stringResource(R.string.episode_ordering_episode_option)
    EpisodeOrderingOption.FILE_NAME -> stringResource(R.string.episode_ordering_file_name_option)
  }

private val SKIP_PRESETS_SECONDS = listOf(0, 10, 15, 30, 45, 60, 90, 120, 180)
