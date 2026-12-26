package com.gcaguilar.biciradar.core

import com.gcaguilar.biciradar.core.auth.AuthProvider
import com.gcaguilar.biciradar.core.auth.AuthState
import com.gcaguilar.biciradar.core.auth.AuthTokenProvider
import com.gcaguilar.biciradar.core.backend.BackendConfig
import com.gcaguilar.biciradar.core.backend.BiciRadarApiClient
import com.gcaguilar.biciradar.core.backend.SubscriptionSyncService
import com.gcaguilar.biciradar.core.push.NoOpDeviceTokenProvider
import com.gcaguilar.biciradar.testutils.FakeFavoritesRepository
import com.gcaguilar.biciradar.testutils.FakeSavedPlaceAlertsRepository
import com.gcaguilar.biciradar.testutils.FakeSettingsRepository
import com.gcaguilar.biciradar.testutils.FakeSurfaceMonitoringRepository
import com.gcaguilar.biciradar.testutils.FakeSurfaceSnapshotRepository
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class BootstrapSessionConcurrencyTest {
  @Test
  fun `concurrent execute bootstraps auth and local repositories once`() =
    runTest {
      val auth = GatedAuthProvider()
      val settings = CountingSettingsRepository()
      val favorites = CountingFavoritesRepository()
      val alerts = FakeSavedPlaceAlertsRepository()
      val surfaceSnapshot = FakeSurfaceSnapshotRepository()
      val surfaceMonitoring = FakeSurfaceMonitoringRepository()
      val routines = CountingLocalRoutineRepository()
      val session =
        session(
          settings = settings,
          favorites = favorites,
          alerts = alerts,
          surfaceSnapshot = surfaceSnapshot,
          surfaceMonitoring = surfaceMonitoring,
          routines = routines,
          auth = auth,
          scope = backgroundScope,
        )

      val first = async(start = CoroutineStart.UNDISPATCHED) { session.execute() }
      auth.entered.await()
      val second = async(start = CoroutineStart.UNDISPATCHED) { session.execute() }
      auth.release.complete(Unit)
      first.await()
      second.await()

      assertEquals(1, auth.bootstrapCount)
      assertEquals(1, settings.bootstrapCount)
      assertEquals(1, favorites.bootstrapCount)
      assertEquals(1, alerts.bootstrapCount)
      assertEquals(1, surfaceSnapshot.bootstrapCount)
      assertEquals(1, surfaceMonitoring.bootstrapCount)
      assertEquals(1, routines.bootstrapCount)
    }

  @Test
  fun `local bootstrap failure retries on the next execute`() =
    runTest {
      val auth = ImmediateAuthProvider()
      val settings = CountingSettingsRepository(failures = 1)
      val favorites = CountingFavoritesRepository()
      val alerts = FakeSavedPlaceAlertsRepository()
      val surfaceSnapshot = FakeSurfaceSnapshotRepository()
      val surfaceMonitoring = FakeSurfaceMonitoringRepository()
      val routines = CountingLocalRoutineRepository()
      val session =
        session(
          settings = settings,
          favorites = favorites,
          alerts = alerts,
          surfaceSnapshot = surfaceSnapshot,
          surfaceMonitoring = surfaceMonitoring,
          routines = routines,
          auth = auth,
          scope = backgroundScope,
        )

      assertFailsWith<IllegalStateException> { session.execute() }
      assertEquals(1, auth.bootstrapCount)
      session.execute()
      assertEquals(2, settings.bootstrapCount)
      assertEquals(1, auth.bootstrapCount)
      val favoritesAfterRetry = favorites.bootstrapCount
      val alertsAfterRetry = alerts.bootstrapCount
      val surfaceSnapshotAfterRetry = surfaceSnapshot.bootstrapCount
      val surfaceMonitoringAfterRetry = surfaceMonitoring.bootstrapCount
      val routinesAfterRetry = routines.bootstrapCount

      session.execute()

      assertEquals(2, settings.bootstrapCount)
      assertEquals(1, auth.bootstrapCount)
      assertEquals(favoritesAfterRetry, favorites.bootstrapCount)
      assertEquals(alertsAfterRetry, alerts.bootstrapCount)
      assertEquals(surfaceSnapshotAfterRetry, surfaceSnapshot.bootstrapCount)
      assertEquals(surfaceMonitoringAfterRetry, surfaceMonitoring.bootstrapCount)
      assertEquals(routinesAfterRetry, routines.bootstrapCount)
    }

  @Test
  fun `optional local bootstrap failure retries on the next execute`() =
    runTest {
      val auth = ImmediateAuthProvider()
      val settings = CountingSettingsRepository()
      val favorites = CountingFavoritesRepository(failures = 1)
      val alerts = FakeSavedPlaceAlertsRepository()
      val surfaceSnapshot = FakeSurfaceSnapshotRepository()
      val surfaceMonitoring = FakeSurfaceMonitoringRepository()
      val routines = CountingLocalRoutineRepository()
      val session =
        session(
          settings = settings,
          favorites = favorites,
          alerts = alerts,
          surfaceSnapshot = surfaceSnapshot,
          surfaceMonitoring = surfaceMonitoring,
          routines = routines,
          auth = auth,
          scope = backgroundScope,
        )

      session.execute()
      assertEquals(1, favorites.bootstrapCount)
      assertEquals(1, settings.bootstrapCount)

      session.execute()
      assertEquals(2, favorites.bootstrapCount)
      assertEquals(2, settings.bootstrapCount)
      assertEquals(1, auth.bootstrapCount)

      session.execute()
      assertEquals(2, favorites.bootstrapCount)
      assertEquals(2, settings.bootstrapCount)
      assertEquals(1, auth.bootstrapCount)
    }

  private fun session(
    settings: SettingsRepository,
    favorites: FavoritesRepository,
    alerts: SavedPlaceAlertsRepository,
    surfaceSnapshot: SurfaceSnapshotRepository,
    surfaceMonitoring: SurfaceMonitoringRepository,
    routines: RoutineRepository,
    auth: AuthProvider,
    scope: kotlinx.coroutines.CoroutineScope,
  ): BootstrapSession {
    val httpClient = HttpClient(MockEngine { error("no network expected") })
    val apiClient =
      BiciRadarApiClient(
        httpClient = httpClient,
        json = Json,
        config = BackendConfig(null),
        tokenProvider = AuthTokenProvider { null },
        logger = NoOpLogger,
      )
    val subscriptionSyncService =
      SubscriptionSyncService(
        apiClient = apiClient,
        authProvider = auth,
        favoritesRepository = favorites,
        savedPlaceAlertsRepository = alerts,
        settingsRepository = settings,
        deviceTokenProvider = NoOpDeviceTokenProvider,
        scope = scope,
      )
    return BootstrapSession(
      settingsRepository = settings,
      favoritesRepository = favorites,
      savedPlaceAlertsRepository = alerts,
      surfaceSnapshotRepository = surfaceSnapshot,
      surfaceMonitoringRepository = surfaceMonitoring,
      routineRepository = routines,
      subscriptionSyncService = subscriptionSyncService,
      authProvider = auth,
    )
  }

  private class CountingSettingsRepository(
    private val failures: Int = 0,
  ) : FakeSettingsRepository() {
    var bootstrapCount = 0
      private set

    override suspend fun bootstrap() {
      bootstrapCount++
      if (bootstrapCount <= failures) throw IllegalStateException("settings failure")
    }
  }

  private class CountingFavoritesRepository(
    private val failures: Int = 0,
  ) : FakeFavoritesRepository() {
    var bootstrapCount = 0
      private set

    override suspend fun bootstrap() {
      bootstrapCount++
      if (bootstrapCount <= failures) throw IllegalStateException("favorites failure")
    }
  }

  private class CountingLocalRoutineRepository : LocalRoutineRepository {
    private val mutableState = MutableStateFlow<List<Routine>>(emptyList())
    override val state: StateFlow<List<Routine>> = mutableState
    var bootstrapCount = 0
      private set

    override suspend fun bootstrap() {
      bootstrapCount++
    }

    override fun routineById(id: String): Routine? = mutableState.value.firstOrNull { it.id == id }

    override suspend fun upsertRoutine(routine: Routine) {
      mutableState.value = mutableState.value.filterNot { it.id == routine.id } + routine
    }

    override suspend fun deleteRoutine(id: String) {
      mutableState.value = mutableState.value.filterNot { it.id == id }
    }

    override suspend fun setEnabled(
      id: String,
      enabled: Boolean,
    ) = Unit
  }

  private class GatedAuthProvider : AuthProvider {
    val entered = CompletableDeferred<Unit>()
    val release = CompletableDeferred<Unit>()
    var bootstrapCount = 0
      private set
    override val credentialsState: StateFlow<AuthState> = MutableStateFlow(AuthState.Anonymous)

    override suspend fun login(): Boolean = true

    override suspend fun logout() = Unit

    override suspend fun bootstrap() {
      bootstrapCount++
      entered.complete(Unit)
      release.await()
    }

    override suspend fun accessToken(): String? = null
  }

  private class ImmediateAuthProvider : AuthProvider {
    override val credentialsState: StateFlow<AuthState> = MutableStateFlow(AuthState.Anonymous)
    var bootstrapCount = 0
      private set

    override suspend fun login(): Boolean = true

    override suspend fun logout() = Unit

    override suspend fun bootstrap() {
      bootstrapCount++
    }

    override suspend fun accessToken(): String? = null
  }
}
