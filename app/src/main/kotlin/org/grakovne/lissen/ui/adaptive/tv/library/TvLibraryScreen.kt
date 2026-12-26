package org.grakovne.lissen.ui.adaptive.tv.library

import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SyncProblem
import androidx.compose.material.icons.outlined.Tune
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.paging.LoadState
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.tv.material3.Icon
import androidx.tv.material3.IconButton
import androidx.tv.material3.LocalContentColor
import androidx.tv.material3.Text
import coil3.ImageLoader
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.launch
import org.grakovne.lissen.R
import org.grakovne.lissen.common.LibraryGrouping
import org.grakovne.lissen.common.LibraryOrderingConfiguration
import org.grakovne.lissen.common.NetworkService
import org.grakovne.lissen.domain.LibraryEntry
import org.grakovne.lissen.domain.LibraryType
import org.grakovne.lissen.domain.RecentBook
import org.grakovne.lissen.ui.adaptive.tv.TV_CARD_SPACING
import org.grakovne.lissen.ui.adaptive.tv.TV_CARD_WIDTH
import org.grakovne.lissen.ui.adaptive.tv.TV_OVERSCAN_HORIZONTAL
import org.grakovne.lissen.ui.adaptive.tv.TV_OVERSCAN_VERTICAL
import org.grakovne.lissen.ui.adaptive.tv.TV_SECTION_SPACING
import org.grakovne.lissen.ui.adaptive.tv.sync.tvProgressSyncCoordinator
import org.grakovne.lissen.ui.adaptive.tv.sync.tvServerMirror
import org.grakovne.lissen.ui.extensions.withMinimumTime
import org.grakovne.lissen.ui.navigation.AppNavigationService
import org.grakovne.lissen.ui.screens.common.RequestLocalNetworkPermission
import org.grakovne.lissen.ui.screens.common.RequestNotificationPermissions
import org.grakovne.lissen.ui.screens.library.refreshLibraryContent
import org.grakovne.lissen.viewmodel.CachingModelView
import org.grakovne.lissen.viewmodel.LibrarySettingsViewModel
import org.grakovne.lissen.viewmodel.LibraryViewModel
import org.grakovne.lissen.viewmodel.PlayerViewModel
import timber.log.Timber

/**
 * 10-foot library screen: continue-listening row plus a cover grid of focusable cards. Reuses
 * the phone ViewModels untouched — presentation only. No touch affordances: refresh happens on
 * entry and via a focusable action, search via a focusable text field.
 */
