package com.gcaguilar.biciradar.mobileui.components.trip

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.gcaguilar.biciradar.core.TRIP_ALERT_DURATION_OPTIONS_SECONDS
import com.gcaguilar.biciradar.core.TripMonitoringFailure
import com.gcaguilar.biciradar.mobile_ui.generated.resources.Res
import com.gcaguilar.biciradar.mobile_ui.generated.resources.monitorThisStation
import com.gcaguilar.biciradar.mobile_ui.generated.resources.monitorThisStationDescription
import com.gcaguilar.biciradar.mobile_ui.generated.resources.startMonitoring
import com.gcaguilar.biciradar.mobile_ui.generated.resources.tripAccountAction
import com.gcaguilar.biciradar.mobile_ui.generated.resources.tripAccountError
import com.gcaguilar.biciradar.mobile_ui.generated.resources.tripAccountWhy
import com.gcaguilar.biciradar.mobile_ui.generated.resources.tripDurationLabel
import com.gcaguilar.biciradar.mobile_ui.generated.resources.tripMonitoringNotificationsUnavailable
import com.gcaguilar.biciradar.mobile_ui.generated.resources.tripMonitoringSignInRequired
import com.gcaguilar.biciradar.mobile_ui.generated.resources.tripMonitoringUnavailable
import com.gcaguilar.biciradar.mobileui.BiziAlpha
import com.gcaguilar.biciradar.mobileui.BiziCard
import com.gcaguilar.biciradar.mobileui.BiziIconSize
import com.gcaguilar.biciradar.mobileui.BiziSpacing
import com.gcaguilar.biciradar.mobileui.LocalBiziColors
import com.gcaguilar.biciradar.mobileui.components.BiziLoadingIndicator
import org.jetbrains.compose.resources.stringResource

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun TripMonitoringSetupCard(
  selectedDurationSeconds: Int,
  onDurationSelected: (Int) -> Unit,
  onStartMonitoring: () -> Unit,
  failure: TripMonitoringFailure? = null,
  requiresAccount: Boolean = false,
  loginInProgress: Boolean = false,
  loginError: Boolean = false,
  onLogin: () -> Unit = {},
  modifier: Modifier = Modifier,
) {
  val c = LocalBiziColors.current
  val motion = MaterialTheme.motionScheme
  BiziCard(modifier = modifier) {
    Column(
      modifier =
        Modifier
          .padding(BiziSpacing.cardPadding)
          .animateContentSize(animationSpec = motion.defaultSpatialSpec()),
      verticalArrangement = Arrangement.spacedBy(BiziSpacing.contentGap),
    ) {
      Text(
        stringResource(Res.string.monitorThisStation),
        style = MaterialTheme.typography.titleSmall,
      )
      Text(
        stringResource(Res.string.monitorThisStationDescription),
        style = MaterialTheme.typography.bodySmall,
        color = c.muted,
      )
      Text(
        stringResource(Res.string.tripDurationLabel),
        style = MaterialTheme.typography.labelLarge,
      )
      Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(BiziSpacing.rowGap),
      ) {
        TRIP_ALERT_DURATION_OPTIONS_SECONDS.forEach { durationSeconds ->
          val minutes = durationSeconds / 60
          FilterChip(
            selected = selectedDurationSeconds == durationSeconds,
            onClick = { onDurationSelected(durationSeconds) },
            label = { Text("$minutes min") },
            shapes = FilterChipDefaults.shapes(),
            colors =
              FilterChipDefaults.filterChipColors(
                selectedContainerColor = c.red.copy(alpha = BiziAlpha.tint),
                selectedLabelColor = c.red,
              ),
          )
        }
      }
      AnimatedVisibility(
        visible = failure != null,
        enter = fadeIn(motion.defaultEffectsSpec()) + expandVertically(motion.defaultSpatialSpec()),
        exit = fadeOut(motion.fastEffectsSpec()) + shrinkVertically(motion.fastSpatialSpec()),
      ) {
        failure?.let {
          Text(
            text =
              stringResource(
                when (it) {
                  TripMonitoringFailure.SignInRequired -> Res.string.tripMonitoringSignInRequired
                  TripMonitoringFailure.NotificationsUnavailable -> Res.string.tripMonitoringNotificationsUnavailable
                  TripMonitoringFailure.BackendUnavailable -> Res.string.tripMonitoringUnavailable
                },
              ),
            style = MaterialTheme.typography.bodySmall,
            color = c.red,
          )
        }
      }
      if (requiresAccount) {
        Text(
          text = stringResource(Res.string.tripAccountWhy),
          style = MaterialTheme.typography.bodySmall,
          color = c.muted,
        )
        AnimatedVisibility(
          visible = loginError,
          enter = fadeIn(motion.defaultEffectsSpec()) + expandVertically(motion.defaultSpatialSpec()),
          exit = fadeOut(motion.fastEffectsSpec()) + shrinkVertically(motion.fastSpatialSpec()),
        ) {
          Text(
            text = stringResource(Res.string.tripAccountError),
            style = MaterialTheme.typography.bodySmall,
            color = c.red,
          )
        }
        Button(
          onClick = onLogin,
          enabled = !loginInProgress,
          modifier = Modifier.fillMaxWidth(),
          colors = ButtonDefaults.buttonColors(containerColor = c.red, contentColor = c.onAccent),
        ) {
          if (loginInProgress) {
            BiziLoadingIndicator(
              modifier = Modifier.size(BiziIconSize.medium),
              color = c.onAccent,
            )
            Spacer(Modifier.width(BiziSpacing.inlineGap))
          }
          Text(stringResource(Res.string.tripAccountAction))
        }
      } else {
        Button(
          onClick = onStartMonitoring,
          modifier = Modifier.fillMaxWidth(),
          colors = ButtonDefaults.buttonColors(containerColor = c.ink, contentColor = c.onAccent),
        ) {
          Text(stringResource(Res.string.startMonitoring))
        }
      }
    }
  }
}
