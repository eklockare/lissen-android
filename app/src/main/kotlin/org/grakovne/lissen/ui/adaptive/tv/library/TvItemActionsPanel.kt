package org.grakovne.lissen.ui.adaptive.tv.library

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.ListItem
import androidx.tv.material3.Text
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.grakovne.lissen.R
import org.grakovne.lissen.domain.CacheStatus
import org.grakovne.lissen.domain.DetailedItem
import org.grakovne.lissen.domain.LibraryEntry
import org.grakovne.lissen.domain.LibraryType
import org.grakovne.lissen.domain.downloadableSeries
import org.grakovne.lissen.playback.service.calculateChapterIndex
import org.grakovne.lissen.ui.adaptive.tv.TV_PANEL_TEXT_INSET
import org.grakovne.lissen.ui.adaptive.tv.player.TvDownloadsPanel
import org.grakovne.lissen.ui.adaptive.tv.player.TvItemInfoPanel
import org.grakovne.lissen.ui.adaptive.tv.player.TvPanelTitle
import org.grakovne.lissen.ui.adaptive.tv.player.TvPendingStart
import org.grakovne.lissen.ui.adaptive.tv.player.formatTvStartTime
import org.grakovne.lissen.ui.adaptive.tv.player.parseTvStartTime
import org.grakovne.lissen.ui.adaptive.tv.player.tvPanelItemColors
import org.grakovne.lissen.ui.adaptive.tv.tvSidePanel
import org.grakovne.lissen.ui.extensions.formatTime
import org.grakovne.lissen.ui.navigation.AppNavigationService
import org.grakovne.lissen.viewmodel.CachingModelView
import org.grakovne.lissen.viewmodel.LibraryViewModel

/** The book a long press opened the panel for. */
data class TvActionTarget(
  val id: String,
  val title: String,
  val subtitle: String?,
)

internal enum class TvActionsPage {
  MAIN,
  CHAPTERS,
  TIME,
  INFO,
  DOWNLOADS,
  SERIES,
  AUTHOR,
  NARRATOR,
}

/** The shelf group for a "more in this series / by this author / narrator" page. */
internal fun TvActionsPage.shelfEntry(item: DetailedItem): LibraryEntry? =
  when (this) {
    TvActionsPage.SERIES -> {
      item.series
        .firstOrNull { it.id != null }
        ?.let { LibraryEntry.SeriesEntry(it.id!!, it.name, item.author, 0, emptyList()) }
    }

    TvActionsPage.AUTHOR -> {
      item.authors.firstOrNull()?.let { LibraryEntry.AuthorEntry(it.id, it.name, 0) }
    }

    // Narrator books load by name; the id only keys the shelf cache.
    TvActionsPage.NARRATOR -> {
      item.narrator
        ?.split(',')
        ?.firstOrNull()
        ?.trim()
        ?.takeIf { it.isNotEmpty() }
        ?.let { LibraryEntry.NarratorEntry("tv_narrator_$it", it, 0) }
    }

    else -> {
      null
    }
  }

/** Which progress rows to show, from the server progress of a book. */
internal data class TvProgressRows(
  val markFinished: Boolean,
  val reset: Boolean,
  val removeFromContinue: Boolean,
)

internal fun tvProgressRows(
  podcast: Boolean,
  state: TvProgressState,
): TvProgressRows {
  val progress = (state as? TvProgressState.Loaded)?.progress
  return when {
    podcast || state !is TvProgressState.Loaded -> {
      TvProgressRows(markFinished = false, reset = false, removeFromContinue = false)
    }

    else -> {
      TvProgressRows(
        markFinished = progress?.isFinished != true,
        reset = progress != null,
        removeFromContinue = progress != null && progress.isFinished.not() && progress.hideFromContinueListening.not(),
      )
    }
  }
}

