package com.illustar0.teishucan.platform

import co.touchlab.kermit.Logger
import com.illustar0.teishucan.domain.AppPreferences
import com.illustar0.teishucan.domain.GithubUpdateChannel
import com.illustar0.teishucan.domain.LatestRelease
import com.illustar0.teishucan.domain.isNewerSemVer
import com.illustar0.teishucan.domain.resolveGithubUrl
import com.illustar0.teishucan.domain.selectPackage
import dev.nucleusframework.core.runtime.Platform
import dev.nucleusframework.nativehttp.NativeHttpClient.withNativeSsl
import dev.nucleusframework.updater.NucleusUpdater
import dev.nucleusframework.updater.UpdateInfo
import dev.nucleusframework.updater.UpdateResult
import dev.nucleusframework.updater.exception.ChecksumException
import dev.nucleusframework.updater.exception.UpdateException
import dev.nucleusframework.updater.provider.UpdateProvider
import java.io.File
import java.net.http.HttpClient
import java.time.Duration
import kotlin.concurrent.Volatile
import okio.IOException

private val log = Logger.withTag("TeishuCan.Update")

private const val GithubOwner = "Illustar0"
private const val GithubRepo = "TeishuCan"
private const val GithubOriginPrefix = "https://github.com/"
private const val GithubReleasesBaseUrl = "https://github.com/$GithubOwner/$GithubRepo/releases"
private const val ReleaseTagUrlPrefix = "$GithubReleasesBaseUrl/tag/"
private const val LatestChannel = "latest"
private const val UpdaterConnectTimeoutSeconds = 15L
private const val PercentScale = 100.0

internal data class ReleaseDownloadTarget(
    val tag: String,
    val channel: GithubUpdateChannel = GithubUpdateChannel.Official,
    val customProxyUrl: String = "",
)

/**
 * 按已知的 Release 标签与用户更新源直接拼接 Nucleus 元数据与安装包地址的 [UpdateProvider]。
 *
 * 桌面端通过 `api.github.com` 发现新版本后，下载阶段凭已获知的 [ReleaseDownloadTarget.tag]
 * 直接构造 `latest-*.yml`、`.blockmap` 与安装包地址，并统一经 [resolveGithubUrl] 走用户选择的代理源，
 * 避免直连国内连通性不佳的 `github.com` 或 `objects.githubusercontent.com`。
 */
internal class ChanneledGitHubProvider(
    private val releasesBaseUrl: String = GithubReleasesBaseUrl,
) : UpdateProvider {
    @Volatile
    var target: ReleaseDownloadTarget? = null

    override fun getUpdateMetadataUrl(channel: String, platform: Platform): String {
        val fileName = metadataFileName(channel, platform)
        val currentTarget = target
        val base = releasesBaseUrl.trimEnd('/')
        val rawUrl = if (currentTarget != null && currentTarget.tag.isNotBlank()) {
            "$base/download/${currentTarget.tag}/$fileName"
        } else {
            "$base/latest/download/$fileName"
        }
        return rewriteUrl(rawUrl, currentTarget)
    }

    override fun getDownloadUrl(fileName: String, version: String): String {
        val assetName = fileName.substringAfterLast('/').replace(' ', '-')
        val currentTarget = target
        val tag = currentTarget?.tag?.takeIf(String::isNotBlank) ?: "v${version.removePrefix("v")}"
        val rawUrl = "${releasesBaseUrl.trimEnd('/')}/download/$tag/$assetName"
        return rewriteUrl(rawUrl, currentTarget)
    }

    private fun rewriteUrl(rawUrl: String, currentTarget: ReleaseDownloadTarget?): String {
        if (currentTarget == null || !rawUrl.startsWith(GithubOriginPrefix, ignoreCase = true)) {
            return rawUrl
        }
        return resolveGithubUrl(
            rawUrl = rawUrl,
            channel = currentTarget.channel,
            customProxyUrl = currentTarget.customProxyUrl,
        )
    }
}

internal fun metadataFileName(channel: String, platform: Platform): String = when (platform) {
    Platform.MacOS -> "$channel-mac.yml"
    Platform.Linux -> "$channel-linux.yml"
    Platform.Windows, Platform.Unknown -> "$channel.yml"
}

internal fun desktopArchSuffix(osArch: String): String {
    val normalized = osArch.lowercase()
    return if ("aarch64" in normalized || "arm64" in normalized) "arm64" else "x64"
}

/** 判断 [release] 的发布资产中是否包含当前桌面系统与 CPU 架构所需的 Nucleus 自更新清单及安装包。 */
internal fun isDesktopPackageAvailable(
    release: LatestRelease,
    platform: Platform,
    osArch: String,
): Boolean {
    val expectedMetadata = metadataFileName(LatestChannel, platform)
    if (release.assets.none { it.name == expectedMetadata }) return false
    if (platform == Platform.MacOS) {
        val zipSuffix = "macos-${desktopArchSuffix(osArch)}.zip"
        return selectPackage(release.assets, release.version, listOf(zipSuffix)) != null
    }
    return true
}

