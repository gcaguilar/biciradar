package com.gcaguilar.biciradar.mobileui.viewmodel

import com.gcaguilar.biciradar.core.City
import com.gcaguilar.biciradar.core.EngagementSnapshot
import com.gcaguilar.biciradar.core.FavoriteCategory
import com.gcaguilar.biciradar.core.FavoriteCategoryIds
import com.gcaguilar.biciradar.core.FavoritesCategorizationCapability
import com.gcaguilar.biciradar.core.FavoritesPeerSyncCapability
import com.gcaguilar.biciradar.core.FavoritesRepository
import com.gcaguilar.biciradar.core.GeoPoint
import com.gcaguilar.biciradar.core.OnboardingChecklistSnapshot
import com.gcaguilar.biciradar.core.PreferredMapApp
import com.gcaguilar.biciradar.core.RouteLauncher
import com.gcaguilar.biciradar.core.SavedPlaceAlertCondition
import com.gcaguilar.biciradar.core.SavedPlaceAlertRule
import com.gcaguilar.biciradar.core.SavedPlaceAlertTarget
import com.gcaguilar.biciradar.core.SavedPlaceAlertsRepository
import com.gcaguilar.biciradar.core.SettingsRepository
import com.gcaguilar.biciradar.core.Station
import com.gcaguilar.biciradar.core.StationsRepository
import com.gcaguilar.biciradar.core.StationsState
import com.gcaguilar.biciradar.core.ThemePreference
import com.gcaguilar.biciradar.core.auth.AuthState
import com.gcaguilar.biciradar.core.suggestions.HomeWorkSuggestion
import com.gcaguilar.biciradar.core.suggestions.SuggestedRole
import com.gcaguilar.biciradar.mobileui.usecases.FavoritesManagementUseCase
import com.gcaguilar.biciradar.mobileui.usecases.RouteLaunchUseCase
import com.gcaguilar.biciradar.mobileui.usecases.SavedPlaceAlertsAccess
import com.gcaguilar.biciradar.mobileui.usecases.SavedPlaceAlertsUseCase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

@OptIn(ExperimentalCoroutinesApi::class)
class FavoritesViewModelTest {
  private val dispatcher = StandardTestDispatcher()

  @BeforeTest
  fun setUp() {
    Dispatchers.setMain(dispatcher)
  }

  @AfterTest
  fun tearDown() {
    Dispatchers.resetMain()
  }

  @Test
  fun `assignment candidate uses ranked station matching instead of raw name contains`() =
    runTest(dispatcher) {
      val stationsRepository =
        FakeFavoriteStationsRepository(
          listOf(
            Station(
              id = "station-1",
              name = "Universidad",
              address = "Plaza San Francisco",
              location = GeoPoint(41.64, -0.89),
              bikesAvailable = 4,
              slotsFree = 8,
              distanceMeters = 200,
            ),
          ),
        )
      val favoritesRepository = FakeFavoritesRepo()
      val settingsRepository = FakeFavoriteSettingsRepository()
      val savedPlaceAlertsRepository = FakeFavoriteAlertsRepository()
      val viewModel =
        FavoritesViewModel(
          favoritesManagementUseCase =
            FavoritesManagementUseCase(
              favoritesRepository = favoritesRepository,
              favoritesCategories = favoritesRepository,
              stationsRepository = stationsRepository,
              settingsRepository = settingsRepository,
            ),
          savedPlaceAlertsUseCase =
            SavedPlaceAlertsUseCase(
              savedPlaceAlertsRepository = savedPlaceAlertsRepository,
            ),
          savedPlaceAlertsAccessUseCase = signedInAlertsAccess(),
          homeWorkSuggestions = FakeHomeWorkSuggestionRepository(),
          routeLaunchUseCase =
            RouteLaunchUseCase(
              routeLauncher = NoOpFavoriteRouteLauncher,
              settingsRepository = FakeFavoriteSettingsRepository(),
            ),
        )

      viewModel.onSearchQueryChange("san francisco")
      advanceUntilIdle()

      assertEquals(
        "station-1",
        viewModel.uiState.value.assignmentCandidate
          ?.id,
      )
    }

