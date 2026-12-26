package com.gcaguilar.biciradar.mobileui.viewmodel

import app.cash.turbine.test
import com.gcaguilar.biciradar.core.City
import com.gcaguilar.biciradar.core.EngagementSnapshot
import com.gcaguilar.biciradar.core.FavoritesRepository
import com.gcaguilar.biciradar.core.GeoPoint
import com.gcaguilar.biciradar.core.NearbyStationSelection
import com.gcaguilar.biciradar.core.OnboardingChecklistSnapshot
import com.gcaguilar.biciradar.core.PreferredMapApp
import com.gcaguilar.biciradar.core.RouteLauncher
import com.gcaguilar.biciradar.core.SavedPlaceAlertCondition
import com.gcaguilar.biciradar.core.SavedPlaceAlertRule
import com.gcaguilar.biciradar.core.SavedPlaceAlertTarget
import com.gcaguilar.biciradar.core.SettingsRepository
import com.gcaguilar.biciradar.core.Station
import com.gcaguilar.biciradar.core.StationsRepository
import com.gcaguilar.biciradar.core.StationsState
import com.gcaguilar.biciradar.core.ThemePreference
import com.gcaguilar.biciradar.core.TripMode
import com.gcaguilar.biciradar.mobileui.MapFilter
import com.gcaguilar.biciradar.testutils.FakeSavedPlaceAlertsRepository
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
class MapViewModelTest {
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
  fun `loads persisted filters on bootstrap and persists when updated`() =
    runTest(dispatcher) {
      val settingsRepository =
        FakeMapSettingsRepository(
          persistedFilterNames = linkedSetOf(MapFilter.ONLY_BIKES.name),
        )
      val viewModel =
        MapViewModel(
          settingsRepository = settingsRepository,
          stationsRepository = FakeMapStationsRepository(),
          favoritesRepository = FakeMapFavoritesRepository(),
          routeLauncher = NoOpMapRouteLauncher(),
          savedPlaceAlertsRepository = FakeSavedPlaceAlertsRepository(),
        )

      advanceUntilIdle()
      assertEquals(setOf(MapFilter.ONLY_BIKES), viewModel.uiState.value.persistedActiveFilters)

      viewModel.onPersistedMapFiltersChanged(setOf(MapFilter.ONLY_SLOTS))
      advanceUntilIdle()

      assertEquals(setOf(MapFilter.ONLY_SLOTS), viewModel.uiState.value.persistedActiveFilters)
      assertEquals(
        listOf(setOf(MapFilter.ONLY_SLOTS.name)),
        settingsRepository.persistedFilterWrites,
      )
    }

  @Test
  fun `onToggleFilter sanitizes and toggles availability filters`() =
    runTest(dispatcher) {
      val settingsRepository = FakeMapSettingsRepository()
      val viewModel =
        MapViewModel(
          settingsRepository = settingsRepository,
          stationsRepository = FakeMapStationsRepository(),
          favoritesRepository = FakeMapFavoritesRepository(),
          routeLauncher = NoOpMapRouteLauncher(),
          savedPlaceAlertsRepository = FakeSavedPlaceAlertsRepository(),
        )
      advanceUntilIdle()

      val availableFilters = setOf(MapFilter.ONLY_BIKES, MapFilter.ONLY_SLOTS)
      viewModel.onToggleFilter(MapFilter.ONLY_SLOTS, availableFilters)
      advanceUntilIdle()
      assertEquals(setOf(MapFilter.ONLY_SLOTS), viewModel.uiState.value.persistedActiveFilters)

      viewModel.onToggleFilter(MapFilter.ONLY_SLOTS, availableFilters)
      advanceUntilIdle()
      assertEquals(emptySet(), viewModel.uiState.value.persistedActiveFilters)

      assertEquals(
        listOf(
          setOf(MapFilter.ONLY_SLOTS.name),
          emptySet<String>(),
        ),
        settingsRepository.persistedFilterWrites,
      )
    }

  @Test
  fun `onAvailableFiltersChanged sanitizes active filters and persists when changed`() =
    runTest(dispatcher) {
      val settingsRepository =
        FakeMapSettingsRepository(
          persistedFilterNames = linkedSetOf(MapFilter.ONLY_BIKES.name, MapFilter.ONLY_SLOTS.name),
        )
      val viewModel =
        MapViewModel(
          settingsRepository = settingsRepository,
          stationsRepository = FakeMapStationsRepository(),
          favoritesRepository = FakeMapFavoritesRepository(),
          routeLauncher = NoOpMapRouteLauncher(),
          savedPlaceAlertsRepository = FakeSavedPlaceAlertsRepository(),
        )
      advanceUntilIdle()
      settingsRepository.persistedFilterWrites.clear()

      viewModel.onAvailableFiltersChanged(setOf(MapFilter.ONLY_BIKES))
      advanceUntilIdle()

      assertEquals(setOf(MapFilter.ONLY_BIKES), viewModel.uiState.value.persistedActiveFilters)
      assertEquals(
        listOf(setOf(MapFilter.ONLY_BIKES.name)),
        settingsRepository.persistedFilterWrites,
      )

      viewModel.onAvailableFiltersChanged(setOf(MapFilter.ONLY_BIKES))
      advanceUntilIdle()
      assertEquals(1, settingsRepository.persistedFilterWrites.size)
    }

