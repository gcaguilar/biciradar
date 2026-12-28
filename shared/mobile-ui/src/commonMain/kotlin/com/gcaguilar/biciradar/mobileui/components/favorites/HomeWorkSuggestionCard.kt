package com.gcaguilar.biciradar.mobileui.components.favorites

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.gcaguilar.biciradar.core.suggestions.SuggestedRole
import com.gcaguilar.biciradar.mobile_ui.generated.resources.Res
import com.gcaguilar.biciradar.mobile_ui.generated.resources.homeWorkSuggestionHome
import com.gcaguilar.biciradar.mobile_ui.generated.resources.homeWorkSuggestionNotNow
import com.gcaguilar.biciradar.mobile_ui.generated.resources.homeWorkSuggestionSaveHome
import com.gcaguilar.biciradar.mobile_ui.generated.resources.homeWorkSuggestionSaveWork
import com.gcaguilar.biciradar.mobile_ui.generated.resources.homeWorkSuggestionWork
import com.gcaguilar.biciradar.mobileui.BiziCard
import com.gcaguilar.biciradar.mobileui.BiziSpacing
import com.gcaguilar.biciradar.mobileui.BiziTestTags
import com.gcaguilar.biciradar.mobileui.viewmodel.HomeWorkSuggestionUi
import org.jetbrains.compose.resources.stringResource

/** Dismissible card offering to save a frequently opened station as Casa/Trabajo. */
@Composable
internal fun HomeWorkSuggestionCard(
  suggestion: HomeWorkSuggestionUi,
  onAccept: () -> Unit,
  onDismiss: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val stationName = suggestion.station.name
  val message =
    when (suggestion.role) {
      SuggestedRole.Home -> stringResource(Res.string.homeWorkSuggestionHome, stationName)
      SuggestedRole.Work -> stringResource(Res.string.homeWorkSuggestionWork, stationName)
    }
  val acceptLabel =
    when (suggestion.role) {
      SuggestedRole.Home -> stringResource(Res.string.homeWorkSuggestionSaveHome)
      SuggestedRole.Work -> stringResource(Res.string.homeWorkSuggestionSaveWork)
    }
  BiziCard(modifier = modifier.fillMaxWidth().testTag(BiziTestTags.HomeWorkSuggestionCard)) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(BiziSpacing.cardPadding),
      verticalArrangement = Arrangement.spacedBy(BiziSpacing.contentGap),
    ) {
      Text(text = message, style = MaterialTheme.typography.bodyMedium)
      Row(horizontalArrangement = Arrangement.spacedBy(BiziSpacing.inlineGap)) {
        TextButton(onClick = onAccept, modifier = Modifier.testTag(BiziTestTags.HomeWorkSuggestionAccept)) {
          Text(acceptLabel)
        }
        TextButton(onClick = onDismiss, modifier = Modifier.testTag(BiziTestTags.HomeWorkSuggestionDismiss)) {
          Text(stringResource(Res.string.homeWorkSuggestionNotNow))
        }
      }
    }
  }
}
