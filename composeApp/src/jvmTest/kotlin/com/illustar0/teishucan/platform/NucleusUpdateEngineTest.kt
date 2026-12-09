package com.illustar0.teishucan.platform

import com.illustar0.teishucan.data.UpdateRateLimitedException
import com.illustar0.teishucan.domain.AppPreferences
import com.illustar0.teishucan.domain.GithubUpdateChannel
import com.illustar0.teishucan.domain.LatestRelease
import com.illustar0.teishucan.domain.UpdateAsset
import com.sun.net.httpserver.HttpServer
import dev.nucleusframework.core.runtime.Platform
import dev.nucleusframework.updater.NucleusUpdater
import dev.nucleusframework.updater.UpdateSimulation
import java.net.InetSocketAddress
import java.net.http.HttpClient
import java.security.MessageDigest
import java.util.Base64
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Instant
import kotlinx.coroutines.test.runTest

class NucleusUpdateEngineTest {
    @Test
    fun latestRelease_andDownload_simulatedUpdate_streamsProgressAndInstalls() = runTest {
        val provider = ChanneledGitHubProvider()
        val updater = NucleusUpdater {
            currentVersion = "1.0.0"
            this.provider = provider
            simulation = UpdateSimulation(
                scenario = UpdateSimulation.Scenario.UPDATE_AVAILABLE,
                version = "1.2.0",
                checkDuration = Duration.ZERO,
                downloadDuration = Duration.ZERO,
            )
        }
        val engine = NucleusUpdateEngine(
            updater = updater,
            provider = provider,
            fetchGithubRelease = { null },
        )

        val release = engine.latestRelease()
        assertNotNull(release)
        assertEquals("1.2.0", release.version)
        assertEquals("v1.2.0", release.tag)
        assertEquals("https://github.com/Illustar0/TeishuCan/releases/tag/v1.2.0", release.releaseUrl)
        assertTrue(engine.hasInstallablePackage(release))

        val progress = mutableListOf<Float?>()
        engine.download(release, AppPreferences()) { progress += it }

        assertEquals(1f, progress.last())
        assertEquals(UpdateInstallResult.InstallerOpened, engine.install())
    }

    @Test
    fun latestRelease_simulatedUpToDate_returnsNull() = runTest {
        val provider = ChanneledGitHubProvider()
        val updater = NucleusUpdater {
            currentVersion = "1.2.0"
            this.provider = provider
            simulation = UpdateSimulation(
                scenario = UpdateSimulation.Scenario.UP_TO_DATE,
                checkDuration = Duration.ZERO,
            )
        }
        val engine = NucleusUpdateEngine(
            updater = updater,
            provider = provider,
            fetchGithubRelease = { null },
        )

        assertNull(engine.latestRelease())
    }

    @Test
    fun download_simulatedChecksumError_throwsUpdateVerificationException() = runTest {
        val provider = ChanneledGitHubProvider()
        val updater = NucleusUpdater {
            currentVersion = "1.0.0"
            this.provider = provider
            simulation = UpdateSimulation(
                scenario = UpdateSimulation.Scenario.CHECKSUM_ERROR,
                version = "1.2.0",
                checkDuration = Duration.ZERO,
                downloadDuration = Duration.ZERO,
            )
        }
        val engine = NucleusUpdateEngine(
            updater = updater,
            provider = provider,
            fetchGithubRelease = { null },
        )
        val release = assertNotNull(engine.latestRelease())

        assertFailsWith<UpdateVerificationException> {
            engine.download(release, AppPreferences()) {}
        }
    }

