package org.grakovne.lissen.ui.screens.player.composable

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Book
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Cancel
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Label
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.PauseCircle
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.outlined.PlaylistAdd
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import org.grakovne.lissen.R
import org.grakovne.lissen.channel.common.makeText
import org.grakovne.lissen.domain.HardcoverAction
import org.grakovne.lissen.domain.HardcoverList
import org.grakovne.lissen.domain.HardcoverPrivacy
import org.grakovne.lissen.domain.HardcoverReadDate
import org.grakovne.lissen.domain.HardcoverStatus
import org.grakovne.lissen.viewmodel.HardcoverViewModel
import java.text.NumberFormat

/**
 * The Hardcover section of the book details sheet, styled like the Hardcover app's book menu:
 * status rows, a tappable star rating, then review / journal / dates / tags / lists / privacy.
 * Renders nothing while loading or when the server has no Hardcover match for the book (404).
 */
@Composable
fun HardcoverSectionComposable(
  itemId: String,
  viewModel: HardcoverViewModel = hiltViewModel(),
) {
  val uiState by viewModel.uiState.collectAsState()

  LaunchedEffect(itemId) { viewModel.load(itemId) }

  when (val state = uiState) {
    is HardcoverViewModel.UiState.Ready -> {
      HardcoverSection(
        itemId = itemId,
        state = state,
        onAction = { viewModel.perform(itemId, it) },
      )
    }

    else -> {
      Unit
    }
  }
}

