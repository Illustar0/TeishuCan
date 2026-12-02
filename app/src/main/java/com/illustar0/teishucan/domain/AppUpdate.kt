package com.illustar0.teishucan.domain

import io.github.z4kn4fein.semver.Version
import io.github.z4kn4fein.semver.VersionFormatException
import kotlinx.serialization.Serializable

const val UpdateManifestUrl = "https://github.com/Illustar0/TeishuCan/releases/latest/download/latest.json"
const val UniversalAbi = "universal"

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
