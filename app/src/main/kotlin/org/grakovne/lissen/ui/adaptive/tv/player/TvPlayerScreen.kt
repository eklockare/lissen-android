package org.grakovne.lissen.ui.adaptive.tv.player

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.FastForward
import androidx.compose.material.icons.outlined.FastRewind
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.QueueMusic
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material.icons.outlined.SkipPrevious
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.withResumed
import androidx.tv.material3.Icon
import androidx.tv.material3.IconButton
import androidx.tv.material3.ListItem
import androidx.tv.material3.ListItemDefaults
import androidx.tv.material3.Text
import coil3.ImageLoader
import coil3.request.ImageRequest
import kotlinx.coroutines.launch
import org.grakovne.lissen.R
import org.grakovne.lissen.domain.CacheStatus
import org.grakovne.lissen.domain.CurrentEpisodeTimerOption
import org.grakovne.lissen.domain.DetailedItem
import org.grakovne.lissen.domain.DurationTimerOption
import org.grakovne.lissen.domain.FinishedSuggestionSource
import org.grakovne.lissen.domain.TimerOption
import org.grakovne.lissen.domain.downloadableSeries
import org.grakovne.lissen.playback.autoskip.AutoSkipConfiguration
import org.grakovne.lissen.playback.service.calculateChapterIndex
import org.grakovne.lissen.ui.adaptive.tv.TV_OVERSCAN_HORIZONTAL
import org.grakovne.lissen.ui.adaptive.tv.TV_OVERSCAN_VERTICAL
import org.grakovne.lissen.ui.adaptive.tv.TV_PANEL_WIDTH
import org.grakovne.lissen.ui.adaptive.tv.TV_SECTION_SPACING
import org.grakovne.lissen.ui.adaptive.tv.tvSidePanel
import org.grakovne.lissen.ui.adaptive.tv.tvWindowHeight
import org.grakovne.lissen.ui.adaptive.tv.tvWindowWidth
import org.grakovne.lissen.ui.components.AsyncShimmeringImage
import org.grakovne.lissen.ui.components.BookCoverKey
import org.grakovne.lissen.ui.extensions.formatTime
import org.grakovne.lissen.ui.navigation.AppNavigationService
import org.grakovne.lissen.ui.screens.player.composable.primaryAuthorName
import org.grakovne.lissen.ui.screens.player.composable.seriesName
import org.grakovne.lissen.ui.screens.player.isSortable
import org.grakovne.lissen.ui.screens.player.resolvePlayerContent
import org.grakovne.lissen.viewmodel.CachingModelView
import org.grakovne.lissen.viewmodel.FinishedSuggestionViewModel
import org.grakovne.lissen.viewmodel.PlaybackSettingsViewModel
import org.grakovne.lissen.viewmodel.PlayerViewModel

/**
 * 10-foot player: cover art on the left, metadata, a d-pad-driven progress bar and a focusable
 * transport row on the right, plus a chapter list panel instead of a bottom sheet. Media keys
 * are handled by the Media3 session — this screen only wires d-pad focus to the existing
 * [PlayerViewModel] actions.
 */
