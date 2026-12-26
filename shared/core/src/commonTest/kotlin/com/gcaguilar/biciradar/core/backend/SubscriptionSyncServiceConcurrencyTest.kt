package com.gcaguilar.biciradar.core.backend

import com.gcaguilar.biciradar.core.NoOpLogger
import com.gcaguilar.biciradar.core.auth.AuthProvider
import com.gcaguilar.biciradar.core.auth.AuthState
import com.gcaguilar.biciradar.core.auth.AuthTokenProvider
import com.gcaguilar.biciradar.core.push.DeviceTokenProvider
import com.gcaguilar.biciradar.testutils.FakeFavoritesRepository
import com.gcaguilar.biciradar.testutils.FakeSavedPlaceAlertsRepository
import com.gcaguilar.biciradar.testutils.FakeSettingsRepository
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.expectSuccess
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals

class SubscriptionSyncServiceConcurrencyTest {
  private val jsonHeaders = headersOf(HttpHeaders.ContentType, "application/json")

  @Test
  fun `authenticated startup sends once and pins both requests to snapshot credentials`() =
    runTest {
      val requests = mutableListOf<Pair<String, String?>>()
      val firstPut = CompletableDeferred<Unit>()
      val client =
        HttpClient(
          MockEngine { request ->
            requests += request.url.encodedPath to request.headers[HttpHeaders.Authorization]
            if (request.url.encodedPath == "/v1/subscriptions") firstPut.complete(Unit)
            respond("""{"subscriptions":[]}""", headers = jsonHeaders)
          },
        )
      val auth = FakeSubscriptionAuthProvider(AuthState.Authenticated, "snapshot")
      val service = service(client, backgroundScope, auth, FakeDeviceTokenProvider("device"))
      service.start()
      runCurrent()
      firstPut.await()
      // An explicit retry queues behind all startup pushes and remains unconditional.
      service.syncNow()
      assertEquals(
        listOf<Pair<String, String?>>(
          "/v1/devices" to "Bearer snapshot",
          "/v1/subscriptions" to "Bearer snapshot",
          "/v1/subscriptions" to "Bearer snapshot",
        ),
        requests.toList(),
      )
    }

  @Test
  fun `switch during registration drops stale subscription snapshot`() =
    runTest {
      val entered = CompletableDeferred<Unit>()
      val release = CompletableDeferred<Unit>()
      val puts = mutableListOf<String?>()
      val client =
        HttpClient(
          MockEngine { request ->
            if (request.url.encodedPath == "/v1/devices") {
              entered.complete(Unit)
              release.await()
            } else {
              puts += request.headers[HttpHeaders.Authorization]
            }
            respond("""{"subscriptions":[]}""", headers = jsonHeaders)
          },
        )
      val auth = FakeSubscriptionAuthProvider(AuthState.Authenticated, "first")
      val service = service(client, backgroundScope, auth, FakeDeviceTokenProvider("device"))
      val push = async { service.syncNow() }
      entered.await()
      auth.accessTokenValue = "second"
      release.complete(Unit)
      push.await()
      assertEquals(0, puts.size)
      service.syncNow()
      assertEquals(listOf<String?>("Bearer second"), puts)
    }

  @Test
  fun `unchanged device token is not registered twice and failed registration retries`() =
    runTest {
      var deviceCalls = 0
      var subscriptionCalls = 0
      var failNextDevice = false
      val httpClient =
        HttpClient(
          MockEngine { request ->
            when (request.url.encodedPath) {
              "/v1/devices" -> {
                deviceCalls++
                if (failNextDevice) {
                  failNextDevice = false
                  respond(content = "", status = HttpStatusCode.InternalServerError)
                } else {
                  respond(content = "{}", status = HttpStatusCode.OK, headers = jsonHeaders)
                }
              }

              "/v1/subscriptions" -> {
                subscriptionCalls++
                respond(
                  content = """{"subscriptions":[]}""",
                  status = HttpStatusCode.OK,
                  headers = jsonHeaders,
                )
              }

              else -> {
                error("Unexpected path ${request.url.encodedPath}")
              }
            }
          },
        ) { expectSuccess = true }
      val authProvider = FakeSubscriptionAuthProvider(AuthState.Authenticated)
      val deviceTokenProvider = FakeDeviceTokenProvider(token = "token-1")
      val service =
        service(
          httpClient = httpClient,
          scope = backgroundScope,
          authProvider = authProvider,
          deviceTokenProvider = deviceTokenProvider,
        )

      service.syncNow()
      service.syncNow()
      assertEquals(1, deviceCalls)
      assertEquals(2, subscriptionCalls)

      deviceTokenProvider.token = "token-2"
      failNextDevice = true
      service.syncNow()
      assertEquals(2, deviceCalls)
      service.syncNow()
      assertEquals(3, deviceCalls)
      service.syncNow()
      assertEquals(3, deviceCalls)

      authProvider.state.value = AuthState.Anonymous
      service.syncNow()
      authProvider.state.value = AuthState.Authenticated
      service.syncNow()
      assertEquals(4, deviceCalls)
    }

