package com.illustar0.teishucan.data

import com.illustar0.teishucan.domain.LatestRelease
import com.illustar0.teishucan.domain.UpdateAsset
import com.illustar0.teishucan.domain.isValidSha256Hex
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** 最新正式版接口，不返回预发布版和草稿。 */
internal const val LatestReleaseApiUrl = "https://api.github.com/repos/Illustar0/TeishuCan/releases/latest"

private const val GithubJsonMediaType = "application/vnd.github+json"
private const val ApiVersionHeader = "X-GitHub-Api-Version"
private const val ApiVersion = "2026-03-10"
private const val Sha256DigestPrefix = "sha256:"

private val GithubJson = Json { ignoreUnknownKeys = true }

/**
 * 通过 GitHub API 读取最新正式版。
 *
 * GitHub 的接口地址、请求头和返回格式只在这里出现，[latest] 返回的 [LatestRelease] 不依赖数据来源。
 * 没有 SHA-256 校验值的发布文件会被丢弃，调用方拿到的安装包都能校验。
 */
internal class GithubReleaseSource(private val httpClient: HttpClient) {
    /** 网络失败、状态码不是 2xx 或最终地址不是 HTTPS 时抛出 `IOException`；返回内容无法解析时抛出 `SerializationException`。 */
    suspend fun latest(): LatestRelease {
        val response = httpClient.get(LatestReleaseApiUrl) {
            header(HttpHeaders.Accept, GithubJsonMediaType)
            header(ApiVersionHeader, ApiVersion)
        }
        ensureSecureSuccess(response)
        return GithubJson.decodeFromString<GithubRelease>(response.bodyAsText()).toLatestRelease()
    }
}

@Serializable
private data class GithubRelease(
    @SerialName("tag_name") val tagName: String,
    @SerialName("html_url") val htmlUrl: String = "",
    val body: String? = null,
    val assets: List<GithubAsset> = emptyList(),
) {
    fun toLatestRelease(): LatestRelease = LatestRelease(
        version = tagName.removePrefix("v"),
        tag = tagName,
        notes = body.orEmpty(),
        releaseUrl = htmlUrl,
        assets = assets.mapNotNull(GithubAsset::toVerifiableAssetOrNull),
    )
}

@Serializable
private data class GithubAsset(
    val name: String,
    @SerialName("browser_download_url") val browserDownloadUrl: String,
    val size: Long,
    val digest: String? = null,
) {
    fun toVerifiableAssetOrNull(): UpdateAsset? {
        if (digest == null || !digest.startsWith(Sha256DigestPrefix)) return null
        val sha256 = digest.removePrefix(Sha256DigestPrefix)
        if (!isValidSha256Hex(sha256)) return null
        return UpdateAsset(name = name, url = browserDownloadUrl, sha256 = sha256, size = size)
    }
}