/**
 * The library long-press panel for one book: start it in several ways, show its info and
 * downloads, list more of its series, author or narrator, and change its server progress.
 * Back goes from a sub-page to the main page, then closes the panel.
 */
@Composable
internal fun TvItemActionsPanel(
  target: TvActionTarget,
  libraryType: LibraryType,
  navController: AppNavigationService,
  libraryViewModel: LibraryViewModel,
  cachingModelView: CachingModelView,
  onLinkedSearch: (String) -> Unit,
  onProgressChanged: () -> Unit,
  onDownloadsDropped: (String) -> Unit,
  onClose: () -> Unit,
) {
  val actions = tvItemProgressActions()
  val scope = rememberCoroutineScope()
  val podcast = libraryType == LibraryType.PODCAST

  var page by remember(target.id) { mutableStateOf(TvActionsPage.MAIN) }
  var item by remember(target.id) { mutableStateOf<DetailedItem?>(null) }
  var itemLoaded by remember(target.id) { mutableStateOf(false) }
  var progress by remember(target.id) { mutableStateOf<TvProgressState>(TvProgressState.Loading) }
  var confirmReset by remember(target.id) { mutableStateOf(false) }
  var working by remember(target.id) { mutableStateOf(false) }
  var failed by remember(target.id) { mutableStateOf(false) }
  var armed by remember(target.id) { mutableStateOf(false) }

  LaunchedEffect(target.id) {
    item = actions.fetchItem(target.id)
    itemLoaded = true
  }

  LaunchedEffect(target.id) {
    progress =
      when (podcast) {
        true -> TvProgressState.Unavailable
        false -> actions.fetchProgress(target.id)
      }
  }

  BackHandler {
    when (page) {
      TvActionsPage.MAIN -> onClose()
      else -> page = TvActionsPage.MAIN
    }
  }

  fun openPlayer(position: Double?) {
    position?.let { TvPendingStart.set(target.id, it) }
    onClose()
    navController.showPlayer(target.id, target.title, target.subtitle)
  }

  fun runProgressAction(action: suspend () -> Result<Unit>) {
    if (working) return
    working = true
    failed = false
    scope.launch {
      val result = action()
      working = false
      result
        .onSuccess {
          onProgressChanged()
          onClose()
        }.onFailure { failed = true }
    }
  }

  val currentItem = item
  val serverPosition = (progress as? TvProgressState.Loaded)?.progress?.currentTime ?: 0.0

  when (page) {
    TvActionsPage.INFO -> {
      TvItemInfoPanel(
        book = currentItem,
        libraryType = libraryType,
        totalPosition = serverPosition,
        onLinkedSearch = onLinkedSearch,
      )
      return
    }

    TvActionsPage.DOWNLOADS -> {
      currentItem?.let { book ->
        val cacheProgress by remember(book.id) { cachingModelView.getProgress(book.id) }.collectAsState()
        val hasCachedItems by remember(book.id) { cachingModelView.provideCacheState(book.id) }.collectAsState(initial = false)

        TvDownloadsPanel(
          libraryType = libraryType,
          isForceCache = cachingModelView.localCacheUsing(),
          hasCachedItems = hasCachedItems,
          cachingInProgress = cacheProgress.status is CacheStatus.Caching,
          initialNextCount = cachingModelView.getDownloadChaptersCount(),
          maxNextCount = (book.chapters.size - calculateChapterIndex(book, serverPosition)).coerceAtLeast(1),
          onNextCountChanged = { cachingModelView.saveDownloadChaptersCount(it) },
          seriesAvailable = book.downloadableSeries() != null,
          onDownload = { option ->
            cachingModelView.cache(mediaItem = book, currentPosition = serverPosition, option = option)
            page = TvActionsPage.MAIN
          },
          onDownloadSeries = {
            cachingModelView.cacheSeries(book)
            page = TvActionsPage.MAIN
          },
          onStop = {
            cachingModelView.stopCaching(book)
            page = TvActionsPage.MAIN
          },
          onDrop = {
            scope.launch {
              // Runs to the end even if the panel closes meanwhile.
              withContext(NonCancellable) { cachingModelView.dropCache(book.id) }
              onDownloadsDropped(book.id)
              onProgressChanged()
            }
            page = TvActionsPage.MAIN
          },
        )
      }
      return
    }

    else -> {
      Unit
    }
  }

  val firstItemFocus = remember(page) { FocusRequester() }
  LaunchedEffect(page, itemLoaded) { runCatching { firstItemFocus.requestFocus() } }

  LazyColumn(
    modifier =
      Modifier
        .tvSidePanel()
        .onPreviewKeyEvent { event ->
          // The panel opens while OK is still held from the long press. Its repeats and its
          // release must not click the row that just got the focus.
          val guard =
            tvSelectGuard(
              armed = armed,
              selectKey = event.isSelectKey(),
              keyUp = event.type == KeyEventType.KeyUp,
              repeatCount = event.nativeKeyEvent.repeatCount,
            )
          when (guard) {
            TvSelectGuard.PASS -> {
              false
            }

            TvSelectGuard.ARM_AND_PASS -> {
              armed = true
              false
            }

            TvSelectGuard.SWALLOW -> {
              true
            }

            TvSelectGuard.ARM_AND_SWALLOW -> {
              armed = true
              true
            }
          }
        },
    verticalArrangement = Arrangement.spacedBy(4.dp),
  ) {
    item(key = "title") {
      Text(
        text = target.title,
        style = MaterialTheme.typography.titleMedium,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.padding(horizontal = TV_PANEL_TEXT_INSET, vertical = 8.dp),
      )
    }

    when (page) {
      TvActionsPage.MAIN -> {
        tvActionsMainRows(
          podcast = podcast,
          item = currentItem,
          itemLoaded = itemLoaded,
          progressState = progress,
          confirmReset = confirmReset,
          working = working,
          failed = failed,
          firstItemFocus = firstItemFocus,
          onPage = { page = it },
          onPlayFromStart = { openPlayer(0.0) },
          onMarkFinished = { runProgressAction { actions.markFinished(target.id) } },
          onReset = {
            when (confirmReset) {
              true -> confirmReset = false
              false -> confirmReset = true
            }
          },
          onResetConfirmed = {
            confirmReset = false
            (progress as? TvProgressState.Loaded)?.progress?.let { server ->
              runProgressAction { actions.resetProgress(target.id, server.id) }
            }
          },
          onRemoveFromContinue = {
            (progress as? TvProgressState.Loaded)?.progress?.let { server ->
              runProgressAction { actions.removeFromContinueListening(target.id, server.id) }
            }
          },
          onClose = onClose,
        )
      }

      TvActionsPage.CHAPTERS -> {
        val chapters = currentItem?.chapters.orEmpty()

        item(key = "chapters_title") {
          TvPanelTitle(
            when (podcast) {
              true -> stringResource(R.string.player_screen_chapter_list_navigation_podcast)
              false -> stringResource(R.string.player_screen_chapter_list_navigation_library)
            },
          )
        }

        chapters.forEachIndexed { index, chapter ->
          item(key = "chapter_${chapter.id}") {
            ListItem(
              selected = false,
              enabled = chapter.available,
              onClick = {
                onClose()
                navController.showPlayer(target.id, target.title, target.subtitle, startInstantly = true, chapterId = chapter.id)
              },
              colors = tvPanelItemColors(),
              modifier = if (index == 0) Modifier.focusRequester(firstItemFocus) else Modifier,
              headlineContent = { Text(chapter.title, maxLines = 2, overflow = TextOverflow.Ellipsis) },
              supportingContent = { Text(chapter.start.toInt().formatTime()) },
            )
          }
        }
      }

      TvActionsPage.TIME -> {
        item(key = "time") {
          TvStartTimeField(
            initial = formatTvStartTime(serverPosition),
            duration = currentItem?.chapters?.sumOf { it.duration } ?: 0.0,
            focusRequester = firstItemFocus,
            onStart = { openPlayer(it) },
          )
        }
      }

      TvActionsPage.SERIES, TvActionsPage.AUTHOR, TvActionsPage.NARRATOR -> {
        currentItem?.let { book ->
          tvActionsShelfRows(
            page = page,
            book = book,
            libraryViewModel = libraryViewModel,
            firstItemFocus = firstItemFocus,
            onOpen = { other ->
              onClose()
              navController.showPlayer(other.id, other.title, other.subtitle)
            },
          )
        }
      }

      else -> {
        Unit
      }
    }
  }
}

