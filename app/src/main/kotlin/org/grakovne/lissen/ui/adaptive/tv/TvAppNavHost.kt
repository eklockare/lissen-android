package org.grakovne.lissen.ui.adaptive.tv

import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.media3.common.util.UnstableApi
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import coil3.ImageLoader
import org.grakovne.lissen.common.NetworkService
import org.grakovne.lissen.persistence.preferences.PlaybackPreferences
import org.grakovne.lissen.persistence.preferences.SessionPreferences
import org.grakovne.lissen.ui.adaptive.tv.library.TvLibraryScreen
import org.grakovne.lissen.ui.adaptive.tv.login.TvLoginScreen
import org.grakovne.lissen.ui.adaptive.tv.player.TvPlayerScreen
import org.grakovne.lissen.ui.adaptive.tv.settings.TvSettingsScreen
import org.grakovne.lissen.ui.adaptive.tv.sync.tvPlaybackProgressSync
import org.grakovne.lissen.ui.navigation.ARG_BOOK_ID
import org.grakovne.lissen.ui.navigation.ARG_BOOK_SUBTITLE
import org.grakovne.lissen.ui.navigation.ARG_BOOK_TITLE
import org.grakovne.lissen.ui.navigation.ARG_CHAPTER_ID
import org.grakovne.lissen.ui.navigation.ARG_LINKED_SEARCH_TOKEN
import org.grakovne.lissen.ui.navigation.ARG_START_INSTANTLY
import org.grakovne.lissen.ui.navigation.AppLaunchAction
import org.grakovne.lissen.ui.navigation.AppNavigationService
import org.grakovne.lissen.ui.navigation.ROUTE_LIBRARY
import org.grakovne.lissen.ui.navigation.ROUTE_LIBRARY_PATTERN
import org.grakovne.lissen.ui.navigation.ROUTE_LOGIN
import org.grakovne.lissen.ui.navigation.ROUTE_PLAYER_PATTERN
import org.grakovne.lissen.ui.navigation.ROUTE_SETTINGS
import org.grakovne.lissen.ui.navigation.ROUTE_SETTINGS_ADVANCED
import org.grakovne.lissen.ui.navigation.ROUTE_SETTINGS_APPEARANCE
import org.grakovne.lissen.ui.navigation.ROUTE_SETTINGS_CACHE
import org.grakovne.lissen.ui.navigation.ROUTE_SETTINGS_CACHED_ITEMS
import org.grakovne.lissen.ui.navigation.ROUTE_SETTINGS_CLIENT_CERTIFICATE
import org.grakovne.lissen.ui.navigation.ROUTE_SETTINGS_CONFIG_BACKUP
import org.grakovne.lissen.ui.navigation.ROUTE_SETTINGS_CONNECTION
import org.grakovne.lissen.ui.navigation.ROUTE_SETTINGS_CUSTOM_HEADERS
import org.grakovne.lissen.ui.navigation.ROUTE_SETTINGS_PLAYBACK
import org.grakovne.lissen.ui.navigation.ROUTE_SETTINGS_SEEK
import org.grakovne.lissen.ui.navigation.ROUTE_SETTINGS_SLEEP_TIMER
import org.grakovne.lissen.ui.navigation.playerRoute
import org.grakovne.lissen.ui.screens.settings.advanced.AdvancedSettingsComposable
import org.grakovne.lissen.ui.screens.settings.advanced.AppearancePreferencesScreen
import org.grakovne.lissen.ui.screens.settings.advanced.ClientCertificateSettingsScreen
import org.grakovne.lissen.ui.screens.settings.advanced.ConfigBackupSettingsScreen
import org.grakovne.lissen.ui.screens.settings.advanced.ConnectionSettingsScreen
import org.grakovne.lissen.ui.screens.settings.advanced.CustomHeadersSettingsScreen
import org.grakovne.lissen.ui.screens.settings.advanced.PlaybackPreferencesScreen
import org.grakovne.lissen.ui.screens.settings.advanced.SeekSettingsScreen
import org.grakovne.lissen.ui.screens.settings.advanced.SleepTimerSettingsScreen
import org.grakovne.lissen.ui.screens.settings.advanced.cache.CacheSettingsScreen
import org.grakovne.lissen.ui.screens.settings.advanced.cache.CachedItemsSettingsScreen

/**
 * Navigation graph for the television form factor. Reuses the shared route constants and
 * [AppNavigationService], so deep links (continue playback, manage downloads) behave exactly
 * like the phone graph. Destinations start out on the phone composables and are replaced by
 * Tv* screens one at a time.
 */
