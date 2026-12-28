package com.gcaguilar.biciradar.mobileui

import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Transition
import androidx.compose.animation.core.animateDp
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.updateTransition
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardColors
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CardElevation
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

@Composable
internal fun biziCardColors(
  containerColor: Color = MaterialTheme.colorScheme.surfaceContainer,
  contentColor: Color = MaterialTheme.colorScheme.onSurface,
): CardColors =
  CardDefaults.cardColors(
    containerColor = containerColor,
    contentColor = contentColor,
    // Disabled cards (e.g. a quick-route card with no station yet) keep their surface;
    // their content already explains why there is nothing to open.
    disabledContainerColor = containerColor,
    disabledContentColor = LocalBiziColors.current.ink,
  )

@Composable
internal fun biziCardElevation(): CardElevation =
  CardDefaults.cardElevation(
    defaultElevation = 0.dp,
    pressedElevation = 1.dp,
    focusedElevation = 0.dp,
    hoveredElevation = 0.dp,
  )

@Composable
internal fun biziCardBorder(
  color: Color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = BiziAlpha.borderDefault),
): BorderStroke = BorderStroke(width = 1.dp, color = color)

/**
 * Tonal surface card used across the app.
 *
 * Every card shares the same platform-aware [LocalBiziCardShape], hairline border and
 * flat elevation. Pass [onClick] instead of a `clickable` modifier so the ripple and
 * the pressed state are clipped to the card [shape] and the card is announced as a
 * button. [containerColor]/[contentColor]/[borderColor] allow status-tinted cards to
 * reuse the same geometry without falling back to a raw Material `Card`.
 */
@Composable
internal fun BiziCard(
  modifier: Modifier = Modifier,
  shape: Shape = LocalBiziCardShape.current,
  containerColor: Color = MaterialTheme.colorScheme.surfaceContainer,
  contentColor: Color = MaterialTheme.colorScheme.onSurface,
  borderColor: Color? = MaterialTheme.colorScheme.outlineVariant.copy(alpha = BiziAlpha.borderDefault),
  onClick: (() -> Unit)? = null,
  enabled: Boolean = true,
  content: @Composable ColumnScope.() -> Unit,
) {
  val colors = biziCardColors(containerColor, contentColor)
  val elevation = biziCardElevation()
  val border = borderColor?.let { biziCardBorder(it) }
  if (onClick != null) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val pressTransition = updateTransition(targetState = pressed, label = "bizi-card-press")
    val scaleState =
      pressTransition.animateFloat(
        transitionSpec = { MaterialTheme.motionScheme.fastSpatialSpec() },
        label = "bizi-card-scale",
      ) { isPressed ->
        if (isPressed) PRESSED_CARD_SCALE else 1f
      }
    val density = LocalDensity.current
    val cornerSpec: FiniteAnimationSpec<Dp> = MaterialTheme.motionScheme.fastSpatialSpec()
    val morphedShape = shape.pressMorph(pressTransition, density, cornerSpec)
    Card(
      onClick = onClick,
      modifier =
        modifier.graphicsLayer {
          scaleX = scaleState.value
          scaleY = scaleState.value
        },
      enabled = enabled,
      interactionSource = interactionSource,
      shape = morphedShape,
      colors = colors,
      border = border,
      elevation = elevation,
      content = content,
    )
  } else {
    Card(
      modifier = modifier,
      shape = shape,
      colors = colors,
      border = border,
      elevation = elevation,
      content = content,
    )
  }
}

private const val PRESSED_CARD_SCALE = 0.985f
private val PressedCornerReduction = BiziSpacing.small

/** Tightens the corners of a [RoundedCornerShape] while pressed (Material 3 Expressive shape morph). */
@Composable
private fun Shape.pressMorph(
  transition: Transition<Boolean>,
  density: Density,
  cornerSpec: FiniteAnimationSpec<Dp>,
): Shape {
  if (this !is RoundedCornerShape) return this
  val topStart =
    animatedCorner(topStart.toPx(Size.Unspecified, density), transition, density, cornerSpec, "top-start")
  val topEnd =
    animatedCorner(this.topEnd.toPx(Size.Unspecified, density), transition, density, cornerSpec, "top-end")
  val bottomEnd =
    animatedCorner(this.bottomEnd.toPx(Size.Unspecified, density), transition, density, cornerSpec, "bottom-end")
  val bottomStart =
    animatedCorner(this.bottomStart.toPx(Size.Unspecified, density), transition, density, cornerSpec, "bottom-start")
  return RoundedCornerShape(topStart, topEnd, bottomEnd, bottomStart)
}

@Composable
private fun animatedCorner(
  restingPx: Float,
  transition: Transition<Boolean>,
  density: Density,
  cornerSpec: FiniteAnimationSpec<Dp>,
  corner: String,
): Dp {
  val resting = with(density) { restingPx.toDp() }
  val pressedTarget = (resting - PressedCornerReduction).coerceAtLeast(0.dp)
  val value by transition.animateDp(
    transitionSpec = { cornerSpec },
    label = "bizi-card-corner-$corner",
  ) { pressed ->
    if (pressed) pressedTarget else resting
  }
  return value.coerceAtLeast(0.dp)
}