  @Test
  fun `selection events update new ui fields`() =
    runTest(dispatcher) {
      val viewModel =
        MapViewModel(
          settingsRepository = FakeMapSettingsRepository(),
          stationsRepository = FakeMapStationsRepository(),
          favoritesRepository = FakeMapFavoritesRepository(),
          routeLauncher = NoOpMapRouteLauncher(),
          savedPlaceAlertsRepository = FakeSavedPlaceAlertsRepository(),
        )
      advanceUntilIdle()

      assertEquals(null, viewModel.uiState.value.selectedMapStationId)
      assertFalse(viewModel.uiState.value.hasExplicitMapSelection)
      assertFalse(viewModel.uiState.value.isCardDismissed)
      assertEquals(0, viewModel.uiState.value.recenterRequestToken)

      viewModel.onStationSelected("s1")
      advanceUntilIdle()
      assertEquals("s1", viewModel.uiState.value.selectedMapStationId)
      assertTrue(viewModel.uiState.value.hasExplicitMapSelection)
      assertFalse(viewModel.uiState.value.isCardDismissed)

      viewModel.onStationCardDismissed()
      advanceUntilIdle()
      assertTrue(viewModel.uiState.value.isCardDismissed)

      viewModel.onRecenterRequested()
      advanceUntilIdle()
      assertEquals(1, viewModel.uiState.value.recenterRequestToken)
      assertFalse(viewModel.uiState.value.isCardDismissed)
    }

  @Test
  fun `alert count per station includes alerts created from any saved place`() =
    runTest(dispatcher) {
      val alerts = FakeSavedPlaceAlertsRepository()
      val viewModel =
        MapViewModel(
          settingsRepository = FakeMapSettingsRepository(),
          stationsRepository = FakeMapStationsRepository(),
          favoritesRepository = FakeMapFavoritesRepository(),
          routeLauncher = NoOpMapRouteLauncher(),
          savedPlaceAlertsRepository = alerts,
        )
      alerts.rules.value =
        listOf(
          SavedPlaceAlertRule(
            "a1",
            SavedPlaceAlertTarget.Station("s1", "zaragoza"),
            SavedPlaceAlertCondition.BikesEqualsZero,
          ),
          SavedPlaceAlertRule(
            "a2",
            SavedPlaceAlertTarget.Home("s1", "zaragoza"),
            SavedPlaceAlertCondition.DocksEqualsZero,
          ),
          SavedPlaceAlertRule(
            "a3",
            SavedPlaceAlertTarget.Station("s2", "zaragoza"),
            SavedPlaceAlertCondition.BikesAtLeast(2),
          ),
        )
      advanceUntilIdle()
      assertEquals(mapOf("s1" to 2, "s2" to 1), viewModel.uiState.value.alertCountByStationId)
    }

  @Test
  fun `retry forces a refresh even after a failed load`() =
    runTest(dispatcher) {
      val stationsRepository = FakeMapStationsRepository()
      val viewModel =
        MapViewModel(
          settingsRepository = FakeMapSettingsRepository(),
          stationsRepository = stationsRepository,
          favoritesRepository = FakeMapFavoritesRepository(),
          routeLauncher = NoOpMapRouteLauncher(),
          savedPlaceAlertsRepository = FakeSavedPlaceAlertsRepository(),
        )
      advanceUntilIdle()

      viewModel.onRetry()
      advanceUntilIdle()

      assertEquals(0, stationsRepository.loadIfNeededCalls)
      assertEquals(1, stationsRepository.forceRefreshCalls)
    }

  @Test
  fun `quick route follows the trip mode`() =
    runTest(dispatcher) {
      val settingsRepository = FakeMapSettingsRepository()
      val routeLauncher = RecordingMapRouteLauncher()
      val viewModel =
        MapViewModel(
          settingsRepository = settingsRepository,
          stationsRepository = FakeMapStationsRepository(),
          favoritesRepository = FakeMapFavoritesRepository(),
          routeLauncher = routeLauncher,
          savedPlaceAlertsRepository = FakeSavedPlaceAlertsRepository(),
        )
      advanceUntilIdle()
      val selected = station("a", 41.7, -0.8)

      viewModel.onQuickRoute(selected)
      advanceUntilIdle()
      assertEquals(listOf(selected), routeLauncher.launchedStations)
      assertTrue(routeLauncher.bikeDestinations.isEmpty())

      settingsRepository.tripMode.value = TripMode.Cyclist
      viewModel.onQuickRoute(selected)
      advanceUntilIdle()
      assertEquals(listOf(selected.location), routeLauncher.bikeDestinations)
    }