private fun androidx.compose.foundation.lazy.LazyListScope.tvActionsMainRows(
  podcast: Boolean,
  item: DetailedItem?,
  itemLoaded: Boolean,
  progressState: TvProgressState,
  confirmReset: Boolean,
  working: Boolean,
  failed: Boolean,
  firstItemFocus: FocusRequester,
  onPage: (TvActionsPage) -> Unit,
  onPlayFromStart: () -> Unit,
  onMarkFinished: () -> Unit,
  onReset: () -> Unit,
  onResetConfirmed: () -> Unit,
  onRemoveFromContinue: () -> Unit,
  onClose: () -> Unit,
) {
  val rows = tvProgressRows(podcast, progressState)

  item(key = "play_start") {
    TvActionRow(
      text = stringResource(R.string.tv_item_action_play_from_start),
      onClick = onPlayFromStart,
      modifier = Modifier.focusRequester(firstItemFocus),
    )
  }

  if (itemLoaded.not()) {
    item(key = "loading") {
      CircularProgressIndicator(
        modifier = Modifier.padding(start = TV_PANEL_TEXT_INSET).size(24.dp),
        strokeWidth = 2.dp,
      )
    }
  }

  if (item != null) {
    item(key = "start_chapter") {
      TvActionRow(
        text =
          when (podcast) {
            true -> stringResource(R.string.tv_item_action_start_from_episode)
            false -> stringResource(R.string.tv_item_action_start_from_chapter)
          },
        onClick = { onPage(TvActionsPage.CHAPTERS) },
      )
    }

    item(key = "start_time") {
      TvActionRow(text = stringResource(R.string.tv_item_action_start_from_time), onClick = { onPage(TvActionsPage.TIME) })
    }

    item(key = "info") {
      TvActionRow(text = stringResource(R.string.tv_item_action_info), onClick = { onPage(TvActionsPage.INFO) })
    }

    item(key = "downloads") {
      TvActionRow(text = stringResource(R.string.player_screen_downloads_navigation), onClick = { onPage(TvActionsPage.DOWNLOADS) })
    }

    if (TvActionsPage.SERIES.shelfEntry(item) != null) {
      item(key = "series") {
        TvActionRow(text = stringResource(R.string.tv_item_action_more_in_series), onClick = { onPage(TvActionsPage.SERIES) })
      }
    }

    if (TvActionsPage.AUTHOR.shelfEntry(item) != null) {
      item(key = "author") {
        TvActionRow(text = stringResource(R.string.tv_item_action_more_by_author), onClick = { onPage(TvActionsPage.AUTHOR) })
      }
    }

    if (TvActionsPage.NARRATOR.shelfEntry(item) != null) {
      item(key = "narrator") {
        TvActionRow(text = stringResource(R.string.tv_item_action_more_by_narrator), onClick = { onPage(TvActionsPage.NARRATOR) })
      }
    }
  }

  if (podcast.not() && progressState is TvProgressState.Loading) {
    item(key = "progress_loading") {
      CircularProgressIndicator(
        modifier = Modifier.padding(start = TV_PANEL_TEXT_INSET).size(24.dp),
        strokeWidth = 2.dp,
      )
    }
  }

  if (rows.markFinished) {
    item(key = "finish") {
      TvActionRow(text = stringResource(R.string.tv_item_action_mark_finished), onClick = onMarkFinished, enabled = working.not())
    }
  }

  if (rows.removeFromContinue) {
    item(key = "hide") {
      TvActionRow(
        text = stringResource(R.string.tv_item_action_remove_from_continue),
        onClick = onRemoveFromContinue,
        enabled = working.not(),
      )
    }
  }

  if (rows.reset) {
    item(key = "reset") {
      TvActionRow(text = stringResource(R.string.tv_item_action_reset_progress), onClick = onReset, enabled = working.not())
    }

    // A second, explicit step, like logout: the server progress is deleted for good.
    if (confirmReset) {
      item(key = "reset_confirm") {
        TvActionRow(
          text = stringResource(R.string.tv_item_action_reset_confirm),
          onClick = onResetConfirmed,
          enabled = working.not(),
          error = true,
        )
      }
    }
  }

  if (failed) {
    item(key = "failed") {
      Text(
        text = stringResource(R.string.tv_item_action_failed),
        color = MaterialTheme.colorScheme.error,
        modifier = Modifier.padding(horizontal = TV_PANEL_TEXT_INSET, vertical = 8.dp),
      )
    }
  }

  item(key = "close") {
    TvActionRow(text = stringResource(R.string.mini_player_action_close), onClick = onClose)
  }
}

