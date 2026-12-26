package com.gcaguilar.biciradar.core.geo

import com.gcaguilar.biciradar.core.Logger
import com.gcaguilar.biciradar.core.StorageDirectoryProvider
import com.gcaguilar.biciradar.core.crypto.INSTALLATION_KEY_ALIAS
import com.gcaguilar.biciradar.core.crypto.SecureKeyStore
import com.gcaguilar.biciradar.core.logHttpFailure
import com.gcaguilar.biciradar.core.logNetworkFailure
import com.gcaguilar.biciradar.core.runCatchingCancellable
import dev.zacsweers.metro.Inject
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.expectSuccess
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okio.FileSystem
import okio.Path.Companion.toPath
import kotlin.io.encoding.Base64

/**
 * Manages the device's installation identity.
 *
 * On first call to [getOrRegister] it:
 *  1. Generates (or loads) an Ed25519 key pair via [SecureKeyStore].
 *  2. POSTs a proof of possession to `/api/install/register`.
 *  3. Persists the returned [InstallationIdentity] (including refreshToken) to disk.
 *
 * Subsequent calls return the cached identity instantly.
 * Call [updateRefreshToken] after each token refresh to persist the rotated token.
 */
@Inject
class InstallationIdentityRepository(
  private val httpClient: HttpClient,
  private val json: Json,
  private val fileSystem: FileSystem,
  private val storageDirectoryProvider: StorageDirectoryProvider,
  private val secureKeyStore: SecureKeyStore,
  private val appVersion: String,
  private val osVersion: String,
  private val platform: String,
  private val logger: Logger = com.gcaguilar.biciradar.core.NoOpLogger,
) {
  private val mutex = Mutex()
  private var pendingWrite = false

  @kotlin.concurrent.Volatile
  private var cached: Pair<InstallationIdentity, com.gcaguilar.biciradar.core.crypto.PlatformKeyPair>? = null

  /**
   * Returns the current [InstallationIdentity] and its associated key pair.
   * Registers with the server if no identity is persisted yet.
   *
   * @throws GeoError.Network on network issues
   * @throws GeoError.Server on non-2xx responses
   */
  suspend fun getOrRegister(): Pair<InstallationIdentity, com.gcaguilar.biciradar.core.crypto.PlatformKeyPair> =
    mutex.withLock {
      cached?.let {
        if (pendingWrite) {
          withContext(Dispatchers.Default) { saveToDisk(it.first) }
          pendingWrite = false
        }
        logger.debug("InstallRepo", "returning cached identity installationId=${it.first.installationId}")
        return@withLock it
      }

      // 1. Try loading from disk
      logger.debug("InstallRepo", "loading identity from disk...")
      val persisted = withContext(Dispatchers.Default) { loadFromDisk() }

      logger.debug("InstallRepo", "generating/loading key pair...")
      val keyPair =
        runCatchingCancellable {
          withContext(Dispatchers.Default) {
            secureKeyStore.getOrCreateKeyPair(INSTALLATION_KEY_ALIAS)
          }
        }.getOrElse { ex ->
          logger.error("InstallRepo", "KEY PAIR ERROR: ${ex::class.simpleName} — ${ex.message}", ex)
          throw GeoError.Unknown(ex)
        }
      logger.debug("InstallRepo", "key pair OK publicKey=${keyPair.publicKeyDerBase64.take(20)}...")

      if (persisted != null && persisted.publicKeyBase64 == keyPair.publicKeyDerBase64) {
        logger.debug("InstallRepo", "found persisted identity installationId=${persisted.installationId}")
        val result = persisted to keyPair
        cached = result
        return@withLock result
      }
      if (persisted != null) {
        logger.warn("InstallRepo", "persisted identity does not match the local key — registering again")
        withContext(Dispatchers.Default) { fileSystem.delete(identityPath()) }
      }

      // 2. Register with the server
      logger.info(
        "InstallRepo",
        "no persisted identity — registering with server platform=$platform appVersion=$appVersion osVersion=$osVersion",
      )
      val publicKeyBase64 = keyPair.publicKeyDerBase64
      val challenge = Base64.Default.encode(kotlin.random.Random.nextBytes(REGISTRATION_CHALLENGE_BYTES))
      val proofPayload = listOf(platform, appVersion, osVersion, publicKeyBase64, challenge).joinToString("\n")
      val response =
        try {
          httpClient.post("$BASE_URL/install/register") {
            expectSuccess = false
            contentType(ContentType.Application.Json)
            setBody(
              json.encodeToString(
                RegisterRequest(
                  platform = platform,
                  appVersion = appVersion,
                  osVersion = osVersion,
                  publicKey = publicKeyBase64,
                  challenge = challenge,
                  signature = keyPair.sign(proofPayload.encodeToByteArray()),
                ),
              ),
            )
          }
        } catch (cancelled: CancellationException) {
          throw cancelled
        } catch (ex: Throwable) {
          logger.logNetworkFailure(
            "InstallRepo",
            "NETWORK ERROR /install/register: ${ex::class.simpleName} — ${ex.message}",
            ex,
          )
          throw GeoError.Network(ex)
        }

      logger.debug("InstallRepo", "/install/register status=${response.status.value}")
      if (!response.status.isSuccess()) {
        val errorBody = response.safeBodyAsText()
        val error = GeoError.Server(response.status.value, errorBody ?: response.status.description)
        logger.logHttpFailure(
          "InstallRepo",
          "SERVER ERROR /install/register: ${response.status.value} ${response.status.description} body=$errorBody",
          response.status.value,
          error,
        )
        throw error
      }

      // 3. Parse, persist and cache. The server already issued this identity,
      // so cancellation must not drop it or leave disk and cache inconsistent.
      withContext(NonCancellable + Dispatchers.Default) {
        val registerResponse =
          runCatchingCancellable { response.body<RegisterResponse>() }
            .getOrElse { ex ->
              logger.error("InstallRepo", "PARSE ERROR /install/register: ${ex::class.simpleName} — ${ex.message}", ex)
              throw GeoError.Unknown(ex)
            }

        val identity =
          InstallationIdentity(
            installationId = registerResponse.installId,
            publicKeyBase64 = publicKeyBase64,
            refreshToken = registerResponse.refreshToken,
          )
        logger.info("InstallRepo", "registered installationId=${identity.installationId}")

        saveToDisk(identity)
        logger.debug("InstallRepo", "identity persisted to disk")
        val result = identity to keyPair
        cached = result
        result
      }
    }

  /**
   * Persists a rotated [refreshToken] returned by `/api/token/refresh`.
   * Must be called after each successful token refresh.
   */
  suspend fun updateRefreshToken(newRefreshToken: String) {
    withContext(NonCancellable) {
      mutex.withLock {
        val current = cached ?: return@withLock
        val updated = current.first.copy(refreshToken = newRefreshToken)
        withContext(Dispatchers.Default) {
          // The server already invalidated the previous token. Retry persistence
          // before using the rotated identity if the filesystem is unavailable.
          cached = updated to current.second
          pendingWrite = true
          saveToDisk(updated)
          pendingWrite = false
        }
        logger.debug("InstallRepo", "refreshToken rotated and persisted")
      }
    }
  }

  /** Clears the persisted identity (e.g., for re-registration after a device restore). */
  suspend fun clear() {
    withContext(NonCancellable) {
      mutex.withLock {
        logger.debug("InstallRepo", "clearing identity from cache and disk")
        withContext(Dispatchers.Default) {
          cached = null
          pendingWrite = false
          val path = identityPath()
          if (fileSystem.exists(path)) fileSystem.delete(path)
          secureKeyStore.deleteKeyPair(INSTALLATION_KEY_ALIAS)
        }
        logger.debug("InstallRepo", "identity cleared")
      }
    }
  }

  // ------------------------------------------------------------------
  // Disk I/O
  // ------------------------------------------------------------------

  private fun identityPath() = "${storageDirectoryProvider.rootPath}/installation_identity.json".toPath()

  private fun loadFromDisk(): InstallationIdentity? {
    val path = identityPath()
    if (!fileSystem.exists(path)) {
      logger.debug("InstallRepo", "no identity file at $path")
      return null
    }
    return runCatching {
      json.decodeFromString<InstallationIdentity>(fileSystem.read(path) { readUtf8() })
    }.getOrElse { ex ->
      logger.warn("InstallRepo", "PARSE ERROR loading identity from disk: ${ex::class.simpleName} — ${ex.message}", ex)
      null
    }
  }

  private fun saveToDisk(identity: InstallationIdentity) {
    val path = identityPath()
    val dir = path.parent ?: return
    fileSystem.createDirectories(dir)
    val temporary = dir / "installation_identity.${kotlin.random.Random.nextLong()}.tmp"
    try {
      fileSystem.write(temporary) { writeUtf8(json.encodeToString(identity)) }
      fileSystem.atomicMove(temporary, path)
    } finally {
      fileSystem.delete(temporary)
    }
  }

  companion object {
    internal const val BASE_URL = "https://datosbizi.com/api"
    private const val REGISTRATION_CHALLENGE_BYTES = 32
  }
}

private suspend fun io.ktor.client.statement.HttpResponse.safeBodyAsText(): String? =
  runCatchingCancellable { bodyAsText().takeIf { it.isNotBlank() } }.getOrNull()
