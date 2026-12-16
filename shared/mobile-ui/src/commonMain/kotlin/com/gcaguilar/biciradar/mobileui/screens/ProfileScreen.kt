package com.gcaguilar.biciradar.mobileui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.gcaguilar.biciradar.core.City
import com.gcaguilar.biciradar.core.PreferredMapApp
import com.gcaguilar.biciradar.core.ThemePreference
import com.gcaguilar.biciradar.core.auth.AuthState
import com.gcaguilar.biciradar.mobile_ui.generated.resources.Res
import com.gcaguilar.biciradar.mobile_ui.generated.resources.aboutAppTitle
import com.gcaguilar.biciradar.mobile_ui.generated.resources.accountDeleteAction
import com.gcaguilar.biciradar.mobile_ui.generated.resources.accountDeleteConfirmAction
import com.gcaguilar.biciradar.mobile_ui.generated.resources.accountDeleteConfirmBody
import com.gcaguilar.biciradar.mobile_ui.generated.resources.accountDeleteConfirmTitle
import com.gcaguilar.biciradar.mobile_ui.generated.resources.accountDeleteFailedBody
import com.gcaguilar.biciradar.mobile_ui.generated.resources.accountDeleteFailedTitle
import com.gcaguilar.biciradar.mobile_ui.generated.resources.accountDeletedBody
import com.gcaguilar.biciradar.mobile_ui.generated.resources.accountDeletedTitle
import com.gcaguilar.biciradar.mobile_ui.generated.resources.accountDeleting
import com.gcaguilar.biciradar.mobile_ui.generated.resources.accountLocalOnlyDescription
import com.gcaguilar.biciradar.mobile_ui.generated.resources.accountModeLocal
import com.gcaguilar.biciradar.mobile_ui.generated.resources.accountModeSynced
import com.gcaguilar.biciradar.mobile_ui.generated.resources.accountSignInAction
import com.gcaguilar.biciradar.mobile_ui.generated.resources.accountSignInError
import com.gcaguilar.biciradar.mobile_ui.generated.resources.accountSignOutAction
import com.gcaguilar.biciradar.mobile_ui.generated.resources.accountSignedInDescription
import com.gcaguilar.biciradar.mobile_ui.generated.resources.accountTitle
import com.gcaguilar.biciradar.mobile_ui.generated.resources.alertsRoutinesTitle
import com.gcaguilar.biciradar.mobile_ui.generated.resources.appVersionLabel
import com.gcaguilar.biciradar.mobile_ui.generated.resources.appearance
import com.gcaguilar.biciradar.mobile_ui.generated.resources.appearanceDescription
import com.gcaguilar.biciradar.mobile_ui.generated.resources.cancel
import com.gcaguilar.biciradar.mobile_ui.generated.resources.citySelectionSearchNoResults
import com.gcaguilar.biciradar.mobile_ui.generated.resources.citySelectionSearchPlaceholder
import com.gcaguilar.biciradar.mobile_ui.generated.resources.citySelectionSubtitle
import com.gcaguilar.biciradar.mobile_ui.generated.resources.clearUsageConfirmAction
import com.gcaguilar.biciradar.mobile_ui.generated.resources.clearUsageConfirmBody
import com.gcaguilar.biciradar.mobile_ui.generated.resources.clearUsageConfirmTitle
import com.gcaguilar.biciradar.mobile_ui.generated.resources.clearUsageDescription
import com.gcaguilar.biciradar.mobile_ui.generated.resources.clearUsageDone
import com.gcaguilar.biciradar.mobile_ui.generated.resources.clearUsageTitle
import com.gcaguilar.biciradar.mobile_ui.generated.resources.close
import com.gcaguilar.biciradar.mobile_ui.generated.resources.dark
import com.gcaguilar.biciradar.mobile_ui.generated.resources.dataSourceDescription
import com.gcaguilar.biciradar.mobile_ui.generated.resources.dataSourceDetailsAction
import com.gcaguilar.biciradar.mobile_ui.generated.resources.dataSourceGbfsDetail
import com.gcaguilar.biciradar.mobile_ui.generated.resources.dataSourceTitle
import com.gcaguilar.biciradar.mobile_ui.generated.resources.feedbackAndSuggestions
import com.gcaguilar.biciradar.mobile_ui.generated.resources.feedbackDescription
import com.gcaguilar.biciradar.mobile_ui.generated.resources.iPhoneRouteApp
import com.gcaguilar.biciradar.mobile_ui.generated.resources.iPhoneRouteAppDescription
import com.gcaguilar.biciradar.mobile_ui.generated.resources.iPhoneRouteAppFallback
import com.gcaguilar.biciradar.mobile_ui.generated.resources.light
import com.gcaguilar.biciradar.mobile_ui.generated.resources.nearbyStationRadius
import com.gcaguilar.biciradar.mobile_ui.generated.resources.nearbyStationRadiusDescription
import com.gcaguilar.biciradar.mobile_ui.generated.resources.openFeedbackForm
import com.gcaguilar.biciradar.mobile_ui.generated.resources.openPrivacyPolicy
import com.gcaguilar.biciradar.mobile_ui.generated.resources.openShortcutsGuide
import com.gcaguilar.biciradar.mobile_ui.generated.resources.permissionDenied
import com.gcaguilar.biciradar.mobile_ui.generated.resources.permissionGranted
import com.gcaguilar.biciradar.mobile_ui.generated.resources.permissionNotRequested
import com.gcaguilar.biciradar.mobile_ui.generated.resources.permissionsLocationLabel
import com.gcaguilar.biciradar.mobile_ui.generated.resources.permissionsNotificationsLabel
import com.gcaguilar.biciradar.mobile_ui.generated.resources.permissionsOpenSettings
import com.gcaguilar.biciradar.mobile_ui.generated.resources.permissionsTitle
import com.gcaguilar.biciradar.mobile_ui.generated.resources.preferencesTitle
import com.gcaguilar.biciradar.mobile_ui.generated.resources.privacyAndData
import com.gcaguilar.biciradar.mobile_ui.generated.resources.privacyDescription
import com.gcaguilar.biciradar.mobile_ui.generated.resources.profileSetupCardAction
import com.gcaguilar.biciradar.mobile_ui.generated.resources.profileSetupCardBody
import com.gcaguilar.biciradar.mobile_ui.generated.resources.profileSetupCardTitle
import com.gcaguilar.biciradar.mobile_ui.generated.resources.profileSubtitle
import com.gcaguilar.biciradar.mobile_ui.generated.resources.rateApp
import com.gcaguilar.biciradar.mobile_ui.generated.resources.retry
import com.gcaguilar.biciradar.mobile_ui.generated.resources.routinesManage
import com.gcaguilar.biciradar.mobile_ui.generated.resources.savedPlaceAlertsProfileAction
import com.gcaguilar.biciradar.mobile_ui.generated.resources.savedPlaceAlertsProfileSubtitle
import com.gcaguilar.biciradar.mobile_ui.generated.resources.selectedCity
import com.gcaguilar.biciradar.mobile_ui.generated.resources.settings
import com.gcaguilar.biciradar.mobile_ui.generated.resources.shortcuts
import com.gcaguilar.biciradar.mobile_ui.generated.resources.shortcutsReviewCommands
import com.gcaguilar.biciradar.mobile_ui.generated.resources.system
import com.gcaguilar.biciradar.mobile_ui.generated.resources.tripRoutinesDescription
import com.gcaguilar.biciradar.mobile_ui.generated.resources.viewWhatsNew
import com.gcaguilar.biciradar.mobileui.BiziCard
import com.gcaguilar.biciradar.mobileui.BiziSpacing
import com.gcaguilar.biciradar.mobileui.BiziTestTags
import com.gcaguilar.biciradar.mobileui.LocalBiziColors
import com.gcaguilar.biciradar.mobileui.MobileUiPlatform
import com.gcaguilar.biciradar.mobileui.components.SearchRadiusSelector
import com.gcaguilar.biciradar.mobileui.components.buttons.RadiusSelectionButton
import com.gcaguilar.biciradar.mobileui.components.cards.BiziSectionCard
import com.gcaguilar.biciradar.mobileui.pageBackgroundColor
import com.gcaguilar.biciradar.mobileui.responsivePageWidth
import com.gcaguilar.biciradar.mobileui.viewmodel.AccountDeletionUiState
import com.gcaguilar.biciradar.mobileui.viewmodel.PermissionStatus
import com.gcaguilar.biciradar.mobileui.viewmodel.ProfileUiState
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun ProfileScreen(
  state: ProfileUiState,
  mobilePlatform: MobileUiPlatform,
  paddingValues: PaddingValues,
  onSearchRadiusSelected: (Int) -> Unit,
  onPreferredMapAppSelected: (PreferredMapApp) -> Unit,
  onThemePreferenceSelected: (ThemePreference) -> Unit,
  onCitySelected: (City) -> Unit,
  onCitySearchQueryChange: (String) -> Unit,
  onClearCitySearchQuery: () -> Unit,
  onShowChangelog: () -> Unit,
  onOpenOnboarding: () -> Unit,
  onOpenShortcuts: () -> Unit,
  onOpenRoutines: () -> Unit,
  onOpenAlerts: () -> Unit,
  onClearUsageData: () -> Unit,
  onDismissUsageDataCleared: () -> Unit,
  onOpenFeedback: () -> Unit,
  onRateApp: () -> Unit,
  onLogin: () -> Unit,
  onLogout: () -> Unit,
  onDeleteAccount: () -> Unit,
  onDismissAccountDeletionResult: () -> Unit,
  onOpenAppSettings: () -> Unit,
) {
  var showDataSourcesDialog by remember { mutableStateOf(false) }
  var confirmAccountDeletion by remember { mutableStateOf(false) }
  var confirmClearUsage by remember { mutableStateOf(false) }
  val accountDeletion = state.accountDeletion
  val deletingAccount = accountDeletion == AccountDeletionUiState.Deleting
  Box(
    modifier =
      Modifier
        .fillMaxSize()
        .padding(paddingValues)
        .background(pageBackgroundColor(mobilePlatform)),
    contentAlignment = Alignment.TopCenter,
  ) {
    LazyColumn(
      modifier = Modifier.responsivePageWidth(),
      contentPadding = PaddingValues(BiziSpacing.screenPadding),
      verticalArrangement = Arrangement.spacedBy(BiziSpacing.screenPadding),
    ) {
      item {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Text(
            text = stringResource(Res.string.settings),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
          )
          Text(
            text = stringResource(Res.string.profileSubtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = LocalBiziColors.current.muted,
          )
        }
      }
      if (state.showProfileSetupCard) {
        item {
          BiziSectionCard(
            title = stringResource(Res.string.profileSetupCardTitle),
            description = stringResource(Res.string.profileSetupCardBody),
            actionLabel = stringResource(Res.string.profileSetupCardAction),
            onAction = onOpenOnboarding,
            actionTestTag = "profile_setup_continue",
            contentSpacing = BiziSpacing.medium,
          )
        }
      }
      item {
        val authenticated = state.authState == AuthState.Authenticated
        BiziSectionCard(
          title = stringResource(Res.string.accountTitle),
          description =
            stringResource(
              if (authenticated) {
                Res.string.accountSignedInDescription
              } else {
                Res.string.accountLocalOnlyDescription
              },
            ),
          modifier = Modifier.testTag(BiziTestTags.ProfileAccountSection),
        ) {
          if (authenticated) {
            Column(verticalArrangement = Arrangement.spacedBy(BiziSpacing.small)) {
              TextButton(
                onClick = onLogout,
                enabled = !state.authLogoutInProgress && !deletingAccount,
                modifier = Modifier.testTag(BiziTestTags.ProfileAccountSignOut),
              ) {
                if (state.authLogoutInProgress) {
                  CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp,
                  )
                  Spacer(modifier = Modifier.width(BiziSpacing.medium))
                }
                Text(stringResource(Res.string.accountSignOutAction))
              }
              TextButton(
                onClick = { confirmAccountDeletion = true },
                enabled = !deletingAccount && !state.authLogoutInProgress,
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                modifier = Modifier.testTag(BiziTestTags.ProfileAccountDelete),
              ) {
                Text(
                  text =
                    if (deletingAccount) {
                      stringResource(Res.string.accountDeleting)
                    } else {
                      stringResource(Res.string.accountDeleteAction)
                    },
                )
              }
            }
          } else if (state.authConfigured) {
            Column(verticalArrangement = Arrangement.spacedBy(BiziSpacing.small)) {
              Button(
                onClick = onLogin,
                enabled = !state.authLoginInProgress,
                modifier = Modifier.fillMaxWidth().testTag(BiziTestTags.ProfileAccountSignIn),
                colors =
                  ButtonDefaults.buttonColors(
                    containerColor = LocalBiziColors.current.red,
                    contentColor = LocalBiziColors.current.onAccent,
                  ),
              ) {
                if (state.authLoginInProgress) {
                  CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = LocalBiziColors.current.onAccent,
                  )
                  Spacer(modifier = Modifier.width(BiziSpacing.medium))
                }
                Text(stringResource(Res.string.accountSignInAction))
              }
              if (state.authLoginError) {
                Text(
                  text = stringResource(Res.string.accountSignInError),
                  style = MaterialTheme.typography.bodySmall,
                  color = LocalBiziColors.current.red,
                )
              }
            }
          }
        }
      }
      item {
        SettingsGroupCard(title = stringResource(Res.string.preferencesTitle)) {
          SettingsBlock(
            label = stringResource(Res.string.selectedCity),
            description = stringResource(Res.string.citySelectionSubtitle),
          ) {
            CitySelector(
              selectedCity = state.selectedCity,
              searchQuery = state.citySearchQuery,
              filteredCities = state.filteredCities,
              onCitySelected = onCitySelected,
              onSearchQueryChange = onCitySearchQueryChange,
              onClearSearchQuery = onClearCitySearchQuery,
            )
          }
          SettingsDivider()
          SettingsBlock(
            label = stringResource(Res.string.nearbyStationRadius),
            description = stringResource(Res.string.nearbyStationRadiusDescription),
          ) {
            SearchRadiusSelector(
              selectedRadiusMeters = state.searchRadiusMeters,
              onSearchRadiusSelected = onSearchRadiusSelected,
            )
          }
          SettingsDivider()
          SettingsBlock(
            label = stringResource(Res.string.appearance),
            description = stringResource(Res.string.appearanceDescription),
          ) {
            Row(horizontalArrangement = Arrangement.spacedBy(BiziSpacing.xLarge)) {
              RadiusSelectionButton(
                modifier = Modifier.weight(1f).testTag("profile_theme_system"),
                selected = state.themePreference == ThemePreference.System,
                label = stringResource(Res.string.system),
                onClick = { onThemePreferenceSelected(ThemePreference.System) },
              )
              RadiusSelectionButton(
                modifier = Modifier.weight(1f).testTag("profile_theme_light"),
                selected = state.themePreference == ThemePreference.Light,
                label = stringResource(Res.string.light),
                onClick = { onThemePreferenceSelected(ThemePreference.Light) },
              )
              RadiusSelectionButton(
                modifier = Modifier.weight(1f).testTag("profile_theme_dark"),
                selected = state.themePreference == ThemePreference.Dark,
                label = stringResource(Res.string.dark),
                onClick = { onThemePreferenceSelected(ThemePreference.Dark) },
              )
            }
          }
          if (mobilePlatform == MobileUiPlatform.IOS && state.canSelectGoogleMapsInIos) {
            SettingsDivider()
            SettingsBlock(
              label = stringResource(Res.string.iPhoneRouteApp),
              description = stringResource(Res.string.iPhoneRouteAppDescription),
            ) {
              Row(horizontalArrangement = Arrangement.spacedBy(BiziSpacing.xLarge)) {
                RadiusSelectionButton(
                  modifier = Modifier.weight(1f).testTag("profile_route_app_apple_maps"),
                  selected = state.preferredMapApp == PreferredMapApp.AppleMaps,
                  label = "Apple Maps",
                  onClick = { onPreferredMapAppSelected(PreferredMapApp.AppleMaps) },
                )
                RadiusSelectionButton(
                  modifier = Modifier.weight(1f).testTag("profile_route_app_google_maps"),
                  selected = state.preferredMapApp == PreferredMapApp.GoogleMaps,
                  label = "Google Maps",
                  onClick = { onPreferredMapAppSelected(PreferredMapApp.GoogleMaps) },
                )
              }
              Text(
                stringResource(Res.string.iPhoneRouteAppFallback),
                style = MaterialTheme.typography.bodySmall,
                color = LocalBiziColors.current.muted,
              )
            }
          }
        }
      }
      item {
        // Canonical home for alerts and routines. Contextual entry points (station bell,
        // Favorites, Trip tab) navigate to the same screens.
        SettingsGroupCard(
          title = stringResource(Res.string.alertsRoutinesTitle),
          modifier = Modifier.testTag(BiziTestTags.ProfileAlertsRoutinesSection),
        ) {
          SettingsActionRow(
            title = stringResource(Res.string.savedPlaceAlertsProfileAction),
            description = stringResource(Res.string.savedPlaceAlertsProfileSubtitle),
            onClick = onOpenAlerts,
            testTag = BiziTestTags.ProfileAlertsAction,
          )
          if (state.backendConfigured) {
            SettingsActionRow(
              title = stringResource(Res.string.routinesManage),
              description = stringResource(Res.string.tripRoutinesDescription),
              onClick = onOpenRoutines,
              testTag = BiziTestTags.ProfileRoutinesAction,
            )
          }
          SettingsActionRow(
            title = stringResource(Res.string.shortcuts),
            description = stringResource(Res.string.shortcutsReviewCommands, mobilePlatform.profileAssistantName()),
            onClick = onOpenShortcuts,
            testTag = BiziTestTags.ProfileShortcutsAction,
          )
        }
      }
      item {
        SettingsGroupCard(
          title = stringResource(Res.string.permissionsTitle),
          modifier = Modifier.testTag(BiziTestTags.ProfilePermissionsSection),
        ) {
          Column(
            modifier = Modifier.padding(horizontal = BiziSpacing.cardPadding),
            verticalArrangement = Arrangement.spacedBy(BiziSpacing.medium),
          ) {
            PermissionStatusRow(
              label = stringResource(Res.string.permissionsLocationLabel),
              status = state.locationPermissionStatus,
              statusTestTag = BiziTestTags.ProfileLocationPermissionStatus,
            )
            PermissionStatusRow(
              label = stringResource(Res.string.permissionsNotificationsLabel),
              status = state.notificationsPermissionStatus,
              statusTestTag = BiziTestTags.ProfileNotificationsPermissionStatus,
            )
          }
          SettingsActionRow(
            title = stringResource(Res.string.permissionsOpenSettings),
            onClick = onOpenAppSettings,
            testTag = BiziTestTags.ProfileOpenSettings,
          )
        }
      }
      item {
        val uriHandler = LocalUriHandler.current
        SettingsGroupCard(title = stringResource(Res.string.privacyAndData)) {
          SettingsActionRow(
            title = stringResource(Res.string.openPrivacyPolicy),
            description = stringResource(Res.string.privacyDescription),
            onClick = { uriHandler.openUri("https://gcaguilar.github.io/biciradar-privacy-policy/") },
            testTag = "profile_privacy_action",
          )
          SettingsActionRow(
            title = stringResource(Res.string.dataSourceTitle),
            description = stringResource(Res.string.dataSourceDescription),
            onClick = { showDataSourcesDialog = true },
            testTag = BiziTestTags.ProfileDataSourceCard,
          )
          SettingsActionRow(
            title = stringResource(Res.string.clearUsageTitle),
            description = stringResource(Res.string.clearUsageDescription),
            onClick = { confirmClearUsage = true },
            testTag = BiziTestTags.ProfileClearUsageData,
            destructive = true,
          )
        }
      }
      item {
        SettingsGroupCard(
          title = stringResource(Res.string.aboutAppTitle),
          modifier = Modifier.testTag(BiziTestTags.ProfileAboutSection),
        ) {
          SettingsActionRow(
            title = stringResource(Res.string.viewWhatsNew),
            onClick = onShowChangelog,
            testTag = BiziTestTags.ProfileChangelogAction,
          )
          SettingsActionRow(
            title = stringResource(Res.string.rateApp),
            onClick = onRateApp,
            testTag = "profile_rate_action",
          )
          SettingsActionRow(
            title = stringResource(Res.string.feedbackAndSuggestions),
            description = stringResource(Res.string.feedbackDescription),
            onClick = onOpenFeedback,
            testTag = "profile_feedback_action",
          )
          SettingsDivider()
          Column(
            modifier = Modifier.padding(horizontal = BiziSpacing.cardPadding),
            verticalArrangement = Arrangement.spacedBy(BiziSpacing.medium),
          ) {
            ProfileInfoRow(
              label = stringResource(Res.string.appVersionLabel),
              value = state.appVersion.ifBlank { "—" },
              valueTestTag = BiziTestTags.ProfileAppVersion,
            )
            ProfileInfoRow(
              label = stringResource(Res.string.accountTitle),
              value =
                stringResource(
                  if (state.accountModeSynced) {
                    Res.string.accountModeSynced
                  } else {
                    Res.string.accountModeLocal
                  },
                ),
              valueTestTag = BiziTestTags.ProfileAccountMode,
            )
          }
        }
      }
    }
  }

  if (showDataSourcesDialog) {
    AlertDialog(
      onDismissRequest = { showDataSourcesDialog = false },
      title = { Text(stringResource(Res.string.dataSourceTitle)) },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text(
            text = stringResource(Res.string.dataSourceGbfsDetail),
            style = MaterialTheme.typography.bodySmall,
          )
        }
      },
      confirmButton = {
        TextButton(onClick = { showDataSourcesDialog = false }) {
          Text(stringResource(Res.string.close))
        }
      },
    )
  }

  if (confirmClearUsage) {
    AlertDialog(
      onDismissRequest = { confirmClearUsage = false },
      title = { Text(stringResource(Res.string.clearUsageConfirmTitle)) },
      text = { Text(stringResource(Res.string.clearUsageConfirmBody)) },
      confirmButton = {
        TextButton(
          onClick = {
            confirmClearUsage = false
            onClearUsageData()
          },
          colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
          modifier = Modifier.testTag(BiziTestTags.ProfileClearUsageConfirm),
        ) {
          Text(stringResource(Res.string.clearUsageConfirmAction))
        }
      },
      dismissButton = {
        TextButton(onClick = { confirmClearUsage = false }) {
          Text(stringResource(Res.string.cancel))
        }
      },
    )
  }

  if (state.usageDataCleared) {
    AlertDialog(
      onDismissRequest = onDismissUsageDataCleared,
      title = { Text(stringResource(Res.string.clearUsageTitle)) },
      text = { Text(stringResource(Res.string.clearUsageDone)) },
      confirmButton = {
        TextButton(onClick = onDismissUsageDataCleared) {
          Text(stringResource(Res.string.close))
        }
      },
    )
  }

  if (confirmAccountDeletion) {
    AlertDialog(
      onDismissRequest = { confirmAccountDeletion = false },
      title = { Text(stringResource(Res.string.accountDeleteConfirmTitle)) },
      text = { Text(stringResource(Res.string.accountDeleteConfirmBody)) },
      confirmButton = {
        TextButton(
          onClick = {
            confirmAccountDeletion = false
            onDeleteAccount()
          },
          colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
        ) {
          Text(stringResource(Res.string.accountDeleteConfirmAction))
        }
      },
      dismissButton = {
        TextButton(onClick = { confirmAccountDeletion = false }) {
          Text(stringResource(Res.string.cancel))
        }
      },
    )
  }

  if (accountDeletion == AccountDeletionUiState.Succeeded) {
    AlertDialog(
      onDismissRequest = onDismissAccountDeletionResult,
      title = { Text(stringResource(Res.string.accountDeletedTitle)) },
      text = { Text(stringResource(Res.string.accountDeletedBody)) },
      confirmButton = {
        TextButton(onClick = onDismissAccountDeletionResult) {
          Text(stringResource(Res.string.close))
        }
      },
    )
  }

  if (accountDeletion == AccountDeletionUiState.Failed) {
    AlertDialog(
      onDismissRequest = onDismissAccountDeletionResult,
      title = { Text(stringResource(Res.string.accountDeleteFailedTitle)) },
      text = { Text(stringResource(Res.string.accountDeleteFailedBody)) },
      confirmButton = {
        TextButton(onClick = onDismissAccountDeletionResult) {
          Text(stringResource(Res.string.close))
        }
      },
      dismissButton = {
        TextButton(
          onClick = {
            onDismissAccountDeletionResult()
            onDeleteAccount()
          },
        ) {
          Text(stringResource(Res.string.retry))
        }
      },
    )
  }
}