private fun androidx.compose.foundation.lazy.LazyListScope.tvActionsShelfRows(
  page: TvActionsPage,
  book: DetailedItem,
  libraryViewModel: LibraryViewModel,
  firstItemFocus: FocusRequester,
  onOpen: (org.grakovne.lissen.domain.Book) -> Unit,
) {
  val entry = page.shelfEntry(book) ?: return
  val key = entry.groupKey() ?: return

  item(key = "shelf_title") {
    TvPanelTitle(
      when (entry) {
        is LibraryEntry.SeriesEntry -> entry.title
        is LibraryEntry.AuthorEntry -> entry.name
        is LibraryEntry.NarratorEntry -> entry.name
        else -> ""
      },
    )
  }

  item(key = "shelf_books") {
    val groups by libraryViewModel.groups.collectAsState()
    LaunchedEffect(key) { libraryViewModel.prefetchGroup(entry) }

    val books = groups.books[key]
    var sawLoading by remember(key) { mutableStateOf(false) }
    LaunchedEffect(key in groups.loading) { if (key in groups.loading) sawLoading = true }

    when {
      tvShelfFailed(loaded = books != null, sawLoading = sawLoading, loading = key in groups.loading) -> {
        Text(
          text = stringResource(R.string.tv_item_action_list_failed),
          color = MaterialTheme.colorScheme.error,
          modifier = Modifier.padding(horizontal = TV_PANEL_TEXT_INSET, vertical = 8.dp),
        )
      }

      books == null -> {
        CircularProgressIndicator(modifier = Modifier.padding(start = TV_PANEL_TEXT_INSET).size(24.dp), strokeWidth = 2.dp)
      }

      else -> {
        androidx.compose.foundation.layout.Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
          books.forEachIndexed { index, other ->
            TvActionRow(
              text = other.title,
              supporting = other.author,
              onClick = { onOpen(other) },
              modifier = if (index == 0) Modifier.focusRequester(firstItemFocus) else Modifier,
            )
          }
        }

        LaunchedEffect(books.size) { runCatching { firstItemFocus.requestFocus() } }
      }
    }
  }
}

