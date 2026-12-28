package com.gcaguilar.biciradar.mobileui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsBike
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.gcaguilar.biciradar.mobile_ui.generated.resources.*
import com.gcaguilar.biciradar.mobileui.components.BiziBottomSheet
import org.jetbrains.compose.resources.stringResource

internal sealed interface TopUpdateBanner {
  data object Hidden : TopUpdateBanner

  data class Available(
    val version: String,
    val flexible: Boolean,
    val storeUrl: String?,
  ) : TopUpdateBanner

  data class Downloaded(
    val version: String,
  ) : TopUpdateBanner
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun BoxScope.EngagementTopOverlays(
  updateBanner: TopUpdateBanner,
  showFeedbackNudge: Boolean,
  onDismissAvailableUpdate: (String) -> Unit,
  onDismissDownloadedUpdate: () -> Unit,
  onStartUpdate: () -> Unit,
  onRestartToUpdate: () -> Unit,
  onFeedbackSend: () -> Unit,
  onFeedbackDismiss: () -> Unit,
) {
  val motion = MaterialTheme.motionScheme
  Column(
    modifier =
      Modifier
        .align(Alignment.TopCenter)
        .fillMaxWidth()
        .statusBarsPadding()
        .padding(horizontal = BiziSpacing.medium, vertical = BiziSpacing.rowGap)
        .zIndex(4f)
        .animateContentSize(animationSpec = motion.defaultSpatialSpec()),
    verticalArrangement = Arrangement.spacedBy(BiziSpacing.rowGap),
  ) {
    AnimatedContent(
      targetState = updateBanner,
      transitionSpec = {
        fadeIn(motion.defaultEffectsSpec()) togetherWith fadeOut(motion.fastEffectsSpec())
      },
      label = "top-update-banner",
    ) { banner ->
      when (banner) {
        TopUpdateBanner.Hidden -> {
          Unit
        }

        is TopUpdateBanner.Available -> {
          Surface(
            color = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            shape = MaterialTheme.shapes.largeIncreased,
            shadowElevation = 2.dp,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(
              modifier = Modifier.padding(BiziSpacing.cardPadding),
              verticalArrangement = Arrangement.spacedBy(BiziSpacing.rowGap),
            ) {
              Text(
                text = stringResource(Res.string.updateAvailableTitle),
                style = MaterialTheme.typography.titleSmall,
              )
              Row(
                horizontalArrangement = Arrangement.spacedBy(BiziSpacing.rowGap),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Button(onClick = onStartUpdate) {
                  Text(stringResource(Res.string.updateNow))
                }
                TextButton(onClick = { onDismissAvailableUpdate(banner.version) }) {
                  Text(stringResource(Res.string.updateDismiss))
                }
              }
            }
          }
        }

        is TopUpdateBanner.Downloaded -> {
          Surface(
            color = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            shape = MaterialTheme.shapes.largeIncreased,
            shadowElevation = 2.dp,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(
              modifier = Modifier.padding(BiziSpacing.cardPadding),
              verticalArrangement = Arrangement.spacedBy(BiziSpacing.rowGap),
            ) {
              Text(
                text = stringResource(Res.string.restartToUpdate),
                style = MaterialTheme.typography.bodyMedium,
              )
              Row(
                horizontalArrangement = Arrangement.spacedBy(BiziSpacing.rowGap),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Button(onClick = onRestartToUpdate) {
                  Text(stringResource(Res.string.restartToUpdate))
                }
                TextButton(onClick = onDismissDownloadedUpdate) {
                  Text(stringResource(Res.string.close))
                }
              }
            }
          }
        }
      }
    }

    AnimatedVisibility(
      visible = showFeedbackNudge,
      enter = fadeIn(motion.defaultEffectsSpec()) + expandVertically(motion.defaultSpatialSpec()),
      exit = fadeOut(motion.fastEffectsSpec()) + shrinkVertically(motion.fastSpatialSpec()),
    ) {
      FeedbackNudgeCard(
        onFeedbackSend = onFeedbackSend,
        onFeedbackDismiss = onFeedbackDismiss,
      )
    }
  }
}

@Composable
internal fun FeedbackNudgeCard(
  onFeedbackSend: () -> Unit,
  onFeedbackDismiss: () -> Unit,
) {
  val colors = LocalBiziColors.current
  Surface(
    color = MaterialTheme.colorScheme.surfaceContainerHigh,
    shape = MaterialTheme.shapes.largeIncreased,
    shadowElevation = 2.dp,
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier.padding(BiziSpacing.cardPadding),
      verticalArrangement = Arrangement.spacedBy(BiziSpacing.rowGap),
    ) {
      Text(
        text = stringResource(Res.string.feedbackNudgeTitle),
        style = MaterialTheme.typography.titleSmall,
        color = colors.ink,
      )
      Text(
        text = stringResource(Res.string.feedbackNudgeBody),
        style = MaterialTheme.typography.bodySmall,
        color = colors.muted,
      )
      Row(
        horizontalArrangement = Arrangement.spacedBy(BiziSpacing.rowGap),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        FilledTonalButton(onClick = onFeedbackSend) {
          Text(stringResource(Res.string.feedbackNudgeAction))
        }
        TextButton(onClick = onFeedbackDismiss) {
          Text(stringResource(Res.string.updateDismiss))
        }
      }
    }
  }
}

