package com.illustar0.teishucan.data

import com.illustar0.teishucan.domain.AppPreferences
import com.illustar0.teishucan.domain.AppRelease
import com.illustar0.teishucan.domain.GithubUpdateChannel
import com.illustar0.teishucan.domain.UpdateAsset
import com.illustar0.teishucan.domain.UpdateManifest
import com.illustar0.teishucan.domain.UpdateManifestUrl
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.respondError
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.Locale
import kotlin.time.Clock
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import okio.Path.Companion.toPath
import okio.fakefilesystem.FakeFileSystem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class AppUpdateRepositoryTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private class MutableClock(var now: Instant) : Clock {
        override fun now(): Instant = now
    }

    private fun createRepository(
        engine: MockEngine,
        preferences: AppPreferences = AppPreferences(),
        preferencesFlow: Flow<AppPreferences> = MutableStateFlow(preferences),
        installedVersion: () -> String = { "0.1.0" },
        installedVersionCode: () -> Int = { 1000 },
        supportedAbis: List<String> = listOf("arm64-v8a", "armeabi-v7a"),
        clock: Clock = MutableClock(Instant.parse("2026-12-02T00:00:00Z")),
        updatesDir: File = temporaryFolder.root.resolve("updates"),
        scope: CoroutineScope,
    ): AppUpdateRepository {
        val cacheStore = JsonDataStore(
            path = "/cache_${System.nanoTime()}.json".toPath(),
            serializer = JsonSerializer(UpdateCheckCache(), UpdateCheckCache.serializer()),
            scope = scope,
            fileSystem = FakeFileSystem(),
        )
        return AppUpdateRepository(
            httpClient = HttpClient(engine),
            preferencesFlow = preferencesFlow,
            cacheStore = cacheStore,
            updatesDir = updatesDir,
            supportedAbis = { supportedAbis },
            installedVersion = installedVersion,
            installedVersionCode = installedVersionCode,
            clock = clock,
            scope = scope,
            ioDispatcher = Dispatchers.IO,
        )
    }

    @Test
    fun checkForUpdate_newerManifestViaProxy_selectsMatchingAbiAsset() = runTest {
        var requestedUrl = ""
        val downloadBase = "https://github.com/Illustar0/TeishuCan/releases/download/v0.2.0"
        val manifest = UpdateManifest(
            version = "0.2.0",
            versionCode = 1042,
            tag = "v0.2.0",
            releaseUrl = "https://github.com/Illustar0/TeishuCan/releases/tag/v0.2.0",
            notes = "## Changes\n- Update check",
            assets = listOf(
                UpdateAsset(
                    abi = "universal",
                    name = "TeishuCan-0.2.0-universal.apk",
                    url = "$downloadBase/TeishuCan-0.2.0-universal.apk",
                    sha256 = "abc",
                    size = 100L,
                ),
                UpdateAsset(
                    abi = "arm64-v8a",
                    name = "TeishuCan-0.2.0-arm64-v8a.apk",
                    url = "$downloadBase/TeishuCan-0.2.0-arm64-v8a.apk",
                    sha256 = "def",
                    size = 80L,
                ),
            ),
        )
        val engine = MockEngine { request ->
            requestedUrl = request.url.toString()
            respond(
                content = Json.encodeToString(manifest),
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, "application/json"),
            )
        }
        val repo = createRepository(
            engine = engine,
            preferences = AppPreferences(githubUpdateChannel = GithubUpdateChannel.Proxy7ed),
            installedVersion = { "0.1.0" },
            scope = backgroundScope,
        )

        val release = repo.checkForUpdate()

        assertEquals("https://gh.sevencdn.com/$UpdateManifestUrl", requestedUrl)
        assertNotNull(release)
        assertEquals("0.2.0", release?.version)
        assertEquals("v0.2.0", release?.displayTag)
        assertEquals("arm64-v8a", release?.asset?.abi)
        assertTrue(repo.isUpdateAvailable.first { it })
    }

    @Test
    fun checkForUpdate_devBuildAheadOfRelease_returnsNull() = runTest {
        val manifest = UpdateManifest(version = "0.2.0", versionCode = 1020, tag = "v0.2.0")
        val engine = MockEngine {
            respond(
                content = Json.encodeToString(manifest),
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, "application/json"),
            )
        }
        val repo = createRepository(
            engine = engine,
            installedVersion = { "0.3.0-dev.3+gabc1234" },
            scope = backgroundScope,
        )

        assertNull(repo.checkForUpdate())
        assertFalse(repo.isUpdateAvailable.value)
    }

    @Test
    fun checkForUpdate_httpError_preservesPreviouslyCachedRelease() = runTest {
        var shouldFail = false
        val manifest = UpdateManifest(version = "0.2.0", versionCode = 1042, tag = "v0.2.0")
        val engine = MockEngine {
            if (shouldFail) {
                respondError(HttpStatusCode.ServiceUnavailable)
            } else {
                respond(
                    content = Json.encodeToString(manifest),
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, "application/json"),
                )
            }
        }
        val repo = createRepository(engine = engine, scope = backgroundScope)

        assertNotNull(repo.checkForUpdate())
        assertTrue(repo.isUpdateAvailable.first { it })

        shouldFail = true
        try {
            repo.checkForUpdate()
            fail("Expected IOException")
        } catch (expected: IOException) {
            assertTrue(expected.message.orEmpty().contains("503"))
        }
        assertEquals("0.2.0", repo.availableRelease.value?.version)
    }

    @Test
    fun checkIfStale_throttlesWithinIntervalAndCleansInstalledApkAfterUpgrade() = runTest {
        var requestCount = 0
        val manifest = UpdateManifest(version = "0.2.0", versionCode = 1042, tag = "v0.2.0")
        val engine = MockEngine {
            requestCount++
            respond(
                content = Json.encodeToString(manifest),
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, "application/json"),
            )
        }
        val clock = MutableClock(Instant.parse("2026-12-02T08:00:00Z"))
        var installed = "0.1.0"
        val updatesDir = temporaryFolder.root.resolve("updates").apply {
            mkdirs()
            resolve("TeishuCan-0.2.0.apk").writeText("installed-apk")
            resolve("TeishuCan-0.2.0.apk.part").writeText("stale-part")
        }
        val repo = createRepository(
            engine = engine,
            installedVersion = { installed },
            clock = clock,
            updatesDir = updatesDir,
            scope = backgroundScope,
        )

        repo.checkIfStale()
        assertEquals(1, requestCount)
        assertTrue(repo.isUpdateAvailable.first { it })
        assertFalse(updatesDir.resolve("TeishuCan-0.2.0.apk.part").exists())
        assertTrue(updatesDir.resolve("TeishuCan-0.2.0.apk").exists())

        clock.now += 2.hours
        repo.checkIfStale()
        assertEquals(1, requestCount)

        installed = "0.2.0"
        repo.checkIfStale()
        assertEquals(1, requestCount)
        assertNull(repo.availableRelease.first { it == null })
        assertFalse(updatesDir.resolve("TeishuCan-0.2.0.apk").exists())

        clock.now += 25.hours
        repo.checkIfStale()
        assertEquals(2, requestCount)
    }

    @Test
    fun checkIfStale_autoCheckDisabled_skipsNetworkButCleansUpgradedCacheAndAllowsManualCheck() = runTest {
        var requestCount = 0
        val manifest = UpdateManifest(version = "0.2.0", versionCode = 1042, tag = "v0.2.0")
        val engine = MockEngine {
            requestCount++
            respond(
                content = Json.encodeToString(manifest),
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, "application/json"),
            )
        }
        val clock = MutableClock(Instant.parse("2026-12-02T08:00:00Z"))
        var installed = "0.1.0"
        val updatesDir = temporaryFolder.root.resolve("updates").apply { mkdirs() }
        val repo = createRepository(
            engine = engine,
            preferences = AppPreferences(isAutoUpdateCheckEnabled = false),
            installedVersion = { installed },
            clock = clock,
            updatesDir = updatesDir,
            scope = backgroundScope,
        )

        repo.checkIfStale()
        assertEquals(0, requestCount)
        assertFalse(repo.isUpdateAvailable.value)

        assertNotNull(repo.checkForUpdate())
        assertEquals(1, requestCount)
        assertTrue(repo.isUpdateAvailable.first { it })
        updatesDir.resolve("TeishuCan-0.2.0.apk").writeText("installed-apk")

        installed = "0.2.0"
        clock.now += 25.hours
        repo.checkIfStale()
        assertEquals(1, requestCount)
        assertNull(repo.availableRelease.first { it == null })
        assertFalse(updatesDir.resolve("TeishuCan-0.2.0.apk").exists())
    }

    @Test
    fun checkOnForeground_togglingAutoCheck_skipsWhenDisabledAndChecksWhenReEnabled() = runTest {
        var requestCount = 0
        var remoteVersion = "0.2.0"
        val engine = MockEngine {
            requestCount++
            val manifest = UpdateManifest(version = remoteVersion, versionCode = 1042, tag = "v$remoteVersion")
            respond(
                content = Json.encodeToString(manifest),
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, "application/json"),
            )
        }
        val clock = MutableClock(Instant.parse("2026-12-02T08:00:00Z"))
        var installed = "0.1.0"
        val preferencesState = MutableStateFlow(AppPreferences(isAutoUpdateCheckEnabled = true))
        val isForeground = MutableStateFlow(true)
        val repo = createRepository(
            engine = engine,
            preferencesFlow = preferencesState,
            installedVersion = { installed },
            clock = clock,
            scope = backgroundScope,
        )

        repo.checkOnForeground(isForeground)
        assertEquals("0.2.0", repo.availableRelease.first { it != null }?.version)
        assertEquals(1, requestCount)

        preferencesState.value = AppPreferences(isAutoUpdateCheckEnabled = false)
        isForeground.value = false
        installed = "0.2.0"
        remoteVersion = "0.3.0"
        clock.now += 25.hours
        isForeground.value = true

        assertNull(repo.availableRelease.first { it == null })
        assertEquals(1, requestCount)

        preferencesState.value = AppPreferences(isAutoUpdateCheckEnabled = true)
        assertEquals("0.3.0", repo.availableRelease.first { it?.version == "0.3.0" }?.version)
        assertEquals(2, requestCount)
    }

    @Test
    fun checkForUpdate_callerCancelledMidFlight_completesSharedRequestAndPersistsCache() = runTest {
        val gate = CompletableDeferred<Unit>()
        val started = CompletableDeferred<Unit>()
        var requestCount = 0
        val manifest = UpdateManifest(version = "0.2.0", versionCode = 1042, tag = "v0.2.0")
        val engine = MockEngine {
            requestCount++
            started.complete(Unit)
            gate.await()
            respond(
                content = Json.encodeToString(manifest),
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, "application/json"),
            )
        }
        val repo = createRepository(engine = engine, scope = backgroundScope)

        val caller = launch { repo.checkForUpdate() }
        started.await()
        caller.cancelAndJoin()
        gate.complete(Unit)

        assertEquals("0.2.0", repo.availableRelease.first { it != null }?.version)
        assertEquals(1, requestCount)
    }

    @Test
    fun downloadApk_validSha256_streamsAndReusesCachedFile() = runTest {
        val payload = "fake-apk-binary-content".encodeToByteArray()
        val expectedSha = sha256Hex(payload)
        var requestCount = 0
        val engine = MockEngine {
            requestCount++
            respond(
                content = payload,
                status = HttpStatusCode.OK,
                headers = headersOf(
                    HttpHeaders.ContentType to listOf("application/octet-stream"),
                    HttpHeaders.ContentLength to listOf(payload.size.toString()),
                ),
            )
        }
        val repo = createRepository(engine = engine, scope = backgroundScope)
        val release = AppRelease(
            version = "0.2.0",
            tag = "v0.2.0",
            notes = "",
            releaseUrl = "",
            asset = UpdateAsset(
                abi = "arm64-v8a",
                name = "TeishuCan-0.2.0-arm64-v8a.apk",
                url = "https://github.com/Illustar0/TeishuCan/releases/download/v0.2.0/TeishuCan-0.2.0-arm64-v8a.apk",
                sha256 = expectedSha,
                size = payload.size.toLong(),
            ),
        )
        val progress = mutableListOf<Float?>()

        val downloaded = repo.downloadApk(release, GithubUpdateChannel.Official, "") { progress += it }
        val reused = repo.downloadApk(release, GithubUpdateChannel.Official, "") {}

        assertEquals(1, requestCount)
        assertEquals(downloaded, reused)
        assertTrue(downloaded.isFile)
        assertEquals(payload.toList(), downloaded.readBytes().toList())
        assertEquals(1f, progress.last())
    }

    @Test
    fun downloadApk_checksumMismatch_deletesPartialFileAndThrows() = runTest {
        val payload = "tampered-apk".encodeToByteArray()
        val engine = MockEngine {
            respond(
                content = payload,
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentLength, payload.size.toString()),
            )
        }
        val repo = createRepository(engine = engine, scope = backgroundScope)
        val release = AppRelease(
            version = "0.2.0",
            tag = "v0.2.0",
            notes = "",
            releaseUrl = "",
            asset = UpdateAsset(
                abi = "arm64-v8a",
                name = "TeishuCan-0.2.0-arm64-v8a.apk",
                url = "https://github.com/Illustar0/TeishuCan/releases/download/v0.2.0/TeishuCan-0.2.0-arm64-v8a.apk",
                sha256 = "0000000000000000000000000000000000000000000000000000000000000000",
                size = payload.size.toLong(),
            ),
        )

        try {
            repo.downloadApk(release, GithubUpdateChannel.Official, "") {}
            fail("Expected UpdateChecksumMismatchException")
        } catch (_: UpdateChecksumMismatchException) {
            val remaining = temporaryFolder.root.resolve("updates").listFiles().orEmpty()
            assertTrue(remaining.isEmpty())
        }
    }

    @Test
    fun downloadApk_blankSha256_rejectsUnverifiedPayload() = runTest {
        val payload = "unverified-apk".encodeToByteArray()
        val engine = MockEngine {
            respond(
                content = payload,
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentLength, payload.size.toString()),
            )
        }
        val repo = createRepository(engine = engine, scope = backgroundScope)
        val release = AppRelease(
            version = "0.2.0",
            tag = "v0.2.0",
            notes = "",
            releaseUrl = "",
            asset = UpdateAsset(
                abi = "arm64-v8a",
                name = "TeishuCan-0.2.0-arm64-v8a.apk",
                url = "https://github.com/Illustar0/TeishuCan/releases/download/v0.2.0/TeishuCan-0.2.0-arm64-v8a.apk",
                sha256 = "",
                size = payload.size.toLong(),
            ),
        )

        try {
            repo.downloadApk(release, GithubUpdateChannel.Official, "") {}
            fail("Expected UpdateChecksumMismatchException")
        } catch (_: UpdateChecksumMismatchException) {
            val remaining = temporaryFolder.root.resolve("updates").listFiles().orEmpty()
            assertTrue(remaining.isEmpty())
        }
    }

    private fun sha256Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(Locale.ROOT, it) }
}