@Composable
private fun SettingsGroupCard(
  title: String,
  modifier: Modifier = Modifier,
  content: @Composable ColumnScope.() -> Unit,
) {
  BiziCard(modifier = modifier.fillMaxWidth()) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(vertical = BiziSpacing.medium),
      verticalArrangement = Arrangement.spacedBy(BiziSpacing.small),
    ) {
      Text(
        text = title,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
        color = LocalBiziColors.current.red,
        modifier = Modifier.padding(horizontal = BiziSpacing.cardPadding, vertical = BiziSpacing.small),
      )
      content()
    }
  }
}

@Composable
private fun SettingsBlock(
  label: String,
  description: String?,
  content: @Composable ColumnScope.() -> Unit,
) {
  Column(
    modifier = Modifier.fillMaxWidth().padding(horizontal = BiziSpacing.cardPadding),
    verticalArrangement = Arrangement.spacedBy(BiziSpacing.medium),
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
      Text(label, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
      description?.let {
        Text(it, style = MaterialTheme.typography.bodySmall, color = LocalBiziColors.current.muted)
      }
    }
    content()
  }
}

@Composable
private fun SettingsDivider() {
  HorizontalDivider(
    modifier = Modifier.padding(horizontal = BiziSpacing.cardPadding),
    color = LocalBiziColors.current.panel,
  )
}

