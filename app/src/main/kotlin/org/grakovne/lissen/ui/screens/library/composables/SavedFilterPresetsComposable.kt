package org.grakovne.lissen.ui.screens.library.composables

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BookmarkAdded
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import org.grakovne.lissen.R
import org.grakovne.lissen.common.MetadataFilterPreset
import org.grakovne.lissen.common.withHaptic

/**
 * The "Saved filters" editor in the library quick-settings sheet: save the current filter setup
 * (metadata chips + query + min ratings) under a name, tap a preset to apply it, and rename or
 * delete presets via the trailing menu.
 */
@Composable
fun SavedFilterPresetsComposable(
  presets: List<MetadataFilterPreset>,
  onSave: (String) -> Boolean,
  onApply: (String) -> Unit,
  onRename: (String, String) -> Boolean,
  onDelete: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  var nameText by remember { mutableStateOf("") }
  var nameError by remember { mutableStateOf(false) }
  var renameTarget by remember { mutableStateOf<String?>(null) }
  var renameText by remember { mutableStateOf("") }
  var renameError by remember { mutableStateOf(false) }

  Column(
    modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp),
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      modifier = Modifier.fillMaxWidth(),
    ) {
      OutlinedTextField(
        value = nameText,
        onValueChange = {
          nameText = it
          nameError = false
        },
        label = { Text(stringResource(R.string.library_saved_filters_name_hint)) },
        supportingText = {
          if (nameError) Text(stringResource(R.string.library_saved_filters_empty_name))
        },
        isError = nameError,
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        modifier = Modifier.weight(1f),
      )
      Spacer(modifier = Modifier.width(8.dp))
      IconButton(
        onClick = {
          if (onSave(nameText)) {
            nameText = ""
            nameError = false
          } else {
            nameError = true
          }
        },
      ) {
        Icon(
          imageVector = Icons.Outlined.Save,
          contentDescription = stringResource(R.string.library_saved_filters_save),
        )
      }
    }

    if (presets.isEmpty()) {
      Text(
        text = stringResource(R.string.library_saved_filters_empty),
        style = typography.bodySmall,
        modifier = Modifier.padding(top = 8.dp),
      )
    }

    presets.forEach { preset ->
      PresetRow(
        preset = preset,
        onApply = { onApply(preset.name) },
        onStartRename = {
          renameTarget = preset.name
          renameText = preset.name
          renameError = false
        },
        onDelete = { onDelete(preset.name) },
      )
    }
  }

  if (renameTarget != null) {
    AlertDialog(
      onDismissRequest = { renameTarget = null },
      title = { Text(stringResource(R.string.library_saved_filters_rename_title)) },
      text = {
        OutlinedTextField(
          value = renameText,
          onValueChange = {
            renameText = it
            renameError = false
          },
          label = { Text(stringResource(R.string.library_saved_filters_name_hint)) },
          supportingText = {
            if (renameError) Text(stringResource(R.string.library_saved_filters_name_taken))
          },
          isError = renameError,
          singleLine = true,
          keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        )
      },
      confirmButton = {
        TextButton(
          onClick = {
            if (onRename(renameTarget!!, renameText)) {
              renameTarget = null
            } else {
              renameError = true
            }
          },
        ) {
          Text(stringResource(R.string.library_saved_filters_rename))
        }
      },
      dismissButton = {
        TextButton(onClick = { renameTarget = null }) {
          Text(stringResource(android.R.string.cancel))
        }
      },
    )
  }
}

@Composable
private fun PresetRow(
  preset: MetadataFilterPreset,
  onApply: () -> Unit,
  onStartRename: () -> Unit,
  onDelete: () -> Unit,
) {
  var menuExpanded by remember { mutableStateOf(false) }
  val view = LocalView.current

  Box(modifier = Modifier.fillMaxWidth()) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      modifier =
        Modifier
          .fillMaxWidth()
          .clickable { withHaptic(view) { onApply() } }
          .padding(vertical = 10.dp),
    ) {
      Icon(
        imageVector = Icons.Outlined.BookmarkAdded,
        contentDescription = null,
        modifier = Modifier.size(20.dp),
      )
      Spacer(modifier = Modifier.width(12.dp))
      Text(
        text = preset.name,
        style = typography.bodyLarge,
        modifier = Modifier.weight(1f),
      )
      IconButton(onClick = { menuExpanded = true }) {
        Icon(
          imageVector = Icons.Outlined.MoreVert,
          contentDescription = stringResource(R.string.library_saved_filters_more_options),
        )
      }
    }

    DropdownMenu(
      expanded = menuExpanded,
      onDismissRequest = { menuExpanded = false },
    ) {
      DropdownMenuItem(
        text = { Text(stringResource(R.string.library_saved_filters_rename)) },
        leadingIcon = { Icon(Icons.Outlined.Edit, contentDescription = null) },
        onClick = {
          menuExpanded = false
          onStartRename()
        },
      )
      DropdownMenuItem(
        text = { Text(stringResource(R.string.library_saved_filters_delete)) },
        leadingIcon = { Icon(Icons.Outlined.Delete, contentDescription = null) },
        onClick = {
          menuExpanded = false
          onDelete()
        },
      )
    }
  }
}