@Composable
private fun TvActionRow(
  text: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  supporting: String? = null,
  enabled: Boolean = true,
  error: Boolean = false,
) {
  ListItem(
    selected = false,
    enabled = enabled,
    onClick = onClick,
    colors = tvPanelItemColors(),
    modifier = modifier.fillMaxWidth(),
    headlineContent = {
      Text(
        text = text,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        color = if (error) MaterialTheme.colorScheme.error else androidx.compose.ui.graphics.Color.Unspecified,
      )
    },
    supportingContent = supporting?.let { { Text(it, maxLines = 1, overflow = TextOverflow.Ellipsis) } },
  )
}

/** "Start from a time": type h:mm on the on-screen keyboard, then start. */
@Composable
private fun TvStartTimeField(
  initial: String,
  duration: Double,
  focusRequester: FocusRequester,
  onStart: (Double) -> Unit,
) {
  val focusManager = LocalFocusManager.current
  // The whole text is selected, so typing replaces it, like the bookmark title.
  var text by remember { mutableStateOf(TextFieldValue(initial, TextRange(0, initial.length))) }
  var invalid by remember { mutableStateOf(false) }

  fun submit() {
    val seconds = parseTvStartTime(text.text)
    when {
      seconds == null || (duration > 0 && seconds > duration) -> invalid = true
      else -> onStart(seconds)
    }
  }

  androidx.compose.foundation.layout.Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    TvPanelTitle(stringResource(R.string.tv_item_action_start_from_time))

    OutlinedTextField(
      value = text,
      onValueChange = {
        text = it
        invalid = false
      },
      singleLine = true,
      isError = invalid,
      label = { androidx.compose.material3.Text(stringResource(R.string.tv_item_action_time_hint)) },
      supportingText =
        when {
          invalid -> {
            { androidx.compose.material3.Text(stringResource(R.string.tv_item_action_time_invalid)) }
          }

          duration > 0 -> {
            { androidx.compose.material3.Text(duration.toInt().formatTime()) }
          }

          else -> {
            null
          }
        },
      // Decimal: a number keyboard that also has "." to split hours and minutes.
      keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Go),
      keyboardActions = KeyboardActions(onGo = { submit() }),
      modifier =
        Modifier
          .fillMaxWidth()
          .focusRequester(focusRequester)
          .onPreviewKeyEvent { event ->
            // Compose text fields hold the d-pad focus on TV: move it explicitly.
            when {
              event.type == KeyEventType.KeyDown && event.key == Key.DirectionDown -> focusManager.moveFocus(FocusDirection.Down)
              event.type == KeyEventType.KeyDown && event.key == Key.DirectionUp -> focusManager.moveFocus(FocusDirection.Up)
              else -> false
            }
          },
    )

    TvActionRow(text = stringResource(R.string.tv_item_action_start), onClick = { submit() })
  }
}

