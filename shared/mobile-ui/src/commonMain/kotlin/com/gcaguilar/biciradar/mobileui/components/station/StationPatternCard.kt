package com.gcaguilar.biciradar.mobileui.components.station

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.gcaguilar.biciradar.core.StationHourlyPattern
import com.gcaguilar.biciradar.mobile_ui.generated.resources.Res
import com.gcaguilar.biciradar.mobile_ui.generated.resources.averageBikesHour
import com.gcaguilar.biciradar.mobile_ui.generated.resources.mostBikes
import com.gcaguilar.biciradar.mobile_ui.generated.resources.mostSlots
import com.gcaguilar.biciradar.mobile_ui.generated.resources.noDataForDayType
import com.gcaguilar.biciradar.mobile_ui.generated.resources.noUsagePatternData
import com.gcaguilar.biciradar.mobile_ui.generated.resources.usagePattern
import com.gcaguilar.biciradar.mobileui.BiziAlpha
import com.gcaguilar.biciradar.mobileui.BiziCard
import com.gcaguilar.biciradar.mobileui.BiziIconSize
import com.gcaguilar.biciradar.mobileui.BiziSpacing
import com.gcaguilar.biciradar.mobileui.ChoiceGroup
import com.gcaguilar.biciradar.mobileui.LocalBiziColors
import com.gcaguilar.biciradar.mobileui.components.BiziLoadingIndicator
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun StationPatternCard(
  patterns: List<StationHourlyPattern>,
  isLoading: Boolean,
  isError: Boolean,
  showWeekend: Boolean,
  onToggleDayType: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = LocalBiziColors.current
  val motion = MaterialTheme.motionScheme

  BiziCard(modifier = modifier) {
    Column(
      modifier = Modifier.padding(BiziSpacing.cardPadding),
      verticalArrangement = Arrangement.spacedBy(BiziSpacing.contentGap),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = stringResource(Res.string.usagePattern),
          style = MaterialTheme.typography.titleSmall,
          modifier = Modifier.weight(1f),
        )
        ChoiceGroup(
          options = listOf("L-V", "S-D"),
          selectedIndex = if (showWeekend) 1 else 0,
          onSelect = { onToggleDayType() },
          modifier = Modifier.width(132.dp),
        )
      }

      val contentKey =
        when {
          isLoading -> "loading"
          isError || patterns.isEmpty() -> "empty"
          showWeekend -> "weekend"
          else -> "weekday"
        }
      AnimatedContent(
        targetState = contentKey,
        transitionSpec = {
          (
            fadeIn(motion.defaultEffectsSpec()) +
              slideInVertically(motion.defaultSpatialSpec()) { height -> height / 8 }
          ).togetherWith(
            fadeOut(motion.fastEffectsSpec()) +
              slideOutVertically(motion.fastSpatialSpec()) { height -> -height / 8 },
          )
        },
        label = "station-pattern-content",
      ) { state ->
        when (state) {
          "loading" -> {
            Box(
              modifier = Modifier.fillMaxWidth().height(160.dp),
              contentAlignment = Alignment.Center,
            ) {
              BiziLoadingIndicator(color = colors.red, modifier = Modifier.size(BiziIconSize.extraLarge))
            }
          }

          "empty" -> {
            Box(
              modifier = Modifier.fillMaxWidth().height(80.dp),
              contentAlignment = Alignment.Center,
            ) {
              Text(
                stringResource(Res.string.noUsagePatternData),
                style = MaterialTheme.typography.bodySmall,
                color = colors.muted,
              )
            }
          }

          else -> {
            val dayType = if (state == "weekend") "WEEKEND" else "WEEKDAY"
            val filtered =
              remember(patterns, dayType) {
                patterns.filter { it.dayType == dayType }.sortedBy { it.hour }
              }
            if (filtered.isEmpty()) {
              Box(
                modifier = Modifier.fillMaxWidth().height(80.dp),
                contentAlignment = Alignment.Center,
              ) {
                Text(
                  stringResource(Res.string.noDataForDayType),
                  style = MaterialTheme.typography.bodySmall,
                  color = colors.muted,
                )
              }
            } else {
              Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(BiziSpacing.rowGap),
              ) {
                Text(
                  stringResource(Res.string.averageBikesHour),
                  style = MaterialTheme.typography.bodySmall,
                  color = colors.muted,
                )
                StationPatternChart(
                  patterns = filtered,
                  modifier = Modifier.fillMaxWidth().height(160.dp),
                )
                val bestBikesHour = filtered.maxByOrNull { it.bikesAvg }
                val bestSlotsHour = filtered.maxByOrNull { it.anchorsAvg }
                if (bestBikesHour != null && bestSlotsHour != null) {
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(BiziSpacing.rowGap),
                  ) {
                    PatternHintPill(
                      modifier = Modifier.weight(1f),
                      label = stringResource(Res.string.mostBikes),
                      value = "${bestBikesHour.hour}:00h (~${bestBikesHour.bikesAvg.roundToInt()})",
                      tint = colors.red,
                    )
                    PatternHintPill(
                      modifier = Modifier.weight(1f),
                      label = stringResource(Res.string.mostSlots),
                      value = "${bestSlotsHour.hour}:00h (~${bestSlotsHour.anchorsAvg.roundToInt()})",
                      tint = colors.blue,
                    )
                  }
                }
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun PatternHintPill(
  label: String,
  value: String,
  tint: androidx.compose.ui.graphics.Color,
  modifier: Modifier = Modifier,
) {
  Surface(
    modifier = modifier,
    shape = MaterialTheme.shapes.large,
    color = tint.copy(alpha = BiziAlpha.tint),
  ) {
    Column(
      modifier =
        Modifier.padding(
          horizontal = BiziSpacing.chipHorizontal,
          vertical = BiziSpacing.rowGap,
        ),
    ) {
      Text(label, style = MaterialTheme.typography.labelSmall, color = tint)
      Text(
        value,
        style = MaterialTheme.typography.titleSmall,
      )
    }
  }
}