@UnstableApi
@Composable
fun TvAppNavHost(
  navController: NavHostController,
  playbackPreferences: PlaybackPreferences,
  sessionPreferences: SessionPreferences,
  networkService: NetworkService,
  navigationService: AppNavigationService,
  imageLoader: ImageLoader,
  appLaunchAction: AppLaunchAction,
) {
  // Sync progress on every play and pause while the app runs on a TV.
  val playbackProgressSync = tvPlaybackProgressSync()
  LaunchedEffect(Unit) { playbackProgressSync.install() }

  // Mirrors the phone start-destination logic: resolved once when the graph is first laid out.
  val startDestination =
    remember {
      val book = playbackPreferences.getLastPlayingItem()

      when {
        sessionPreferences.hasCredentials().not() -> {
          ROUTE_LOGIN
        }

        appLaunchAction == AppLaunchAction.MANAGE_DOWNLOADS -> {
          ROUTE_SETTINGS_CACHED_ITEMS
        }

        appLaunchAction == AppLaunchAction.CONTINUE_PLAYBACK && book != null -> {
          playerRoute(book.id, book.title, book.subtitle, startInstantly = true)
        }

        else -> {
          ROUTE_LIBRARY
        }
      }
    }

  NavHost(
    navController = navController,
    startDestination = startDestination,
    modifier = Modifier.fillMaxSize(),
    enterTransition = { fadeIn() },
    exitTransition = { fadeOut() },
    popEnterTransition = { fadeIn() },
    popExitTransition = { fadeOut() },
  ) {
    composable(
      route = ROUTE_LIBRARY_PATTERN,
      arguments =
        listOf(
          navArgument(ARG_LINKED_SEARCH_TOKEN) {
            type = NavType.StringType
            nullable = true
          },
        ),
    ) { backStackEntry ->
      val linkedSearchToken = backStackEntry.arguments?.getString(ARG_LINKED_SEARCH_TOKEN)

      TvLibraryScreen(
        navController = navigationService,
        imageLoader = imageLoader,
        networkService = networkService,
        linkedSearchToken = linkedSearchToken,
      )
    }

    composable(
      route = ROUTE_PLAYER_PATTERN,
      arguments =
        listOf(
          navArgument(ARG_BOOK_ID) { type = NavType.StringType },
          navArgument(ARG_BOOK_TITLE) {
            type = NavType.StringType
            nullable = true
          },
          navArgument(ARG_BOOK_SUBTITLE) {
            type = NavType.StringType
            nullable = true
          },
          navArgument(ARG_START_INSTANTLY) {
            type = NavType.BoolType
            nullable = false
          },
          navArgument(ARG_CHAPTER_ID) {
            type = NavType.StringType
            nullable = true
          },
        ),
    ) { navigationStack ->
      val bookId = navigationStack.arguments?.getString(ARG_BOOK_ID) ?: return@composable
      val bookTitle = navigationStack.arguments?.getString(ARG_BOOK_TITLE) ?: ""
      val bookSubtitle = navigationStack.arguments?.getString(ARG_BOOK_SUBTITLE)
      val startInstantly = navigationStack.arguments?.getBoolean(ARG_START_INSTANTLY) ?: false
      val chapterId = navigationStack.arguments?.getString(ARG_CHAPTER_ID)

      TvPlayerScreen(
        navController = navigationService,
        imageLoader = imageLoader,
        bookId = bookId,
        bookTitle = bookTitle,
        bookSubtitle = bookSubtitle,
        playInstantly = startInstantly,
        chapterId = chapterId,
      )
    }

    composable(route = ROUTE_LOGIN) {
      TvLoginScreen(navigationService)
    }

    composable(route = ROUTE_SETTINGS) {
      TvSettingsScreen(navController = navigationService)
    }

    composable(route = ROUTE_SETTINGS_CACHED_ITEMS) {
      CachedItemsSettingsScreen(
        onBack = navigationService::goBack,
        imageLoader = imageLoader,
      )
    }

    composable(route = ROUTE_SETTINGS_CACHE) {
      CacheSettingsScreen(
        navController = navigationService,
        onBack = navigationService::goBack,
      )
    }

    composable(route = ROUTE_SETTINGS_CUSTOM_HEADERS) {
      CustomHeadersSettingsScreen(onBack = navigationService::goBack)
    }

    composable(route = ROUTE_SETTINGS_CLIENT_CERTIFICATE) {
      ClientCertificateSettingsScreen(onBack = navigationService::goBack)
    }

    composable(route = ROUTE_SETTINGS_CONNECTION) {
      ConnectionSettingsScreen(
        navController = navigationService,
        onBack = navigationService::goBack,
      )
    }

    composable(route = ROUTE_SETTINGS_ADVANCED) {
      AdvancedSettingsComposable(
        onBack = navigationService::goBack,
        navController = navigationService,
      )
    }

    composable(route = ROUTE_SETTINGS_CONFIG_BACKUP) {
      ConfigBackupSettingsScreen(onBack = navigationService::goBack)
    }

    composable(route = ROUTE_SETTINGS_SEEK) {
      SeekSettingsScreen(onBack = navigationService::goBack)
    }

    composable(route = ROUTE_SETTINGS_SLEEP_TIMER) {
      SleepTimerSettingsScreen(onBack = navigationService::goBack)
    }

    composable(route = ROUTE_SETTINGS_PLAYBACK) {
      PlaybackPreferencesScreen(
        navController = navigationService,
        onBack = navigationService::goBack,
      )
    }

    composable(route = ROUTE_SETTINGS_APPEARANCE) {
      AppearancePreferencesScreen(onBack = navigationService::goBack)
    }
  }
}