@Composable
fun TvLibraryScreen(
  navController: AppNavigationService,
  libraryViewModel: LibraryViewModel = hiltViewModel(),
  playerViewModel: PlayerViewModel = hiltViewModel(),
  settingsViewModel: LibrarySettingsViewModel = hiltViewModel(),
  cachingModelView: CachingModelView = hiltViewModel(),
  imageLoader: ImageLoader,
  networkService: NetworkService,
  linkedSearchToken: String? = null,
) {
  val context = LocalContext.current
  val coroutineScope = rememberCoroutineScope()

  val recentBooks: List<RecentBook> by libraryViewModel.recentBooks.collectAsState()
  val searchRequested by libraryViewModel.searchRequested.collectAsState()
  val searchToken by libraryViewModel.searchToken.collectAsState()
  val preferredLibrary by settingsViewModel.preferredLibrary.collectAsState()
  val preparingError by playerViewModel.preparingError.collectAsState()
  val groups by libraryViewModel.groups.collectAsState()
  val forceCache by cachingModelView.forceCache.collectAsState(false)
  val loadedBook by playerViewModel.book.collectAsState()
  val libraryGrouping by settingsViewModel.libraryGrouping.collectAsState(LibraryGrouping.NONE)
  var optionsVisible by remember { mutableStateOf(false) }
  var actionTarget by remember { mutableStateOf<TvActionTarget?>(null) }
  var serverSyncVisible by remember { mutableStateOf(false) }
  var serverSyncWorking by remember { mutableStateOf(false) }
  var serverSyncFailed by remember { mutableStateOf(false) }
  var serverSyncBlocked by remember { mutableStateOf(false) }

  // While "replace with the server" runs, its panel stays and nothing else may push or open.
  fun openActions(target: TvActionTarget) {
    if (serverSyncWorking) return
    optionsVisible = false
    serverSyncVisible = false
    actionTarget = target
  }

  var refreshing by remember { mutableStateOf(false) }
  var currentLibraryId by rememberSaveable { mutableStateOf("") }
  var localCacheUpdatedAt by rememberSaveable { mutableStateOf(0L) }
  var currentOrdering by rememberSaveable(stateSaver = LibraryOrderingConfiguration.saver) {
    mutableStateOf(LibraryOrderingConfiguration.default)
  }

  val library = libraryViewModel.getPager(searchRequested).collectAsLazyPagingItems()
  val progressSyncCoordinator = tvProgressSyncCoordinator()
  val serverMirror = tvServerMirror()

  fun refreshContent() {
    if (refreshing || serverSyncWorking) return

    coroutineScope.launch {
      if (libraryViewModel.hasCredentials().not()) {
        navController.showLogin()
        return@launch
      }

      refreshing = true
      Timber.d("TV refresh: started")

      try {
        // A failed progress sync must not abort the refresh itself
        val syncResult = runCatching { progressSyncCoordinator.syncNewestWins().getOrThrow() }
        syncResult.onFailure { Timber.e(it, "TV refresh: progress sync failed") }

        val refreshResult =
          runCatching {
            withMinimumTime(500L) {
              listOf(
                async { settingsViewModel.fetchLibraries() },
                async { libraryViewModel.fetchRecentListening() },
              ).awaitAll()
              library.refresh()
            }
          }

        refreshResult.onFailure { Timber.e(it, "TV refresh: reload failed") }
        Timber.d("TV refresh: finished, sync=${syncResult.isSuccess} refresh=${refreshResult.isSuccess}")
      } finally {
        refreshing = false
      }
    }
  }

  // Reloads the grid and the continue-listening row after a book's progress changed. The
  // open shelves stay open, unlike after a library option change.
  fun reloadAfterProgressChange() {
    coroutineScope.launch {
      refreshLibraryContent(
        refreshPaging = library::refresh,
        fetchLibraries = settingsViewModel::fetchLibraries,
        fetchRecentListening = libraryViewModel::fetchRecentListening,
      )
    }
  }

  // Reloads the grid after a library option changed, like the phone quick settings do.
  fun reloadLibrary() {
    libraryViewModel.resetGroupExpansion()
    coroutineScope.launch {
      refreshLibraryContent(
        refreshPaging = library::refresh,
        fetchLibraries = settingsViewModel::fetchLibraries,
        fetchRecentListening = libraryViewModel::fetchRecentListening,
      )
    }
  }

  val activity = LocalActivity.current

  // Mirrors the phone: Back closes the panel, then the search, and on the root screen moves
  // the app to the background instead of finishing the activity.
  BackHandler {
    when (tvLibraryBackAction(optionsVisible, searchRequested, linkedSearchToken != null)) {
      TvLibraryBackAction.CLOSE_OPTIONS -> optionsVisible = false
      TvLibraryBackAction.GO_BACK -> navController.goBack()
      TvLibraryBackAction.DISMISS_SEARCH -> libraryViewModel.dismissSearch()
      TvLibraryBackAction.MOVE_TO_BACKGROUND -> activity?.moveTaskToBack(true)
    }
  }

  // Same requests as the phone library: notifications (download progress) and, on Android 17+,
  // local network access, without which a LAN server is unreachable.
  RequestNotificationPermissions()

  // Android 17+ asks for local network access; without it a LAN server is unreachable.
  RequestLocalNetworkPermission(onGranted = { reloadLibrary() })

  LaunchedEffect(preparingError) {
    if (preparingError && cachingModelView.localCacheUsing().not()) {
      playerViewModel.clearPlayingBook()
    }
  }

  LaunchedEffect(Unit) {
    if (linkedSearchToken != null) {
      libraryViewModel.applyLinkedSearch(linkedSearchToken)
    }
  }

  // Mirrors the phone screen's on-entry refresh: reload when the library, ordering or local
  // cache changed since the last composition of this screen.
  LaunchedEffect(Unit) {
    val emptyContent = library.itemCount == 0
    val libraryChanged = currentLibraryId != settingsViewModel.fetchPreferredLibraryId()
    val orderingChanged = currentOrdering != settingsViewModel.fetchLibraryOrdering()

    val localCacheUsing = cachingModelView.localCacheUsing()
    val localCacheUpdated =
      cachingModelView.fetchLatestUpdate(currentLibraryId)?.let { it > localCacheUpdatedAt }
        ?: true

    if (libraryChanged) {
      libraryViewModel.resetGroupExpansion()
    }

    playerViewModel.updatePlayingItem()

    if (emptyContent || libraryChanged || orderingChanged || (localCacheUsing && localCacheUpdated)) {
      currentLibraryId = settingsViewModel.fetchPreferredLibraryId()
      currentOrdering = settingsViewModel.fetchLibraryOrdering()
      localCacheUpdatedAt = cachingModelView.fetchLatestUpdate(currentLibraryId) ?: 0L

      refreshLibraryContent(
        refreshPaging = library::refresh,
        fetchLibraries = settingsViewModel::fetchLibraries,
        fetchRecentListening = libraryViewModel::fetchRecentListening,
      )
    } else {
      settingsViewModel.fetchLibraries()
    }

    if (libraryViewModel.hasCredentials().not()) {
      navController.showLogin()
    }
  }

  val libraryTitle =
    remember(preferredLibrary) {
      when (libraryViewModel.fetchPreferredLibraryType()) {
        LibraryType.LIBRARY -> {
          libraryViewModel.fetchPreferredLibraryTitle()
            ?: context.getString(R.string.library_screen_library_title)
        }

        LibraryType.PODCAST -> {
          libraryViewModel.fetchPreferredLibraryTitle()
            ?: context.getString(R.string.library_screen_podcast_title)
        }
      }
    }

  val searchFieldFocusRequester = remember { FocusRequester() }
  val gridFocusRequester = remember { FocusRequester() }

  // A closed side panel took the focus with it: give it back to the last focused card.
  val panelOpen = optionsVisible || actionTarget != null || serverSyncVisible
  var panelWasOpen by remember { mutableStateOf(false) }
  LaunchedEffect(panelOpen) {
    if (panelWasOpen && panelOpen.not()) runCatching { gridFocusRequester.requestFocus() }
    panelWasOpen = panelOpen
  }
  val focusManager = LocalFocusManager.current

  Column(
    modifier =
      Modifier
        .fillMaxSize()
        .padding(
          horizontal = TV_OVERSCAN_HORIZONTAL,
          vertical = TV_OVERSCAN_VERTICAL,
        ),
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      modifier = Modifier.fillMaxWidth(),
    ) {
      Text(
        text = libraryTitle,
        style =
          MaterialTheme.typography.headlineMedium.copy(
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onBackground,
          ),
        maxLines = 1,
        modifier = Modifier.weight(1f),
      )

      // TV has no mini player: this is the way back to the loaded item.
      loadedBook?.let { book ->
        IconButton(onClick = { navController.showPlayer(book.id, book.title, book.subtitle) }) {
          Icon(
            imageVector = Icons.Outlined.PlayCircle,
            contentDescription = stringResource(R.string.player_screen_title),
          )
        }

        Spacer(modifier = Modifier.width(8.dp))
      }

      IconButton(
        onClick = {
          when (searchRequested) {
            true -> libraryViewModel.dismissSearch()
            false -> libraryViewModel.requestSearch()
          }
        },
      ) {
        Icon(
          imageVector = Icons.Outlined.Search,
          contentDescription = stringResource(R.string.a11y_search),
        )
      }

      Spacer(modifier = Modifier.width(8.dp))

      IconButton(onClick = { refreshContent() }) {
        when (refreshing) {
          true -> {
            CircularProgressIndicator(
              modifier = Modifier.size(20.dp),
              strokeWidth = 2.dp,
              // Inherit the tv-material button's content color, like the Icon branch does:
              // the phone scheme's onBackground can match the button container and vanish.
              color = LocalContentColor.current,
            )
          }

          false -> {
            Icon(
              imageVector = Icons.Outlined.Refresh,
              contentDescription = stringResource(R.string.a11y_refresh),
            )
          }
        }
      }

      Spacer(modifier = Modifier.width(8.dp))

      // Replace with the server: pulls the server progress and bookmarks, pushes nothing.
      IconButton(
        onClick = {
          // Opens during a refresh too: the confirm then says that a refresh is running.
          if (serverSyncWorking.not()) {
            actionTarget = null
            optionsVisible = false
            serverSyncFailed = false
            serverSyncBlocked = false
            serverSyncVisible = !serverSyncVisible
          }
        },
      ) {
        Icon(
          imageVector = Icons.Outlined.SyncProblem,
          contentDescription = stringResource(R.string.tv_server_sync_title),
        )
      }

      Spacer(modifier = Modifier.width(8.dp))

      IconButton(
        onClick = {
          if (serverSyncWorking.not()) {
            actionTarget = null
            serverSyncVisible = false
            optionsVisible = !optionsVisible
          }
        },
      ) {
        Icon(
          imageVector = Icons.Outlined.Tune,
          contentDescription = stringResource(R.string.library_quick_settings_grouping_title),
        )
      }

      Spacer(modifier = Modifier.width(8.dp))

      IconButton(onClick = { navController.showSettings() }) {
        Icon(
          imageVector = Icons.Outlined.Settings,
          contentDescription = stringResource(R.string.a11y_settings),
        )
      }
    }

    if (searchRequested) {
      Spacer(modifier = Modifier.height(TV_CARD_SPACING))

      OutlinedTextField(
        value = searchToken,
        onValueChange = { libraryViewModel.updateSearch(it) },
        singleLine = true,
        placeholder = { androidx.compose.material3.Text(stringResource(R.string.library_search_hint)) },
        modifier =
          Modifier
            .fillMaxWidth()
            .focusRequester(searchFieldFocusRequester)
            .onPreviewKeyEvent { event ->
              // Compose text fields hold d-pad focus on TV; move it down explicitly so the
              // remote can leave the search field for the results grid.
              when {
                event.type == KeyEventType.KeyDown && event.key == Key.DirectionDown -> {
                  focusManager.moveFocus(FocusDirection.Down)
                }

                event.type == KeyEventType.KeyDown && event.key == Key.DirectionUp -> {
                  focusManager.moveFocus(FocusDirection.Up)
                }

                else -> {
                  false
                }
              }
            },
      )

      LaunchedEffect(Unit) {
        searchFieldFocusRequester.requestFocus()
      }
    }

    Spacer(modifier = Modifier.height(TV_SECTION_SPACING))

    Row(modifier = Modifier.fillMaxSize()) {
      LazyVerticalGrid(
        columns = GridCells.Adaptive(TV_CARD_WIDTH),
        horizontalArrangement = Arrangement.spacedBy(TV_CARD_SPACING),
        verticalArrangement = Arrangement.spacedBy(TV_CARD_SPACING),
        contentPadding = PaddingValues(bottom = TV_OVERSCAN_VERTICAL),
        modifier =
          Modifier
            .weight(1f)
            .fillMaxSize()
            .focusRequester(gridFocusRequester)
            .focusRestorer(),
      ) {
        if (!searchRequested && recentBooks.isNotEmpty()) {
          item(key = "recent_title", span = { GridItemSpan(maxLineSpan) }) {
            TvSectionTitle(stringResource(R.string.library_screen_continue_listening_title))
          }

          item(key = "recent_books", span = { GridItemSpan(maxLineSpan) }) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(TV_CARD_SPACING)) {
              items(recentBooks.size, key = { "recent_${recentBooks[it].id}" }) { index ->
                val book = recentBooks[index]

                TvBookCard(
                  bookId = book.id,
                  title = book.title,
                  subtitle = book.author,
                  imageLoader = imageLoader,
                  onClick = { navController.showPlayer(book.id, book.title, book.subtitle) },
                  onLongClick = { openActions(TvActionTarget(book.id, book.title, book.subtitle)) },
                )
              }
            }
          }

          item(key = "library_title", span = { GridItemSpan(maxLineSpan) }) {
            Column {
              Spacer(modifier = Modifier.height(TV_CARD_SPACING))
              TvSectionTitle(libraryTitle)
            }
          }
        }

        val emptyMessage =
          tvLibraryEmptyMessage(
            searchRequested = searchRequested,
            searchBlank = searchToken.isBlank(),
            forceCache = forceCache,
            podcast = libraryViewModel.fetchPreferredLibraryType() == LibraryType.PODCAST,
            playlists = libraryGrouping == LibraryGrouping.PLAYLIST,
            hasNetwork = networkService.isNetworkAvailable(),
          )

        if (library.itemCount == 0 && (library.loadState.refresh is LoadState.Loading || emptyMessage != null)) {
          item(key = "library_state", span = { GridItemSpan(maxLineSpan) }) {
            when (library.loadState.refresh is LoadState.Loading) {
              true -> {
                CircularProgressIndicator(modifier = Modifier.size(32.dp), strokeWidth = 3.dp)
              }

              false -> {
                Text(
                  text = emptyMessage?.let { stringResource(it) }.orEmpty(),
                  style =
                    MaterialTheme.typography.bodyLarge.copy(
                      color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f),
                    ),
                )
              }
            }
          }
        }

        // Indexed loop instead of items(count) so an expanded group can add its shelf right
        // after its own card. peek() does not trigger paging loads.
        for (index in 0 until library.itemCount) {
          item(key = "library_item_$index") {
            val entry = library[index] ?: return@item

            TvLibraryEntryCard(
              entry = entry,
              imageLoader = imageLoader,
              expanded = entry.groupKey() in groups.expanded,
              onBookClick = { book -> navController.showPlayer(book.id, book.title, book.subtitle) },
              onGroupClick = { libraryViewModel.toggleGroup(entry) },
              onBookLongClick = { book -> openActions(TvActionTarget(book.id, book.title, book.subtitle)) },
            )
          }

          val entry = library.peek(index) ?: continue
          val groupKey = entry.groupKey() ?: continue
          if (groupKey !in groups.expanded) continue

          item(key = "library_group_$groupKey", span = { GridItemSpan(maxLineSpan) }) {
            TvGroupShelf(
              entry = entry,
              books = groups.books[groupKey].orEmpty(),
              loading = groupKey in groups.loading,
              imageLoader = imageLoader,
              navController = navController,
              onBookLongClick = { book -> openActions(TvActionTarget(book.id, book.title, book.subtitle)) },
            )
          }
        }
      }

      if (serverSyncVisible) {
        TvServerSyncPanel(
          working = serverSyncWorking,
          failed = serverSyncFailed,
          // Shown only while the refresh that blocked the confirm still runs.
          blockedByRefresh = serverSyncBlocked && refreshing,
          onConfirm = {
            // A running refresh pushes local progress: wait for it to end.
            if (serverSyncWorking) return@TvServerSyncPanel
            serverSyncBlocked = refreshing
            if (refreshing) return@TvServerSyncPanel
            serverSyncWorking = true
            serverSyncFailed = false
            coroutineScope.launch {
              val result = serverMirror.replaceWithServer()
              serverSyncWorking = false
              result
                .onSuccess {
                  serverSyncVisible = false
                  reloadAfterProgressChange()
                }.onFailure { serverSyncFailed = true }
            }
          },
          onCancel = { serverSyncVisible = false },
        )
      }

      actionTarget?.let { target ->
        TvItemActionsPanel(
          target = target,
          libraryType = libraryViewModel.fetchPreferredLibraryType(),
          navController = navController,
          libraryViewModel = libraryViewModel,
          cachingModelView = cachingModelView,
          onLinkedSearch = {
            actionTarget = null
            libraryViewModel.applyLinkedSearch(it)
          },
          onProgressChanged = { reloadAfterProgressChange() },
          onDownloadsDropped = { droppedId ->
            // Same as the player: the dropped item can no longer play from the cache.
            if (playerViewModel.book.value?.id == droppedId) playerViewModel.clearPlayingBook()
          },
          onClose = { actionTarget = null },
        )
      }

      if (optionsVisible) {
        TvLibraryOptionsPanel(
          settingsViewModel = settingsViewModel,
          libraryType = libraryViewModel.fetchPreferredLibraryType(),
          forceCache = forceCache,
          onForceCacheToggled = {
            cachingModelView.toggleCacheForce()
            playerViewModel.book.value?.let { book ->
              val representationMismatch = cachingModelView.localCacheUsing() != book.localProvided
              if (representationMismatch || playerViewModel.isPlaybackReady.value.not()) {
                playerViewModel.preparePlayback(book.id, book.libraryType)
              }
            }
            reloadLibrary()
          },
          onChanged = { reloadLibrary() },
        )
      }
    }
  }
}