internal fun createDesktopNucleusUpdater(provider: UpdateProvider): NucleusUpdater {
    val jdkHttpClient = HttpClient.newBuilder()
        .followRedirects(HttpClient.Redirect.NORMAL)
        .connectTimeout(Duration.ofSeconds(UpdaterConnectTimeoutSeconds))
        .withNativeSsl()
        .build()
    return NucleusUpdater {
        currentVersion = GeneratedAppBuildInfo.VERSION_NAME
        this.provider = provider
        httpClient = jdkHttpClient
    }
}

/** 桌面端基于 [NucleusUpdater] 的自更新引擎：检测走 GitHub API，下载阶段经代理拉取 `.yml`、差分块与安装包并重启安装。 */
internal class NucleusUpdateEngine(
    private val updater: NucleusUpdater,
    private val provider: ChanneledGitHubProvider,
    private val fetchGithubRelease: suspend () -> LatestRelease?,
) : UpdateEngine.SelfInstall {
    @Volatile
    private var cachedBypassedInfo: UpdateInfo? = null

    @Volatile
    private var preparedFile: File? = null

    init {
        updater.consumeUpdateEvent()?.let { event ->
            log.i { "Completed desktop update: ${event.previousVersion} -> ${event.newVersion} (${event.updateLevel})" }
        }
        updater.consumeInstallFailure()?.let { failure ->
            log.w {
                "Previous desktop update install failed (version=${failure.version}, " +
                    "exitCode=${failure.exitCode}): ${failure.output}"
            }
        }
    }

    private fun isBypassedFeed(): Boolean = updater.simulation != null || updater.feedOverride != null

    override suspend fun latestRelease(): LatestRelease? {
        if (!isBypassedFeed()) {
            cachedBypassedInfo = null
            return fetchGithubRelease()
        }
        return when (val result = updater.checkForUpdates()) {
            is UpdateResult.NotAvailable -> {
                cachedBypassedInfo = null
                null
            }

            is UpdateResult.Error -> throw result.exception.toIoException()

            is UpdateResult.Available -> {
                cachedBypassedInfo = result.info
                val normalizedVersion = result.info.version.removePrefix("v")
                val tag = "v$normalizedVersion"
                LatestRelease(
                    version = result.info.version,
                    tag = tag,
                    releaseUrl = "$ReleaseTagUrlPrefix$tag",
                )
            }
        }
    }

    override fun hasInstallablePackage(release: LatestRelease): Boolean =
        isBypassedFeed() || isDesktopPackageAvailable(
            release = release,
            platform = Platform.Current,
            osArch = System.getProperty("os.arch").orEmpty(),
        )

    override suspend fun download(
        release: LatestRelease,
        preferences: AppPreferences,
        onProgress: suspend (Float?) -> Unit,
    ) {
        val pendingRestart = updater.pendingRestartVersion.value
        if (pendingRestart != null && !isNewerSemVer(release.version, pendingRestart)) {
            preparedFile = null
            onProgress(1f)
            return
        }
        val normalizedVersion = release.version.removePrefix("v")
        provider.target = ReleaseDownloadTarget(
            tag = release.tag.ifBlank { "v$normalizedVersion" },
            channel = preferences.githubUpdateChannel,
            customProxyUrl = preferences.customGithubProxyUrl,
        )
        val info = if (isBypassedFeed()) {
            cachedBypassedInfo?.takeIf { it.version == release.version } ?: resolveUpdateInfo(release.version)
        } else {
            resolveUpdateInfo(release.version)
        }
        verifyManifestVersion(info, normalizedVersion)
        preparedFile = null
        try {
            updater.downloadUpdate(info).collect { progress ->
                val fraction = if (progress.totalBytes > 0L) {
                    (progress.percent / PercentScale).toFloat().coerceIn(0f, 1f)
                } else {
                    null
                }
                onProgress(fraction)
                progress.file?.let { staged -> preparedFile = staged }
            }
        } catch (cause: UpdateException) {
            throw cause.toIoException()
        }
        if (preparedFile == null) {
            throw IOException("Nucleus updater completed without staging a package")
        }
    }

    override fun install(): UpdateInstallResult {
        if (updater.restartToInstalledVersion()) {
            return UpdateInstallResult.InstallerOpened
        }
        val installerFile = preparedFile?.takeIf(File::exists)
            ?: throw UpdateVerificationException("Prepared update package is missing")
        updater.installAndRestart(installerFile)
        return UpdateInstallResult.InstallerOpened
    }

    private suspend fun resolveUpdateInfo(version: String): UpdateInfo = when (val result = updater.checkForUpdates()) {
        is UpdateResult.Available -> {
            if (isBypassedFeed()) {
                cachedBypassedInfo = result.info
            }
            result.info
        }

        is UpdateResult.NotAvailable -> throw IOException("Update $version is no longer available")

        is UpdateResult.Error -> throw result.exception.toIoException()
    }

    private fun verifyManifestVersion(info: UpdateInfo, expectedVersion: String) {
        if (info.version.removePrefix("v") != expectedVersion) {
            throw UpdateVerificationException(
                "Update manifest version mismatch: expected=$expectedVersion, actual=${info.version}",
            )
        }
    }

    private fun UpdateException.toIoException(): IOException = when (this) {
        is ChecksumException -> UpdateVerificationException(message ?: "Update checksum mismatch", this)
        else -> IOException(message ?: "Desktop update failed", this)
    }
}
