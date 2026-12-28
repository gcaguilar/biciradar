package com.gcaguilar.biciradar.mobileui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.zIndex
import com.gcaguilar.biciradar.mobile_ui.generated.resources.*
import com.gcaguilar.biciradar.mobileui.components.biziTopAppBarColors
import com.gcaguilar.biciradar.mobileui.experience.ChangelogCatalogEntry
import com.gcaguilar.biciradar.mobileui.experience.ChangelogVersionSection
import org.jetbrains.compose.resources.stringResource

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ChangelogHistoryScreen(
  mobilePlatform: MobileUiPlatform,
  sections: List<ChangelogVersionSection>,
  highlightedVersion: String?,
  onBack: () -> Unit,
) {
  val colors = LocalBiziColors.current
  PlatformBackHandler(enabled = true, onBack = onBack)
  Surface(
    modifier =
      Modifier
        .fillMaxSize()
        .zIndex(8f),
    color = pageBackgroundColor(mobilePlatform),
  ) {
    val topBarScroll = TopAppBarDefaults.pinnedScrollBehavior()
    Scaffold(
      modifier = Modifier.nestedScroll(topBarScroll.nestedScrollConnection),
      containerColor = androidx.compose.ui.graphics.Color.Transparent,
      topBar = {
        TopAppBar(
          colors = biziTopAppBarColors(mobilePlatform),
          scrollBehavior = topBarScroll,
          title = {
            Text(stringResource(Res.string.changelogWhatsNew))
          },
          navigationIcon = {
            IconButton(onClick = onBack) {
              Icon(
                Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = stringResource(Res.string.back),
              )
            }
          },
          actions = {
            TextButton(onClick = onBack) {
              Text(stringResource(Res.string.gotIt))
            }
          },
        )
      },
    ) { innerPadding ->
      LazyColumn(
        modifier =
          Modifier
            .fillMaxSize()
            .responsivePageWidth(),
        contentPadding =
          PaddingValues(
            start = BiziSpacing.screenPadding,
            end = BiziSpacing.screenPadding,
            top = innerPadding.calculateTopPadding() + BiziSpacing.screenPadding,
            bottom = innerPadding.calculateBottomPadding() + BiziSpacing.screenPadding,
          ),
        verticalArrangement = Arrangement.spacedBy(BiziSpacing.sectionGap),
      ) {
        items(
          items = sections,
          key = { it.versionName },
        ) { section ->
          val isHighlighted = section.versionName == highlightedVersion
          BiziCard(
            containerColor = if (isHighlighted) colors.red.copy(alpha = BiziAlpha.tint) else colors.surface,
            borderColor =
              if (isHighlighted) {
                colors.red.copy(alpha = BiziAlpha.strongSelectedBorder)
              } else {
                colors.panel
              },
          ) {
            androidx.compose.foundation.layout.Column(
              modifier = Modifier.padding(BiziSpacing.cardPadding),
              verticalArrangement = Arrangement.spacedBy(BiziSpacing.contentGap),
            ) {
              Text(
                text = "v${section.versionName}",
                style = MaterialTheme.typography.titleMedium,
                color = if (isHighlighted) colors.red else colors.ink,
              )
              section.entries.forEach { entry ->
                ChangelogEntryItem(entry)
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun ChangelogEntryItem(entry: ChangelogCatalogEntry) {
  val colors = LocalBiziColors.current
  androidx.compose.foundation.layout.Column(
    verticalArrangement = Arrangement.spacedBy(BiziSpacing.tightGap),
  ) {
    Text(
      stringResource(entry.titleKey),
      style = MaterialTheme.typography.titleSmall,
    )
    Text(
      stringResource(entry.descriptionKey),
      style = MaterialTheme.typography.bodySmall,
      color = colors.muted,
    )
  }
}
