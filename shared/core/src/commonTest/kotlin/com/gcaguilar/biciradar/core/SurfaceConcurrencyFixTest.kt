package com.gcaguilar.biciradar.core

import com.gcaguilar.biciradar.core.auth.AuthProvider
import com.gcaguilar.biciradar.core.auth.AuthState
import com.gcaguilar.biciradar.core.auth.AuthTokenProvider
import com.gcaguilar.biciradar.core.backend.BackendConfig
import com.gcaguilar.biciradar.core.backend.BiciRadarApiClient
import com.gcaguilar.biciradar.core.backend.MonitoringWindowService
import com.gcaguilar.biciradar.core.backend.MonitoringWindowServiceImpl
import com.gcaguilar.biciradar.core.backend.MonitoringWindowStart
import com.gcaguilar.biciradar.core.push.DeviceTokenProvider
import com.gcaguilar.biciradar.testutils.FakeEngagementRepository
import com.gcaguilar.biciradar.testutils.FakeFavoritesRepository
import com.gcaguilar.biciradar.testutils.FakeSettingsRepository
import com.gcaguilar.biciradar.testutils.FakeStationsRepository
import com.gcaguilar.biciradar.testutils.FakeSurfaceSnapshotRepository
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.expectSuccess
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class SurfaceConcurrencyFixTest {
  @Test
  fun `refresh station data can skip snapshot refresh while still bootstrapping and loading`() =
    runTest {
      val stations = FakeStationsRepository()
      val snapshot = FakeSurfaceSnapshotRepository()
      val useCase = RefreshStationDataIfNeeded(stations, snapshot)

      useCase.execute(forceRefresh = true, refreshSnapshot = false)

      assertEquals(1, snapshot.bootstrapCount)
      assertEquals(0, snapshot.refreshCount)
      assertEquals(1, stations.forceRefreshCount)
    }

  @Test
  fun `concurrent station monitoring starts serialize and cancel the orphaned window`() =
    runTest {
      val monitoringRepository = WindowRecordingMonitoringRepository()
      val windowService = DelayedWindowService()
      val useCase = StartStationMonitoring(monitoringRepository, windowService)

      val results =
        coroutineScope {
          awaitAll(
            async { useCase.execute(stationId = "station-42") },
            async { useCase.execute(stationId = "station-42") },
          )
        }

      assertTrue(results.all { it })
      assertEquals(2, windowService.startCount)
      assertEquals(listOf("window-1"), windowService.cancelledWindowIds)
      assertEquals("window-2", monitoringRepository.lastStartedWindowId)
      assertEquals("window-2", monitoringRepository.sessionFor("station-42")?.windowId)
      assertEquals(1, monitoringRepository.activeSessions().size)
    }

  @Test
  fun `favorite monitoring loads station data only once`() =
    runTest {
      val settings = FakeSettingsRepository()
      val favorites =
        FakeFavoritesRepository().apply {
          favoriteIds.value = setOf("station-1")
        }
      val stations = FakeStationsRepository()
      val snapshot = FakeSurfaceSnapshotRepository()
      val monitoringRepository =
        SurfaceMonitoringRepositoryImpl(
          favoritesRepository = favorites,
          engagementRepository = FakeEngagementRepository(),
          scope = backgroundScope,
          settingsRepository = settings,
          stationsRepository = stations,
          surfaceSnapshotRepository = snapshot,
        )

      val started = monitoringRepository.startMonitoringFavoriteStation(durationSeconds = 600)

      assertTrue(started)
      assertEquals(1, stations.loadIfNeededCount)
      assertTrue(monitoringRepository.sessionFor("station-1")?.isActive == true)
    }

  @Test
  fun `window service registers device once per token and resets after sign out`() =
    runTest {
      val requests = mutableListOf<String>()
      var windows = 0
      val httpClient =
        HttpClient(
          MockEngine { request ->
            val path = request.url.encodedPath
            requests += "${request.method.value} $path"
            if (path == "/v1/devices") {
              respond(content = "{}", status = HttpStatusCode.OK)
            } else {
              windows += 1
              respond(content = """{"id":"window-$windows"}""", status = HttpStatusCode.OK)
            }
          },
        ) { expectSuccess = true }
      val auth = MutableTestAuthProvider(AuthState.Authenticated)
      val tokens = MutableDeviceTokenProvider("token-1")
      val service =
        MonitoringWindowServiceImpl(
          apiClient =
            BiciRadarApiClient(
              httpClient = httpClient,
              json = Json,
              config = BackendConfig("https://api.example.com"),
              tokenProvider = AuthTokenProvider { null },
              logger = NoOpLogger,
            ),
          authProvider = auth,
          settingsRepository = FakeSettingsRepository(),
          deviceTokenProvider = tokens,
        )

      assertIs<MonitoringWindowStart.Started>(service.start("station-1", 600, SurfaceMonitoringKind.Docks))
      assertIs<MonitoringWindowStart.Started>(service.start("station-1", 600, SurfaceMonitoringKind.Docks))
      assertEquals(1, requests.count { it == "POST /v1/devices" })
      assertEquals(2, requests.count { it == "POST /v1/monitoring-windows" })

      tokens.token = "token-2"
      assertIs<MonitoringWindowStart.Started>(service.start("station-1", 600, SurfaceMonitoringKind.Docks))
      assertEquals(2, requests.count { it == "POST /v1/devices" })

      auth.credentialsState.value = AuthState.Anonymous
      val signedOut =
        assertIs<MonitoringWindowStart.Failed>(
          service.start("station-1", 600, SurfaceMonitoringKind.Docks),
        )
      assertEquals(TripMonitoringFailure.SignInRequired, signedOut.failure)

      auth.credentialsState.value = AuthState.Authenticated
      assertIs<MonitoringWindowStart.Started>(service.start("station-1", 600, SurfaceMonitoringKind.Docks))
      assertEquals(3, requests.count { it == "POST /v1/devices" })
    }

  @Test
  fun `window service re-registers when registration metadata or auth account changes`() =
    runTest {
      var deviceCalls = 0
      var windowCalls = 0
      val httpClient =
        HttpClient(
          MockEngine { request ->
            if (request.url.encodedPath == "/v1/devices") {
              deviceCalls += 1
              respond(content = "{}", status = HttpStatusCode.OK)
            } else {
              windowCalls += 1
              respond(content = """{"id":"window-$windowCalls"}""", status = HttpStatusCode.OK)
            }
          },
        ) { expectSuccess = true }
      val auth = MutableTestAuthProvider(AuthState.Authenticated, accessTokenValue = "account-a")
      val tokens = MutableDeviceTokenProvider("token-1")
      val service =
        MonitoringWindowServiceImpl(
          apiClient =
            BiciRadarApiClient(
              httpClient = httpClient,
              json = Json,
              config = BackendConfig("https://api.example.com"),
              tokenProvider = AuthTokenProvider { null },
              logger = NoOpLogger,
            ),
          authProvider = auth,
          settingsRepository = FakeSettingsRepository(),
          deviceTokenProvider = tokens,
        )

      assertIs<MonitoringWindowStart.Started>(service.start("station-1", 600, SurfaceMonitoringKind.Docks))
      assertIs<MonitoringWindowStart.Started>(service.start("station-1", 600, SurfaceMonitoringKind.Docks))
      assertEquals(1, deviceCalls)

      tokens.localeValue = "ca"
      assertIs<MonitoringWindowStart.Started>(service.start("station-1", 600, SurfaceMonitoringKind.Docks))
      assertEquals(2, deviceCalls)

      tokens.widgetToken = "widget-1"
      assertIs<MonitoringWindowStart.Started>(service.start("station-1", 600, SurfaceMonitoringKind.Docks))
      assertEquals(3, deviceCalls)

      auth.accessTokenValue = "account-b"
      assertIs<MonitoringWindowStart.Started>(service.start("station-1", 600, SurfaceMonitoringKind.Docks))
      assertEquals(4, deviceCalls)

      assertIs<MonitoringWindowStart.Started>(service.start("station-1", 600, SurfaceMonitoringKind.Docks))
      assertEquals(4, deviceCalls)
    }

  @Test
  fun `window service retries device registration after a failed attempt`() =
    runTest {
      var deviceAttempts = 0
      var windows = 0
      val httpClient =
        HttpClient(
          MockEngine { request ->
            if (request.url.encodedPath == "/v1/devices") {
              deviceAttempts += 1
              if (deviceAttempts == 1) {
                respond(content = """{"error":"boom"}""", status = HttpStatusCode.InternalServerError)
              } else {
                respond(content = "{}", status = HttpStatusCode.OK)
              }
            } else {
              windows += 1
              respond(content = """{"id":"window-$windows"}""", status = HttpStatusCode.OK)
            }
          },
        ) { expectSuccess = true }
      val service =
        MonitoringWindowServiceImpl(
          apiClient =
            BiciRadarApiClient(
              httpClient = httpClient,
              json = Json,
              config = BackendConfig("https://api.example.com"),
              tokenProvider = AuthTokenProvider { null },
              logger = NoOpLogger,
            ),
          authProvider = MutableTestAuthProvider(AuthState.Authenticated),
          settingsRepository = FakeSettingsRepository(),
          deviceTokenProvider = MutableDeviceTokenProvider("token-1"),
        )

      val failed =
        assertIs<MonitoringWindowStart.Failed>(
          service.start("station-1", 600, SurfaceMonitoringKind.Docks),
        )
      assertEquals(TripMonitoringFailure.BackendUnavailable, failed.failure)
      assertEquals(1, deviceAttempts)

      assertIs<MonitoringWindowStart.Started>(service.start("station-1", 600, SurfaceMonitoringKind.Docks))
      assertEquals(2, deviceAttempts)
    }
}

