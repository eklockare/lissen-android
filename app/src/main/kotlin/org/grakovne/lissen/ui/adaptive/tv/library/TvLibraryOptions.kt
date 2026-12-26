package org.grakovne.lissen.ui.adaptive.tv.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.tv.material3.ListItem
import androidx.tv.material3.ListItemDefaults
import androidx.tv.material3.Text
import org.grakovne.lissen.R
import org.grakovne.lissen.common.LibraryGrouping
import org.grakovne.lissen.common.LibraryOrderingDirection
import org.grakovne.lissen.common.LibraryOrderingOption
import org.grakovne.lissen.common.supportsHideCompleted
import org.grakovne.lissen.domain.LibraryType
import org.grakovne.lissen.ui.adaptive.tv.tvSidePanel
import org.grakovne.lissen.viewmodel.LibrarySettingsViewModel

/**
 * The phone's library quick settings, as a focusable side panel: downloaded-only mode, hide
 * finished items, grouping and sort order. Each row cycles or toggles on click. [onChanged]
 * runs after each change so the screen can reload the grid.
 */
@Composable
internal fun TvLibraryOptionsPanel(
  settingsViewModel: LibrarySettingsViewModel,
  libraryType: LibraryType,
  forceCache: Boolean,
  onForceCacheToggled: () -> Unit,
  onChanged: () -> Unit,
) {
  val hideCompleted by settingsViewModel.hideCompleted.collectAsState(false)
  val grouping by settingsViewModel.libraryGrouping.collectAsState(LibraryGrouping.NONE)
  val ordering by settingsViewModel.preferredLibraryOrdering.collectAsState()

  val isLibrary = libraryType == LibraryType.LIBRARY
  val hideCompletedSupported = isLibrary && (forceCache || grouping.supportsHideCompleted())
  val sortSupported = grouping !in NAME_SORTED_GROUPINGS

  val firstItemFocus = remember { FocusRequester() }
  LaunchedEffect(Unit) { runCatching { firstItemFocus.requestFocus() } }

  val colors =
    ListItemDefaults.colors(
      containerColor = Color.Transparent,
      contentColor = MaterialTheme.colorScheme.onBackground,
      focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
      focusedContentColor = MaterialTheme.colorScheme.onBackground,
    )

  LazyColumn(
    modifier =
      Modifier
        .tvSidePanel(),
    verticalArrangement = Arrangement.spacedBy(4.dp),
  ) {
    item(key = "downloaded_only") {
      ListItem(
        selected = false,
        onClick = onForceCacheToggled,
        colors = colors,
        modifier = Modifier.focusRequester(firstItemFocus),
        headlineContent = { Text(stringResource(R.string.show_downloaded_content_only)) },
        supportingContent = { Text(onOff(forceCache)) },
      )
    }

    item(key = "hide_completed") {
      ListItem(
        selected = false,
        enabled = hideCompletedSupported,
        onClick = {
          settingsViewModel.toggleHideCompleted()
          onChanged()
        },
        colors = colors,
        headlineContent = { Text(stringResource(R.string.hide_completed_items)) },
        supportingContent = { Text(onOff(hideCompleted && hideCompletedSupported)) },
      )
    }

    item(key = "grouping") {
      ListItem(
        selected = false,
        onClick = {
          val options = LibraryGrouping.entries
          settingsViewModel.preferLibraryGrouping(options[(options.indexOf(grouping) + 1) % options.size])
          onChanged()
        },
        colors = colors,
        headlineContent = { Text(stringResource(R.string.library_quick_settings_grouping_title)) },
        supportingContent = { Text(groupingName(grouping)) },
      )
    }

    item(key = "sort_option") {
      ListItem(
        selected = false,
        enabled = sortSupported,
        onClick = {
          val options = LibraryOrderingOption.entries
          val next = options[(options.indexOf(ordering.option) + 1) % options.size]
          settingsViewModel.preferLibraryOrdering(ordering.copy(option = next))
          onChanged()
        },
        colors = colors,
        headlineContent = { Text(stringResource(R.string.library_quick_settings_sort_title)) },
        supportingContent = { Text(orderingName(ordering.option)) },
      )
    }

    item(key = "sort_direction") {
      ListItem(
        selected = false,
        enabled = sortSupported,
        onClick = {
          val next =
            when (ordering.direction) {
              LibraryOrderingDirection.ASCENDING -> LibraryOrderingDirection.DESCENDING
              LibraryOrderingDirection.DESCENDING -> LibraryOrderingDirection.ASCENDING
            }
          settingsViewModel.preferLibraryOrdering(ordering.copy(direction = next))
          onChanged()
        },
        colors = colors,
        headlineContent = {
          Text(
            when (ordering.direction) {
              LibraryOrderingDirection.ASCENDING -> stringResource(R.string.episode_ordering_ascending)
              LibraryOrderingDirection.DESCENDING -> stringResource(R.string.episode_ordering_descending)
            },
          )
        },
      )
    }
  }
}

@Composable
private fun onOff(value: Boolean): String =
  when (value) {
    true -> stringResource(R.string.tv_settings_dim_immediately_on)
    false -> stringResource(R.string.tv_settings_dim_immediately_off)
  }

@Composable
private fun groupingName(grouping: LibraryGrouping): String =
  when (grouping) {
    LibraryGrouping.NONE -> stringResource(R.string.library_grouping_disabled)
    LibraryGrouping.SERIES -> stringResource(R.string.library_grouping_series)
    LibraryGrouping.AUTHOR -> stringResource(R.string.library_grouping_author)
    LibraryGrouping.GENRE -> stringResource(R.string.library_grouping_genre)
    LibraryGrouping.NARRATOR -> stringResource(R.string.library_grouping_narrator)
    LibraryGrouping.PLAYLIST -> stringResource(R.string.library_grouping_playlist)
  }

@Composable
private fun orderingName(option: LibraryOrderingOption): String =
  when (option) {
    LibraryOrderingOption.TITLE -> stringResource(R.string.settings_screen_library_ordering_title_option)
    LibraryOrderingOption.AUTHOR -> stringResource(R.string.settings_screen_library_ordering_author_option)
    LibraryOrderingOption.CREATED_AT -> stringResource(R.string.settings_screen_library_ordering_creation_date_option)
    LibraryOrderingOption.UPDATED_AT -> stringResource(R.string.settings_screen_library_ordering_modification_date_option)
    LibraryOrderingOption.SERVER_RATING -> stringResource(R.string.settings_screen_library_ordering_server_rating_option)
    LibraryOrderingOption.AUDIBLE_RATING -> stringResource(R.string.settings_screen_library_ordering_audible_rating_option)
  }

// Mirrors the phone quick settings: these groupings are always sorted by name.
private val NAME_SORTED_GROUPINGS =
  setOf(LibraryGrouping.AUTHOR, LibraryGrouping.GENRE, LibraryGrouping.NARRATOR, LibraryGrouping.PLAYLIST)