@Composable
private fun SettingsActionRow(
  title: String,
  onClick: () -> Unit,
  testTag: String,
  description: String? = null,
  destructive: Boolean = false,
) {
  val colors = LocalBiziColors.current
  Row(
    modifier =
      Modifier
        .fillMaxWidth()
        .clickable(onClick = onClick)
        .testTag(testTag)
        .padding(horizontal = BiziSpacing.cardPadding, vertical = BiziSpacing.medium),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(BiziSpacing.medium),
  ) {
    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
      Text(
        text = title,
        style = MaterialTheme.typography.bodyLarge,
        color = if (destructive) MaterialTheme.colorScheme.error else colors.ink,
      )
      description?.let {
        Text(it, style = MaterialTheme.typography.bodySmall, color = colors.muted)
      }
    }
    Icon(
      imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
      contentDescription = null,
      tint = colors.muted,
    )
  }
}

@Composable
private fun PermissionStatusRow(
  label: String,
  status: PermissionStatus,
  statusTestTag: String,
) {
  val colors = LocalBiziColors.current
  val statusText =
    stringResource(
      when (status) {
        PermissionStatus.Granted -> Res.string.permissionGranted
        PermissionStatus.Denied -> Res.string.permissionDenied
        PermissionStatus.NotRequested -> Res.string.permissionNotRequested
      },
    )
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.bodyMedium,
      color = colors.ink,
    )
    Text(
      text = statusText,
      style = MaterialTheme.typography.bodySmall,
      fontWeight = FontWeight.SemiBold,
      color =
        when (status) {
          PermissionStatus.Granted -> colors.blue
          PermissionStatus.Denied -> colors.red
          PermissionStatus.NotRequested -> colors.muted
        },
      modifier = Modifier.testTag(statusTestTag),
    )
  }
}