@Composable
private fun HardcoverSection(
  itemId: String,
  state: HardcoverViewModel.UiState.Ready,
  onAction: (HardcoverAction) -> Unit,
) {
  val book = state.state
  val unsupported = state.unsupportedActions

  var reviewDialog by remember { mutableStateOf(false) }
  var datesDialog by remember { mutableStateOf(false) }
  var tagsDialog by remember { mutableStateOf(false) }
  var listsDialog by remember { mutableStateOf(false) }

  Column(modifier = Modifier.fillMaxWidth()) {
    Text(
      text = stringResource(R.string.hardcover_section_title),
      style = typography.titleMedium.copy(fontWeight = FontWeight.Bold),
      color = colorScheme.onSurface,
      modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
    )

    // Hardcover community rating, like the Hardcover app's book page: hidden without ratings
    if (book.hcRating != null && book.hcRatingsCount > 0) {
      HardcoverCommunityRatingRow(rating = book.hcRating, count = book.hcRatingsCount)
      HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp, horizontal = 16.dp).alpha(0.2f))
    }

    HardcoverStatus.entries.forEach { status ->
      HardcoverRow(
        icon = status.icon(),
        label = status.label(),
        selected = book.status == status,
        enabled = status.name !in unsupported,
        onClick = { onAction(HardcoverAction.SetStatus(status)) },
      )
    }

    HardcoverRow(
      icon = Icons.Outlined.Delete,
      label = stringResource(R.string.hardcover_status_remove),
      destructive = true,
      enabled = HardcoverAction.Remove.name !in unsupported,
      onClick = { onAction(HardcoverAction.Remove) },
    )

    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp, horizontal = 16.dp).alpha(0.2f))

    // Star rating: five tappable stars reflecting the current rating
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      (1..5).forEach { star ->
        IconButton(
          onClick = { onAction(HardcoverAction.SetRating(star)) },
          enabled = "set_rating" !in unsupported,
          modifier = Modifier.size(36.dp),
        ) {
          Icon(
            imageVector = if (book.rating != null && star <= book.rating) Icons.Filled.Star else Icons.Outlined.StarBorder,
            contentDescription = null,
            tint = if (book.rating != null && star <= book.rating) colorScheme.primary else colorScheme.onSurface.copy(alpha = 0.6f),
          )
        }
      }
    }

    if (book.rating != null) {
      HardcoverRow(
        icon = Icons.Outlined.Clear,
        label = stringResource(R.string.hardcover_clear_rating),
        enabled = "clear_rating" !in unsupported,
        onClick = { onAction(HardcoverAction.ClearRating) },
      )
    }

    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp, horizontal = 16.dp).alpha(0.2f))

    HardcoverRow(
      icon = Icons.Outlined.Edit,
      label = stringResource(R.string.hardcover_write_review),
      enabled = "set_review" !in unsupported,
      onClick = { reviewDialog = true },
    )

    HardcoverRow(
      icon = Icons.Outlined.Book,
      label = stringResource(R.string.hardcover_open_journal),
      onClick = { datesDialog = true },
    )

    HardcoverRow(
      icon = Icons.Outlined.CalendarMonth,
      label = stringResource(R.string.hardcover_dates_read),
      enabled = "add_read_date" !in unsupported,
      onClick = { datesDialog = true },
    )

    HardcoverRow(
      icon = Icons.Outlined.Label,
      label = stringResource(R.string.hardcover_genres_moods_tags),
      enabled = "set_user_tags" !in unsupported,
      onClick = { tagsDialog = true },
    )

    HardcoverRow(
      icon = Icons.Outlined.PlaylistAdd,
      label = stringResource(R.string.hardcover_add_to_list),
      enabled = "add_to_list" !in unsupported,
      onClick = { listsDialog = true },
    )

    // Privacy selector: Public / Follows / Private
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Icon(
        imageVector = Icons.Outlined.Lock,
        contentDescription = null,
        modifier = Modifier.size(20.dp),
        tint = colorScheme.onSurface,
      )
      Spacer(modifier = Modifier.width(12.dp))
      Text(
        text = stringResource(R.string.hardcover_privacy),
        style = typography.bodyLarge,
        color = colorScheme.onSurface,
        modifier = Modifier.weight(1f),
      )
      HardcoverPrivacy.entries.forEach { privacy ->
        FilterChip(
          selected = book.privacy == privacy,
          enabled = "set_privacy" !in unsupported,
          onClick = { onAction(HardcoverAction.SetPrivacy(privacy)) },
          label = { Text(privacy.label()) },
          modifier = Modifier.padding(end = 4.dp),
        )
      }
    }

    state.error?.let { error ->
      Text(
        text = error.makeText(LocalContext.current),
        style = typography.bodySmall,
        color = colorScheme.error,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
      )
    }

    Spacer(modifier = Modifier.height(8.dp))
  }

  if (reviewDialog) {
    var text by remember(book.review) { mutableStateOf(book.review.orEmpty()) }
    AlertDialog(
      onDismissRequest = { reviewDialog = false },
      title = { Text(stringResource(R.string.hardcover_review_title)) },
      text = {
        OutlinedTextField(
          value = text,
          onValueChange = { text = it },
          label = { Text(stringResource(R.string.hardcover_review_hint)) },
          modifier = Modifier.fillMaxWidth(),
        )
      },
      confirmButton = {
        TextButton(
          onClick = {
            onAction(HardcoverAction.SetReview(text))
            reviewDialog = false
          },
        ) { Text(stringResource(R.string.hardcover_save)) }
      },
      dismissButton = {
        TextButton(onClick = { reviewDialog = false }) { Text(stringResource(android.R.string.cancel)) }
      },
    )
  }

  if (datesDialog) {
    HardcoverDatesDialog(
      dates = book.datesRead,
      onDismiss = { datesDialog = false },
      onAdd = { startedAt, finishedAt ->
        onAction(HardcoverAction.AddReadDate(startedAt, finishedAt))
        datesDialog = false
      },
      onRemove = { onAction(HardcoverAction.RemoveReadDate(it)) },
    )
  }

  if (tagsDialog) {
    var text by remember(book.userTags) { mutableStateOf(book.userTags.joinToString(", ")) }
    AlertDialog(
      onDismissRequest = { tagsDialog = false },
      title = { Text(stringResource(R.string.hardcover_tags_title)) },
      text = {
        OutlinedTextField(
          value = text,
          onValueChange = { text = it },
          label = { Text(stringResource(R.string.hardcover_tags_hint)) },
          modifier = Modifier.fillMaxWidth(),
        )
      },
      confirmButton = {
        TextButton(
          onClick = {
            onAction(HardcoverAction.SetUserTags(text.split(',').map { it.trim() }.filter { it.isNotEmpty() }))
            tagsDialog = false
          },
        ) { Text(stringResource(R.string.hardcover_save)) }
      },
      dismissButton = {
        TextButton(onClick = { tagsDialog = false }) { Text(stringResource(android.R.string.cancel)) }
      },
    )
  }

  if (listsDialog) {
    HardcoverListsDialog(
      available = state.availableLists,
      memberOf = book.lists,
      onDismiss = { listsDialog = false },
      onToggle = { list ->
        val action =
          when (book.lists.any { it.id == list.id }) {
            true -> HardcoverAction.RemoveFromList(list.id)
            false -> HardcoverAction.AddToList(list.id)
          }
        onAction(action)
      },
    )
  }
}