@Composable
fun TvPlayerScreen(
  navController: AppNavigationService,
  imageLoader: ImageLoader,
  bookId: String,
  bookTitle: String,
  bookSubtitle: String?,
  playInstantly: Boolean,
  chapterId: String? = null,
) {
  val context = LocalContext.current

  val playerViewModel: PlayerViewModel = hiltViewModel()
  val playbackSettingsViewModel: PlaybackSettingsViewModel = hiltViewModel()
  val cachingModelView: CachingModelView = hiltViewModel()
  val finishedSuggestionViewModel: FinishedSuggestionViewModel = hiltViewModel()

  val loadedBook by playerViewModel.book.collectAsState()
  val isPlaying by playerViewModel.isPlaying.collectAsState()
  val playbackReady by playerViewModel.isPlaybackReady.collectAsState()
  val preparingError by playerViewModel.preparingError.collectAsState()

  // Like the phone: show and act on the requested item only, never the previous one that is
  // still loaded while the new one prepares.
  val playerContent = resolvePlayerContent(bookId, loadedBook, playbackReady)
  val playingBook = playerContent.book
  val isPlaybackReady = playerContent.ready
  val currentChapterIndex by playerViewModel.currentChapterIndex.collectAsState()
  val currentChapterPosition by playerViewModel.currentChapterPosition.collectAsState()
  val currentChapterDuration by playerViewModel.currentChapterDuration.collectAsState()
  val playbackSpeed by playerViewModel.playbackSpeed.collectAsState()
  val timerOption by playerViewModel.timerOption.collectAsState()
  val timerRemaining by playerViewModel.timerRemaining.collectAsState()
  val seekTime by playbackSettingsViewModel.seekTime.collectAsState()

  var panel by remember { mutableStateOf<TvPlayerPanel?>(null) }

  val finishedBook by finishedSuggestionViewModel.finishedBook.collectAsState()
  val finishedSuggestion by finishedSuggestionViewModel.suggestion.collectAsState()
  val episodeOrdering by remember(bookId) { playerViewModel.episodeOrdering(bookId) }.collectAsState(initial = null)
  val autoSkip by remember(bookId) { playerViewModel.autoSkip(bookId) }
    .collectAsState(initial = AutoSkipConfiguration.disabled)

  LaunchedEffect(finishedBook?.id) {
    finishedBook?.id?.let(finishedSuggestionViewModel::load)
  }

  val cacheProgress by remember(bookId) { cachingModelView.getProgress(bookId) }.collectAsState()
  val hasCachedItems by remember(bookId) { cachingModelView.provideCacheState(bookId) }.collectAsState(initial = false)
  val totalPosition by playerViewModel.totalPosition.collectAsState()
  val downloadScope = rememberCoroutineScope()

  val activeSuggestion =
    finishedBook
      ?.takeIf { it.id == bookId }
      ?.let { book -> finishedSuggestion?.let { book to it } }

  val lifecycle = LocalLifecycleOwner.current.lifecycle

  val preferredLibraryType by playerViewModel.preferredLibraryType.collectAsState()
  var firstEntry by rememberSaveable { mutableStateOf(true) }

  // Mirrors the phone player's preparation flow.
  LaunchedEffect(Unit) {
    val useLocalCache = cachingModelView.localCacheUsing()

    if (playerViewModel.requiresBookPreparation(bookId, useLocalCache) &&
      playerViewModel.hasCredentials().not()
    ) {
      navController.showLogin()
      return@LaunchedEffect
    }

    lifecycle.withResumed {}

    playerViewModel.openBook(
      bookId = bookId,
      libraryType = playingBook?.takeIf { it.id == bookId }?.libraryType ?: preferredLibraryType,
      useLocalCache = useLocalCache,
      playInstantly = playInstantly && firstEntry,
      chapterId = chapterId.takeIf { firstEntry },
    )
    firstEntry = false
  }

  // A start position from the library long-press panel: seek once the item is ready, then play.
  LaunchedEffect(isPlaybackReady, playingBook?.id) {
    val book = playingBook ?: return@LaunchedEffect
    if (isPlaybackReady.not()) return@LaunchedEffect

    TvPendingStart.take(book.id)?.let { position ->
      val duration = book.chapters.sumOf { it.duration }
      playerViewModel.setTotalPosition(position.coerceIn(0.0, duration.coerceAtLeast(0.0)))
      if (playerViewModel.isPlaying.value.not()) playerViewModel.togglePlayPause()
    }
  }

  BackHandler(enabled = panel != null || activeSuggestion != null || playInstantly) {
    when {
      activeSuggestion != null -> finishedSuggestionViewModel.dismiss()
      panel != null -> panel = null
      else -> navController.showLibrary(clearHistory = true)
    }
  }

  val playPauseFocusRequester = remember { FocusRequester() }

  LaunchedEffect(isPlaybackReady) {
    if (isPlaybackReady && panel == null) {
      runCatching { playPauseFocusRequester.requestFocus() }
    }
  }

  val chapters = playingBook?.chapters.orEmpty()
  val chapterTitle = chapters.getOrNull(currentChapterIndex)?.title

  TvDimContainer(
    isPlaying = isPlaying,
    overlayTitle = playingBook?.title ?: bookTitle,
    overlayChapter = chapterTitle,
    overlayBookPosition = bookPositionLabel(totalPosition, chapters.sumOf { it.duration }),
    overlaySubtitle =
      "${currentChapterPosition.toInt().formatTime()} / " +
        currentChapterDuration.toInt().formatTime(),
    overlayRemaining =
      playingBook?.let {
        val chapterLeft = (currentChapterDuration - currentChapterPosition).coerceAtLeast(0.0)
        TvRemaining(
          bookSeconds = (chapters.sumOf { chapter -> chapter.duration } - totalPosition).coerceAtLeast(0.0),
          chapterSeconds = chapterLeft,
          speed = playbackSpeed,
          // An end-of-chapter timer stops with the chapter; a duration timer counts real time.
          sleepSeconds =
            when (timerOption) {
              null -> null
              is CurrentEpisodeTimerOption -> chapterLeft / playbackSpeed.coerceAtLeast(0.1f)
              else -> timerRemaining?.toDouble()
            },
        )
      },
  ) {
    Row(
      modifier =
        Modifier
          .fillMaxSize()
          .padding(
            horizontal = TV_OVERSCAN_HORIZONTAL,
            vertical = TV_OVERSCAN_VERTICAL,
          ),
      horizontalArrangement = Arrangement.spacedBy(TV_SECTION_SPACING),
    ) {
      // Cover: square, at most the safe height and 60% of the safe width. While a panel is
      // open and the window is too narrow for cover, controls and panel, the cover gives way.
      val safeWidth = tvWindowWidth - TV_OVERSCAN_HORIZONTAL * 2
      val coverSize = min(tvWindowHeight - TV_OVERSCAN_VERTICAL * 2, safeWidth * COVER_MAX_WIDTH_FRACTION)
      val panelOpen = panel != null || activeSuggestion != null
      val coverVisible = tvCoverVisible(panelOpen, coverSize, TV_PANEL_WIDTH, TV_SECTION_SPACING, safeWidth)

      val imageRequest =
        remember(bookId) {
          ImageRequest
            .Builder(context)
            .data(BookCoverKey(bookId))
            .build()
        }

      if (coverVisible) {
        AsyncShimmeringImage(
          imageRequest = imageRequest,
          imageLoader = imageLoader,
          contentDescription = null,
          contentScale = ContentScale.FillBounds,
          modifier =
            Modifier
              .size(coverSize)
              .clip(RoundedCornerShape(8.dp))
              .align(Alignment.CenterVertically),
          error = painterResource(R.drawable.cover_fallback),
        )
      }

      Column(
        modifier =
          Modifier
            .weight(1f)
            .fillMaxHeight(),
        verticalArrangement = Arrangement.Center,
      ) {
        Text(
          text = playingBook?.title ?: bookTitle,
          style =
            MaterialTheme.typography.headlineMedium.copy(
              fontWeight = FontWeight.SemiBold,
              color = MaterialTheme.colorScheme.onBackground,
            ),
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )

        if (preparingError) {
          Spacer(modifier = Modifier.height(8.dp))

          Text(
            text = stringResource(R.string.a11y_playback_error),
            style = MaterialTheme.typography.titleMedium.copy(color = MaterialTheme.colorScheme.error),
          )
        }

        (chapterTitle ?: bookSubtitle)
          ?.takeIf { it.isNotBlank() }
          ?.let {
            Spacer(modifier = Modifier.height(8.dp))

            Text(
              text = it,
              style =
                MaterialTheme.typography.titleMedium.copy(
                  color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f),
                ),
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }

        Spacer(modifier = Modifier.height(TV_SECTION_SPACING))

        TvSeekBar(
          position = currentChapterPosition,
          duration = currentChapterDuration,
          onSeekBack = { playerViewModel.rewind() },
          onSeekForward = { playerViewModel.forward() },
        )

        Spacer(modifier = Modifier.height(8.dp))

        Text(
          text =
            "${currentChapterPosition.toInt().formatTime()} / " +
              currentChapterDuration.toInt().formatTime(),
          style =
            MaterialTheme.typography.bodyMedium.copy(
              color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f),
            ),
        )

        Spacer(modifier = Modifier.height(TV_SECTION_SPACING))

        // Wraps onto a second line when the controls column is narrow.
        FlowRow(
          verticalArrangement = Arrangement.Center,
          itemVerticalAlignment = Alignment.CenterVertically,
        ) {
          IconButton(onClick = { playerViewModel.previousTrack() }) {
            Icon(
              imageVector = Icons.Outlined.SkipPrevious,
              contentDescription = stringResource(R.string.a11y_previous_track),
            )
          }

          IconButton(onClick = { playerViewModel.rewind() }) {
            Icon(
              imageVector = Icons.Outlined.FastRewind,
              contentDescription =
                stringResource(R.string.a11y_rewind_seconds, seekTime.rewind),
            )
          }

          IconButton(
            onClick = { playerViewModel.togglePlayPause() },
            modifier = Modifier.focusRequester(playPauseFocusRequester),
          ) {
            Icon(
              imageVector =
                when (isPlaying) {
                  true -> Icons.Outlined.Pause
                  false -> Icons.Outlined.PlayArrow
                },
              contentDescription =
                when (isPlaying) {
                  true -> stringResource(R.string.a11y_pause)
                  false -> stringResource(R.string.a11y_play)
                },
            )
          }

          IconButton(onClick = { playerViewModel.forward() }) {
            Icon(
              imageVector = Icons.Outlined.FastForward,
              contentDescription =
                stringResource(R.string.a11y_fast_forward_seconds, seekTime.forward),
            )
          }

          IconButton(onClick = { playerViewModel.nextTrack() }) {
            Icon(
              imageVector = Icons.Outlined.SkipNext,
              contentDescription = stringResource(R.string.a11y_next_track),
            )
          }

          Spacer(modifier = Modifier.width(TV_SECTION_SPACING))

          IconButton(
            onClick = {
              playerViewModel.setPlaybackSpeed(nextSpeed(playbackSpeed))
            },
          ) {
            Icon(
              imageVector = Icons.Outlined.Speed,
              contentDescription = null,
            )
          }

          Text(
            text = "×$playbackSpeed",
            style =
              MaterialTheme.typography.bodyMedium.copy(
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f),
              ),
          )

          Spacer(modifier = Modifier.width(TV_SECTION_SPACING))

          IconButton(
            onClick = { playerViewModel.setTimer(nextTimerOption(timerOption)) },
          ) {
            Icon(
              imageVector = Icons.Outlined.Bedtime,
              contentDescription = null,
              tint =
                when (timerOption) {
                  null -> androidx.tv.material3.LocalContentColor.current
                  else -> MaterialTheme.colorScheme.primary
                },
            )
          }

          Spacer(modifier = Modifier.width(TV_SECTION_SPACING))

          IconButton(onClick = { panel = panel.toggle(TvPlayerPanel.CHAPTERS) }) {
            Icon(
              imageVector = Icons.Outlined.QueueMusic,
              contentDescription = null,
            )
          }

          IconButton(onClick = { panel = panel.toggle(TvPlayerPanel.BOOKMARKS) }) {
            Icon(
              imageVector = Icons.Outlined.BookmarkBorder,
              contentDescription = stringResource(R.string.bookmarks_title),
            )
          }

          IconButton(onClick = { panel = panel.toggle(TvPlayerPanel.DOWNLOADS) }) {
            Icon(
              imageVector = Icons.Outlined.Download,
              contentDescription = stringResource(R.string.player_screen_downloads_navigation),
              tint =
                when (cacheProgress.status) {
                  is CacheStatus.Caching -> MaterialTheme.colorScheme.primary
                  else -> androidx.tv.material3.LocalContentColor.current
                },
            )
          }

          IconButton(onClick = { panel = panel.toggle(TvPlayerPanel.INFO) }) {
            Icon(
              imageVector = Icons.Outlined.Info,
              contentDescription = null,
            )
          }

          IconButton(onClick = { panel = panel.toggle(TvPlayerPanel.OPTIONS) }) {
            Icon(
              imageVector = Icons.Outlined.Tune,
              contentDescription = stringResource(R.string.player_settings_auto_skip),
            )
          }
        }
      }

      when {
        activeSuggestion != null -> {
          val (book, suggestion) = activeSuggestion

          TvFinishedSuggestionPanel(
            book = book,
            suggestion = suggestion,
            imageLoader = imageLoader,
            onCandidateClick = { candidate ->
              finishedSuggestionViewModel.dismiss()
              navController.showPlayer(candidate.id, candidate.title, candidate.subtitle, startInstantly = true)
            },
            onSeeAll = {
              finishedSuggestionViewModel.dismiss()
              when (suggestion.source) {
                FinishedSuggestionSource.SERIES -> navController.showLinkedSearch(book.seriesName())
                FinishedSuggestionSource.AUTHOR -> navController.showLinkedSearch(book.primaryAuthorName())
                FinishedSuggestionSource.LIBRARY -> navController.showLibrary()
              }
            },
            onDismiss = finishedSuggestionViewModel::dismiss,
          )
        }

        panel == TvPlayerPanel.CHAPTERS -> {
          TvChapterList(
            playingBook = playingBook,
            currentChapterIndex = currentChapterIndex,
            onChapterSelected = {
              playerViewModel.setChapter(it)
              panel = null
            },
            playerViewModel = playerViewModel,
          )
        }

        panel == TvPlayerPanel.BOOKMARKS -> {
          TvBookmarksPanel(playerViewModel = playerViewModel)
        }

        panel == TvPlayerPanel.DOWNLOADS -> {
          val book = playingBook
          val libraryType = book?.libraryType ?: preferredLibraryType
          val remaining =
            book
              ?.let { (it.chapters.size - calculateChapterIndex(it, totalPosition)).coerceAtLeast(1) }
              ?: 1

          TvDownloadsPanel(
            libraryType = libraryType,
            isForceCache = cachingModelView.localCacheUsing(),
            hasCachedItems = hasCachedItems,
            cachingInProgress = cacheProgress.status is CacheStatus.Caching,
            initialNextCount = cachingModelView.getDownloadChaptersCount(),
            maxNextCount = remaining,
            onNextCountChanged = { cachingModelView.saveDownloadChaptersCount(it) },
            seriesAvailable = book?.downloadableSeries() != null,
            onDownload = { option ->
              book?.let { cachingModelView.cache(mediaItem = it, currentPosition = totalPosition, option = option) }
              panel = null
            },
            onDownloadSeries = {
              book?.let { cachingModelView.cacheSeries(it) }
              panel = null
            },
            onStop = {
              book?.let { cachingModelView.stopCaching(it) }
              panel = null
            },
            onDrop = {
              panel = null
              book?.let {
                downloadScope.launch {
                  cachingModelView.dropCache(it.id)

                  // Same as the phone: the dropped item can no longer play from the cache.
                  playerViewModel.clearPlayingBook()
                  navController.showLibrary(true)
                }
              }
            },
          )
        }

        panel == TvPlayerPanel.INFO -> {
          TvItemInfoPanel(
            book = playingBook,
            libraryType = playingBook?.libraryType ?: preferredLibraryType,
            totalPosition = totalPosition,
            onLinkedSearch = {
              panel = null
              navController.showLinkedSearch(it)
            },
          )
        }

        panel == TvPlayerPanel.OPTIONS -> {
          TvPlayerOptionsPanel(
            ordering = episodeOrdering,
            orderingVisible = isSortable(playingBook, preferredLibraryType),
            orderingEnabled = remember(isPlaybackReady, playingBook, bookId) { playerViewModel.canReorderPlayingItem(bookId) },
            onOrderingChanged = { playerViewModel.setEpisodeOrdering(bookId, it) },
            autoSkip = autoSkip,
            onAutoSkipChanged = { playerViewModel.setAutoSkip(bookId, it) },
            onOpenSettings = {
              panel = null
              navController.showSettings()
            },
          )
        }
      }
    }
  }
}