@Composable
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
internal fun FeedbackBottomSheet(
  onDismiss: () -> Unit,
  onOpenFeedbackForm: () -> Unit,
) {
  val colors = LocalBiziColors.current
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  BiziBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = colors.surface,
  ) {
    Column(
      modifier =
        Modifier
          .animateContentSize(animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec())
          .padding(
            start = BiziSpacing.sheetPadding,
            end = BiziSpacing.sheetPadding,
            top = BiziSpacing.rowGap,
            bottom = BiziSpacing.sheetPadding,
          ),
      verticalArrangement = Arrangement.spacedBy(BiziSpacing.sectionGap),
    ) {
      Text(
        text = stringResource(Res.string.feedbackAndSuggestions),
        color = colors.ink,
        style = MaterialTheme.typography.titleLarge,
      )
      Text(
        text = stringResource(Res.string.feedbackDescription),
        color = colors.muted,
      )
      Row(
        horizontalArrangement = Arrangement.spacedBy(BiziSpacing.rowGap),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Button(onClick = onOpenFeedbackForm) {
          Text(stringResource(Res.string.openFeedbackForm))
        }
        TextButton(onClick = onDismiss) {
          Text(stringResource(Res.string.close))
        }
      }
    }
  }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun StartupSplashScreen(mobilePlatform: MobileUiPlatform) {
  val colors = LocalBiziColors.current
  val backgroundColor =
    if (mobilePlatform == MobileUiPlatform.IOS) {
      colors.groupedBackground
    } else {
      colors.background
    }
  Box(
    modifier =
      Modifier
        .fillMaxSize()
        .background(backgroundColor),
    contentAlignment = Alignment.Center,
  ) {
    Column(
      modifier = Modifier.padding(horizontal = BiziSpacing.extraExtraLarge),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(BiziSpacing.sectionGap),
    ) {
      Surface(
        shape = MaterialShapes.Cookie9Sided.toShape(),
        color = colors.red,
      ) {
        Icon(
          imageVector = Icons.AutoMirrored.Rounded.DirectionsBike,
          contentDescription = null,
          tint = colors.onAccent,
          modifier =
            Modifier
              .padding(BiziSpacing.extraLarge)
              .size(BiziIconSize.extraLarge),
        )
      }
      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(BiziSpacing.tightGap),
      ) {
        Text(
          text = stringResource(Res.string.appName),
          style = MaterialTheme.typography.headlineMedium,
          color = colors.red,
        )
        Text(
          text = stringResource(Res.string.loadingStationsFavoritesShortcuts),
          style = MaterialTheme.typography.bodyMedium,
          color = colors.muted,
        )
      }
      Text(
        text =
          if (mobilePlatform == MobileUiPlatform.IOS) {
            stringResource(Res.string.preparingIphoneExperience)
          } else {
            stringResource(Res.string.preparingAndroidExperience)
          },
        style = MaterialTheme.typography.labelMedium,
        color = colors.muted,
      )
      LoadingIndicator(color = colors.red)
    }
  }
}