/** "Ratings 2,460   Average 4.3 ★" — the Hardcover community rating, styled like the other rating rows. */
@Composable
private fun HardcoverCommunityRatingRow(
  rating: Float,
  count: Int,
) {
  Row(
    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Icon(
      imageVector = Icons.Filled.Star,
      contentDescription = null,
      modifier = Modifier.size(20.dp),
      tint = colorScheme.primary,
    )
    Spacer(modifier = Modifier.width(12.dp))
    Text(
      text = stringResource(R.string.hardcover_community_ratings, NumberFormat.getIntegerInstance().format(count)),
      style = typography.bodyLarge,
      color = colorScheme.onSurface,
      modifier = Modifier.weight(1f),
    )
    Text(
      text = stringResource(R.string.hardcover_community_average, rating),
      style = typography.bodyLarge,
      color = colorScheme.onSurface,
    )
    Spacer(modifier = Modifier.width(4.dp))
    Icon(
      imageVector = Icons.Filled.Star,
      contentDescription = null,
      modifier = Modifier.size(16.dp),
      tint = colorScheme.primary,
    )
  }
}

@Composable
private fun HardcoverRow(
  icon: ImageVector,
  label: String,
  selected: Boolean = false,
  enabled: Boolean = true,
  destructive: Boolean = false,
  onClick: () -> Unit,
) {
  val contentColor =
    when {
      !enabled -> colorScheme.onSurface.copy(alpha = 0.38f)
      destructive -> colorScheme.error
      else -> colorScheme.onSurface
    }
  Row(
    modifier =
      Modifier
        .fillMaxWidth()
        .then(
          if (enabled) {
            Modifier.clickable { onClick() }
          } else {
            Modifier
          },
        ).padding(horizontal = 16.dp, vertical = 10.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Icon(
      imageVector = icon,
      contentDescription = null,
      modifier = Modifier.size(20.dp),
      tint = if (selected) colorScheme.primary else contentColor,
    )
    Spacer(modifier = Modifier.width(12.dp))
    Text(
      text = label,
      style = typography.bodyLarge,
      color = if (selected) colorScheme.primary else contentColor,
      modifier = Modifier.weight(1f),
    )
    if (selected) {
      Icon(
        imageVector = Icons.Outlined.Check,
        contentDescription = null,
        modifier = Modifier.size(20.dp),
        tint = colorScheme.primary,
      )
    }
  }
}

@Composable
private fun HardcoverDatesDialog(
  dates: List<HardcoverReadDate>,
  onDismiss: () -> Unit,
  onAdd: (startedAt: String?, finishedAt: String?) -> Unit,
  onRemove: (id: String) -> Unit,
) {
  var startedAt by remember { mutableStateOf("") }
  var finishedAt by remember { mutableStateOf("") }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(stringResource(R.string.hardcover_dates_title)) },
    text = {
      Column(modifier = Modifier.fillMaxWidth()) {
        if (dates.isEmpty()) {
          Text(
            text = stringResource(R.string.hardcover_dates_empty),
            style = typography.bodyMedium,
            color = colorScheme.onSurface.copy(alpha = 0.6f),
          )
        }
        dates.forEach { date ->
          Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = listOfNotNull(date.startedAt, date.finishedAt).joinToString(" → "),
              style = typography.bodyMedium,
              modifier = Modifier.weight(1f),
            )
            date.id?.let { id ->
              IconButton(onClick = { onRemove(id) }, modifier = Modifier.size(32.dp)) {
                Icon(
                  imageVector = Icons.Outlined.Delete,
                  contentDescription = null,
                  modifier = Modifier.size(18.dp),
                )
              }
            }
          }
        }
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedTextField(
          value = startedAt,
          onValueChange = { startedAt = it },
          label = { Text(stringResource(R.string.hardcover_dates_started_hint)) },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        Spacer(modifier = Modifier.height(4.dp))
        OutlinedTextField(
          value = finishedAt,
          onValueChange = { finishedAt = it },
          label = { Text(stringResource(R.string.hardcover_dates_finished_hint)) },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
      }
    },
    confirmButton = {
      TextButton(
        onClick = {
          onAdd(
            startedAt.trim().takeIf { it.isNotEmpty() },
            finishedAt.trim().takeIf { it.isNotEmpty() },
          )
        },
      ) { Text(stringResource(R.string.hardcover_dates_add)) }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text(stringResource(android.R.string.cancel)) }
    },
  )
}

