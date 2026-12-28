package com.gcaguilar.biciradar.mobileui.components

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.gcaguilar.biciradar.mobileui.BiziCard
import com.gcaguilar.biciradar.mobileui.BiziSpacing
import com.gcaguilar.biciradar.mobileui.LocalBiziColors

@Composable
internal fun EmptyStatePlaceholder(
  title: String,
  description: String,
  primaryAction: String? = null,
  onPrimaryAction: (() -> Unit)? = null,
  modifier: Modifier = Modifier,
) {
  val c = LocalBiziColors.current
  BiziCard(
    modifier =
      modifier.animateContentSize(
        animationSpec =
          androidx.compose.animation.core
            .spring(dampingRatio = 0.9f, stiffness = 500f),
      ),
  ) {
    Column(
      modifier = Modifier.padding(BiziSpacing.cardPadding),
      verticalArrangement = Arrangement.spacedBy(BiziSpacing.contentGap),
    ) {
      Text(title, style = MaterialTheme.typography.titleMedium, color = c.ink)
      Text(description, style = MaterialTheme.typography.bodySmall, color = c.muted)
      if (primaryAction != null && onPrimaryAction != null) {
        OutlinedButton(
          onClick = onPrimaryAction,
          colors = ButtonDefaults.outlinedButtonColors(contentColor = c.red),
        ) {
          Text(primaryAction)
        }
      }
    }
  }
}