  @Test
  fun `reconcileSelection falls back to nearest and handles search overrides`() =
    runTest(dispatcher) {
      val viewModel =
        MapViewModel(
          settingsRepository = FakeMapSettingsRepository(),
          stationsRepository = FakeMapStationsRepository(),
          favoritesRepository = FakeMapFavoritesRepository(),
          routeLauncher = NoOpMapRouteLauncher(),
          savedPlaceAlertsRepository = FakeSavedPlaceAlertsRepository(),
        )
      val a = station("a", 41.7, -0.8)
      val b = station("b", 41.6, -0.9)
      val c = station("c", 41.65, -0.88)

      viewModel.onStationSelected("c")
      viewModel.onStationCardDismissed()
      advanceUntilIdle()
      assertTrue(viewModel.uiState.value.hasExplicitMapSelection)
      assertTrue(viewModel.uiState.value.isCardDismissed)

      viewModel.reconcileSelection(
        mapStations = listOf(a, b),
        nearestSelection =
          NearbyStationSelection(
            withinRadiusStation = b,
            fallbackStation = a,
            radiusMeters = 500,
          ),
        searchQuery = "",
      )
      advanceUntilIdle()
      assertEquals("b", viewModel.uiState.value.selectedMapStationId)
      assertFalse(viewModel.uiState.value.hasExplicitMapSelection)
      assertFalse(viewModel.uiState.value.isCardDismissed)

      viewModel.reconcileSelection(
        mapStations = listOf(a, b),
        nearestSelection =
          NearbyStationSelection(
            withinRadiusStation = b,
            fallbackStation = a,
            radiusMeters = 500,
          ),
        searchQuery = "centro",
      )
      advanceUntilIdle()
      assertEquals("a", viewModel.uiState.value.selectedMapStationId)
      assertFalse(viewModel.uiState.value.hasExplicitMapSelection)
    }

  @Test
  fun `trip mode recommends an availability filter when none is explicit`() =
    runTest(dispatcher) {
      val viewModel =
        MapViewModel(
          settingsRepository = FakeMapSettingsRepository(),
          stationsRepository = FakeMapStationsRepository(),
          favoritesRepository = FakeMapFavoritesRepository(),
          routeLauncher = NoOpMapRouteLauncher(),
          savedPlaceAlertsRepository = FakeSavedPlaceAlertsRepository(),
        )
      advanceUntilIdle()
      viewModel.onStationsChanged(listOf(station("s1", 41.65, -0.88)))
      advanceUntilIdle()

      assertEquals(emptySet(), viewModel.uiState.value.persistedActiveFilters)
      assertEquals(setOf(MapFilter.HAS_BIKES), viewModel.uiState.value.activeFilters)

      viewModel.onTripModeChanged(TripMode.Cyclist)
      advanceUntilIdle()

      assertEquals(setOf(MapFilter.HAS_SLOTS), viewModel.uiState.value.activeFilters)
    }

  @Test
  fun `explicit availability filter is respected across trip mode changes`() =
    runTest(dispatcher) {
      val viewModel =
        MapViewModel(
          settingsRepository = FakeMapSettingsRepository(),
          stationsRepository = FakeMapStationsRepository(),
          favoritesRepository = FakeMapFavoritesRepository(),
          routeLauncher = NoOpMapRouteLauncher(),
          savedPlaceAlertsRepository = FakeSavedPlaceAlertsRepository(),
        )
      advanceUntilIdle()
      viewModel.onStationsChanged(listOf(station("s1", 41.65, -0.88)))
      advanceUntilIdle()

      val available = viewModel.uiState.value.availableFilters
      assertTrue(MapFilter.BIKES_AND_SLOTS in available)
      viewModel.onToggleFilter(MapFilter.BIKES_AND_SLOTS, available)
      advanceUntilIdle()
      assertEquals(setOf(MapFilter.BIKES_AND_SLOTS), viewModel.uiState.value.activeFilters)

      viewModel.onTripModeChanged(TripMode.Cyclist)
      advanceUntilIdle()

      assertEquals(setOf(MapFilter.BIKES_AND_SLOTS), viewModel.uiState.value.activeFilters)
    }