  @Test
  fun `assignment candidate stays empty when favorites search query is blank`() =
    runTest(dispatcher) {
      val stationsRepository =
        FakeFavoriteStationsRepository(
          listOf(
            Station(
              id = "station-1",
              name = "Universidad",
              address = "Plaza San Francisco",
              location = GeoPoint(41.64, -0.89),
              bikesAvailable = 4,
              slotsFree = 8,
              distanceMeters = 200,
            ),
          ),
        )
      val favoritesRepository = FakeFavoritesRepo()
      val viewModel =
        FavoritesViewModel(
          favoritesManagementUseCase =
            FavoritesManagementUseCase(
              favoritesRepository = favoritesRepository,
              favoritesCategories = favoritesRepository,
              stationsRepository = stationsRepository,
              settingsRepository = FakeFavoriteSettingsRepository(),
            ),
          savedPlaceAlertsUseCase =
            SavedPlaceAlertsUseCase(
              savedPlaceAlertsRepository = FakeFavoriteAlertsRepository(),
            ),
          savedPlaceAlertsAccessUseCase = signedInAlertsAccess(),
          homeWorkSuggestions = FakeHomeWorkSuggestionRepository(),
          routeLaunchUseCase =
            RouteLaunchUseCase(
              routeLauncher = NoOpFavoriteRouteLauncher,
              settingsRepository = FakeFavoriteSettingsRepository(),
            ),
        )

      advanceUntilIdle()

      assertEquals("", viewModel.uiState.value.searchQuery)
      assertNull(viewModel.uiState.value.assignmentCandidate)
    }

  @Test
  fun `ui state follows repository updates without manual publish`() =
    runTest(dispatcher) {
      val favoritesRepository = FakeFavoritesRepo()
      val stationsRepository =
        FakeFavoriteStationsRepository(
          listOf(
            Station(
              id = "station-1",
              name = "Universidad",
              address = "Plaza San Francisco",
              location = GeoPoint(41.64, -0.89),
              bikesAvailable = 4,
              slotsFree = 8,
              distanceMeters = 200,
            ),
          ),
        )
      val settingsRepository = FakeFavoriteSettingsRepository()
      val savedPlaceAlertsRepository = FakeFavoriteAlertsRepository()
      val viewModel =
        FavoritesViewModel(
          favoritesManagementUseCase =
            FavoritesManagementUseCase(
              favoritesRepository = favoritesRepository,
              favoritesCategories = favoritesRepository,
              stationsRepository = stationsRepository,
              settingsRepository = settingsRepository,
            ),
          savedPlaceAlertsUseCase =
            SavedPlaceAlertsUseCase(
              savedPlaceAlertsRepository = savedPlaceAlertsRepository,
            ),
          savedPlaceAlertsAccessUseCase = signedInAlertsAccess(),
          homeWorkSuggestions = FakeHomeWorkSuggestionRepository(),
          routeLaunchUseCase =
            RouteLaunchUseCase(
              routeLauncher = NoOpFavoriteRouteLauncher,
              settingsRepository = FakeFavoriteSettingsRepository(),
            ),
        )

      advanceUntilIdle()
      assertEquals(City.ZARAGOZA.id, viewModel.uiState.value.savedPlaceAlertsCityId)
      assertEquals(emptyList<Station>(), viewModel.uiState.value.favoriteStations)

      favoritesRepository.favoriteIds.value = setOf("station-1")
      settingsRepository.selectedCity.value = City.MADRID
      savedPlaceAlertsRepository.rules.value =
        listOf(
          SavedPlaceAlertRule(
            id = "rule-1",
            target =
              SavedPlaceAlertTarget.Home(
                stationId = "station-1",
                cityId = City.ZARAGOZA.id,
              ),
            condition = SavedPlaceAlertCondition.BikesAtLeast(1),
            isEnabled = true,
          ),
        )
      advanceUntilIdle()

      assertEquals(
        "station-1",
        viewModel.uiState.value.favoriteStations
          .single()
          .id,
      )
      assertEquals(null, viewModel.uiState.value.homeStation)
      assertEquals(City.MADRID.id, viewModel.uiState.value.savedPlaceAlertsCityId)
      assertEquals(1, viewModel.uiState.value.savedPlaceAlertRules.size)
    }

