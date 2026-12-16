package com.gcaguilar.biciradar.mobileui.viewmodel

import com.gcaguilar.biciradar.core.City
import com.gcaguilar.biciradar.core.DatosBiziApi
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
import com.gcaguilar.biciradar.core.StationHourlyPattern
import com.gcaguilar.biciradar.core.StationsRepository
import com.gcaguilar.biciradar.core.StationsState
import com.gcaguilar.biciradar.core.ThemePreference
import com.gcaguilar.biciradar.core.backend.PatternsNotOfferedException
import com.gcaguilar.biciradar.mobileui.usecases.StationDetailUseCase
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
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class StationDetailViewModelTest {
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
  fun `ui state derives from repository flows and pattern refresh`() =
    runTest(dispatcher) {
      val favoritesRepository = FakeStationDetailFavoritesRepository()
      val settingsRepository = FakeStationDetailSettingsRepository()
      val savedPlaceAlertsRepository = FakeStationDetailAlertsRepository()
      val datosBiziApi =
        FakeStationDetailDatosBiziApi(
          patterns =
            listOf(
              StationHourlyPattern(
                stationId = "station-1",
                dayType = "weekday",
                hour = 9,
                bikesAvg = 3.0,
                anchorsAvg = 5.0,
                occupancyAvg = 0.42,
                sampleCount = 12,
              ),
            ),
        )
      val stationDetailUseCase =
        StationDetailUseCase(
          favoritesRepository = favoritesRepository,
          settingsRepository = settingsRepository,
          savedPlaceAlertsRepository = savedPlaceAlertsRepository,
          datosBiziApi = datosBiziApi,
          routeLauncher = NoOpStationDetailRouteLauncher,
        )

      val viewModel =
        StationDetailViewModel(
          stationDetailUseCase = stationDetailUseCase,
          stationsRepository = FakeStationDetailStationsRepository(),
          savedPlaceAlertsAccessUseCase = signedInAlertsAccess(),
          homeWorkSuggestions = FakeHomeWorkSuggestionRepository(),
          stationId = "station-1",
        )

      advanceUntilIdle()

      assertTrue(viewModel.uiState.value.isFavorite)
      assertTrue(viewModel.uiState.value.isHomeStation)
      assertFalse(viewModel.uiState.value.isWorkStation)
      assertTrue(viewModel.uiState.value.supportsUsagePatterns)
      assertEquals(City.ZARAGOZA.id, viewModel.uiState.value.savedPlaceAlertsCityId)
      assertEquals(1, viewModel.uiState.value.patterns.size)
      assertFalse(viewModel.uiState.value.patternsLoading)
      assertFalse(viewModel.uiState.value.patternsError)

      favoritesRepository.favoriteIds.value = emptySet()
      favoritesRepository.homeStationId.value = null
      favoritesRepository.workStationId.value = "station-1"
      settingsRepository.selectedCity.value = City.MADRID
      savedPlaceAlertsRepository.rules.value =
        listOf(
          SavedPlaceAlertRule(
            id = "rule-1",
            target =
              SavedPlaceAlertTarget.Work(
                stationId = "station-1",
                cityId = City.MADRID.id,
              ),
            condition = SavedPlaceAlertCondition.BikesAtLeast(2),
            isEnabled = true,
          ),
        )
      advanceUntilIdle()

      assertFalse(viewModel.uiState.value.isFavorite)
      assertFalse(viewModel.uiState.value.isHomeStation)
      assertTrue(viewModel.uiState.value.isWorkStation)
      assertFalse(viewModel.uiState.value.supportsUsagePatterns)
      assertEquals(City.MADRID.id, viewModel.uiState.value.savedPlaceAlertsCityId)
      assertEquals(1, viewModel.uiState.value.savedPlaceAlertRules.size)
    }

  @Test
  fun `patterns are fetched for the selected city when the provider covers it`() =
    runTest(dispatcher) {
      val settingsRepository = FakeStationDetailSettingsRepository()
      val datosBiziApi =
        FakeStationDetailDatosBiziApi(
          patterns =
            listOf(
              StationHourlyPattern(
                stationId = "station-1",
                dayType = "WEEKDAY",
                hour = 9,
                bikesAvg = 3.0,
                anchorsAvg = 5.0,
                occupancyAvg = 0.375,
                sampleCount = 4,
              ),
            ),
          supportedCityIds = setOf(City.ZARAGOZA.id, City.MADRID.id),
        )
      val stationDetailUseCase =
        StationDetailUseCase(
          favoritesRepository = FakeStationDetailFavoritesRepository(),
          settingsRepository = settingsRepository,
          savedPlaceAlertsRepository = FakeStationDetailAlertsRepository(),
          datosBiziApi = datosBiziApi,
          routeLauncher = NoOpStationDetailRouteLauncher,
        )
      val viewModel =
        StationDetailViewModel(
          stationDetailUseCase = stationDetailUseCase,
          stationsRepository = FakeStationDetailStationsRepository(),
          savedPlaceAlertsAccessUseCase = signedInAlertsAccess(),
          homeWorkSuggestions = FakeHomeWorkSuggestionRepository(),
          stationId = "station-1",
        )

      advanceUntilIdle()

      assertTrue(viewModel.uiState.value.supportsUsagePatterns)
      assertEquals(listOf(City.ZARAGOZA.id to "station-1"), datosBiziApi.calls)

      // A city served by the backend is gated and queried with its own cityId.
      settingsRepository.selectedCity.value = City.MADRID
      viewModel.refreshPatterns()
      advanceUntilIdle()

      assertTrue(viewModel.uiState.value.supportsUsagePatterns)
      assertEquals(City.MADRID.id to "station-1", datosBiziApi.calls.last())
      assertEquals(1, viewModel.uiState.value.patterns.size)
      assertFalse(viewModel.uiState.value.patternsError)
    }

  @Test
  fun `station updated timestamp takes precedence over the global timestamp`() =
    runTest(dispatcher) {
      val viewModel =
        createViewModel(
          stationsState =
            StationsState(
              stations = listOf(station(updatedAtEpoch = 1_234L)),
              lastUpdatedEpoch = 9_999L,
            ),
        )

      advanceUntilIdle()

      assertEquals(1_234L, viewModel.uiState.value.stationUpdatedAtEpoch)
      assertEquals(9_999L, viewModel.uiState.value.lastUpdatedEpoch)
    }

  @Test
  fun `station updated timestamp falls back to the global timestamp when missing`() =
    runTest(dispatcher) {
      val viewModel =
        createViewModel(
          stationsState =
            StationsState(
              stations = listOf(station(updatedAtEpoch = null)),
              lastUpdatedEpoch = 9_999L,
            ),
        )

      advanceUntilIdle()

      assertEquals(9_999L, viewModel.uiState.value.stationUpdatedAtEpoch)
    }

  @Test
  fun `station updated timestamp is null when neither station nor global has one`() =
    runTest(dispatcher) {
      val viewModel =
        createViewModel(
          stationsState =
            StationsState(
              stations = listOf(station(updatedAtEpoch = null)),
              lastUpdatedEpoch = null,
            ),
        )

      advanceUntilIdle()

      assertEquals(null, viewModel.uiState.value.stationUpdatedAtEpoch)
    }

  @Test
  fun `hides the patterns card when the backend has no history for the city`() =
    runTest(dispatcher) {
      val datosBiziApi =
        FakeStationDetailDatosBiziApi(
          supportedCityIds = setOf(City.ZARAGOZA.id, City.MADRID.id),
          failure = PatternsNotOfferedException(City.ZARAGOZA.id),
        )
      val stationDetailUseCase =
        StationDetailUseCase(
          favoritesRepository = FakeStationDetailFavoritesRepository(),
          settingsRepository = FakeStationDetailSettingsRepository(),
          savedPlaceAlertsRepository = FakeStationDetailAlertsRepository(),
          datosBiziApi = datosBiziApi,
          routeLauncher = NoOpStationDetailRouteLauncher,
        )
      val viewModel =
        StationDetailViewModel(
          stationDetailUseCase = stationDetailUseCase,
          stationsRepository = FakeStationDetailStationsRepository(),
          savedPlaceAlertsAccessUseCase = signedInAlertsAccess(),
          homeWorkSuggestions = FakeHomeWorkSuggestionRepository(),
          stationId = "station-1",
        )

      advanceUntilIdle()

      assertFalse(viewModel.uiState.value.supportsUsagePatterns)
      assertEquals(0, viewModel.uiState.value.patterns.size)
      assertFalse(viewModel.uiState.value.patternsLoading)
      assertFalse(viewModel.uiState.value.patternsError)
    }

  @Test
  fun `opening the detail and launching a route record the station locally`() =
    runTest(dispatcher) {
      val suggestions = FakeHomeWorkSuggestionRepository()
      val station = station(updatedAtEpoch = null)
      val viewModel = createViewModel(StationsState(stations = listOf(station)), suggestions)
      advanceUntilIdle()
      assertEquals(listOf("station-1"), suggestions.recorded)

      viewModel.onRoute(station)
      advanceUntilIdle()
      assertEquals(listOf("station-1", "station-1"), suggestions.recorded)
    }

  private fun createViewModel(
    stationsState: StationsState,
    suggestions: FakeHomeWorkSuggestionRepository = FakeHomeWorkSuggestionRepository(),
  ): StationDetailViewModel =
    StationDetailViewModel(
      stationDetailUseCase =
        StationDetailUseCase(
          favoritesRepository = FakeStationDetailFavoritesRepository(),
          settingsRepository = FakeStationDetailSettingsRepository(),
          savedPlaceAlertsRepository = FakeStationDetailAlertsRepository(),
          datosBiziApi = FakeStationDetailDatosBiziApi(),
          routeLauncher = NoOpStationDetailRouteLauncher,
        ),
      stationsRepository = FakeStationDetailStationsRepository(stationsState),
      savedPlaceAlertsAccessUseCase = signedInAlertsAccess(),
      homeWorkSuggestions = suggestions,
      stationId = "station-1",
    )

  private fun station(updatedAtEpoch: Long?): Station =
    Station(
      id = "station-1",
      name = "Plaza España",
      address = "Centro",
      location = GeoPoint(41.65, -0.88),
      bikesAvailable = 3,
      slotsFree = 5,
      distanceMeters = 100,
      updatedAtEpoch = updatedAtEpoch,
    )
}