  @Test
  fun `clearing the recommended filter is not overridden by the mode default`() =
    runTest(dispatcher) {
      val viewModel =
        MapViewModel(
          settingsRepository = FakeMapSettingsRepository(),
          stationsRepository = FakeMapStationsRepository(),
          favoritesRepository = FakeMapFavoritesRepository(),
          routeLauncher = NoOpMapRouteLauncher(),
          savedPlaceAlertsRepository = FakeSavedPlaceAlertsRepository(),
        )
      advanceUntilIdle()
      viewModel.onStationsChanged(listOf(station("s1", 41.65, -0.88)))
      advanceUntilIdle()
      assertEquals(setOf(MapFilter.HAS_BIKES), viewModel.uiState.value.activeFilters)

      viewModel.onToggleFilter(MapFilter.HAS_BIKES, viewModel.uiState.value.availableFilters)
      advanceUntilIdle()

      assertEquals(emptySet(), viewModel.uiState.value.activeFilters)
    }
}

private fun station(
  id: String,
  latitude: Double,
  longitude: Double,
) = Station(
  id = id,
  name = id,
  address = "Centro",
  location = GeoPoint(latitude, longitude),
  bikesAvailable = 5,
  slotsFree = 5,
  distanceMeters = 100,
)

private class FakeMapSettingsRepository(
  persistedFilterNames: Set<String> = emptySet(),
) : SettingsRepository {
  override val searchRadiusMeters = MutableStateFlow(500)
  override val preferredMapApp = MutableStateFlow(PreferredMapApp.AppleMaps)
  override val lastSeenChangelogVersion = MutableStateFlow(0)
  override val lastSeenChangelogAppVersion = MutableStateFlow<String?>(null)
  override val themePreference = MutableStateFlow(ThemePreference.System)
  override val selectedCity = MutableStateFlow(City.ZARAGOZA)
  override val hasCompletedOnboarding = MutableStateFlow(true)
  override val onboardingChecklist = MutableStateFlow(OnboardingChecklistSnapshot(completedAtEpoch = 1L))
  override val engagementSnapshot = MutableStateFlow(EngagementSnapshot())

  var bootstrapCalls: Int = 0
  var storedPersistedFilterNames: Set<String> = persistedFilterNames
  val persistedFilterWrites = mutableListOf<Set<String>>()
  override val tripMode = MutableStateFlow(TripMode.Pedestrian)

  override suspend fun bootstrap() {
    bootstrapCalls++
  }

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

  override suspend fun setTripMode(mode: TripMode) {
    tripMode.value = mode
  }

  override suspend fun setHasCompletedOnboarding(completed: Boolean) = Unit

  override suspend fun setOnboardingChecklist(snapshot: OnboardingChecklistSnapshot) = Unit

  override suspend fun updateOnboardingChecklist(
    transform: (OnboardingChecklistSnapshot) -> OnboardingChecklistSnapshot,
  ) = Unit

  override suspend fun setEngagementSnapshot(snapshot: EngagementSnapshot) = Unit

  override suspend fun ensureChangelogStringBaseline(appVersion: String) = Unit

  override suspend fun persistedMapFilterNames(): Set<String> = storedPersistedFilterNames

  override suspend fun setPersistedMapFilterNames(names: Set<String>) {
    storedPersistedFilterNames = names
    persistedFilterWrites += names
  }
}

private class FakeMapStationsRepository : StationsRepository {
  override val state = kotlinx.coroutines.flow.MutableStateFlow(StationsState())
  var loadIfNeededCalls = 0
  var forceRefreshCalls = 0

  override suspend fun loadIfNeeded() {
    loadIfNeededCalls++
  }

  override suspend fun forceRefresh() {
    forceRefreshCalls++
  }

  override suspend fun refreshAvailability(stationIds: List<String>) = Unit

  override fun stationById(stationId: String): Station? = null
}

private class FakeMapFavoritesRepository : FavoritesRepository {
  override val favoriteIds = kotlinx.coroutines.flow.MutableStateFlow(emptySet<String>())
  override val homeStationId = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)
  override val workStationId = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)

  override suspend fun bootstrap() = Unit

  override suspend fun toggle(stationId: String) = Unit

  override suspend fun setHomeStationId(stationId: String?) = Unit

  override suspend fun setWorkStationId(stationId: String?) = Unit

  override suspend fun clearAll() = Unit

  override fun isFavorite(stationId: String): Boolean = false

  override fun currentHomeStationId(): String? = null

  override fun currentWorkStationId(): String? = null
}

private class NoOpMapRouteLauncher : RouteLauncher {
  override fun launch(station: Station) = Unit

  override fun launchWalkToLocation(destination: GeoPoint) = Unit
}

private class RecordingMapRouteLauncher : RouteLauncher {
  val launchedStations = mutableListOf<Station>()
  val bikeDestinations = mutableListOf<GeoPoint>()

  override fun launch(station: Station) {
    launchedStations += station
  }

  override fun launchWalkToLocation(destination: GeoPoint) = Unit

  override fun launchBikeToLocation(destination: GeoPoint) {
    bikeDestinations += destination
  }
}