@Composable
private fun ProfileInfoRow(
  label: String,
  value: String,
  valueTestTag: String,
) {
  val colors = LocalBiziColors.current
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.bodyMedium,
      color = colors.muted,
    )
    Text(
      text = value,
      style = MaterialTheme.typography.bodyMedium,
      fontWeight = FontWeight.SemiBold,
      color = colors.ink,
      modifier = Modifier.testTag(valueTestTag),
    )
  }
}

private fun MobileUiPlatform.profileAssistantName(): String =
  when (this) {
    MobileUiPlatform.Android -> "Google Assistant"
    MobileUiPlatform.IOS -> "Siri"
    MobileUiPlatform.Desktop -> "Asistente"
  }

@Composable
private fun CitySelector(
  selectedCity: City,
  searchQuery: String,
  filteredCities: List<City>,
  onCitySelected: (City) -> Unit,
  onSearchQueryChange: (String) -> Unit,
  onClearSearchQuery: () -> Unit,
) {
  val colors = LocalBiziColors.current
  var expanded by remember { mutableStateOf(false) }

  Box {
    androidx.compose.material3.OutlinedButton(
      onClick = {
        onClearSearchQuery()
        expanded = true
      },
      modifier = Modifier.fillMaxWidth().testTag("profile_city_selector"),
      border = androidx.compose.foundation.BorderStroke(1.dp, colors.panel),
      colors =
        androidx.compose.material3.ButtonDefaults
          .outlinedButtonColors(containerColor = colors.surface),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = selectedCity.displayName,
          color = colors.ink,
        )
        androidx.compose.material3.Icon(
          imageVector = Icons.Filled.Navigation,
          contentDescription = null,
          tint = colors.red,
        )
      }
    }

    DropdownMenu(
      expanded = expanded,
      onDismissRequest = {
        onClearSearchQuery()
        expanded = false
      },
      modifier = Modifier.background(colors.surface),
    ) {
      OutlinedTextField(
        value = searchQuery,
        onValueChange = onSearchQueryChange,
        modifier =
          Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 4.dp),
        singleLine = true,
        placeholder = { Text(stringResource(Res.string.citySelectionSearchPlaceholder)) },
      )
      filteredCities.forEach { city ->
        DropdownMenuItem(
          text = {
            Text(
              text = city.displayName,
              color = if (city == selectedCity) colors.red else colors.ink,
              fontWeight = if (city == selectedCity) FontWeight.SemiBold else FontWeight.Normal,
            )
          },
          onClick = {
            onCitySelected(city)
            expanded = false
          },
          leadingIcon = {
            if (city == selectedCity) {
              androidx.compose.material3.Icon(
                imageVector = Icons.Filled.Favorite,
                contentDescription = null,
                tint = colors.red,
              )
            }
          },
        )
      }
      if (filteredCities.isEmpty()) {
        DropdownMenuItem(
          text = {
            Text(
              text = stringResource(Res.string.citySelectionSearchNoResults),
              color = colors.muted,
            )
          },
          onClick = {},
          enabled = false,
        )
      }
    }
  }
}