private class FakeStationDetailFavoritesRepository : FavoritesRepository {
  override val favoriteIds = MutableStateFlow(setOf("station-1"))
  override val homeStationId = MutableStateFlow<String?>("station-1")
  override val workStationId = MutableStateFlow<String?>(null)

  override suspend fun bootstrap() = Unit

  override suspend fun toggle(stationId: String) = Unit

  override suspend fun setHomeStationId(stationId: String?) = Unit

  override suspend fun setWorkStationId(stationId: String?) = Unit

  override suspend fun clearAll() = Unit

  override fun isFavorite(stationId: String): Boolean = stationId in favoriteIds.value

  override fun currentHomeStationId(): String? = homeStationId.value

  override fun currentWorkStationId(): String? = workStationId.value
}

private class FakeStationDetailSettingsRepository : SettingsRepository {
  override val searchRadiusMeters = MutableStateFlow(500)
  override val preferredMapApp = MutableStateFlow(PreferredMapApp.AppleMaps)
  override val lastSeenChangelogVersion = MutableStateFlow(0)
  override val lastSeenChangelogAppVersion = MutableStateFlow<String?>(null)
  override val themePreference = MutableStateFlow(ThemePreference.System)
  override val selectedCity = MutableStateFlow(City.ZARAGOZA)
  override val hasCompletedOnboarding = MutableStateFlow(true)
  override val onboardingChecklist = MutableStateFlow(OnboardingChecklistSnapshot(completedAtEpoch = 1L))
  override val engagementSnapshot =
    MutableStateFlow(
      com.gcaguilar.biciradar.core
        .EngagementSnapshot(),
    )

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

