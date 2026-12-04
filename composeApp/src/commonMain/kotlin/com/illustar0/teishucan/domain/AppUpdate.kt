package com.illustar0.teishucan.domain

import io.github.z4kn4fein.semver.Version
import io.github.z4kn4fein.semver.VersionFormatException
import io.ktor.http.URLProtocol
import io.ktor.http.parseUrl
import kotlinx.serialization.Serializable
import okio.Path

const val Proxy7edBaseUrl = "https://gh.sevencdn.com/"

/** 发布文件名的开头，与 CI 打包脚本一致；完整格式为 `TeishuCan-<版本号>-<后缀>`。 */
private const val PackageNamePrefix = "TeishuCan"
private const val HttpsPrefix = "https://"
private val Sha256HexPattern = Regex("^[0-9a-fA-F]{64}$")

/** Release 里的一个发布文件，[url] 是 GitHub 上的原始下载地址。 */
@Serializable
data class UpdateAsset(
    val name: String,
    val url: String,
    val sha256: String,
    val size: Long,
)

/** 最新正式版。[version] 不带 `v` 前缀，[tag] 是原始的发布标签。 */
@Serializable
data class LatestRelease(
    val version: String,
    val tag: String,
    val notes: String = "",
    val releaseUrl: String = "",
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

/** 更新功能的当前状态：是否正在检查，以及发现的新版本。 */
data class UpdateState(
    val isChecking: Boolean = false,
    val offer: UpdateOffer? = null,
)

/** 比本机新的正式版和它的安装包下载进度；[download] 为 `null` 表示还没开始下载。 */
data class UpdateOffer(
    val release: AppRelease,
    val download: UpdateDownload? = null,
)

sealed interface UpdateDownload {
    data class InProgress(val progress: Float? = null) : UpdateDownload

    data class Ready(val file: Path) : UpdateDownload
}

fun isValidSha256Hex(value: String): Boolean = Sha256HexPattern.matches(value)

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

/** 按 [packageSuffixes] 的先后顺序，从 [assets] 中选出 [version] 版本第一个本机能安装的安装包，都没有时返回 `null`。 */
fun selectPackage(assets: List<UpdateAsset>, version: String, packageSuffixes: List<String>): UpdateAsset? {
    val byName = assets.associateBy { it.name }
    return packageSuffixes.firstNotNullOfOrNull { suffix -> byName["$PackageNamePrefix-$version-$suffix"] }
}

/** 校验链接是否为不含凭据与空白字符的合法 HTTPS URL。 */
fun isHttpsUrl(url: String): Boolean {
    val trimmed = url.trim()
    if (!trimmed.startsWith(HttpsPrefix, ignoreCase = true)) return false
    if (trimmed.any(Char::isWhitespace)) return false
    val parsed = parseUrl(trimmed) ?: return false
    return parsed.protocolOrNull == URLProtocol.HTTPS &&
        parsed.host.isNotBlank() &&
        parsed.user == null &&
        parsed.password == null
}

/** 校验用户输入的自定义 GitHub 代理前缀是否为不含查询参数与锚点的 HTTPS URL。 */
fun isValidCustomProxyUrl(url: String): Boolean {
    val trimmed = url.trim()
    return isHttpsUrl(trimmed) && '?' !in trimmed && '#' !in trimmed
}

/**
 * 按 [channel] 与 [customProxyUrl] 将 GitHub 原始 HTTPS 链接 [rawUrl] 改写为实际请求地址。
 *
 * 自定义代理未配置或格式不合法时回退为直连，避免错误配置导致无法下载。
 */
fun resolveGithubUrl(
    rawUrl: String,
    channel: GithubUpdateChannel,
    customProxyUrl: String,
): String {
    val trimmedRaw = rawUrl.trim()
    require(isHttpsUrl(trimmedRaw)) { "HTTPS URL required" }
    val proxyPrefix = when (channel) {
        GithubUpdateChannel.Official -> ""
        GithubUpdateChannel.Proxy7ed -> Proxy7edBaseUrl
        GithubUpdateChannel.Custom -> customProxyUrl.trim().takeIf(::isValidCustomProxyUrl).orEmpty()
    }
    if (proxyPrefix.isEmpty()) return trimmedRaw
    return "${proxyPrefix.trimEnd('/')}/$trimmedRaw"
}
