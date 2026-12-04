package com.illustar0.teishucan.data

import com.illustar0.teishucan.domain.AppPreferences
import com.illustar0.teishucan.domain.AppRelease
import com.illustar0.teishucan.domain.GithubUpdateChannel
import com.illustar0.teishucan.domain.UpdateAsset
import com.illustar0.teishucan.domain.UpdateManifest
import com.illustar0.teishucan.domain.UpdateManifestUrl
import com.illustar0.teishucan.platform.UpdateDelivery
import com.illustar0.teishucan.platform.UpdateInstallResult
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.respondError
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.fail
import kotlin.time.Clock
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid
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
import okio.ByteString.Companion.toByteString
import okio.FileSystem
import okio.IOException
import okio.Path
import okio.Path.Companion.toPath
import okio.buffer
import okio.fakefilesystem.FakeFileSystem
import okio.use

@OptIn(ExperimentalUuidApi::class)
class AppUpdateRepositoryTest {
    private class MutableClock(var now: Instant) : Clock {
        override fun now(): Instant = now
    }

    private fun FileSystem.writeUtf8(path: Path, text: String) {
        path.parent?.let(::createDirectories)
        sink(path).buffer().use { it.writeUtf8(text) }
    }

    private class FakeApkDelivery : UpdateDelivery.SelfInstall {
        override val packageSuffixes = listOf("arm64-v8a.apk", "armeabi-v7a.apk", "universal.apk")

        override fun verify(file: Path) = Unit

        override fun install(file: Path) = UpdateInstallResult.InstallerOpened
    }

    private fun FileSystem.readBytes(path: Path): ByteArray = source(path).buffer().use { it.readByteArray() }

    private fun createRepository(
        engine: MockEngine,
        fileSystem: FileSystem = FakeFileSystem(),
        preferences: AppPreferences = AppPreferences(),
        preferencesFlow: Flow<AppPreferences> = MutableStateFlow(preferences),
        installedVersion: () -> String = { "0.1.0" },
        installedVersionCode: () -> Int = { 1000 },
        delivery: UpdateDelivery = FakeApkDelivery(),
        clock: Clock = MutableClock(Instant.parse("2026-12-02T00:00:00Z")),
        updatesDir: Path = "/cache/updates".toPath(),
        scope: CoroutineScope,
    ): AppUpdateRepository {
        val cacheStore = JsonDataStore(
            path = "/datastore/cache_${Uuid.random()}.json".toPath(),
            serializer = JsonSerializer(UpdateCheckCache(), UpdateCheckCache.serializer()),
            scope = scope,
            fileSystem = fileSystem,
        )
        return AppUpdateRepository(
            httpClient = HttpClient(engine),
            preferencesFlow = preferencesFlow,
            cacheStore = cacheStore,
            updatesDir = updatesDir,
            fileSystem = fileSystem,
            delivery = delivery,
            installedVersion = installedVersion,
            installedVersionCode = installedVersionCode,
            clock = clock,
            scope = scope,
            ioDispatcher = Dispatchers.Default,
        )
    }

    @Test
    fun checkForUpdate_newerManifestViaProxy_selectsPreferredPackage() = runTest {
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
        assertEquals("0.2.0", release.version)
        assertEquals("v0.2.0", release.displayTag)
        assertEquals("TeishuCan-0.2.0-arm64-v8a.apk", release.asset?.name)
        assertTrue(repo.isUpdateAvailable.first { it })
    }

    @Test
    fun checkForUpdate_releasePageDelivery_offersReleaseWithoutPackage() = runTest {
        val manifest = UpdateManifest(
            version = "0.2.0",
            versionCode = 1042,
            tag = "v0.2.0",
            assets = listOf(
                UpdateAsset(
                    abi = "universal",
                    name = "TeishuCan-0.2.0-universal.apk",
                    url = "https://example.com/TeishuCan-0.2.0-universal.apk",
                ),
            ),
        )
        val engine = MockEngine {
            respond(
                content = Json.encodeToString(manifest),
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, "application/json"),
            )
        }
        val repo = createRepository(engine = engine, delivery = UpdateDelivery.ReleasePage, scope = backgroundScope)

        val release = repo.checkForUpdate()

