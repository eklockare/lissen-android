package io.github.rosgardius.qolissen.stream

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.rosgardius.qolissen.ui.ValueSlider
import org.grakovne.lissen.R
import org.grakovne.lissen.ui.components.LissenModalBottomSheet

/** The setting in the download settings: the value in a row, changed in a sheet. */
@Composable
fun StreamReserveSettingsItem() {
  val context = LocalContext.current
  val minutes by StreamReserveSetting.minutes(context).collectAsState()
  var expanded by remember { mutableStateOf(false) }

  Row(
    modifier =
      Modifier
        .fillMaxWidth()
        .clickable { expanded = true }
        .padding(horizontal = 24.dp, vertical = 12.dp),
  ) {
    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = stringResource(R.string.qol_stream_reserve_title),
        style = typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
        modifier = Modifier.padding(bottom = 4.dp),
      )
      Text(
        text = pluralStringResource(R.plurals.qol_stream_reserve_minutes, minutes, minutes),
        style = typography.bodyMedium,
        color = colorScheme.onSurfaceVariant,
      )
    }
  }

  if (expanded) {
    StreamReserveSheet(
      minutes = minutes,
      onChange = { StreamReserveSetting.set(context, it) },
      onDismissRequest = { expanded = false },
    )
  }
}

@Composable
private fun StreamReserveSheet(
  minutes: Int,
  onChange: (Int) -> Unit,
  onDismissRequest: () -> Unit,
) {
  val title = stringResource(R.string.qol_stream_reserve_title)

  LissenModalBottomSheet(onDismissRequest = onDismissRequest) {
    Column(
      modifier =
        Modifier
          .fillMaxWidth()
          .padding(bottom = 16.dp)
          .padding(horizontal = 16.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Text(
        text = title,
        style = typography.bodyLarge,
      )

      ValueSlider(
        value = minutes,
        range = StreamReserveSetting.MIN..StreamReserveSetting.MAX,
        label = stringResource(R.string.qol_stream_reserve_slider),
        valueText = pluralStringResource(R.plurals.qol_stream_reserve_minutes, minutes, minutes),
        onChange = onChange,
        modifier = Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 8.dp),
        readerStep = 5,
        lessLabel = stringResource(R.string.qol_stream_reserve_less),
        moreLabel = stringResource(R.string.qol_stream_reserve_more),
      )

      Text(
        text = stringResource(R.string.qol_stream_reserve_description),
        style = typography.bodyMedium,
        color = colorScheme.onSurfaceVariant,
      )
    }
  }
}
