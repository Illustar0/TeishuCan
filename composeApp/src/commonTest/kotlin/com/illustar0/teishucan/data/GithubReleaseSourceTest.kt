package com.illustar0.teishucan.data

import com.illustar0.teishucan.domain.LatestRelease
import com.illustar0.teishucan.domain.UpdateAsset
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.respondError
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlinx.coroutines.test.runTest
import okio.IOException

private const val FixtureSha256 = "3f9a1c0b7d2e4f6a8b0c1d2e3f4a5b6c7d8e9f0a1b2c3d4e5f6a7b8c9d0e1f2a"
private const val FixtureDownloadBase = "https://github.com/Illustar0/TeishuCan/releases/download/v1.1.0"

/** 按 GitHub `releases/latest` 真实返回的结构删减而成：一个带 SHA-256 的安装包，一个没有校验值的安装包。 */
private val LatestReleaseFixture = """
    {
      "html_url": "https://github.com/Illustar0/TeishuCan/releases/tag/v1.1.0",
      "id": 280011223,
      "tag_name": "v1.1.0",
      "name": "v1.1.0",
      "draft": false,
      "prerelease": false,
      "body": "## Features\n- Check updates through the GitHub API",
      "assets": [
        {
          "name": "TeishuCan-1.1.0-arm64-v8a.apk",
          "state": "uploaded",
          "size": 9437184,
          "digest": "sha256:$FixtureSha256",
          "browser_download_url": "$FixtureDownloadBase/TeishuCan-1.1.0-arm64-v8a.apk"
        },
        {
          "name": "TeishuCan-1.1.0-universal.apk",
          "state": "uploaded",
          "size": 20971520,
          "digest": null,
          "browser_download_url": "$FixtureDownloadBase/TeishuCan-1.1.0-universal.apk"
        }
      ]
    }
""".trimIndent()

class GithubReleaseSourceTest {
    @Test
    fun latest_githubResponse_mapsReleaseAndKeepsOnlyAssetsWithSha256() = runTest {
        val requests = mutableListOf<Triple<String, String?, String?>>()
        val engine = MockEngine { request ->
            requests += Triple(
                request.url.toString(),
                request.headers[HttpHeaders.Accept],
                request.headers["X-GitHub-Api-Version"],
            )
            respond(LatestReleaseFixture, HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
        }

        val latest = GithubReleaseSource(HttpClient(engine)).latest()

        val expected = LatestRelease(
            version = "1.1.0",
            tag = "v1.1.0",
            notes = "## Features\n- Check updates through the GitHub API",
            releaseUrl = "https://github.com/Illustar0/TeishuCan/releases/tag/v1.1.0",
            assets = listOf(
                UpdateAsset(
                    name = "TeishuCan-1.1.0-arm64-v8a.apk",
                    url = "$FixtureDownloadBase/TeishuCan-1.1.0-arm64-v8a.apk",
                    sha256 = FixtureSha256,
                    size = 9437184L,
                ),
            ),
        )
        assertEquals(expected, latest)
        assertEquals(
            listOf<Triple<String, String?, String?>>(
                Triple(LatestReleaseApiUrl, "application/vnd.github+json", "2026-03-10"),
            ),
            requests,
        )
    }

    @Test
    fun latest_notFound_throwsIOException() = runTest {
        val engine = MockEngine { respondError(HttpStatusCode.NotFound) }

        val failure = assertFailsWith<IOException> { GithubReleaseSource(HttpClient(engine)).latest() }

        assertEquals("HTTP 404", failure.message)
    }
}
