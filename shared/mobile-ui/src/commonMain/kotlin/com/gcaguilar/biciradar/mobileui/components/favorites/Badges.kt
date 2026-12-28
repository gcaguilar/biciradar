package com.gcaguilar.biciradar.mobileui.components.favorites

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Badge
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.gcaguilar.biciradar.mobileui.BiziAlpha
import com.gcaguilar.biciradar.mobileui.BiziSize
import com.gcaguilar.biciradar.mobileui.BiziSpacing
import com.gcaguilar.biciradar.mobileui.LocalBiziColors

/**
 * Header de sección con título y badge de conteo.
 *
 * @param title Título de la sección
 * @param countLabel Texto del badge de conteo
 */
@Composable
internal fun SectionHeader(
  title: String,
  countLabel: String,
  modifier: Modifier = Modifier,
) {
  Row(
    modifier = modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      text = title,
      style = MaterialTheme.typography.titleLarge,
    )
    CountBadge(label = countLabel)
  }
}

/**
 * Badge de contador para mostrar cantidades.
 *
 * @param label Texto del badge (ej: "5 alertas")
 * @param modifier Modificador opcional
 */
@Composable
internal fun CountBadge(
  label: String,
  modifier: Modifier = Modifier,
) {
  val colors = LocalBiziColors.current
  Badge(
    modifier = modifier,
    containerColor = colors.panel.copy(alpha = 0.7f),
    contentColor = colors.muted,
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.labelMedium,
    )
  }
}

/**
 * Pill de sección para etiquetar grupos de elementos.
 *
 * @param label Texto de la sección
 * @param tint Color del tinte
 * @param modifier Modificador opcional
 */
@Composable
internal fun SectionPill(
  label: String,
  tint: Color,
  modifier: Modifier = Modifier,
) {
  Surface(
    modifier = modifier,
    shape = MaterialTheme.shapes.extraLarge,
    color = tint.copy(alpha = 0.10f),
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.labelMedium,
      color = tint,
      modifier =
        Modifier.padding(
          horizontal = BiziSpacing.badgeHorizontal,
          vertical = BiziSpacing.badgeVertical,
        ),
    )
  }
}

/**
 * Pill de estado para mostrar información de estado.
 *
 * @param label Texto del estado
 * @param active Si está activo o no
 * @param onClick Acción al hacer clic
 * @param modifier Modificador opcional
 */
@Composable
internal fun StatusPill(
  label: String,
  active: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = LocalBiziColors.current
  val labelColor = if (active) colors.blue else colors.muted
  AssistChip(
    onClick = onClick,
    label = { Text(text = label, style = MaterialTheme.typography.labelMedium) },
    modifier = modifier,
    shape = CircleShape,
    colors =
      AssistChipDefaults.assistChipColors(
        containerColor = if (active) colors.blue.copy(alpha = BiziAlpha.tint) else colors.panel.copy(alpha = 0.7f),
        labelColor = labelColor,
      ),
  )
}

/**
 * Punto de estado en vivo: relleno (verde) cuando hay disponibilidad, contorneado (gris) si no.
 *
 * @param isLive Si la estación tiene disponibilidad ahora mismo (ej. bicis libres).
 */
@Composable
internal fun LiveStatusDot(
  isLive: Boolean,
  modifier: Modifier = Modifier,
) {
  val colors = LocalBiziColors.current
  Box(
    modifier =
      modifier
        .size(BiziSize.statusDot)
        .let {
          if (isLive) {
            it.background(colors.green, CircleShape)
          } else {
            it.border(1.5.dp, colors.muted.copy(alpha = BiziAlpha.mutedBorder), CircleShape)
          }
        },
  )
}

/**
 * Celda de estadística grande usada en las tarjetas de estaciones fijadas: número
 * grande + caption pequeño, sobre fondo tintado.
 *
 * @param value Número grande a destacar (ej. bicis disponibles)
 * @param caption Etiqueta pequeña bajo el número (ej. "bicis")
 * @param tint Color de acento para el número y el fondo tintado
 */
@Composable
internal fun AvailabilityStatCell(
  value: String,
  caption: String,
  tint: Color,
  modifier: Modifier = Modifier,
) {
  val colors = LocalBiziColors.current
  Surface(
    modifier = modifier,
    shape = MaterialTheme.shapes.large,
    color = tint.copy(alpha = BiziAlpha.tint),
  ) {
    Column(
      modifier =
        Modifier
          .fillMaxWidth()
          .padding(vertical = BiziSpacing.small),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(BiziSpacing.extraExtraSmall),
    ) {
      Text(
        text = value,
        style = MaterialTheme.typography.headlineSmall,
        color = tint,
      )
      Text(
        text = caption,
        style = MaterialTheme.typography.labelSmall,
        color = colors.muted,
      )
    }
  }
}
