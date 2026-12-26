package org.grakovne.lissen.ui.screens.library.composables

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import org.grakovne.lissen.R
import org.grakovne.lissen.common.MetadataFilterGroup
import org.grakovne.lissen.common.MetadataFilterOperator
import org.grakovne.lissen.common.MetadataFilterState
import org.grakovne.lissen.common.MetadataQueryParser
import org.grakovne.lissen.common.MetadataTagSearch
import org.grakovne.lissen.common.MetadataTagValue

/**
 * The metadata filter editor inside the library quick-settings sheet: a tag search across all
 * categories, one multi-select chip group per tag kind (Mood / Genre / Content warning / Tags)
 * with its own AND/OR operator, a global AND/OR combining the groups, and a free-text query box
 * that is ANDed with the chip selection.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MetadataFilterSectionComposable(
  filter: MetadataFilterState,
  available: Map<MetadataFilterGroup, List<MetadataTagValue>>,
  onToggleValue: (MetadataFilterGroup, String) -> Unit,
  onApplyTag: (MetadataFilterGroup, String) -> Unit,
  onGroupOperatorChanged: (MetadataFilterGroup, MetadataFilterOperator) -> Unit,
  onGroupsOperatorChanged: (MetadataFilterOperator) -> Unit,
  onQueryChanged: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  var queryText by remember(filter.query) { mutableStateOf(filter.query) }
  var queryError by remember { mutableStateOf<String?>(null) }
  var tagSearchText by remember { mutableStateOf("") }

  // External changes (e.g. another sheet instance) reset the box; while typing an invalid query
  // nothing is persisted, so filter.query stays unchanged and this does not fire.
  LaunchedEffect(filter.query) {
    queryText = filter.query
    queryError = null
  }

  fun onQueryTextChanged(text: String) {
    queryText = text
    queryError =
      when (val parsed = MetadataQueryParser.parse(text)) {
        is MetadataQueryParser.Valid -> {
          onQueryChanged(text)
          null
        }

        is MetadataQueryParser.Invalid -> {
          parsed.error
        }
      }
  }

  Column(
    modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp),
  ) {
    OutlinedTextField(
      value = tagSearchText,
      onValueChange = { tagSearchText = it },
      label = { Text(stringResource(R.string.library_metadata_filter_search_tags)) },
      singleLine = true,
      keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
      modifier = Modifier.fillMaxWidth(),
    )

    val tagSearchResults = MetadataTagSearch.search(tagSearchText, available)

    if (tagSearchText.isNotBlank()) {
      if (tagSearchResults.isEmpty()) {
        Text(
          text = stringResource(R.string.library_metadata_filter_search_no_matches),
          style = typography.bodySmall,
          modifier = Modifier.padding(top = 4.dp),
        )
      } else {
        tagSearchResults.forEach { (group, matches) ->
          Text(
            text = group.displayName(),
            style = typography.bodyMedium,
            modifier = Modifier.padding(top = 8.dp),
          )
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
          ) {
            matches.forEach { tag ->
              FilterChip(
                selected = tag.slug in filter.selectionOf(group).values,
                onClick = { onApplyTag(group, tag.slug) },
                label = { Text(tag.label) },
              )
            }
          }
        }
      }
    }

    Spacer(modifier = Modifier.height(8.dp))

    OperatorPickerRow(
      label = stringResource(R.string.library_metadata_filter_combine_groups),
      selected = filter.groupsOperator,
      onSelected = onGroupsOperatorChanged,
    )

    MetadataFilterGroup.entries.forEach { group ->
      val selection = filter.selectionOf(group)
      val values = available[group].orEmpty()

      Spacer(modifier = Modifier.height(8.dp))

      OperatorPickerRow(
        label = group.displayName(),
        selected = selection.operator,
        onSelected = { onGroupOperatorChanged(group, it) },
      )

      if (values.isEmpty()) {
        Text(
          text = stringResource(R.string.library_metadata_filter_no_values),
          style = typography.bodySmall,
          modifier = Modifier.padding(top = 4.dp),
        )
      } else {
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp),
          modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
        ) {
          values.forEach { tag ->
            FilterChip(
              selected = tag.slug in selection.values,
              onClick = { onToggleValue(group, tag.slug) },
              label = { Text(tag.label) },
            )
          }
        }
      }
    }

    Spacer(modifier = Modifier.height(8.dp))

    OutlinedTextField(
      value = queryText,
      onValueChange = ::onQueryTextChanged,
      label = { Text(stringResource(R.string.library_metadata_filter_query_label)) },
      supportingText = {
        Text(
          text =
            queryError?.let { stringResource(R.string.library_metadata_filter_query_error, it) }
              ?: stringResource(R.string.library_metadata_filter_query_hint),
        )
      },
      isError = queryError != null,
      singleLine = true,
      keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
      modifier = Modifier.fillMaxWidth(),
    )
  }
}

@Composable
private fun OperatorPickerRow(
  label: String,
  selected: MetadataFilterOperator,
  onSelected: (MetadataFilterOperator) -> Unit,
) {
  Row(
    verticalAlignment = Alignment.CenterVertically,
    modifier = Modifier.fillMaxWidth(),
  ) {
    Text(
      text = label,
      style = typography.bodyMedium,
      modifier = Modifier.weight(1f),
    )
    MetadataFilterOperator.entries.forEach { operator ->
      FilterChip(
        selected = selected == operator,
        onClick = { onSelected(operator) },
        label = {
          Text(
            text =
              when (operator) {
                MetadataFilterOperator.AND -> stringResource(R.string.library_metadata_filter_and)
                MetadataFilterOperator.OR -> stringResource(R.string.library_metadata_filter_or)
              },
          )
        },
      )
      Spacer(modifier = Modifier.width(8.dp))
    }
  }
}

@Composable
private fun MetadataFilterGroup.displayName(): String =
  when (this) {
    MetadataFilterGroup.MOOD -> stringResource(R.string.library_metadata_filter_mood)
    MetadataFilterGroup.GENRE -> stringResource(R.string.library_metadata_filter_genre)
    MetadataFilterGroup.CONTENT_WARNING -> stringResource(R.string.library_metadata_filter_content_warning)
    MetadataFilterGroup.TAGS -> stringResource(R.string.library_metadata_filter_tags)
  }
