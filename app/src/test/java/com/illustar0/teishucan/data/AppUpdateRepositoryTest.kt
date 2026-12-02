package com.illustar0.teishucan.data

import com.illustar0.teishucan.domain.AppPreferences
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class AppUpdateRepositoryTest {
    private fun createRepository(
        engine: MockEngine,
        preferences: AppPreferences = AppPreferences(),
        installedVersion: String = "0.1.0",
        supportedAbis: List<String> = listOf("arm64-v8a", "armeabi-v7a"),
    ): AppUpdateRepository = AppUpdateRepository(
        httpClient = HttpClient(engine),
        preferencesFlow = MutableStateFlow(preferences),
        supportedAbis = { supportedAbis },
        installedVersion = { installedVersion },
        ioDispatcher = Dispatchers.IO,
    )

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
        )

        assertNull(repo.checkForUpdate())
    }

    @Test
    fun checkForUpdate_httpError_throwsIoException() = runTest {
        val engine = MockEngine { respondError(HttpStatusCode.ServiceUnavailable) }
        val repo = createRepository(engine = engine)

        try {
            repo.checkForUpdate()
            fail("Expected IOException")
        } catch (expected: IOException) {
            assertTrue(expected.message.orEmpty().contains("503"))
        }
    }
}
