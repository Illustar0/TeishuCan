package com.illustar0.teishucan.domain

import io.github.z4kn4fein.semver.Version
import io.github.z4kn4fein.semver.VersionFormatException
import io.ktor.http.URLProtocol
import io.ktor.http.parseUrl
import java.io.File
import kotlinx.serialization.Serializable

const val UpdateManifestUrl = "https://github.com/Illustar0/TeishuCan/releases/latest/download/latest.json"
const val Proxy7edBaseUrl = "https://gh.sevencdn.com/"
const val UniversalAbi = "universal"

private const val HttpsPrefix = "https://"
private val Sha256HexPattern = Regex("^[0-9a-fA-F]{64}$")

@Serializable
data class UpdateAsset(
    val abi: String,
    val name: String,
    val url: String,
    val sha256: String = "",
    val size: Long = 0L,
)

/** 桌面端安装包条目；独立于 Android `assets` 字段，保证已发布的旧版 Android 客户端不受影响。 */
@Serializable
data class DesktopUpdateAsset(
    val os: String,
    val arch: String,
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
    val packages: List<DesktopUpdateAsset> = emptyList(),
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

sealed interface UpdateDownload {
    val version: String

    data class InProgress(
        override val version: String,
        val progress: Float? = null,
    ) : UpdateDownload

    data class Ready(
        override val version: String,
        val file: File,
    ) : UpdateDownload
}

/**
 * 判断清单 [manifest] 是否为可安装的更新版本：SemVer 2.0.0 严格高于 [installedVersion]，
 * 且声明了正数 `versionCode` 时不低于 [installedVersionCode]（避免系统安装器因版本倒退拒绝安装）。
 */
fun isUpdateEligible(
    manifest: UpdateManifest,
    installedVersion: String,
    installedVersionCode: Int,
): Boolean = isNewerSemVer(manifest.version, installedVersion) &&
    (manifest.versionCode <= 0 || manifest.versionCode >= installedVersionCode)

/** 校验字符串是否为 64 位十六进制 SHA-256 摘要。 */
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

/**
 * 按 Android 设备支持的 [supportedAbis] 优先级从 [assets] 中选出最匹配的 APK；
 * [supportedAbis] 为空（如非 Android 平台不支持直接安装 APK）时返回 `null`，绝不误选 Android `universal` 包。
 */
fun selectAssetForAbis(assets: List<UpdateAsset>, supportedAbis: Iterable<String>): UpdateAsset? {
    val abiList = supportedAbis.toList()
    if (assets.isEmpty() || abiList.isEmpty()) return null
    val byAbi = assets.associateBy { it.abi.lowercase() }
    return abiList.firstNotNullOfOrNull { abi -> byAbi[abi.lowercase()] }
        ?: byAbi[UniversalAbi]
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
 * 自定义代理未配置或格式不合法时回退为直连，避免错误配置阻断检查更新。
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
