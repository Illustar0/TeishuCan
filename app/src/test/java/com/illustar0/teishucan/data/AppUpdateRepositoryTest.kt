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
import java.io.IOException
import java.security.MessageDigest
import java.time.LocalDate
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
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

    private fun createRepository(
        engine: MockEngine,
        preferences: AppPreferences = AppPreferences(),
        installedVersion: String = "0.1.0",
        supportedAbis: List<String> = listOf("arm64-v8a", "armeabi-v7a"),
        scope: CoroutineScope,
    ): AppUpdateRepository {
        val cacheStore = JsonDataStore(
            file = temporaryFolder.root.resolve("cache_${System.nanoTime()}.json"),
            serializer = JsonSerializer(UpdateCheckCache(), UpdateCheckCache.serializer()),
            scope = scope,
        )
        return AppUpdateRepository(
            httpClient = HttpClient(engine),
            preferencesFlow = MutableStateFlow(preferences),
            cacheStore = cacheStore,
            updatesDir = temporaryFolder.root.resolve("updates"),
            supportedAbis = { supportedAbis },
            installedVersion = { installedVersion },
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
            installedVersion = "0.1.0",
            scope = backgroundScope,
        )

        val release = repo.checkForUpdate()

        assertEquals("https://gh.sevencdn.com/$UpdateManifestUrl", requestedUrl)
        assertNotNull(release)
        assertEquals("0.2.0", release?.version)
        assertEquals("v0.2.0", release?.displayTag)
        assertEquals("arm64-v8a", release?.asset?.abi)
    }

    @Test
    fun checkForUpdate_devBuildAheadOfRelease_returnsNull() = runTest {
        val manifest = UpdateManifest(version = "0.2.0", tag = "v0.2.0")
        val engine = MockEngine {
            respond(
                content = Json.encodeToString(manifest),
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, "application/json"),
            )
        }
        val repo = createRepository(
            engine = engine,
            installedVersion = "0.3.0-dev.3+gabc1234",
            scope = backgroundScope,
        )

        assertNull(repo.checkForUpdate())
    }

    @Test
    fun checkForUpdate_httpError_throwsIoException() = runTest {
        val engine = MockEngine { respondError(HttpStatusCode.ServiceUnavailable) }
        val repo = createRepository(engine = engine, scope = backgroundScope)

        try {
            repo.checkForUpdate()
            fail("Expected IOException")
        } catch (expected: IOException) {
            assertTrue(expected.message.orEmpty().contains("503"))
        }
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

    @Test
    fun automaticCheckCache_claimsOncePerDayAndInvalidatesOnVersionChange() = runTest {
        val engine = MockEngine { respondError(HttpStatusCode.NotFound) }
        val cacheFile = temporaryFolder.root.resolve("daily_cache.json")
        val cacheStore = JsonDataStore(
            file = cacheFile,
            serializer = JsonSerializer(UpdateCheckCache(), UpdateCheckCache.serializer()),
            scope = backgroundScope,
        )
        var installed = "0.1.0"
        val repo = AppUpdateRepository(
            httpClient = HttpClient(engine),
            preferencesFlow = MutableStateFlow(AppPreferences()),
            cacheStore = cacheStore,
            updatesDir = temporaryFolder.root.resolve("updates"),
            supportedAbis = { listOf("arm64-v8a") },
            installedVersion = { installed },
            scope = backgroundScope,
            ioDispatcher = Dispatchers.IO,
        )
        val day1 = LocalDate.of(2026, 12, 2)
        val day2 = LocalDate.of(2026, 12, 3)

        assertTrue(repo.claimAutomaticCheck(day1))
        assertFalse(repo.claimAutomaticCheck(day1))
        assertTrue(repo.claimAutomaticCheck(day2))

        repo.cacheAvailability(day2, isAvailable = true)
        assertTrue(repo.cachedUpdateAvailable(day2))
        assertFalse(repo.cachedUpdateAvailable(day1))

        installed = "0.2.0"
        assertFalse(repo.cachedUpdateAvailable(day2))
    }

    private fun sha256Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(Locale.ROOT, it) }
}
