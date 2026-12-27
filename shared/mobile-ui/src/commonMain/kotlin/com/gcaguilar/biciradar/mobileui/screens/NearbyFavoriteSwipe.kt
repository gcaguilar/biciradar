package com.gcaguilar.biciradar.mobileui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.gcaguilar.biciradar.mobile_ui.generated.resources.Res
import com.gcaguilar.biciradar.mobile_ui.generated.resources.remove
import com.gcaguilar.biciradar.mobile_ui.generated.resources.removeFromFavorites
import com.gcaguilar.biciradar.mobile_ui.generated.resources.save
import com.gcaguilar.biciradar.mobileui.LocalBiziCardShape
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource

internal const val SWIPE_HINT_KEY = "nearbyFavoriteSwipeSeen"

@Composable
internal expect fun rememberMarkSwipeHintSeen(): (() -> Unit)?

internal fun swipeProgress(
  progress: Float,
  delta: Float,
  width: Float,
): Float = (progress - delta / width).coerceIn(0f, 1f)

@Composable
internal fun NearbyFavoriteSwipe(
  favorite: Boolean,
  showHint: Boolean,
  onHintSeen: () -> Unit,
  onToggle: () -> Unit,
  modifier: Modifier = Modifier,
  content: @Composable (Modifier) -> Unit,
) {
  val width = 104.dp
  val widthPx = with(LocalDensity.current) { width.toPx() }
  val toggle by rememberUpdatedState(onToggle)
  val markSeen by rememberUpdatedState(onHintSeen)
  var drag by remember { mutableFloatStateOf(0f) }
  var dragging by remember { mutableStateOf(false) }
  var demonstrating by remember { mutableStateOf(false) }
  LaunchedEffect(showHint, dragging) {
    demonstrating = false
    if (showHint && !dragging) {
      delay(400)
      demonstrating = true
      delay(1100)
      demonstrating = false
      markSeen()
    }
  }
  val progress by animateFloatAsState(
    targetValue =
      when {
        dragging -> drag
        demonstrating -> 1f
        else -> 0f
      },
    animationSpec = if (dragging) snap() else tween(320),
    label = "nearby-favorite",
  )
  val action = stringResource(if (favorite) Res.string.removeFromFavorites else Res.string.save)
  Box(
    modifier
      .clip(LocalBiziCardShape.current)
      .pointerInput(widthPx) {
        detectHorizontalDragGestures(
          onDragStart = { dragging = true },
          onDragCancel = {
            drag = 0f
            dragging = false
          },
          onDragEnd = {
            if (drag >= 0.7f) {
              markSeen()
              toggle()
            }
            drag = 0f
            dragging = false
          },
        ) { change, delta ->
          change.consume()
          drag = swipeProgress(drag, delta, widthPx)
        }
      },
  ) {
    Box(
      Modifier
        .matchParentSize()
        .graphicsLayer { alpha = (progress * 5).coerceIn(0f, 1f) }
        .background(MaterialTheme.colorScheme.primaryContainer)
        .clearAndSetSemantics { },
      contentAlignment = Alignment.CenterEnd,
    ) {
      Column(Modifier.width(width), horizontalAlignment = Alignment.CenterHorizontally) {
        val color = MaterialTheme.colorScheme.onPrimaryContainer
        Icon(if (favorite) Icons.Rounded.FavoriteBorder else Icons.Rounded.Favorite, null, tint = color)
        Text(stringResource(if (favorite) Res.string.remove else Res.string.save), color = color)
      }
    }
    content(
      Modifier
        .graphicsLayer { translationX = -widthPx * progress }
        .semantics {
          customActions =
            listOf(
              CustomAccessibilityAction(action) {
                markSeen()
                toggle()
                true
              },
            )
        },
    )
  }
}