private class WindowRecordingMonitoringRepository : SurfaceMonitoringRepository {
  private val mutableState = MutableStateFlow<Map<String, SurfaceMonitoringSession>>(emptyMap())
  var lastStartedWindowId: String? = null

  override val state: StateFlow<Map<String, SurfaceMonitoringSession>> = mutableState

  override suspend fun bootstrap() = Unit

  override suspend fun startMonitoring(
    stationId: String,
    durationSeconds: Int,
    kind: SurfaceMonitoringKind,
    windowId: String?,
  ): Boolean {
    lastStartedWindowId = windowId
    mutableState.value =
      mutableState.value +
      (
        stationId to
          SurfaceMonitoringSession(
            stationId = stationId,
            stationName = stationId,
            cityId = City.ZARAGOZA.id,
            kind = kind,
            status = SurfaceMonitoringStatus.Monitoring,
            bikesAvailable = 5,
            docksAvailable = 4,
            statusLevel = SurfaceStatusLevel.Good,
            startedAtEpoch = 1L,
            expiresAtEpoch = durationSeconds.toLong() * 1_000L,
            lastUpdatedEpoch = 1L,
            isActive = true,
            windowId = windowId,
          )
      )
    return true
  }

  override suspend fun startMonitoringFavoriteStation(
    durationSeconds: Int,
    kind: SurfaceMonitoringKind,
  ): Boolean = false

