package com.gcaguilar.biciradar.mobileui.components.inputs

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import com.gcaguilar.biciradar.mobileui.BiziIconSize
import com.gcaguilar.biciradar.mobileui.LocalBiziColors
import com.gcaguilar.biciradar.mobileui.biziCardBorder

@Composable
internal fun SuggestionRow(
  title: String,
  secondaryText: String?,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = LocalBiziColors.current
  Surface(
    onClick = onClick,
    modifier = modifier.fillMaxWidth(),
    shape = MaterialTheme.shapes.medium,
    color = colors.background,
    border = biziCardBorder(),
  ) {
    ListItem(
      colors = ListItemDefaults.colors(containerColor = Color.Transparent),
      leadingContent = {
        Icon(
          imageVector = Icons.Rounded.LocationOn,
          contentDescription = null,
          tint = colors.muted,
          modifier = Modifier.size(BiziIconSize.large),
        )
      },
      supportingContent =
        secondaryText?.let { text ->
          {
            Text(
              text = text,
              style = MaterialTheme.typography.bodySmall,
              color = colors.muted,
              maxLines = 2,
              overflow = TextOverflow.Ellipsis,
            )
          }
        },
      content = {
        Text(
          text = title,
          style = MaterialTheme.typography.titleSmall,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      },
    )
  }
}