internal fun TvPlayerPanel?.toggle(target: TvPlayerPanel): TvPlayerPanel? =
  when (this) {
    target -> null
    else -> target
  }

/**
 * Focusable progress bar: while focused, d-pad left/right seeks back/forward with the seek
 * amounts from the existing playback preferences.
 */
@Composable
private fun TvSeekBar(
  position: Double,
  duration: Double,
  onSeekBack: () -> Unit,
  onSeekForward: () -> Unit,
) {
  var focused by remember { mutableStateOf(false) }

  val borderColor =
    when (focused) {
      true -> MaterialTheme.colorScheme.primary
      false -> Color.Transparent
    }

  Box(
    modifier =
      Modifier
        .fillMaxWidth()
        .onFocusChanged { focused = it.isFocused }
        .onKeyEvent { event ->
          if (event.type != KeyEventType.KeyDown) {
            return@onKeyEvent false
          }

          when (event.key) {
            Key.DirectionLeft -> {
              onSeekBack()
              true
            }

            Key.DirectionRight -> {
              onSeekForward()
              true
            }

            else -> {
              false
            }
          }
        }.focusable()
        .border(2.dp, borderColor, RoundedCornerShape(8.dp))
        .padding(6.dp),
  ) {
    LinearProgressIndicator(
      progress = {
        when {
          duration > 0 -> (position / duration).toFloat().coerceIn(0f, 1f)
          else -> 0f
        }
      },
      color = MaterialTheme.colorScheme.primary,
      trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
      modifier =
        Modifier
          .fillMaxWidth()
          .height(6.dp),
    )
  }
}