    @Test
    fun latestRelease_usesGithubReleaseSourceWithoutFetchingYaml_andPropagatesRateLimit() = runTest {
        val requestedPaths = CopyOnWriteArrayList<String>()
        val server = startReleaseServer(emptyMap(), requestedPaths)
        try {
            val baseUrl = "http://127.0.0.1:${server.address.port}"
            val provider = ChanneledGitHubProvider(releasesBaseUrl = "$baseUrl/releases")
            val updater = NucleusUpdater {
                currentVersion = "1.0.0"
                this.provider = provider
                executableType = "zip"
            }
            val expected = LatestRelease(
                version = "1.2.0",
                tag = "v1.2.0",
                notes = "## Changelog\n- GitHub API check",
                releaseUrl = "https://github.com/Illustar0/TeishuCan/releases/tag/v1.2.0",
                assets = listOf(
                    sampleAsset("latest-mac.yml"),
                    sampleAsset("TeishuCan-1.2.0-macos-arm64.zip"),
                ),
            )

            val engine = NucleusUpdateEngine(
                updater = updater,
                provider = provider,
                fetchGithubRelease = { expected },
            )
            assertEquals(expected, engine.latestRelease())
            assertTrue(requestedPaths.isEmpty())

            val rateLimitedEngine = NucleusUpdateEngine(
                updater = updater,
                provider = provider,
                fetchGithubRelease = { throw UpdateRateLimitedException(Instant.DISTANT_FUTURE) },
            )
            assertFailsWith<UpdateRateLimitedException> {
                rateLimitedEngine.latestRelease()
            }
            assertTrue(requestedPaths.isEmpty())
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun download_fetchesManifestBlockmapAndArchiveByReleaseTag_andVerifiesManifestVersion() = runTest {
        val archiveBytes = "fake-nucleus-update-zip-payload".encodeToByteArray()
        val archiveSha512 = Base64.getEncoder().encodeToString(
            MessageDigest.getInstance("SHA-512").digest(archiveBytes),
        )
        val manifestPath = "/releases/download/v1.2.0/${metadataFileName("latest", Platform.Current)}"
        val archivePath = "/releases/download/v1.2.0/TeishuCan-1.2.0.zip"
        val manifestBytes = """
            version: 1.2.0
            files:
              - url: TeishuCan-1.2.0.zip
                sha512: $archiveSha512
                size: ${archiveBytes.size}
            path: TeishuCan-1.2.0.zip
            sha512: $archiveSha512
            releaseDate: '2026-12-09T00:00:00.000Z'
        """.trimIndent().encodeToByteArray()
        val requestedPaths = CopyOnWriteArrayList<String>()
        val server = startReleaseServer(
            routes = mapOf(manifestPath to manifestBytes, archivePath to archiveBytes),
            requestedPaths = requestedPaths,
        )
        try {
            val baseUrl = "http://127.0.0.1:${server.address.port}"
            val provider = ChanneledGitHubProvider(releasesBaseUrl = "$baseUrl/releases")
            val updater = NucleusUpdater {
                currentVersion = "1.0.0"
                this.provider = provider
                executableType = "zip"
            }
            val engine = NucleusUpdateEngine(
                updater = updater,
                provider = provider,
                fetchGithubRelease = { null },
            )

            val progress = mutableListOf<Float?>()
            engine.download(
                release = LatestRelease(version = "1.2.0", tag = "v1.2.0"),
                preferences = AppPreferences(),
            ) { progress += it }

            assertEquals(1f, progress.last())
            assertTrue(manifestPath in requestedPaths)
            assertTrue("$archivePath.blockmap" in requestedPaths)
            assertTrue(archivePath in requestedPaths)
            assertTrue(requestedPaths.none { it.endsWith("/releases/latest") })

            assertFailsWith<UpdateVerificationException> {
                engine.download(
                    release = LatestRelease(version = "1.3.0", tag = "v1.2.0"),
                    preferences = AppPreferences(),
                ) {}
            }
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun channeledGitHubProvider_rewritesMetadataArchiveAndBlockmapThroughProxy() {
        val provider = ChanneledGitHubProvider()
        val httpClient = HttpClient.newHttpClient()
        val rawMetadataUrl = "https://github.com/Illustar0/TeishuCan/releases/download/v1.2.0/latest-mac.yml"
        val rawArchiveUrl =
            "https://github.com/Illustar0/TeishuCan/releases/download/v1.2.0/TeishuCan-1.2.0-macos-arm64.zip"

        provider.target = ReleaseDownloadTarget(
            tag = "v1.2.0",
            channel = GithubUpdateChannel.Proxy7ed,
        )
        val proxiedMetadata = provider.resolveMetadataUrl(
            channel = "latest",
            platform = Platform.MacOS,
            httpClient = httpClient,
            currentVersion = "1.1.0-dev.61+gd06cf44",
            allowPrerelease = true,
        )
        val proxiedArchive = provider.getDownloadUrl("TeishuCan-1.2.0-macos-arm64.zip", "1.2.0")
        assertEquals("https://gh.sevencdn.com/$rawMetadataUrl", proxiedMetadata)
        assertEquals("https://gh.sevencdn.com/$rawArchiveUrl", proxiedArchive)
        assertEquals("https://gh.sevencdn.com/$rawArchiveUrl.blockmap", provider.getBlockMapUrl(proxiedArchive))

        provider.target = ReleaseDownloadTarget(
            tag = "v1.2.0",
            channel = GithubUpdateChannel.Custom,
            customProxyUrl = "https://mirror.example.com/gh/",
        )
        assertEquals(
            "https://mirror.example.com/gh/$rawMetadataUrl",
            provider.getUpdateMetadataUrl("latest", Platform.MacOS),
        )
        assertEquals(
            "https://mirror.example.com/gh/$rawArchiveUrl",
            provider.getDownloadUrl("TeishuCan-1.2.0-macos-arm64.zip", "1.2.0"),
        )

        provider.target = ReleaseDownloadTarget(
            tag = "v1.2.0",
            channel = GithubUpdateChannel.Custom,
            customProxyUrl = "http://insecure.example.com",
        )
        assertEquals(rawMetadataUrl, provider.getUpdateMetadataUrl("latest", Platform.MacOS))

        val localProvider = ChanneledGitHubProvider(releasesBaseUrl = "http://127.0.0.1:8080/releases")
        localProvider.target = ReleaseDownloadTarget(tag = "v1.2.0", channel = GithubUpdateChannel.Proxy7ed)
        assertEquals(
            "http://127.0.0.1:8080/releases/download/v1.2.0/latest-mac.yml",
            localProvider.getUpdateMetadataUrl("latest", Platform.MacOS),
        )
    }

    @Test
    fun isDesktopPackageAvailable_checksMetadataAndMacOsArchZip() {
        val arm64Release = LatestRelease(
            version = "1.2.0",
            tag = "v1.2.0",
            assets = listOf(
                sampleAsset("latest-mac.yml"),
                sampleAsset("TeishuCan-1.2.0-macos-arm64.zip"),
            ),
        )
        assertTrue(isDesktopPackageAvailable(arm64Release, Platform.MacOS, "aarch64"))
        assertFalse(isDesktopPackageAvailable(arm64Release, Platform.MacOS, "x86_64"))

        val missingMetadataRelease = arm64Release.copy(
            assets = listOf(sampleAsset("TeishuCan-1.2.0-macos-arm64.zip")),
        )
        assertFalse(isDesktopPackageAvailable(missingMetadataRelease, Platform.MacOS, "aarch64"))

        val windowsRelease = LatestRelease(
            version = "1.2.0",
            tag = "v1.2.0",
            assets = listOf(sampleAsset("latest.yml")),
        )
        assertTrue(isDesktopPackageAvailable(windowsRelease, Platform.Windows, "amd64"))
    }

    private fun startReleaseServer(
        routes: Map<String, ByteArray>,
        requestedPaths: MutableList<String>,
    ): HttpServer {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            val path = exchange.requestURI.path
            requestedPaths += path
            val payload = routes[path]
            if (payload != null) {
                exchange.sendResponseHeaders(HttpStatusOk, payload.size.toLong())
                exchange.responseBody.use { it.write(payload) }
            } else {
                exchange.sendResponseHeaders(HttpStatusNotFound, -1)
                exchange.close()
            }
        }
        server.start()
        return server
    }

    private fun sampleAsset(name: String): UpdateAsset = UpdateAsset(
        name = name,
        url = "https://github.com/Illustar0/TeishuCan/releases/download/v1.2.0/$name",
        sha256 = SampleSha256,
        size = SampleAssetSize,
    )

    private companion object {
        const val HttpStatusOk = 200
        const val HttpStatusNotFound = 404
        const val SampleAssetSize = 1024L
        const val SampleSha256 = "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef"
    }
}