  @Test
  fun `home and work assignments use dedicated setters`() =
    runTest(dispatcher) {
      val favoritesRepository = FakeFavoritesRepo()
      val viewModel =
        FavoritesViewModel(
          favoritesManagementUseCase =
            FavoritesManagementUseCase(
              favoritesRepository = favoritesRepository,
              favoritesCategories = favoritesRepository,
              stationsRepository = FakeFavoriteStationsRepository(emptyList()),
              settingsRepository = FakeFavoriteSettingsRepository(),
            ),
          savedPlaceAlertsUseCase =
            SavedPlaceAlertsUseCase(
              savedPlaceAlertsRepository = FakeFavoriteAlertsRepository(),
            ),
          savedPlaceAlertsAccessUseCase = signedInAlertsAccess(),
          homeWorkSuggestions = FakeHomeWorkSuggestionRepository(),
          routeLaunchUseCase =
            RouteLaunchUseCase(
              routeLauncher = NoOpFavoriteRouteLauncher,
              settingsRepository = FakeFavoriteSettingsRepository(),
            ),
        )

      val station =
        Station(
          id = "station-1",
          name = "Universidad",
          address = "Plaza San Francisco",
          location = GeoPoint(41.64, -0.89),
          bikesAvailable = 4,
          slotsFree = 8,
          distanceMeters = 200,
        )

      viewModel.onAssignHomeStation(station)
      viewModel.onAssignWorkStation(station)
      advanceUntilIdle()

      assertEquals(listOf<String?>("station-1"), favoritesRepository.setHomeCalls)
      assertEquals(listOf<String?>("station-1"), favoritesRepository.setWorkCalls)
      assertEquals(emptyList<Pair<String, String?>>(), favoritesRepository.assignCalls)
    }

  @Test
  fun `saving saved place alerts updates ui state with configured thresholds`() =
    runTest(dispatcher) {
      val alertsRepository = FakeFavoriteAlertsRepository()
      val favoritesRepository = FakeFavoritesRepo()
      val viewModel =
        FavoritesViewModel(
          favoritesManagementUseCase =
            FavoritesManagementUseCase(
              favoritesRepository = favoritesRepository,
              favoritesCategories = favoritesRepository,
              stationsRepository = FakeFavoriteStationsRepository(emptyList()),
              settingsRepository = FakeFavoriteSettingsRepository(),
            ),
          savedPlaceAlertsUseCase =
            SavedPlaceAlertsUseCase(
              savedPlaceAlertsRepository = alertsRepository,
            ),
          savedPlaceAlertsAccessUseCase = signedInAlertsAccess(),
          homeWorkSuggestions = FakeHomeWorkSuggestionRepository(),
          routeLaunchUseCase =
            RouteLaunchUseCase(
              routeLauncher = NoOpFavoriteRouteLauncher,
              settingsRepository = FakeFavoriteSettingsRepository(),
            ),
        )
      val target =
        SavedPlaceAlertTarget.FavoriteStation(
          stationId = "station-1",
          cityId = City.ZARAGOZA.id,
          stationName = "Universidad",
        )

      viewModel.onUpsertSavedPlaceAlert(target, SavedPlaceAlertCondition.BikesAtLeast(3))
      advanceUntilIdle()

      assertEquals(1, alertsRepository.upsertCalls.size)
      assertEquals(target, alertsRepository.upsertCalls.single().first)
      assertEquals(SavedPlaceAlertCondition.BikesAtLeast(3), alertsRepository.upsertCalls.single().second)
      assertEquals(
        SavedPlaceAlertCondition.BikesAtLeast(3),
        viewModel.uiState.value.savedPlaceAlertRules
          .single()
          .condition,
      )

      viewModel.onUpsertSavedPlaceAlert(target, SavedPlaceAlertCondition.DocksAtLeast(5))
      advanceUntilIdle()

      assertEquals(2, alertsRepository.upsertCalls.size)
      assertEquals(
        SavedPlaceAlertCondition.DocksAtLeast(5),
        viewModel.uiState.value.savedPlaceAlertRules
          .single()
          .condition,
      )
    }

