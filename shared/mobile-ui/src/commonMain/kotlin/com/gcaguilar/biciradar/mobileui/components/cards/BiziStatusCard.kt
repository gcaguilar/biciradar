package com.gcaguilar.biciradar.mobileui.components.cards

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import com.gcaguilar.biciradar.mobileui.BiziAlpha
import com.gcaguilar.biciradar.mobileui.BiziCard
import com.gcaguilar.biciradar.mobileui.BiziSpacing

@Composable
internal fun BiziStatusCard(
  tint: Color,
  modifier: Modifier = Modifier,
  containerAlpha: Float = BiziAlpha.tintSubtle,
  borderAlpha: Float = BiziAlpha.selectedBorder,
  contentPadding: Dp = BiziSpacing.cardPadding,
  contentSpacing: Dp = BiziSpacing.contentGap,
  content: @Composable ColumnScope.() -> Unit,
) {
  BiziCard(
    modifier = modifier,
    containerColor = tint.copy(alpha = containerAlpha),
    borderColor = tint.copy(alpha = borderAlpha),
  ) {
    Column(
      modifier = Modifier.padding(contentPadding),
      verticalArrangement = Arrangement.spacedBy(contentSpacing),
      content = content,
    )
  }
}