/** The list load ended without books: it started loading, stopped, and has no result. */
internal fun tvShelfFailed(
  loaded: Boolean,
  sawLoading: Boolean,
  loading: Boolean,
): Boolean = loaded.not() && sawLoading && loading.not()

internal enum class TvSelectGuard {
  PASS,
  ARM_AND_PASS,
  SWALLOW,
  ARM_AND_SWALLOW,
}

/**
 * What to do with a key while the panel waits for the long-press OK to end. Until then
 * ("armed" is false), OK repeats are swallowed and its release is swallowed and arms the
 * panel. A fresh OK press (no repeat) means the button was already released: it arms and
 * passes. Other keys always pass, so the d-pad moves at once.
 */
internal fun tvSelectGuard(
  armed: Boolean,
  selectKey: Boolean,
  keyUp: Boolean,
  repeatCount: Int,
): TvSelectGuard =
  when {
    armed || selectKey.not() -> TvSelectGuard.PASS
    keyUp -> TvSelectGuard.ARM_AND_SWALLOW
    repeatCount == 0 -> TvSelectGuard.ARM_AND_PASS
    else -> TvSelectGuard.SWALLOW
  }

private fun androidx.compose.ui.input.key.KeyEvent.isSelectKey(): Boolean =
  key == Key.DirectionCenter || key == Key.Enter || key == Key.NumPadEnter