        assertFalse(repo.isSelfInstallSupported)
        assertEquals("0.2.0", release?.version)
        assertNull(release?.asset)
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
        val fs = FakeFileSystem()
        var requestCount = 0
        val packageName = "TeishuCan-0.2.0-arm64-v8a.apk"
        val manifest = UpdateManifest(
            version = "0.2.0",
            versionCode = 1042,
            tag = "v0.2.0",
            assets = listOf(
                UpdateAsset(
                    abi = "arm64-v8a",
                    name = packageName,
                    url = "https://github.com/Illustar0/TeishuCan/releases/download/v0.2.0/$packageName",
                ),
            ),
        )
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
        val updatesDir = "/cache/updates".toPath()
        fs.writeUtf8(updatesDir / packageName, "installed-apk")
        fs.writeUtf8(updatesDir / "$packageName.part", "stale-part")

        val repo = createRepository(
            engine = engine,
            fileSystem = fs,
            installedVersion = { installed },
            clock = clock,
            updatesDir = updatesDir,
            scope = backgroundScope,
        )

        repo.checkIfStale()
        assertEquals(1, requestCount)
        assertTrue(repo.isUpdateAvailable.first { it })
        assertFalse(fs.exists(updatesDir / "$packageName.part"))
        assertTrue(fs.exists(updatesDir / packageName))

        clock.now += 2.hours
        repo.checkIfStale()
        assertEquals(1, requestCount)

        installed = "0.2.0"
        repo.checkIfStale()
        assertEquals(1, requestCount)
        assertNull(repo.availableRelease.first { it == null })
        assertFalse(fs.exists(updatesDir / packageName))

        clock.now += 25.hours
        repo.checkIfStale()
        assertEquals(2, requestCount)
    }

    @Test
    fun checkIfStale_autoCheckDisabled_skipsNetworkButCleansUpgradedCacheAndAllowsManualCheck() = runTest {
        val fs = FakeFileSystem()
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
        val updatesDir = "/cache/updates".toPath()
        fs.createDirectories(updatesDir)
        val repo = createRepository(
            engine = engine,
            fileSystem = fs,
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
        fs.writeUtf8(updatesDir / "TeishuCan-0.2.0-arm64-v8a.apk", "installed-apk")

        installed = "0.2.0"
        clock.now += 25.hours
        repo.checkIfStale()
        assertEquals(1, requestCount)
        assertNull(repo.availableRelease.first { it == null })
        assertFalse(fs.exists(updatesDir / "TeishuCan-0.2.0-arm64-v8a.apk"))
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
    fun downloadPackage_validSha256_streamsAndReusesCachedFile() = runTest {
        val fs = FakeFileSystem()
        val payload = "fake-apk-binary-content".encodeToByteArray()
        val expectedSha = payload.toByteString().sha256().hex()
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
        val repo = createRepository(engine = engine, fileSystem = fs, scope = backgroundScope)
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

        val downloaded = repo.downloadPackage(release, GithubUpdateChannel.Official, "") { progress += it }
        val reused = repo.downloadPackage(release, GithubUpdateChannel.Official, "") {}

        assertEquals(1, requestCount)
        assertEquals(downloaded, reused)
        assertEquals(true, fs.metadataOrNull(downloaded)?.isRegularFile)
        assertEquals(payload.toList(), fs.readBytes(downloaded).toList())
        assertEquals(1f, progress.last())
    }

    @Test
    fun downloadPackage_checksumMismatch_deletesPartialFileAndThrows() = runTest {
        val fs = FakeFileSystem()
        val updatesDir = "/cache/updates".toPath()
        val payload = "tampered-apk".encodeToByteArray()
        val engine = MockEngine {
            respond(
                content = payload,
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentLength, payload.size.toString()),
            )
        }
        val repo = createRepository(engine = engine, fileSystem = fs, updatesDir = updatesDir, scope = backgroundScope)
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
            repo.downloadPackage(release, GithubUpdateChannel.Official, "") {}
            fail("Expected UpdateChecksumMismatchException")
        } catch (_: UpdateChecksumMismatchException) {
            val remaining = fs.listOrNull(updatesDir).orEmpty()
            assertTrue(remaining.isEmpty())
        }
    }

    @Test
    fun downloadPackage_blankSha256_rejectsUnverifiedPayload() = runTest {
        val fs = FakeFileSystem()
        val updatesDir = "/cache/updates".toPath()
        val payload = "unverified-apk".encodeToByteArray()
        val engine = MockEngine {
            respond(
                content = payload,
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentLength, payload.size.toString()),
            )
        }
        val repo = createRepository(engine = engine, fileSystem = fs, updatesDir = updatesDir, scope = backgroundScope)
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
            repo.downloadPackage(release, GithubUpdateChannel.Official, "") {}
            fail("Expected UpdateChecksumMismatchException")
        } catch (_: UpdateChecksumMismatchException) {
            val remaining = fs.listOrNull(updatesDir).orEmpty()
            assertTrue(remaining.isEmpty())
        }
    }
}
