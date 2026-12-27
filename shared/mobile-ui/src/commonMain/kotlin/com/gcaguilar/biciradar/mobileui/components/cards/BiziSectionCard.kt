package com.gcaguilar.biciradar.mobileui.components.cards

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import com.gcaguilar.biciradar.mobileui.BiziCard
import com.gcaguilar.biciradar.mobileui.BiziSpacing
import com.gcaguilar.biciradar.mobileui.LocalBiziColors

@Composable
internal fun BiziSectionCard(
  title: String,
  modifier: Modifier = Modifier,
  description: String? = null,
  actionLabel: String? = null,
  onAction: (() -> Unit)? = null,
  actionTestTag: String? = null,
  onClick: (() -> Unit)? = null,
  contentSpacing: Dp = BiziSpacing.large,
  content: (@Composable ColumnScope.() -> Unit)? = null,
) {
  BiziCard(modifier = modifier.fillMaxWidth(), onClick = onClick) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(BiziSpacing.cardPadding),
      verticalArrangement = Arrangement.spacedBy(contentSpacing),
    ) {
      Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
      description?.let {
        Text(
          text = it,
          style = MaterialTheme.typography.bodySmall,
          color = LocalBiziColors.current.muted,
        )
      }
      content?.invoke(this)
      if (actionLabel != null && onAction != null) {
        Row {
          TextButton(
            onClick = onAction,
            modifier = if (actionTestTag != null) Modifier.testTag(actionTestTag) else Modifier,
          ) {
            Text(actionLabel, style = MaterialTheme.typography.bodySmall)
          }
        }
      }
    }
  }
}