  override suspend fun setEngagementSnapshot(snapshot: com.gcaguilar.biciradar.core.EngagementSnapshot) = Unit

  override suspend fun ensureChangelogStringBaseline(appVersion: String) = Unit
}

private class FakeStationDetailAlertsRepository : SavedPlaceAlertsRepository {
  override val rules = MutableStateFlow<List<SavedPlaceAlertRule>>(emptyList())

  override suspend fun bootstrap() = Unit

  override fun currentRules(): List<SavedPlaceAlertRule> = rules.value

  override fun ruleForTarget(target: SavedPlaceAlertTarget): SavedPlaceAlertRule? = null

  override suspend fun upsertRule(
    target: SavedPlaceAlertTarget,
    condition: SavedPlaceAlertCondition,
    enabled: Boolean,
  ) = Unit

  override suspend fun removeRule(ruleId: String) = Unit

  override suspend fun removeRuleForTarget(target: SavedPlaceAlertTarget) = Unit

  override suspend fun removeRulesForCity(cityId: String) = Unit

  override suspend fun setRuleEnabled(
    ruleId: String,
    enabled: Boolean,
  ) = Unit

  override suspend fun replaceAll(rules: List<SavedPlaceAlertRule>) = Unit
}

private class FakeStationDetailDatosBiziApi(
  private val patterns: List<StationHourlyPattern> = emptyList(),
  private val supportedCityIds: Set<String> = setOf(City.ZARAGOZA.id),
  private val failure: Throwable? = null,
) : DatosBiziApi {
  val calls = mutableListOf<Pair<String, String>>()

  override fun supports(cityId: String): Boolean = cityId in supportedCityIds

  override suspend fun fetchPatterns(
    cityId: String,
    stationId: String,
  ): List<StationHourlyPattern> {
    calls += cityId to stationId
    failure?.let { throw it }
    return if (supports(cityId)) patterns else emptyList()
  }
}

private object NoOpStationDetailRouteLauncher : RouteLauncher {
  override fun launch(station: Station) = Unit

  override fun launchWalkToLocation(destination: GeoPoint) = Unit
}

private class FakeStationDetailStationsRepository(
  initialState: StationsState = StationsState(),
) : StationsRepository {
  override val state = MutableStateFlow(initialState)

  override suspend fun loadIfNeeded() = Unit

  override suspend fun forceRefresh() = Unit

  override suspend fun refreshAvailability(stationIds: List<String>) = Unit

  override fun stationById(stationId: String): Station? = null
}
