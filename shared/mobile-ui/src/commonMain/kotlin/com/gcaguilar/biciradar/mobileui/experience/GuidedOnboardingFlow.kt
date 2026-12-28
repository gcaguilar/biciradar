package com.gcaguilar.biciradar.mobileui.experience

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.gcaguilar.biciradar.core.OnboardingChecklistSnapshot
import com.gcaguilar.biciradar.mobile_ui.generated.resources.*
import com.gcaguilar.biciradar.mobile_ui.generated.resources.Res
import com.gcaguilar.biciradar.mobileui.BiziSpacing
import com.gcaguilar.biciradar.mobileui.BiziTestTags
import org.jetbrains.compose.resources.stringResource

/**
 * First-run steps after the city choice. Only location is asked up front: notifications are
 * requested in context, when the user saves an alert, a routine or starts a trip watch (all of
 * which need an account), so a new user never grants a permission that nothing uses yet.
 */
enum class GuidedOnboardingStep {
  LocationPermission,
  Completed,
}

data class GuidedOnboardingCallbacks(
  val onRequestLocationPermission: () -> Unit,
  val onDismissLocationStep: () -> Unit,
  val onSkipAll: () -> Unit,
)

internal fun OnboardingChecklistSnapshot.guidedOnboardingStep(): GuidedOnboardingStep =
  when {
    !locationDecisionMade -> GuidedOnboardingStep.LocationPermission
    else -> GuidedOnboardingStep.Completed
  }

@Composable
fun GuidedOnboardingFlow(
  checklist: OnboardingChecklistSnapshot,
  callbacks: GuidedOnboardingCallbacks,
) {
  val step = checklist.guidedOnboardingStep()
  Box(
    modifier =
      Modifier
        .fillMaxSize()
        .background(MaterialTheme.colorScheme.background)
        .windowInsetsPadding(WindowInsets.safeDrawing),
  ) {
    Column(
      modifier =
        Modifier
          .fillMaxSize()
          .padding(horizontal = BiziSpacing.screenPadding)
          // Reserve room for the pinned skip action so step content never sits under it.
          .padding(top = 64.dp, bottom = BiziSpacing.screenPadding),
      verticalArrangement = Arrangement.Center,
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      when (step) {
        GuidedOnboardingStep.LocationPermission -> {
          Text(
            stringResource(Res.string.onboardingLocationTitle),
            style = MaterialTheme.typography.headlineSmall,
          )
          Spacer(Modifier.height(BiziSpacing.contentGap))
          Text(
            stringResource(Res.string.onboardingLocationBody),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Spacer(Modifier.height(BiziSpacing.extraLarge))
          Button(
            onClick = callbacks.onRequestLocationPermission,
            modifier = Modifier.fillMaxWidth().testTag(BiziTestTags.OnboardingAllow),
          ) { Text(stringResource(Res.string.onboardingAllow)) }
          Spacer(Modifier.height(BiziSpacing.rowGap))
          OutlinedButton(
            onClick = callbacks.onDismissLocationStep,
            modifier = Modifier.fillMaxWidth().testTag(BiziTestTags.OnboardingLater),
          ) { Text(stringResource(Res.string.onboardingLater)) }
        }

        GuidedOnboardingStep.Completed -> {
          Unit
        }
      }
    }
    // Drawn after the content with a higher z-index so the skip action stays tappable.
    TextButton(
      onClick = callbacks.onSkipAll,
      modifier =
        Modifier
          .align(Alignment.TopEnd)
          .zIndex(1f)
          .background(MaterialTheme.colorScheme.background)
          .padding(horizontal = BiziSpacing.screenPadding, vertical = BiziSpacing.rowGap)
          .testTag(BiziTestTags.OnboardingSkip),
    ) {
      Text(stringResource(Res.string.onboardingSkip))
    }
  }
}