  @Test
  fun `widget token and locale changes trigger registration again`() =
    runTest {
      var deviceCalls = 0
      val httpClient =
        HttpClient(
          MockEngine { request ->
            when (request.url.encodedPath) {
              "/v1/devices" -> {
                deviceCalls++
                respond(content = "{}", status = HttpStatusCode.OK, headers = jsonHeaders)
              }

              "/v1/subscriptions" -> {
                respond(
                  content = """{"subscriptions":[]}""",
                  status = HttpStatusCode.OK,
                  headers = jsonHeaders,
                )
              }

              else -> {
                error("Unexpected path ${request.url.encodedPath}")
              }
            }
          },
        ) { expectSuccess = true }
      val authProvider = FakeSubscriptionAuthProvider(AuthState.Authenticated)
      val deviceTokenProvider = FakeDeviceTokenProvider(token = "token-1")
      val service =
        service(
          httpClient = httpClient,
          scope = backgroundScope,
          authProvider = authProvider,
          deviceTokenProvider = deviceTokenProvider,
        )

      service.syncNow()
      service.syncNow()
      assertEquals(1, deviceCalls)

      deviceTokenProvider.widgetToken = "widget-1"
      service.syncNow()
      service.syncNow()
      assertEquals(2, deviceCalls)

      deviceTokenProvider.locale = "en"
      service.syncNow()
      service.syncNow()
      assertEquals(3, deviceCalls)

      deviceTokenProvider.identifierIsFid = true
      service.syncNow()
      assertEquals(4, deviceCalls)
    }

  @Test
  fun `account switch with a new access token re-registers the device`() =
    runTest {
      var deviceCalls = 0
      val httpClient =
        HttpClient(
          MockEngine { request ->
            when (request.url.encodedPath) {
              "/v1/devices" -> {
                deviceCalls++
                respond(content = "{}", status = HttpStatusCode.OK, headers = jsonHeaders)
              }

              "/v1/subscriptions" -> {
                respond(
                  content = """{"subscriptions":[]}""",
                  status = HttpStatusCode.OK,
                  headers = jsonHeaders,
                )
              }

              else -> {
                error("Unexpected path ${request.url.encodedPath}")
              }
            }
          },
        ) { expectSuccess = true }
      val authProvider = FakeSubscriptionAuthProvider(AuthState.Authenticated, accessToken = "access-1")
      val service =
        service(
          httpClient = httpClient,
          scope = backgroundScope,
          authProvider = authProvider,
          deviceTokenProvider = FakeDeviceTokenProvider(token = "token-1"),
        )

      service.syncNow()
      service.syncNow()
      assertEquals(1, deviceCalls)

      authProvider.accessTokenValue = "access-2"
      service.syncNow()
      assertEquals(2, deviceCalls)
    }

  @Test
  fun `auth transitions while push blocked force fresh device registration`() =
    runTest {
      val firstRegisterEntered = CompletableDeferred<Unit>()
      val secondRegisterEntered = CompletableDeferred<Unit>()
      val releaseFirstRegister = CompletableDeferred<Unit>()
      var deviceCalls = 0
      val httpClient =
        HttpClient(
          MockEngine { request ->
            when (request.url.encodedPath) {
              "/v1/devices" -> {
                deviceCalls++
                if (deviceCalls == 1) {
                  firstRegisterEntered.complete(Unit)
                  releaseFirstRegister.await()
                } else if (deviceCalls == 2) {
                  secondRegisterEntered.complete(Unit)
                }
                respond(content = "{}", status = HttpStatusCode.OK, headers = jsonHeaders)
              }

              "/v1/subscriptions" -> {
                respond(
                  content = """{"subscriptions":[]}""",
                  status = HttpStatusCode.OK,
                  headers = jsonHeaders,
                )
              }

              else -> {
                error("Unexpected path ${request.url.encodedPath}")
              }
            }
          },
        ) { expectSuccess = true }
      val authProvider = FakeSubscriptionAuthProvider(AuthState.Authenticated)
      val service =
        service(
          httpClient = httpClient,
          scope = backgroundScope,
          authProvider = authProvider,
          deviceTokenProvider = FakeDeviceTokenProvider(token = "token-1"),
        )

      service.start()
      firstRegisterEntered.await()
      authProvider.state.value = AuthState.Anonymous
      runCurrent()
      authProvider.state.value = AuthState.Authenticated
      runCurrent()
      releaseFirstRegister.complete(Unit)
      secondRegisterEntered.await()
      runCurrent()
      advanceUntilIdle()

      assertEquals(2, deviceCalls)
      service.syncNow()
      assertEquals(2, deviceCalls)
    }