  @Test
  fun `signed out favorites expose sign in access and do not save alerts`() =
    runTest(dispatcher) {
      val alertsRepository = FakeFavoriteAlertsRepository()
      val favoritesRepository = FakeFavoritesRepo()
      val auth = AlertsTestAuthProvider(AuthState.Anonymous, loginResult = true)
      val viewModel =
        FavoritesViewModel(
          favoritesManagementUseCase =
            FavoritesManagementUseCase(
              favoritesRepository = favoritesRepository,
              favoritesCategories = favoritesRepository,
              stationsRepository = FakeFavoriteStationsRepository(emptyList()),
              settingsRepository = FakeFavoriteSettingsRepository(),
            ),
          savedPlaceAlertsUseCase = SavedPlaceAlertsUseCase(savedPlaceAlertsRepository = alertsRepository),
          savedPlaceAlertsAccessUseCase = alertsAccess(auth),
          homeWorkSuggestions = FakeHomeWorkSuggestionRepository(),
          routeLaunchUseCase =
            RouteLaunchUseCase(
              routeLauncher = NoOpFavoriteRouteLauncher,
              settingsRepository = FakeFavoriteSettingsRepository(),
            ),
        )
      val target =
        SavedPlaceAlertTarget.FavoriteStation(
          stationId = "station-1",
          cityId = City.ZARAGOZA.id,
          stationName = "Universidad",
        )
      advanceUntilIdle()
      assertEquals(SavedPlaceAlertsAccess.SignInRequired, viewModel.uiState.value.savedPlaceAlertsAccess)

      viewModel.onUpsertSavedPlaceAlert(target, SavedPlaceAlertCondition.BikesAtLeast(3))
      advanceUntilIdle()
      assertEquals(0, alertsRepository.upsertCalls.size)

      viewModel.onSignIn()
      advanceUntilIdle()
      assertEquals(SavedPlaceAlertsAccess.Available, viewModel.uiState.value.savedPlaceAlertsAccess)

      viewModel.onUpsertSavedPlaceAlert(target, SavedPlaceAlertCondition.BikesAtLeast(3))
      advanceUntilIdle()
      assertEquals(1, alertsRepository.upsertCalls.size)
    }

  @Test
  fun `clearing category assignment removes every duplicated legacy match`() =
    runTest(dispatcher) {
      val favoritesRepository =
        FakeFavoritesRepo().apply {
          categories.value =
            listOf(
              FavoriteCategory(FavoriteCategoryIds.FAVORITE, "Favorita", isSystem = true),
              FavoriteCategory(FavoriteCategoryIds.HOME, "Casa", isSystem = true),
              FavoriteCategory(FavoriteCategoryIds.WORK, "Trabajo", isSystem = true),
              FavoriteCategory("custom:uni", "Universidad", isSystem = false),
            )
          stationCategory.value =
            mapOf(
              "station-1" to "custom:uni",
              "station-2" to "custom:uni",
            )
        }
      val viewModel =
        FavoritesViewModel(
          favoritesManagementUseCase =
            FavoritesManagementUseCase(
              favoritesRepository = favoritesRepository,
              favoritesCategories = favoritesRepository,
              stationsRepository = FakeFavoriteStationsRepository(emptyList()),
              settingsRepository = FakeFavoriteSettingsRepository(),
            ),
          savedPlaceAlertsUseCase =
            SavedPlaceAlertsUseCase(
              savedPlaceAlertsRepository = FakeFavoriteAlertsRepository(),
            ),
          savedPlaceAlertsAccessUseCase = signedInAlertsAccess(),
          homeWorkSuggestions = FakeHomeWorkSuggestionRepository(),
          routeLaunchUseCase =
            RouteLaunchUseCase(
              routeLauncher = NoOpFavoriteRouteLauncher,
              settingsRepository = FakeFavoriteSettingsRepository(),
            ),
        )

      advanceUntilIdle()
      viewModel.onClearCategoryAssignment("custom:uni")
      advanceUntilIdle()

      assertEquals(emptyMap<String, String>(), favoritesRepository.stationCategory.value)
      assertEquals(
        listOf<Pair<String, String?>>("station-1" to null, "station-2" to null),
        favoritesRepository.assignCalls,
      )
    }

