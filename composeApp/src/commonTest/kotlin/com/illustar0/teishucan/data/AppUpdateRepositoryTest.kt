package com.illustar0.teishucan.data

import com.illustar0.teishucan.domain.AppPreferences
import com.illustar0.teishucan.domain.AppRelease
import com.illustar0.teishucan.domain.GithubUpdateChannel
import com.illustar0.teishucan.domain.UpdateAsset
import com.illustar0.teishucan.domain.UpdateDownload
import com.illustar0.teishucan.domain.UpdateOffer
import com.illustar0.teishucan.platform.UpdateDelivery
import com.illustar0.teishucan.platform.UpdateInstallResult
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.respondError
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.fail
import kotlin.time.Clock
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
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
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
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

    /** 按 GitHub `releases/latest` 的返回格式构造 [version] 正式版，[packageNames] 里的文件都带 [sha256] 校验值和 [size]。 */
    private fun githubReleaseJson(
        version: String,
        vararg packageNames: String,
        sha256: String = "a".repeat(64),
        size: Int = 100,
    ): String = buildJsonObject {
        val releaseBase = "https://github.com/Illustar0/TeishuCan/releases"
        put("tag_name", "v$version")
        put("html_url", "$releaseBase/tag/v$version")
        put("body", "## Changes\n- Update check")
        putJsonArray("assets") {
            packageNames.forEach { name ->
                addJsonObject {
                    put("name", name)
                    put("browser_download_url", "$releaseBase/download/v$version/$name")
                    put("size", size)
                    put("digest", "sha256:$sha256")
                }
            }
        }
    }.toString()

    /** 等到 [AppUpdateRepository.state] 里的新版本满足 [predicate]，返回此时的新版本。 */
    private suspend fun AppUpdateRepository.awaitOffer(predicate: (UpdateOffer?) -> Boolean): UpdateOffer? =
        state.first { predicate(it.offer) }.offer

    private fun MockRequestHandleScope.respondJson(json: String): HttpResponseData = respond(
        content = json,
        status = HttpStatusCode.OK,
        headers = headersOf(HttpHeaders.ContentType, "application/json"),
    )

    private fun createRepository(
        engine: MockEngine,
        fileSystem: FileSystem = FakeFileSystem(),
        preferences: AppPreferences = AppPreferences(),
        preferencesFlow: Flow<AppPreferences> = MutableStateFlow(preferences),
        installedVersion: () -> String = { "0.1.0" },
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
        val httpClient = HttpClient(engine)
        return AppUpdateRepository(
            httpClient = httpClient,
            releaseSource = GithubReleaseSource(httpClient, clock),
            preferencesFlow = preferencesFlow,
            cacheStore = cacheStore,
            updatesDir = updatesDir,
            fileSystem = fileSystem,
            delivery = delivery,
            installedVersion = installedVersion,
            clock = clock,
            scope = scope,
            ioDispatcher = Dispatchers.Default,
        )
    }

    @Test
    fun checkForUpdate_proxyChannel_queriesGithubApiDirectlyAndSelectsPreferredPackage() = runTest {
        var requestedUrl = ""
        val engine = MockEngine { request ->
            requestedUrl = request.url.toString()
            respondJson(githubReleaseJson("0.2.0", "TeishuCan-0.2.0-universal.apk", "TeishuCan-0.2.0-arm64-v8a.apk"))
        }
        val repo = createRepository(
            engine = engine,
            preferences = AppPreferences(githubUpdateChannel = GithubUpdateChannel.Proxy7ed),
            installedVersion = { "0.1.0" },
            scope = backgroundScope,
        )

        val release = repo.checkForUpdate()

        assertEquals(LatestReleaseApiUrl, requestedUrl)
        assertNotNull(release)
        assertEquals("0.2.0", release.version)
        assertEquals("v0.2.0", release.displayTag)
        assertEquals("TeishuCan-0.2.0-arm64-v8a.apk", release.asset?.name)
        assertEquals(release, repo.awaitOffer { it != null }?.release)
    }

    @Test
    fun checkForUpdate_releasePageDelivery_offersReleaseWithoutPackage() = runTest {
        val engine = MockEngine { respondJson(githubReleaseJson("0.2.0", "TeishuCan-0.2.0-universal.apk")) }
        val repo = createRepository(engine = engine, delivery = UpdateDelivery.ReleasePage, scope = backgroundScope)

        val release = repo.checkForUpdate()

        assertFalse(repo.isSelfInstallSupported)
        assertEquals("0.2.0", release?.version)
        assertNull(release?.asset)
    }

    @Test
    fun checkForUpdate_devBuildAheadOfRelease_returnsNull() = runTest {
        val engine = MockEngine { respondJson(githubReleaseJson("0.2.0")) }
        val repo = createRepository(
            engine = engine,
            installedVersion = { "0.3.0-dev.3+gabc1234" },
            scope = backgroundScope,
        )

        assertNull(repo.checkForUpdate())
        assertNull(repo.state.value.offer)
    }

    @Test
    fun checkForUpdate_httpError_preservesPreviouslyCachedRelease() = runTest {
        var shouldFail = false
        val engine = MockEngine {
            if (shouldFail) {
                respondError(HttpStatusCode.ServiceUnavailable)
            } else {
                respondJson(githubReleaseJson("0.2.0"))
            }
        }
        val repo = createRepository(engine = engine, scope = backgroundScope)

        assertNotNull(repo.checkForUpdate())
        assertEquals("0.2.0", repo.awaitOffer { it != null }?.release?.version)

        shouldFail = true
        try {
            repo.checkForUpdate()
            fail("Expected IOException")
        } catch (expected: IOException) {
            assertTrue(expected.message.orEmpty().contains("503"))
        }
        assertEquals("0.2.0", repo.state.value.offer?.release?.version)
    }

    @Test
    fun checkForUpdate_rateLimited_sendsNoRequestUntilRetryTime() = runTest {
        val clock = MutableClock(Instant.parse("2026-12-02T08:00:00Z"))
        val retryAt = clock.now + 30.minutes
        var requestCount = 0
        val engine = MockEngine {
            requestCount++
            if (requestCount == 1) {
                respondError(
                    HttpStatusCode.Forbidden,
                    headers = headersOf(
                        "x-ratelimit-remaining" to listOf("0"),
                        "x-ratelimit-reset" to listOf(retryAt.epochSeconds.toString()),
                    ),
                )
            } else {
                respondJson(githubReleaseJson("0.2.0"))
            }
        }
        val repo = createRepository(engine = engine, clock = clock, scope = backgroundScope)

        assertEquals(retryAt, assertFailsWith<UpdateRateLimitedException> { repo.checkForUpdate() }.retryAt)
        clock.now += 10.minutes
        assertFailsWith<UpdateRateLimitedException> { repo.checkForUpdate() }
        repo.checkIfStale()
        assertEquals(1, requestCount)

        clock.now = retryAt
        assertEquals("0.2.0", repo.checkForUpdate()?.version)
        assertEquals(2, requestCount)
    }

    @Test
    fun checkIfStale_throttlesWithinIntervalAndCleansInstalledApkAfterUpgrade() = runTest {
        val fs = FakeFileSystem()
        var requestCount = 0
        val packageName = "TeishuCan-0.2.0-arm64-v8a.apk"
        val engine = MockEngine {
            requestCount++
            respondJson(githubReleaseJson("0.2.0", packageName))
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
        assertEquals("0.2.0", repo.awaitOffer { it != null }?.release?.version)
        assertFalse(fs.exists(updatesDir / "$packageName.part"))
        assertTrue(fs.exists(updatesDir / packageName))

        clock.now += 2.hours
        repo.checkIfStale()
        assertEquals(1, requestCount)

        installed = "0.2.0"
        repo.checkIfStale()
        assertEquals(1, requestCount)
        assertNull(repo.awaitOffer { it == null })
        assertFalse(fs.exists(updatesDir / packageName))

        clock.now += 25.hours
        repo.checkIfStale()
        assertEquals(2, requestCount)
    }

    @Test
    fun checkIfStale_autoCheckDisabled_skipsNetworkButCleansUpgradedCacheAndAllowsManualCheck() = runTest {
        val fs = FakeFileSystem()
        var requestCount = 0
        val engine = MockEngine {
            requestCount++
            respondJson(githubReleaseJson("0.2.0"))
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
        assertNull(repo.state.value.offer)

        assertNotNull(repo.checkForUpdate())
        assertEquals(1, requestCount)
        assertEquals("0.2.0", repo.awaitOffer { it != null }?.release?.version)
        fs.writeUtf8(updatesDir / "TeishuCan-0.2.0-arm64-v8a.apk", "installed-apk")

        installed = "0.2.0"
        clock.now += 25.hours
        repo.checkIfStale()
        assertEquals(1, requestCount)
        assertNull(repo.awaitOffer { it == null })
        assertFalse(fs.exists(updatesDir / "TeishuCan-0.2.0-arm64-v8a.apk"))
    }

    @Test
    fun checkOnForeground_togglingAutoCheck_skipsWhenDisabledAndChecksWhenReEnabled() = runTest {
        var requestCount = 0
        var remoteVersion = "0.2.0"
        val engine = MockEngine {
            requestCount++
            respondJson(githubReleaseJson(remoteVersion))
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
        assertEquals("0.2.0", repo.awaitOffer { it != null }?.release?.version)
        assertEquals(1, requestCount)

        preferencesState.value = AppPreferences(isAutoUpdateCheckEnabled = false)
        isForeground.value = false
        installed = "0.2.0"
        remoteVersion = "0.3.0"
        clock.now += 25.hours
        isForeground.value = true

        assertNull(repo.awaitOffer { it == null })
        assertEquals(1, requestCount)

        preferencesState.value = AppPreferences(isAutoUpdateCheckEnabled = true)
        assertNotNull(repo.awaitOffer { it?.release?.version == "0.3.0" })
        assertEquals(2, requestCount)
    }

    @Test
    fun checkForUpdate_callerCancelledMidFlight_completesSharedRequestAndPersistsCache() = runTest {
        val gate = CompletableDeferred<Unit>()
        val started = CompletableDeferred<Unit>()
        var requestCount = 0
        val engine = MockEngine {
            requestCount++
            started.complete(Unit)
            gate.await()
            respondJson(githubReleaseJson("0.2.0"))
        }
        val repo = createRepository(engine = engine, scope = backgroundScope)

        val caller = launch { repo.checkForUpdate() }
        started.await()
        caller.cancelAndJoin()
        gate.complete(Unit)

        assertEquals("0.2.0", repo.awaitOffer { it != null }?.release?.version)
        assertEquals(1, requestCount)
    }

    @Test
    fun state_newerReleaseFound_dropsDownloadOfPreviousVersion() = runTest {
        val payload = "fake-apk-binary-content".encodeToByteArray()
        var remoteVersion = "0.2.0"
        val engine = MockEngine { request ->
            if (request.url.toString() == LatestReleaseApiUrl) {
                respondJson(
                    githubReleaseJson(
                        remoteVersion,
                        "TeishuCan-$remoteVersion-arm64-v8a.apk",
                        sha256 = payload.toByteString().sha256().hex(),
                        size = payload.size,
                    ),
                )
            } else {
                respond(
                    content = payload,
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentLength, payload.size.toString()),
                )
            }
        }
        val repo = createRepository(engine = engine, scope = backgroundScope)

        repo.checkForUpdate()
        repo.awaitOffer { it != null }
        repo.startDownload()
        val downloaded = repo.awaitOffer { it?.download is UpdateDownload.Ready }
        assertEquals("0.2.0", downloaded?.release?.version)

        remoteVersion = "0.3.0"
        repo.checkForUpdate()

        assertNull(repo.awaitOffer { it?.release?.version == "0.3.0" }?.download)
    }

    @Test
    fun downloadPackage_proxyChannelWithValidSha256_downloadsThroughProxyAndReusesCachedFile() = runTest {
        val fs = FakeFileSystem()
        val payload = "fake-apk-binary-content".encodeToByteArray()
        val expectedSha = payload.toByteString().sha256().hex()
        val packageUrl = "https://github.com/Illustar0/TeishuCan/releases/download/v0.2.0/TeishuCan-0.2.0-arm64-v8a.apk"
        var requestCount = 0
        var requestedUrl = ""
        val engine = MockEngine { request ->
            requestCount++
            requestedUrl = request.url.toString()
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
                name = "TeishuCan-0.2.0-arm64-v8a.apk",
                url = packageUrl,
                sha256 = expectedSha,
                size = payload.size.toLong(),
            ),
        )
        val progress = mutableListOf<Float?>()

        val downloaded = repo.downloadPackage(release, GithubUpdateChannel.Proxy7ed, "") { progress += it }
        val reused = repo.downloadPackage(release, GithubUpdateChannel.Proxy7ed, "") {}

        assertEquals("https://gh.sevencdn.com/$packageUrl", requestedUrl)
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