  override fun stopMonitoring(stationId: String?) = Unit

  override suspend fun applyRemoteSessions(sessions: List<SurfaceMonitoringSession>) = Unit

  override suspend fun clearMonitoring() {
    mutableState.value = emptyMap()
  }

  override fun sessionFor(stationId: String): SurfaceMonitoringSession? = mutableState.value[stationId]

  override fun activeSessions(): List<SurfaceMonitoringSession> = mutableState.value.values.filter { it.isActive }
}

private class DelayedWindowService : MonitoringWindowService {
  var startCount = 0
  val cancelledWindowIds = mutableListOf<String>()

  override suspend fun start(
    stationId: String,
    durationSeconds: Int,
    kind: SurfaceMonitoringKind,
    threshold: Int?,
  ): MonitoringWindowStart {
    startCount += 1
    val windowId = "window-$startCount"
    delay(10L)
    return MonitoringWindowStart.Started(windowId)
  }

  override suspend fun cancel(windowId: String) {
    cancelledWindowIds += windowId
  }
}

private class MutableTestAuthProvider(
  initialState: AuthState,
  var accessTokenValue: String? = null,
) : AuthProvider {
  override val credentialsState = MutableStateFlow(initialState)

  override suspend fun login(): Boolean = true

  override suspend fun logout() = Unit

  override suspend fun accessToken(): String? = accessTokenValue
}

private class MutableDeviceTokenProvider(
  var token: String?,
  var localeValue: String? = "es",
  var widgetToken: String? = null,
) : DeviceTokenProvider {
  override val platform: String = "ios"
  override val appId: String? = "com.gcaguilar.biciradar.ios"
  override val locale: String? get() = localeValue
  override val pushEnvironment: String = "production"
  override val identifierIsFid: Boolean = true

  override suspend fun currentToken(): String? = token

  override suspend fun widgetPushToken(): String? = widgetToken
}