  @Test
  fun `suggestion is exposed with its station and accepting assigns Casa`() =
    runTest(dispatcher) {
      val station =
        Station(
          id = "station-1",
          name = "Universidad",
          address = "Plaza San Francisco",
          location = GeoPoint(41.64, -0.89),
          bikesAvailable = 4,
          slotsFree = 8,
          distanceMeters = 200,
        )
      val favoritesRepository = FakeFavoritesRepo()
      val suggestions = FakeHomeWorkSuggestionRepository()
      val viewModel = suggestionViewModel(favoritesRepository, listOf(station), suggestions)
      advanceUntilIdle()
      assertNull(viewModel.uiState.value.homeWorkSuggestion)

      suggestions.suggestion.value = HomeWorkSuggestion("station-1", SuggestedRole.Home)
      advanceUntilIdle()
      assertEquals(
        HomeWorkSuggestionUi(station, SuggestedRole.Home),
        viewModel.uiState.value.homeWorkSuggestion,
      )

      viewModel.onAcceptHomeWorkSuggestion()
      advanceUntilIdle()
      assertEquals("station-1", favoritesRepository.homeStationId.value)
    }

  @Test
  fun `suggestion for a station that is not loaded is hidden and dismissing persists it`() =
    runTest(dispatcher) {
      val station =
        Station(
          id = "station-1",
          name = "Universidad",
          address = "Plaza San Francisco",
          location = GeoPoint(41.64, -0.89),
          bikesAvailable = 4,
          slotsFree = 8,
          distanceMeters = 200,
        )
      val suggestions = FakeHomeWorkSuggestionRepository(HomeWorkSuggestion("missing", SuggestedRole.Work))
      val viewModel = suggestionViewModel(FakeFavoritesRepo(), listOf(station), suggestions)
      advanceUntilIdle()
      assertNull(viewModel.uiState.value.homeWorkSuggestion)

      suggestions.suggestion.value = HomeWorkSuggestion("station-1", SuggestedRole.Work)
      advanceUntilIdle()
      viewModel.onDismissHomeWorkSuggestion()
      advanceUntilIdle()

      assertEquals(listOf(HomeWorkSuggestion("station-1", SuggestedRole.Work)), suggestions.dismissed)
      assertNull(viewModel.uiState.value.homeWorkSuggestion)
    }

  @Test
  fun `quick route records the station as opened locally`() =
    runTest(dispatcher) {
      val station =
        Station(
          id = "station-1",
          name = "Universidad",
          address = "Plaza San Francisco",
          location = GeoPoint(41.64, -0.89),
          bikesAvailable = 4,
          slotsFree = 8,
          distanceMeters = 200,
        )
      val suggestions = FakeHomeWorkSuggestionRepository()
      val viewModel = suggestionViewModel(FakeFavoritesRepo(), listOf(station), suggestions)

      viewModel.onQuickRoute(station)
      advanceUntilIdle()

      assertEquals(listOf("station-1"), suggestions.recorded)
    }

