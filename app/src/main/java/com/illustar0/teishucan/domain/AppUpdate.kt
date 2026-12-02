package com.illustar0.teishucan.domain

import io.github.z4kn4fein.semver.Version
import io.github.z4kn4fein.semver.VersionFormatException
import java.io.File
import java.net.URI
import kotlinx.serialization.Serializable

const val UpdateManifestUrl = "https://github.com/Illustar0/TeishuCan/releases/latest/download/latest.json"
const val Proxy7edBaseUrl = "https://gh.sevencdn.com/"
const val UniversalAbi = "universal"

private const val HttpsPrefix = "https://"

@Serializable
data class UpdateAsset(
    val abi: String,
    val name: String,
    val url: String,
    val sha256: String = "",
    val size: Long = 0L,
)

@Serializable
data class UpdateManifest(
    val version: String,
    val versionCode: Int = 0,
    val tag: String = "",
    val releaseUrl: String = "",
    val notes: String = "",
    val assets: List<UpdateAsset> = emptyList(),
)

data class AppRelease(
    val version: String,
    val tag: String,
    val notes: String,
    val releaseUrl: String,
    val asset: UpdateAsset?,
) {
    /** 优先展示发布标签（如 `v0.2.0`），缺失时补齐 `v` 前缀。 */
    val displayTag: String
        get() = tag.ifBlank { "v$version" }
}

data class UpdateDownload(
    val version: String,
    val progress: Float? = null,
    val isDownloading: Boolean = false,
    val file: File? = null,
)

/**
 * 按 SemVer 2.0.0 规则判断 [remoteVersion] 是否严格高于 [installedVersion]。
 *
 * 自动剥离可选的 `v` 前缀；任一版本号无法解析时保守返回 `false`。
 */
fun isNewerSemVer(remoteVersion: String, installedVersion: String): Boolean {
    val remote = parseSemVerOrNull(remoteVersion) ?: return false
    val installed = parseSemVerOrNull(installedVersion) ?: return false
    return remote > installed
}

internal fun parseSemVerOrNull(raw: String): Version? {
    val normalized = raw.trim().removePrefix("v").removePrefix("V")
    if (normalized.isEmpty()) return null
    return try {
        Version.parse(normalized, strict = true)
    } catch (_: VersionFormatException) {
        null
    }
}

/**
 * 按设备支持的 [supportedAbis] 优先级从 [assets] 中选出最匹配的 APK；
 * 均不命中时回退到 `universal`，仍无匹配则取首个可用 APK 资产。
 */
fun selectAssetForAbis(assets: List<UpdateAsset>, supportedAbis: Iterable<String>): UpdateAsset? {
    if (assets.isEmpty()) return null
    val byAbi = assets.associateBy { it.abi.lowercase() }
    return supportedAbis.firstNotNullOfOrNull { abi -> byAbi[abi.lowercase()] }
        ?: byAbi[UniversalAbi]
        ?: assets.firstOrNull { it.name.endsWith(".apk", ignoreCase = true) }
}

/** 校验用户输入的自定义 GitHub 代理地址是否为合法的 HTTPS URL。 */
fun isValidCustomProxyUrl(url: String): Boolean {
    val trimmed = url.trim()
    if (!trimmed.startsWith(HttpsPrefix, ignoreCase = true)) return false
    if (trimmed.any(Char::isWhitespace)) return false
    val parsed = runCatching { URI(trimmed) }.getOrNull() ?: return false
    return parsed.scheme.equals("https", ignoreCase = true) && !parsed.host.isNullOrBlank()
}

/**
 * 按 [channel] 与 [customProxyUrl] 将 GitHub 原始 HTTPS 链接 [rawUrl] 改写为实际请求地址。
 *
 * 自定义代理未配置或格式不合法时回退为直连，避免错误配置阻断检查更新。
 */
fun resolveGithubUrl(
    rawUrl: String,
    channel: GithubUpdateChannel,
    customProxyUrl: String,
): String {
    val trimmedRaw = rawUrl.trim()
    require(trimmedRaw.startsWith(HttpsPrefix, ignoreCase = true)) { "HTTPS URL required: $rawUrl" }
    val proxyPrefix = when (channel) {
        GithubUpdateChannel.Official -> ""
        GithubUpdateChannel.Proxy7ed -> Proxy7edBaseUrl
        GithubUpdateChannel.Custom -> customProxyUrl.trim().takeIf(::isValidCustomProxyUrl).orEmpty()
    }
    if (proxyPrefix.isEmpty()) return trimmedRaw
    return "${proxyPrefix.trimEnd('/')}/$trimmedRaw"
}
