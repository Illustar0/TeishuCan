package com.illustar0.teishucan.data

import com.illustar0.teishucan.domain.AppPreferences
import com.illustar0.teishucan.domain.GithubUpdateChannel
import com.illustar0.teishucan.domain.LatestRelease
import com.illustar0.teishucan.domain.UpdateAsset
import com.illustar0.teishucan.platform.UpdateInstallResult
import com.illustar0.teishucan.platform.UpdateVerificationException
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import okio.ByteString.Companion.toByteString
import okio.FileSystem
import okio.Path
import okio.Path.Companion.toPath
import okio.buffer
import okio.fakefilesystem.FakeFileSystem
import okio.use

class GithubPackageUpdateEngineTest {
    private class FakeApkInstaller : LocalPackageInstaller {
        override val packageSuffixes = listOf("arm64-v8a.apk", "armeabi-v7a.apk", "universal.apk")
        var installedPath: Path? = null

        override fun verify(file: Path) = Unit

        override fun install(file: Path): UpdateInstallResult {
            installedPath = file
            return UpdateInstallResult.InstallerOpened
        }
    }

    private fun FileSystem.writeUtf8(path: Path, text: String) {
        path.parent?.let(::createDirectories)
        sink(path).buffer().use { it.writeUtf8(text) }
    }

    private fun FileSystem.readBytes(path: Path): ByteArray = source(path).buffer().use { it.readByteArray() }

    @Test
    fun download_proxyChannelWithValidSha256_downloadsThroughProxyReusesCacheAndInstalls() = runTest {
        val fs = FakeFileSystem()
        val updatesDir = "/cache/updates".toPath()
        val payload = "fake-apk-binary-content".encodeToByteArray()
        val expectedSha = payload.toByteString().sha256().hex()
        val packageName = "TeishuCan-0.2.0-arm64-v8a.apk"
        val packageUrl = "https://github.com/Illustar0/TeishuCan/releases/download/v0.2.0/$packageName"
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
        val httpClient = HttpClient(engine)
        val installer = FakeApkInstaller()
        val updateEngine = GithubPackageUpdateEngine(
            httpClient = httpClient,
            releaseSource = GithubReleaseSource(httpClient),
            updatesDir = updatesDir,
            fileSystem = fs,
            installer = installer,
            ioDispatcher = Dispatchers.Default,
        )
        val release = LatestRelease(
            version = "0.2.0",
            tag = "v0.2.0",
            assets = listOf(
                UpdateAsset(
                    name = packageName,
                    url = packageUrl,
                    sha256 = expectedSha,
                    size = payload.size.toLong(),
                ),
            ),
        )
        val prefs = AppPreferences(githubUpdateChannel = GithubUpdateChannel.Proxy7ed)
        val progress = mutableListOf<Float?>()

        assertTrue(updateEngine.hasInstallablePackage(release))
        updateEngine.download(release, prefs) { progress += it }
        updateEngine.download(release, prefs) {}

        val expectedFile = updatesDir / packageName
        assertEquals("https://gh.sevencdn.com/$packageUrl", requestedUrl)
        assertEquals(1, requestCount)
        assertEquals(true, fs.metadataOrNull(expectedFile)?.isRegularFile)
        assertEquals(payload.toList(), fs.readBytes(expectedFile).toList())
        assertEquals(1f, progress.last())
        assertEquals(UpdateInstallResult.InstallerOpened, updateEngine.install())
        assertEquals(expectedFile, installer.installedPath)
    }

    @Test
    fun download_checksumMismatch_deletesPartialFileAndThrowsVerificationException() = runTest {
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
        val httpClient = HttpClient(engine)
        val updateEngine = GithubPackageUpdateEngine(
            httpClient = httpClient,
            releaseSource = GithubReleaseSource(httpClient),
            updatesDir = updatesDir,
            fileSystem = fs,
            installer = FakeApkInstaller(),
            ioDispatcher = Dispatchers.Default,
        )
        val release = LatestRelease(
            version = "0.2.0",
            tag = "v0.2.0",
            assets = listOf(
                UpdateAsset(
                    name = "TeishuCan-0.2.0-arm64-v8a.apk",
                    url = "https://github.com/Illustar0/TeishuCan/releases/download/v0.2.0/" +
                        "TeishuCan-0.2.0-arm64-v8a.apk",
                    sha256 = "0".repeat(64),
                    size = payload.size.toLong(),
                ),
            ),
        )

        assertFailsWith<UpdateVerificationException> {
            updateEngine.download(release, AppPreferences()) {}
        }
        assertTrue(fs.listOrNull(updatesDir).orEmpty().isEmpty())
    }

    @Test
    fun download_blankSha256_rejectsUnverifiedPayload() = runTest {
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
        val httpClient = HttpClient(engine)
        val updateEngine = GithubPackageUpdateEngine(
            httpClient = httpClient,
            releaseSource = GithubReleaseSource(httpClient),
            updatesDir = updatesDir,
            fileSystem = fs,
            installer = FakeApkInstaller(),
            ioDispatcher = Dispatchers.Default,
        )
        val release = LatestRelease(
            version = "0.2.0",
            tag = "v0.2.0",
            assets = listOf(
                UpdateAsset(
                    name = "TeishuCan-0.2.0-arm64-v8a.apk",
                    url = "https://github.com/Illustar0/TeishuCan/releases/download/v0.2.0/" +
                        "TeishuCan-0.2.0-arm64-v8a.apk",
                    sha256 = "",
                    size = payload.size.toLong(),
                ),
            ),
        )

        assertFailsWith<UpdateVerificationException> {
            updateEngine.download(release, AppPreferences()) {}
        }
        assertTrue(fs.listOrNull(updatesDir).orEmpty().isEmpty())
    }

    @Test
    fun cleanupCache_keepsCurrentReleasePackageAndDeletesPartAndObsoleteFiles() = runTest {
        val fs = FakeFileSystem()
        val updatesDir = "/cache/updates".toPath()
        val packageName = "TeishuCan-0.2.0-arm64-v8a.apk"
        fs.writeUtf8(updatesDir / packageName, "current-apk")
        fs.writeUtf8(updatesDir / "$packageName.part", "stale-part")
        fs.writeUtf8(updatesDir / "TeishuCan-0.1.0-arm64-v8a.apk", "old-apk")

        val httpClient = HttpClient(MockEngine { respond("") })
        val updateEngine = GithubPackageUpdateEngine(
            httpClient = httpClient,
            releaseSource = GithubReleaseSource(httpClient),
            updatesDir = updatesDir,
            fileSystem = fs,
            installer = FakeApkInstaller(),
            ioDispatcher = Dispatchers.Default,
        )
        val release = LatestRelease(
            version = "0.2.0",
            tag = "v0.2.0",
            assets = listOf(
                UpdateAsset(
                    name = packageName,
                    url = "https://github.com/Illustar0/TeishuCan/releases/download/v0.2.0/$packageName",
                    sha256 = "a".repeat(64),
                    size = 11L,
                ),
            ),
        )

        updateEngine.cleanupCache(keep = release)
        assertTrue(fs.exists(updatesDir / packageName))
        assertFalse(fs.exists(updatesDir / "$packageName.part"))
        assertFalse(fs.exists(updatesDir / "TeishuCan-0.1.0-arm64-v8a.apk"))

        updateEngine.cleanupCache(keep = null)
        assertFalse(fs.exists(updatesDir / packageName))
    }
}