  private fun suggestionViewModel(
    favoritesRepository: FakeFavoritesRepo,
    stations: List<Station>,
    suggestions: FakeHomeWorkSuggestionRepository,
  ): FavoritesViewModel =
    FavoritesViewModel(
      favoritesManagementUseCase =
        FavoritesManagementUseCase(
          favoritesRepository = favoritesRepository,
          favoritesCategories = favoritesRepository,
          stationsRepository = FakeFavoriteStationsRepository(stations),
          settingsRepository = FakeFavoriteSettingsRepository(),
        ),
      savedPlaceAlertsUseCase = SavedPlaceAlertsUseCase(savedPlaceAlertsRepository = FakeFavoriteAlertsRepository()),
      savedPlaceAlertsAccessUseCase = signedInAlertsAccess(),
      homeWorkSuggestions = suggestions,
      routeLaunchUseCase =
        RouteLaunchUseCase(
          routeLauncher = NoOpFavoriteRouteLauncher,
          settingsRepository = FakeFavoriteSettingsRepository(),
        ),
    )
}

internal class FakeFavoritesRepo :
  FavoritesRepository,
  FavoritesPeerSyncCapability,
  FavoritesCategorizationCapability {
  override val favoriteIds = MutableStateFlow(emptySet<String>())
  override val homeStationId = MutableStateFlow<String?>(null)
  override val workStationId = MutableStateFlow<String?>(null)
  override val categories =
    MutableStateFlow(
      listOf(
        FavoriteCategory(FavoriteCategoryIds.FAVORITE, "Favorita", isSystem = true),
        FavoriteCategory(FavoriteCategoryIds.HOME, "Casa", isSystem = true),
        FavoriteCategory(FavoriteCategoryIds.WORK, "Trabajo", isSystem = true),
      ),
    )
  override val stationCategory = MutableStateFlow<Map<String, String>>(emptyMap())

  override suspend fun upsertCategory(
    id: String,
    label: String,
    isSystem: Boolean,
  ) {
    TODO("Not yet implemented")
  }

  override suspend fun removeCategory(categoryId: String) {
    TODO("Not yet implemented")
  }

  val setHomeCalls = mutableListOf<String?>()
  val setWorkCalls = mutableListOf<String?>()
  val assignCalls = mutableListOf<Pair<String, String?>>()

  override suspend fun bootstrap() = Unit

  override suspend fun syncFromPeer() = Unit

  override suspend fun toggle(stationId: String) = Unit

  override suspend fun setHomeStationId(stationId: String?) {
    setHomeCalls += stationId
    val updated = stationCategory.value.toMutableMap()
    updated.entries.removeAll { it.value == FavoriteCategoryIds.HOME }
    stationId?.let { updated[it] = FavoriteCategoryIds.HOME }
    stationCategory.value = updated
    homeStationId.value = stationId
  }

  override suspend fun setWorkStationId(stationId: String?) {
    setWorkCalls += stationId
    val updated = stationCategory.value.toMutableMap()
    updated.entries.removeAll { it.value == FavoriteCategoryIds.WORK }
    stationId?.let { updated[it] = FavoriteCategoryIds.WORK }
    stationCategory.value = updated
    workStationId.value = stationId
  }

  override suspend fun assignStationToCategory(
    stationId: String,
    categoryId: String?,
  ) {
    assignCalls += stationId to categoryId
    val updated = stationCategory.value.toMutableMap()
    if (categoryId == null) {
      updated.remove(stationId)
    } else {
      updated[stationId] = categoryId
    }
    stationCategory.value = updated
  }

  override suspend fun clearAll() = Unit

  override fun isFavorite(stationId: String): Boolean = stationId in favoriteIds.value

  override fun currentHomeStationId(): String? = homeStationId.value

  override fun currentWorkStationId(): String? = workStationId.value
}

internal class FakeFavoriteStationsRepository(
  stations: List<Station>,
) : StationsRepository {
  override val state = MutableStateFlow(StationsState(stations = stations))

  override suspend fun loadIfNeeded() = Unit

  override suspend fun forceRefresh() = Unit

  override suspend fun refreshAvailability(stationIds: List<String>) = Unit

  override fun stationById(stationId: String): Station? = state.value.stations.firstOrNull { it.id == stationId }
}