@Composable
private fun HardcoverListsDialog(
  available: List<HardcoverList>,
  memberOf: List<HardcoverList>,
  onDismiss: () -> Unit,
  onToggle: (HardcoverList) -> Unit,
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(stringResource(R.string.hardcover_lists_title)) },
    text = {
      if (available.isEmpty()) {
        Text(
          text = stringResource(R.string.hardcover_lists_empty),
          style = typography.bodyMedium,
          color = colorScheme.onSurface.copy(alpha = 0.6f),
        )
      } else {
        LazyColumn(modifier = Modifier.fillMaxWidth()) {
          items(available, key = { it.id }) { list ->
            val member = memberOf.any { it.id == list.id }
            Row(
              modifier =
                Modifier
                  .fillMaxWidth()
                  .clickable { onToggle(list) }
                  .padding(vertical = 8.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = list.name,
                style = typography.bodyMedium,
                modifier = Modifier.weight(1f),
              )
              if (member) {
                Icon(
                  imageVector = Icons.Outlined.Check,
                  contentDescription = null,
                  tint = colorScheme.primary,
                )
              }
            }
          }
        }
      }
    },
    confirmButton = {
      TextButton(onClick = onDismiss) { Text(stringResource(android.R.string.ok)) }
    },
  )
}

@Composable
private fun HardcoverStatus.icon(): ImageVector =
  when (this) {
    HardcoverStatus.WANT_TO_READ -> Icons.Outlined.BookmarkBorder
    HardcoverStatus.CURRENTLY_READING -> Icons.Outlined.PlayCircle
    HardcoverStatus.READ -> Icons.Outlined.CheckCircle
    HardcoverStatus.PAUSED -> Icons.Outlined.PauseCircle
    HardcoverStatus.DID_NOT_FINISH -> Icons.Outlined.Cancel
  }

@Composable
private fun HardcoverStatus.label(): String =
  when (this) {
    HardcoverStatus.WANT_TO_READ -> stringResource(R.string.hardcover_status_want_to_read)
    HardcoverStatus.CURRENTLY_READING -> stringResource(R.string.hardcover_status_currently_reading)
    HardcoverStatus.READ -> stringResource(R.string.hardcover_status_read)
    HardcoverStatus.PAUSED -> stringResource(R.string.hardcover_status_paused)
    HardcoverStatus.DID_NOT_FINISH -> stringResource(R.string.hardcover_status_did_not_finish)
  }

@Composable
private fun HardcoverPrivacy.label(): String =
  when (this) {
    HardcoverPrivacy.PUBLIC -> stringResource(R.string.hardcover_privacy_public)
    HardcoverPrivacy.FOLLOWS -> stringResource(R.string.hardcover_privacy_follows)
    HardcoverPrivacy.PRIVATE -> stringResource(R.string.hardcover_privacy_private)
  }
