package com.gcaguilar.biciradar.core.geo

import com.gcaguilar.biciradar.core.NoOpLogger
import com.gcaguilar.biciradar.core.StorageDirectoryProvider
import com.gcaguilar.biciradar.core.crypto.SecureKeyStore
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import okio.FileSystem
import okio.ForwardingFileSystem
import okio.Path
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class GeoAuthConcurrencyTest {
  private val baseUrl = InstallationIdentityRepository.BASE_URL
  private val testJson = Json { ignoreUnknownKeys = true }
  private val jsonHeaders = headersOf(HttpHeaders.ContentType, "application/json")

  @Test
  fun `failed atomic replacement preserves old file and retries rotated token`() =
    runTest {
      var fail = false
      lateinit var identity: Path
      val fs =
        object : ForwardingFileSystem(FileSystem.SYSTEM) {
          override fun atomicMove(
            source: Path,
            target: Path,
          ) {
            identity = target
            check(!fail)
            super.atomicMove(source, target)
          }
        }
      val client =
        httpClient(
          MockEngine {
            respond("""{"installId":"install-1","refreshToken":"old"}""", headers = jsonHeaders)
          },
        )
      val repository = identityRepository(client, fs)
      try {
        val original = repository.getOrRegister().first
        fail = true
        assertFailsWith<IllegalStateException> { repository.updateRefreshToken("new") }
        assertEquals(original, testJson.decodeFromString<InstallationIdentity>(fs.read(identity) { readUtf8() }))
        fail = false
        val rotated = repository.getOrRegister().first
        assertEquals("new", rotated.refreshToken)
        assertEquals(rotated, testJson.decodeFromString<InstallationIdentity>(fs.read(identity) { readUtf8() }))
      } finally {
        repository.clear()
      }
    }

  @Test
  fun `concurrent getOrRegister performs a single registration`() =
    runTest {
      val registerEntered = CompletableDeferred<Unit>()
      val releaseRegister = CompletableDeferred<Unit>()
      var registerCalls = 0
      val httpClient =
        httpClient(
          MockEngine { request ->
            when (request.url.toString()) {
              "$baseUrl/install/register" -> {
                registerCalls++
                registerEntered.complete(Unit)
                if (registerCalls == 1) releaseRegister.await()
                respond(
                  content = """{"installId":"install-1","refreshToken":"refresh-1"}""",
                  status = HttpStatusCode.OK,
                  headers = jsonHeaders,
                )
              }

              else -> {
                error("Unexpected URL ${request.url}")
              }
            }
          },
        )
      val repository = identityRepository(httpClient)

      try {
        val first = async(start = CoroutineStart.UNDISPATCHED) { repository.getOrRegister() }
        registerEntered.await()
        val second = async(start = CoroutineStart.UNDISPATCHED) { repository.getOrRegister() }
        releaseRegister.complete(Unit)

        val results = listOf(first, second).awaitAll()
        assertEquals(1, registerCalls)
        assertEquals(listOf("install-1", "install-1"), results.map { it.first.installationId })
        assertEquals(listOf("refresh-1", "refresh-1"), results.map { it.first.refreshToken })
        assertEquals(results[0].second.publicKeyDerBase64, results[1].second.publicKeyDerBase64)
      } finally {
        repository.clear()
      }
    }

  @Test
  fun `concurrent forceRefresh with the same failed token rotates once`() =
    runTest {
      val forcedRefreshEntered = CompletableDeferred<Unit>()
      val releaseForcedRefresh = CompletableDeferred<Unit>()
      var refreshCalls = 0
      val httpClient =
        httpClient(
          MockEngine { request ->
            when (request.url.toString()) {
              "$baseUrl/install/register" -> {
                respond(
                  content = """{"installId":"install-1","refreshToken":"refresh-1"}""",
                  status = HttpStatusCode.OK,
                  headers = jsonHeaders,
                )
              }

              "$baseUrl/token/refresh" -> {
                refreshCalls++
                when (refreshCalls) {
                  1 -> {
                    respond(
                      content = """{"accessToken":"token-1","refreshToken":"refresh-2","expiresIn":3600}""",
                      status = HttpStatusCode.OK,
                      headers = jsonHeaders,
                    )
                  }

                  else -> {
                    forcedRefreshEntered.complete(Unit)
                    if (refreshCalls == 2) releaseForcedRefresh.await()
                    respond(
                      content = """{"accessToken":"token-2","refreshToken":"refresh-3","expiresIn":3600}""",
                      status = HttpStatusCode.OK,
                      headers = jsonHeaders,
                    )
                  }
                }
              }

              else -> {
                error("Unexpected URL ${request.url}")
              }
            }
          },
        )
      val identityRepository = identityRepository(httpClient)
      val tokenManager = TokenManager(httpClient, testJson, identityRepository)

      try {
        assertEquals("token-1", tokenManager.getValidToken().token)

        val first = async(start = CoroutineStart.UNDISPATCHED) { tokenManager.forceRefresh("token-1") }
        forcedRefreshEntered.await()
        val second = async(start = CoroutineStart.UNDISPATCHED) { tokenManager.forceRefresh("token-1") }
        releaseForcedRefresh.complete(Unit)

        assertEquals("token-2", first.await().token)
        assertEquals("token-2", second.await().token)
        assertEquals(2, refreshCalls)
      } finally {
        identityRepository.clear()
      }
    }

  @Test
  fun `forceRefresh without failed token still rotates a valid token`() =
    runTest {
      var refreshCalls = 0
      val httpClient =
        httpClient(
          MockEngine { request ->
            when (request.url.toString()) {
              "$baseUrl/install/register" -> {
                respond(
                  content = """{"installId":"install-1","refreshToken":"refresh-1"}""",
                  status = HttpStatusCode.OK,
                  headers = jsonHeaders,
                )
              }

              "$baseUrl/token/refresh" -> {
                refreshCalls++
                respond(
                  content =
                    """{"accessToken":"token-$refreshCalls","refreshToken":"refresh-${refreshCalls + 1}",""" +
                      """"expiresIn":3600}""",
                  status = HttpStatusCode.OK,
                  headers = jsonHeaders,
                )
              }

              else -> {
                error("Unexpected URL ${request.url}")
              }
            }
          },
        )
      val identityRepository = identityRepository(httpClient)
      val tokenManager = TokenManager(httpClient, testJson, identityRepository)

      try {
        assertEquals("token-1", tokenManager.getValidToken().token)
        assertEquals("token-2", tokenManager.forceRefresh().token)
        assertEquals(2, refreshCalls)
      } finally {
        identityRepository.clear()
      }
    }

  @Test
  fun `forceRefresh with failed token returns newer token even if near expiry`() =
    runTest {
      var refreshCalls = 0
      val httpClient =
        httpClient(
          MockEngine { request ->
            when (request.url.toString()) {
              "$baseUrl/install/register" -> {
                respond(
                  content = """{"installId":"install-1","refreshToken":"refresh-1"}""",
                  status = HttpStatusCode.OK,
                  headers = jsonHeaders,
                )
              }

              "$baseUrl/token/refresh" -> {
                refreshCalls++
                val expiresIn = if (refreshCalls == 2) 0 else 3600
                respond(
                  content =
                    """{"accessToken":"token-$refreshCalls","refreshToken":"refresh-${refreshCalls + 1}",""" +
                      """"expiresIn":$expiresIn}""",
                  status = HttpStatusCode.OK,
                  headers = jsonHeaders,
                )
              }

              else -> {
                error("Unexpected URL ${request.url}")
              }
            }
          },
        )
      val identityRepository = identityRepository(httpClient)
      val tokenManager = TokenManager(httpClient, testJson, identityRepository)

      try {
        assertEquals("token-1", tokenManager.getValidToken().token)
        assertEquals("token-2", tokenManager.forceRefresh("token-1").token)
        assertEquals("token-2", tokenManager.forceRefresh("token-1").token)
        assertEquals(2, refreshCalls)
      } finally {
        identityRepository.clear()
      }
    }

  @Test
  fun `unauthorized refresh clears cached token and identity`() =
    runTest {
      var registerCalls = 0
      var refreshCalls = 0
      val httpClient =
        httpClient(
          MockEngine { request ->
            when (request.url.toString()) {
              "$baseUrl/install/register" -> {
                registerCalls++
                respond(
                  content = """{"installId":"install-$registerCalls","refreshToken":"refresh-$registerCalls"}""",
                  status = HttpStatusCode.OK,
                  headers = jsonHeaders,
                )
              }

              "$baseUrl/token/refresh" -> {
                refreshCalls++
                when (refreshCalls) {
                  1 -> {
                    respond(
                      content = """{"accessToken":"token-1","refreshToken":"refresh-2","expiresIn":3600}""",
                      status = HttpStatusCode.OK,
                      headers = jsonHeaders,
                    )
                  }

                  2 -> {
                    respond(content = "", status = HttpStatusCode.Unauthorized)
                  }

                  else -> {
                    respond(
                      content = """{"accessToken":"token-2","refreshToken":"refresh-3","expiresIn":3600}""",
                      status = HttpStatusCode.OK,
                      headers = jsonHeaders,
                    )
                  }
                }
              }

              else -> {
                error("Unexpected URL ${request.url}")
              }
            }
          },
        )
      val identityRepository = identityRepository(httpClient)
      val tokenManager = TokenManager(httpClient, testJson, identityRepository)

      try {
        assertEquals("token-1", tokenManager.getValidToken().token)
        assertFailsWith<GeoError.Unauthorized> { tokenManager.forceRefresh() }
        assertEquals("token-2", tokenManager.getValidToken().token)
        assertEquals(2, registerCalls)
        assertEquals(3, refreshCalls)
      } finally {
        identityRepository.clear()
      }
    }

  @Test
  fun `concurrent 401 responses share a single token refresh`() =
    runTest {
      val bothWithOldToken = CompletableDeferred<Unit>()
      var oldTokenSearches = 0
      var newTokenSearches = 0
      var refreshCalls = 0
      val httpClient =
        httpClient(
          MockEngine { request ->
            when (request.url.toString()) {
              "$baseUrl/install/register" -> {
                respond(
                  content = """{"installId":"install-1","refreshToken":"refresh-1"}""",
                  status = HttpStatusCode.OK,
                  headers = jsonHeaders,
                )
              }

              "$baseUrl/token/refresh" -> {
                refreshCalls++
                respond(
                  content =
                    """{"accessToken":"token-$refreshCalls","refreshToken":"refresh-${refreshCalls + 1}",""" +
                      """"expiresIn":3600}""",
                  status = HttpStatusCode.OK,
                  headers = jsonHeaders,
                )
              }

              "$baseUrl/geo/search" -> {
                when (request.headers[HttpHeaders.Authorization]) {
                  "Bearer token-1" -> {
                    oldTokenSearches++
                    if (oldTokenSearches == 2) bothWithOldToken.complete(Unit)
                    if (oldTokenSearches == 1) bothWithOldToken.await()
                    respond(content = "", status = HttpStatusCode.Unauthorized)
                  }

                  "Bearer token-2" -> {
                    newTokenSearches++
                    respond(
                      content =
                        """{"results":[{"id":"r1","name":"Plaza","address":"Centro","lat":41.65,"lon":-0.88}]}""",
                      status = HttpStatusCode.OK,
                      headers = jsonHeaders,
                    )
                  }

                  else -> {
                    error("Unexpected authorization ${request.headers[HttpHeaders.Authorization]}")
                  }
                }
              }

              else -> {
                error("Unexpected URL ${request.url}")
              }
            }
          },
        )
      val identityRepository = identityRepository(httpClient)
      val tokenManager = TokenManager(httpClient, testJson, identityRepository)
      val geoApi =
        GeoApiImpl(
          httpClient = httpClient,
          json = testJson,
          tokenManager = tokenManager,
          identityRepo = identityRepository,
          requestSigner = RequestSigner(identityRepository),
          logger = NoOpLogger,
        )

      try {
        val first = async(start = CoroutineStart.UNDISPATCHED) { geoApi.search("Plaza") }
        val second = async(start = CoroutineStart.UNDISPATCHED) { geoApi.search("Plaza") }

        assertEquals("r1", first.await().single().id)
        assertEquals("r1", second.await().single().id)
        assertEquals(2, refreshCalls)
        assertEquals(2, oldTokenSearches)
        assertEquals(2, newTokenSearches)
      } finally {
        identityRepository.clear()
      }
    }

  private fun httpClient(engine: MockEngine): HttpClient =
    HttpClient(engine) {
      install(ContentNegotiation) { json(testJson) }
    }

  private fun identityRepository(
    httpClient: HttpClient,
    fileSystem: FileSystem = FileSystem.SYSTEM,
  ): InstallationIdentityRepository {
    val storage =
      object : StorageDirectoryProvider {
        override val rootPath = "${FileSystem.SYSTEM_TEMPORARY_DIRECTORY}/biciradar-geo-${Random.nextInt()}"
      }
    return InstallationIdentityRepository(
      httpClient = httpClient,
      json = testJson,
      fileSystem = fileSystem,
      storageDirectoryProvider = storage,
      secureKeyStore = SecureKeyStore(storage),
      appVersion = "1.0",
      osVersion = "test",
      platform = "jvm",
    )
  }
}