  @Test
  fun `concurrent start launches collectors once and observes later changes once`() =
    runTest {
      var subscriptionCalls = 0
      val firstSubscription = CompletableDeferred<Unit>()
      val changedSubscription = CompletableDeferred<Unit>()
      var captureChangedSubscription = false
      val favorites = FakeFavoritesRepository()
      val httpClient =
        HttpClient(
          MockEngine { request ->
            when (request.url.encodedPath) {
              "/v1/devices" -> {
                respond(content = "{}", status = HttpStatusCode.OK, headers = jsonHeaders)
              }

              "/v1/subscriptions" -> {
                subscriptionCalls++
                if (subscriptionCalls == 1) firstSubscription.complete(Unit)
                if (captureChangedSubscription) changedSubscription.complete(Unit)
                respond(
                  content = """{"subscriptions":[]}""",
                  status = HttpStatusCode.OK,
                  headers = jsonHeaders,
                )
              }

              else -> {
                error("Unexpected path ${request.url.encodedPath}")
              }
            }
          },
        ) { expectSuccess = true }
      val authProvider = FakeSubscriptionAuthProvider(AuthState.Anonymous)
      val service =
        service(
          httpClient = httpClient,
          scope = backgroundScope,
          authProvider = authProvider,
          deviceTokenProvider = FakeDeviceTokenProvider(token = "token-1"),
          favorites = favorites,
        )

      listOf(async { service.start() }, async { service.start() }).awaitAll()
      authProvider.state.value = AuthState.Authenticated
      firstSubscription.await()
      runCurrent()
      advanceUntilIdle()
      val callsAfterStart = subscriptionCalls

      captureChangedSubscription = true
      favorites.favoriteIds.value = setOf("station-new")
      changedSubscription.await()
      runCurrent()
      assertEquals(callsAfterStart + 1, subscriptionCalls)
    }

  private fun service(
    httpClient: HttpClient,
    scope: kotlinx.coroutines.CoroutineScope,
    authProvider: AuthProvider,
    deviceTokenProvider: DeviceTokenProvider,
    favorites: FakeFavoritesRepository = FakeFavoritesRepository(),
  ): SubscriptionSyncService {
    val apiClient =
      BiciRadarApiClient(
        httpClient = httpClient,
        json = Json { ignoreUnknownKeys = true },
        config = BackendConfig("https://api.example.test"),
        tokenProvider = AuthTokenProvider { "access" },
        logger = NoOpLogger,
      )
    return SubscriptionSyncService(
      apiClient = apiClient,
      authProvider = authProvider,
      favoritesRepository = favorites,
      savedPlaceAlertsRepository = FakeSavedPlaceAlertsRepository(),
      settingsRepository = FakeSettingsRepository(),
      deviceTokenProvider = deviceTokenProvider,
      scope = scope,
    )
  }

  private class FakeSubscriptionAuthProvider(
    initial: AuthState,
    accessToken: String = "access",
  ) : AuthProvider {
    val state = MutableStateFlow(initial)
    var accessTokenValue: String = accessToken
    override val credentialsState = state

    override suspend fun login(): Boolean = true

    override suspend fun logout() = Unit

    override suspend fun accessToken(): String? = accessTokenValue
  }

  private class FakeDeviceTokenProvider(
    var token: String?,
  ) : DeviceTokenProvider {
    override val platform: String = "android"
    override val appId: String = "com.example"
    override var locale: String = "es"
    override val pushEnvironment: String = "production"
    override var identifierIsFid: Boolean = false
    var widgetToken: String? = null

    override suspend fun currentToken(): String? = token

    override suspend fun widgetPushToken(): String? = widgetToken
  }
}
