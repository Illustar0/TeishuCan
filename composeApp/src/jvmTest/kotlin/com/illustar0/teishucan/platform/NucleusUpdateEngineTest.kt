package com.illustar0.teishucan.platform

import com.illustar0.teishucan.data.UpdateRateLimitedException
import com.illustar0.teishucan.domain.AppPreferences
import com.illustar0.teishucan.domain.GithubUpdateChannel
import com.illustar0.teishucan.domain.LatestRelease
import com.sun.net.httpserver.HttpServer
import dev.nucleusframework.core.runtime.Platform
import dev.nucleusframework.updater.NucleusUpdater
import dev.nucleusframework.updater.UpdateFile
import dev.nucleusframework.updater.UpdateInfo
import dev.nucleusframework.updater.UpdateSimulation
import dev.nucleusframework.updater.provider.GitHubProvider
import dev.nucleusframework.updater.provider.UpdateProvider
import java.net.InetSocketAddress
import java.net.http.HttpClient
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
        val updater = NucleusUpdater {
            currentVersion = "1.0.0"
            provider = GitHubProvider(owner = "Illustar0", repo = "TeishuCan")
            simulation = UpdateSimulation(
                scenario = UpdateSimulation.Scenario.UPDATE_AVAILABLE,
                version = "1.2.0",
                checkDuration = Duration.ZERO,
                downloadDuration = Duration.ZERO,
            )
        }
        val engine = NucleusUpdateEngine(updater = updater, fetchGithubRelease = { null })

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
        val updater = NucleusUpdater {
            currentVersion = "1.2.0"
            provider = GitHubProvider(owner = "Illustar0", repo = "TeishuCan")
            simulation = UpdateSimulation(
                scenario = UpdateSimulation.Scenario.UP_TO_DATE,
                checkDuration = Duration.ZERO,
            )
        }
        val engine = NucleusUpdateEngine(updater = updater, fetchGithubRelease = { null })

        assertNull(engine.latestRelease())
    }

    @Test
    fun download_simulatedChecksumError_throwsUpdateVerificationException() = runTest {
        val updater = NucleusUpdater {
            currentVersion = "1.0.0"
            provider = GitHubProvider(owner = "Illustar0", repo = "TeishuCan")
            simulation = UpdateSimulation(
                scenario = UpdateSimulation.Scenario.CHECKSUM_ERROR,
                version = "1.2.0",
                checkDuration = Duration.ZERO,
                downloadDuration = Duration.ZERO,
            )
        }
        val engine = NucleusUpdateEngine(updater = updater, fetchGithubRelease = { null })
        val release = assertNotNull(engine.latestRelease())

        assertFailsWith<UpdateVerificationException> {
            engine.download(release, AppPreferences()) {}
        }
    }

    @Test
    fun latestRelease_enrichesNotesWhenGithubMatchesAndDegradesGracefullyOnRateLimit() = runTest {
        val manifest = """
            version: 1.2.0
            files:
              - url: TeishuCan-1.2.0.zip
                sha512: AAAA
                size: 1024
            path: TeishuCan-1.2.0.zip
            sha512: AAAA
            releaseDate: '2026-12-09T00:00:00.000Z'
        """.trimIndent()

        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/latest.yml") { exchange ->
            val bytes = manifest.encodeToByteArray()
            exchange.sendResponseHeaders(HttpStatusOk, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
        }
        server.start()
        try {
            val baseUrl = "http://127.0.0.1:${server.address.port}"
            val localProvider = object : UpdateProvider {
                override fun getUpdateMetadataUrl(channel: String, platform: Platform): String = "$baseUrl/latest.yml"

                override fun getDownloadUrl(fileName: String, version: String): String = "$baseUrl/$fileName"
            }
            val updater = NucleusUpdater {
                currentVersion = "1.0.0"
                provider = localProvider
                executableType = "zip"
            }

            val enrichedEngine = NucleusUpdateEngine(
                updater = updater,
                fetchGithubRelease = {
                    LatestRelease(
                        version = "1.2.0",
                        tag = "v1.2.0",
                        notes = "## Changelog\n- Nucleus updater",
                        releaseUrl = "https://github.com/Illustar0/TeishuCan/releases/tag/v1.2.0",
                    )
                },
            )
            val enriched = assertNotNull(enrichedEngine.latestRelease())
            assertEquals("1.2.0", enriched.version)
            assertEquals("## Changelog\n- Nucleus updater", enriched.notes)

            val rateLimitedEngine = NucleusUpdateEngine(
                updater = updater,
                fetchGithubRelease = { throw UpdateRateLimitedException(Instant.DISTANT_FUTURE) },
            )
            val degraded = assertNotNull(rateLimitedEngine.latestRelease())
            assertEquals("1.2.0", degraded.version)
            assertEquals("", degraded.notes)
            assertEquals("https://github.com/Illustar0/TeishuCan/releases/tag/v1.2.0", degraded.releaseUrl)
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun withDownloadChannel_rewritesGithubUrlsAndPreservesLocalFeeds() {
        val githubUrl =
            "https://github.com/Illustar0/TeishuCan/releases/download/v1.2.0/TeishuCan-1.2.0-macos-arm64.zip"
        val localUrl = "http://127.0.0.1:8080/TeishuCan-1.2.0-macos-arm64.zip"
        val githubFile = UpdateFile(
            url = githubUrl,
            sha512 = "hash",
            size = 100L,
            fileName = "TeishuCan-1.2.0-macos-arm64.zip",
        )
        val localFile = githubFile.copy(url = localUrl)
        val info = UpdateInfo(
            version = "1.2.0",
            releaseDate = "2026-12-09T00:00:00.000Z",
            files = listOf(githubFile, localFile),
            currentFile = githubFile,
        )

        val viaProxy7ed = info.withDownloadChannel(GithubUpdateChannel.Proxy7ed, "")
        assertEquals("https://gh.sevencdn.com/$githubUrl", viaProxy7ed.currentFile.url)
        assertEquals("https://gh.sevencdn.com/$githubUrl", viaProxy7ed.files[0].url)
        assertEquals(localUrl, viaProxy7ed.files[1].url)

        val viaCustom = info.withDownloadChannel(GithubUpdateChannel.Custom, "https://mirror.example.com/gh/")
        assertEquals("https://mirror.example.com/gh/$githubUrl", viaCustom.currentFile.url)
    }

    @Test
    fun stableChannelGitHubProvider_devCurrentVersion_forcesStableReleaseLookup() {
        var observedAllowPrerelease: Boolean? = null
        val spyDelegate = object : UpdateProvider {
            override fun getUpdateMetadataUrl(channel: String, platform: Platform): String =
                "https://github.com/Illustar0/TeishuCan/releases/latest/download/latest-mac.yml"

            override fun getDownloadUrl(fileName: String, version: String): String =
                "https://github.com/Illustar0/TeishuCan/releases/download/v$version/$fileName"

            override fun resolveMetadataUrl(
                channel: String,
                platform: Platform,
                httpClient: HttpClient,
                currentVersion: String,
                allowPrerelease: Boolean,
            ): String {
                observedAllowPrerelease = allowPrerelease
                return getUpdateMetadataUrl(channel, platform)
            }
        }
        val provider = StableChannelGitHubProvider(delegate = spyDelegate)

        provider.resolveMetadataUrl(
            channel = "latest",
            platform = Platform.MacOS,
            httpClient = HttpClient.newHttpClient(),
            currentVersion = "1.1.0-dev.61+gd06cf44",
            allowPrerelease = true,
        )

        assertFalse(observedAllowPrerelease ?: true)
    }

    private companion object {
        const val HttpStatusOk = 200
    }
}
