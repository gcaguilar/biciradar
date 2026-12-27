package com.gcaguilar.biciradar.mobileui.components

import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LoadingIndicator
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.gcaguilar.biciradar.mobileui.LocalBiziColors

/** Shared morphing loading indicator used wherever the app is waiting for data. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun BiziLoadingIndicator(
  modifier: Modifier = Modifier,
  color: Color = LocalBiziColors.current.red,
) {
  LoadingIndicator(modifier = modifier, color = color)
}
