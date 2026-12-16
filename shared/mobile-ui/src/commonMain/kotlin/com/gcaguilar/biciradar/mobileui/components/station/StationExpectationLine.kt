package com.gcaguilar.biciradar.mobileui.components.station

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.gcaguilar.biciradar.mobile_ui.generated.resources.Res
import com.gcaguilar.biciradar.mobile_ui.generated.resources.expectedAtThisHour
import com.gcaguilar.biciradar.mobile_ui.generated.resources.expectedAtThisHourBikesOnly
import com.gcaguilar.biciradar.mobileui.LocalBiziColors
import com.gcaguilar.biciradar.mobileui.StationExpectation
import org.jetbrains.compose.resources.stringResource

/** Una línea con la disponibilidad habitual a esta hora. */
@Composable
internal fun StationExpectationLine(
  expectation: StationExpectation,
  modifier: Modifier = Modifier,
) {
  val text =
    if (expectation.docks != null) {
      stringResource(Res.string.expectedAtThisHour, expectation.bikes, expectation.docks)
    } else {
      stringResource(Res.string.expectedAtThisHourBikesOnly, expectation.bikes)
    }
  Text(
    text = text,
    style = MaterialTheme.typography.bodySmall,
    color = LocalBiziColors.current.muted,
    modifier = modifier,
  )
}