internal class FakeFavoriteSettingsRepository : SettingsRepository {
  override val searchRadiusMeters = MutableStateFlow(500)
  override val preferredMapApp = MutableStateFlow(PreferredMapApp.AppleMaps)
  override val lastSeenChangelogVersion = MutableStateFlow(0)
  override val lastSeenChangelogAppVersion = MutableStateFlow<String?>(null)
  override val themePreference = MutableStateFlow(ThemePreference.System)
  override val selectedCity = MutableStateFlow(City.ZARAGOZA)
  override val hasCompletedOnboarding = MutableStateFlow(true)
  override val onboardingChecklist = MutableStateFlow(OnboardingChecklistSnapshot(completedAtEpoch = 1L))
  override val engagementSnapshot = MutableStateFlow(EngagementSnapshot())

  override suspend fun bootstrap() = Unit

  override fun currentSearchRadiusMeters(): Int = searchRadiusMeters.value

  override fun currentPreferredMapApp(): PreferredMapApp = preferredMapApp.value

  override fun currentSelectedCity(): City = selectedCity.value

  override fun currentLastSeenChangelogAppVersion(): String? = lastSeenChangelogAppVersion.value

  override suspend fun setSearchRadiusMeters(searchRadiusMeters: Int) = Unit

  override suspend fun setPreferredMapApp(preferredMapApp: PreferredMapApp) = Unit

  override suspend fun setLastSeenChangelogVersion(version: Int) = Unit

  override suspend fun setLastSeenChangelogAppVersion(version: String?) = Unit

  override suspend fun setThemePreference(preference: ThemePreference) = Unit

  override suspend fun setSelectedCity(city: City) = Unit

  override suspend fun setHasCompletedOnboarding(completed: Boolean) = Unit

  override suspend fun setOnboardingChecklist(snapshot: OnboardingChecklistSnapshot) = Unit

  override suspend fun updateOnboardingChecklist(
    transform: (OnboardingChecklistSnapshot) -> OnboardingChecklistSnapshot,
  ) = Unit

  override suspend fun setEngagementSnapshot(snapshot: EngagementSnapshot) = Unit

  override suspend fun ensureChangelogStringBaseline(appVersion: String) = Unit
}

private class FakeFavoriteAlertsRepository : SavedPlaceAlertsRepository {
  override val rules = MutableStateFlow<List<SavedPlaceAlertRule>>(emptyList())
  val upsertCalls = mutableListOf<Pair<SavedPlaceAlertTarget, SavedPlaceAlertCondition>>()

  override suspend fun bootstrap() = Unit

  override fun currentRules(): List<SavedPlaceAlertRule> = rules.value

  override fun ruleForTarget(target: SavedPlaceAlertTarget): SavedPlaceAlertRule? =
    rules.value.firstOrNull { it.target.identityKey() == target.identityKey() }

  override suspend fun upsertRule(
    target: SavedPlaceAlertTarget,
    condition: SavedPlaceAlertCondition,
    enabled: Boolean,
  ) {
    upsertCalls += target to condition
    val rule =
      SavedPlaceAlertRule(
        id = target.identityKey(),
        target = target,
        condition = condition,
        isEnabled = enabled,
      )
    rules.value =
      rules.value.filterNot { it.target.identityKey() == target.identityKey() } + rule
  }

  override suspend fun removeRule(ruleId: String) {
    rules.value = rules.value.filterNot { it.id == ruleId }
  }

  override suspend fun removeRuleForTarget(target: SavedPlaceAlertTarget) {
    rules.value = rules.value.filterNot { it.target.identityKey() == target.identityKey() }
  }

  override suspend fun removeRulesForCity(cityId: String) {
    rules.value = rules.value.filterNot { it.target.cityId == cityId }
  }

  override suspend fun setRuleEnabled(
    ruleId: String,
    enabled: Boolean,
  ) {
    rules.value =
      rules.value.map { rule ->
        if (rule.id == ruleId) rule.copy(isEnabled = enabled) else rule
      }
  }

  override suspend fun replaceAll(rules: List<SavedPlaceAlertRule>) {
    this.rules.value = rules
  }
}

private object NoOpFavoriteRouteLauncher : RouteLauncher {
  override fun launch(station: Station) = Unit

  override fun launchWalkToLocation(destination: GeoPoint) = Unit
}