@Composable
private fun TvChapterList(
  playingBook: DetailedItem?,
  currentChapterIndex: Int,
  onChapterSelected: (org.grakovne.lissen.domain.PlayingChapter) -> Unit,
  playerViewModel: PlayerViewModel,
) {
  val chapters = playingBook?.chapters.orEmpty()
  val listState = rememberLazyListState()

  LaunchedEffect(Unit) {
    if (currentChapterIndex in chapters.indices) {
      listState.scrollToItem(currentChapterIndex)
    }
  }

  LazyColumn(
    state = listState,
    modifier =
      Modifier
        .tvSidePanel(),
    verticalArrangement = Arrangement.spacedBy(4.dp),
  ) {
    items(chapters.size, key = { chapters[it].id }) { index ->
      val chapter = chapters[index]

      ListItem(
        selected = index == currentChapterIndex,
        onClick = { onChapterSelected(chapter) },
        enabled = chapter.available,
        colors =
          ListItemDefaults.colors(
            containerColor = Color.Transparent,
            contentColor = MaterialTheme.colorScheme.onBackground,
            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            focusedContentColor = MaterialTheme.colorScheme.onBackground,
            selectedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
            selectedContentColor = MaterialTheme.colorScheme.primary,
          ),
        headlineContent = {
          Text(
            text = chapter.title,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        },
        supportingContent = {
          Text(text = chapter.duration.toInt().formatTime())
        },
      )
    }
  }
}

internal fun nextSpeed(current: Float): Float {
  val presets = listOf(1f, 1.2f, 1.5f, 2f, 3f)
  val index = presets.indexOfFirst { it >= current }

  return when {
    index == -1 || index == presets.lastIndex -> presets.first()
    presets[index] > current -> presets[index]
    else -> presets[index + 1]
  }
}

internal fun nextTimerOption(current: TimerOption?): TimerOption? =
  when (current) {
    null -> {
      DurationTimerOption(TIMER_STEP_MINUTES)
    }

    is DurationTimerOption -> {
      when {
        current.duration >= TIMER_MAX_MINUTES -> null
        else -> DurationTimerOption(current.duration + TIMER_STEP_MINUTES)
      }
    }

    else -> {
      null
    }
  }

private const val TIMER_STEP_MINUTES = 15
private const val TIMER_MAX_MINUTES = 60

// "3:12:05 / 10:41:00 · 30%": the position in the whole book, for the dim overlay.
internal fun bookPositionLabel(
  position: Double,
  duration: Double,
): String? {
  if (duration <= 0.0) return null

  val percent = (position / duration * 100).toInt().coerceIn(0, 100)
  return "${position.toInt().formatTime()} / ${duration.toInt().formatTime()} · $percent%"
}

private const val COVER_MAX_WIDTH_FRACTION = 0.6f

// The narrowest the title, seek bar and buttons may get before the cover is hidden.
private val MIN_CONTROLS_WIDTH = 360.dp

/** The cover stays unless a panel is open and cover, controls and panel do not fit side by side. */
internal fun tvCoverVisible(
  panelOpen: Boolean,
  coverSize: Dp,
  panelWidth: Dp,
  spacing: Dp,
  safeWidth: Dp,
): Boolean = panelOpen.not() || coverSize + panelWidth + MIN_CONTROLS_WIDTH + spacing * 2 <= safeWidth
