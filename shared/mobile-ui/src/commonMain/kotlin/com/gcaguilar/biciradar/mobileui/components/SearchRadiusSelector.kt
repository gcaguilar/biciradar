package com.gcaguilar.biciradar.mobileui.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenu
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.gcaguilar.biciradar.core.SEARCH_RADIUS_OPTIONS_METERS
import com.gcaguilar.biciradar.core.formatDistance
import com.gcaguilar.biciradar.mobileui.LocalBiziColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SearchRadiusSelector(
  selectedRadiusMeters: Int,
  onSearchRadiusSelected: (Int) -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = LocalBiziColors.current
  var expanded by remember { mutableStateOf(false) }
  ExposedDropdownMenuBox(
    expanded = expanded,
    onExpandedChange = { expanded = it },
    modifier = modifier,
  ) {
    OutlinedTextField(
      value = formatDistance(selectedRadiusMeters),
      onValueChange = {},
      readOnly = true,
      singleLine = true,
      modifier =
        Modifier
          .fillMaxWidth()
          .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable),
      shape = MaterialTheme.shapes.extraLarge,
      trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
      colors =
        OutlinedTextFieldDefaults.colors(
          focusedContainerColor = colors.surface,
          unfocusedContainerColor = colors.surface,
          focusedBorderColor = colors.red,
          unfocusedBorderColor = colors.panel,
          focusedTextColor = colors.ink,
          unfocusedTextColor = colors.ink,
          focusedTrailingIconColor = colors.red,
          unfocusedTrailingIconColor = colors.muted,
        ),
    )

    ExposedDropdownMenu(
      expanded = expanded,
      onDismissRequest = { expanded = false },
      shape = MaterialTheme.shapes.large,
      containerColor = colors.surface,
    ) {
      SEARCH_RADIUS_OPTIONS_METERS.forEach { radius ->
        DropdownMenuItem(
          text = {
            Text(
              text = formatDistance(radius),
              color = if (radius == selectedRadiusMeters) colors.red else colors.ink,
            )
          },
          onClick = {
            expanded = false
            onSearchRadiusSelected(radius)
          },
        )
      }
    }
  }
}