@Composable
private fun TvSectionTitle(text: String) {
  Text(
    text = text,
    style =
      MaterialTheme.typography.titleLarge.copy(
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onBackground,
      ),
    maxLines = 1,
  )
}

internal enum class TvLibraryBackAction {
  CLOSE_OPTIONS,
  GO_BACK,
  DISMISS_SEARCH,
  MOVE_TO_BACKGROUND,
}

/** Back on the TV library: the options panel first, then the search, then the background. */
internal fun tvLibraryBackAction(
  optionsVisible: Boolean,
  searchRequested: Boolean,
  linkedSearch: Boolean,
): TvLibraryBackAction =
  when {
    optionsVisible -> TvLibraryBackAction.CLOSE_OPTIONS
    searchRequested && linkedSearch -> TvLibraryBackAction.GO_BACK
    searchRequested -> TvLibraryBackAction.DISMISS_SEARCH
    else -> TvLibraryBackAction.MOVE_TO_BACKGROUND
  }

/**
 * The message for an empty grid, in the phone's order, or null when none is shown (a search
 * with no text yet).
 */
internal fun tvLibraryEmptyMessage(
  searchRequested: Boolean,
  searchBlank: Boolean,
  forceCache: Boolean,
  podcast: Boolean,
  playlists: Boolean,
  hasNetwork: Boolean,
): Int? =
  when {
    searchRequested && searchBlank -> null
    searchRequested -> R.string.tv_library_search_no_results
    playlists && (forceCache || hasNetwork) -> R.string.no_playlists_yet
    forceCache && podcast -> R.string.the_offline_podcasts_is_empty
    forceCache -> R.string.the_offline_library_is_empty
    hasNetwork.not() -> R.string.no_internet_connection
    else -> R.string.the_library_is_empty
  }
