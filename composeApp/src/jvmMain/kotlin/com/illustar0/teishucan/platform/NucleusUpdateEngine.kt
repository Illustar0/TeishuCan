package com.illustar0.teishucan.platform

import co.touchlab.kermit.Logger
import com.illustar0.teishucan.domain.AppPreferences
import com.illustar0.teishucan.domain.GithubUpdateChannel
import com.illustar0.teishucan.domain.LatestRelease
import com.illustar0.teishucan.domain.resolveGithubUrl
import dev.nucleusframework.core.runtime.Platform
import dev.nucleusframework.nativehttp.NativeHttpClient.withNativeSsl
import dev.nucleusframework.updater.NucleusUpdater
import dev.nucleusframework.updater.UpdateFile
import dev.nucleusframework.updater.UpdateInfo
import dev.nucleusframework.updater.UpdateResult
import dev.nucleusframework.updater.exception.ChecksumException
import dev.nucleusframework.updater.exception.UpdateException
import dev.nucleusframework.updater.provider.GitHubProvider
import dev.nucleusframework.updater.provider.UpdateProvider
import java.io.File
import java.net.http.HttpClient
import java.time.Duration
import kotlin.concurrent.Volatile
import kotlinx.coroutines.CancellationException
import okio.IOException

private val log = Logger.withTag("TeishuCan.Update")

private const val GithubOwner = "Illustar0"
private const val GithubRepo = "TeishuCan"
private const val GithubOriginPrefix = "https://github.com/"
private const val ReleaseTagUrlPrefix = "https://github.com/$GithubOwner/$GithubRepo/releases/tag/"
private const val UpdaterConnectTimeoutSeconds = 15L
private const val PercentScale = 100.0

/**
 * 始终按正式版通道解析 `latest-*.yml` 的 [UpdateProvider] 包装器。
 *
 * 开发构建的版本号形如 `1.1.0-dev.61+gd06cf44`，`NucleusUpdater` 默认会因其中的 `-dev`
 * 去查询名为 `dev` 的 GitHub 预发布通道并报未找到版本；固定以 `allowPrerelease = false` 查询最新正式版后，
 * `NucleusUpdater` 仍会按 SemVer 规则比较远端正式版与当前开发版（`1.1.0 > 1.1.0-dev.61 > 1.0.0`）。
 */
internal class StableChannelGitHubProvider(
    private val delegate: UpdateProvider = GitHubProvider(owner = GithubOwner, repo = GithubRepo),
) : UpdateProvider {
    override fun getUpdateMetadataUrl(channel: String, platform: Platform): String =
        delegate.getUpdateMetadataUrl(channel, platform)

    override fun getDownloadUrl(fileName: String, version: String): String =
        delegate.getDownloadUrl(fileName, version)

    override fun getDownloadUrl(fileName: String, version: String, metadataUrl: String): String =
        delegate.getDownloadUrl(fileName, version, metadataUrl)

    override fun authHeaders(): Map<String, String> = delegate.authHeaders()

    override fun getBlockMapUrl(fileUrl: String): String = delegate.getBlockMapUrl(fileUrl)

    override fun getSignatureUrl(fileUrl: String): String = delegate.getSignatureUrl(fileUrl)

    override fun resolveMetadataUrl(
        channel: String,
        platform: Platform,
        httpClient: HttpClient,
    ): String = delegate.resolveMetadataUrl(channel, platform, httpClient)

    override fun resolveMetadataUrl(
        channel: String,
        platform: Platform,
        httpClient: HttpClient,
        currentVersion: String,
        allowPrerelease: Boolean,
    ): String = delegate.resolveMetadataUrl(
        channel = channel,
        platform = platform,
        httpClient = httpClient,
        currentVersion = currentVersion,
        allowPrerelease = false,
    )
}

internal fun createDesktopNucleusUpdater(): NucleusUpdater {
    val jdkHttpClient = HttpClient.newBuilder()
        .followRedirects(HttpClient.Redirect.NORMAL)
        .connectTimeout(Duration.ofSeconds(UpdaterConnectTimeoutSeconds))
        .withNativeSsl()
        .build()
    return NucleusUpdater {
        currentVersion = GeneratedAppBuildInfo.VERSION_NAME
        provider = StableChannelGitHubProvider()
        httpClient = jdkHttpClient
    }
}

/** 按用户选择的更新源改写 GitHub 原始产物地址；本地测试源与非 GitHub 地址保持原样。 */
internal fun UpdateInfo.withDownloadChannel(
    channel: GithubUpdateChannel,
    customProxyUrl: String,
): UpdateInfo {
    fun UpdateFile.rewrite(): UpdateFile =
        if (url.startsWith(GithubOriginPrefix, ignoreCase = true)) {
            copy(url = resolveGithubUrl(url, channel, customProxyUrl))
        } else {
            this
        }
    return copy(
        files = files.map(UpdateFile::rewrite),
        currentFile = currentFile.rewrite(),
    )
}

/** 桌面端基于 [NucleusUpdater] 的自更新引擎，负责 `.yml` 检查、差分下载、SHA-512 校验与重启安装。 */
internal class NucleusUpdateEngine(
    private val updater: NucleusUpdater,
    private val fetchGithubRelease: suspend () -> LatestRelease?,
) : UpdateEngine.SelfInstall {
    @Volatile
    private var cachedInfo: UpdateInfo? = null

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

    override suspend fun latestRelease(): LatestRelease? = when (val result = updater.checkForUpdates()) {
        is UpdateResult.NotAvailable -> {
            cachedInfo = null
            null
        }

        is UpdateResult.Error -> throw result.exception.toIoException()

        is UpdateResult.Available -> {
            cachedInfo = result.info
            buildLatestRelease(result.info)
        }
    }

    override fun hasInstallablePackage(release: LatestRelease): Boolean = true

    override suspend fun download(
        release: LatestRelease,
        preferences: AppPreferences,
        onProgress: suspend (Float?) -> Unit,
    ) {
        val baseInfo = cachedInfo?.takeIf { it.version == release.version }
            ?: resolveUpdateInfo(release.version)
        val channeledInfo = baseInfo.withDownloadChannel(
            channel = preferences.githubUpdateChannel,
            customProxyUrl = preferences.customGithubProxyUrl,
        )
        preparedFile = null
        try {
            updater.downloadUpdate(channeledInfo).collect { progress ->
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

    private suspend fun buildLatestRelease(info: UpdateInfo): LatestRelease {
        val normalizedVersion = info.version.removePrefix("v")
        val fallbackTag = "v$normalizedVersion"
        val fallbackUrl = "$ReleaseTagUrlPrefix$fallbackTag"
        val github = if (updater.simulation == null && updater.feedOverride == null) {
            fetchGithubReleaseBestEffort(normalizedVersion)
        } else {
            null
        }
        return LatestRelease(
            version = info.version,
            tag = github?.tag?.ifBlank { fallbackTag } ?: fallbackTag,
            notes = github?.notes.orEmpty(),
            releaseUrl = github?.releaseUrl?.ifBlank { fallbackUrl } ?: fallbackUrl,
        )
    }

    private suspend fun fetchGithubReleaseBestEffort(expectedVersion: String): LatestRelease? = try {
        fetchGithubRelease()?.takeIf { it.version.removePrefix("v") == expectedVersion }
    } catch (cause: CancellationException) {
        throw cause
    } catch (cause: Exception) {
        log.i { "Proceeding without GitHub release notes: $cause" }
        null
    }

    private suspend fun resolveUpdateInfo(version: String): UpdateInfo = when (val result = updater.checkForUpdates()) {
        is UpdateResult.Available -> {
            cachedInfo = result.info
            result.info
        }

        is UpdateResult.NotAvailable -> throw IOException("Update $version is no longer available")

        is UpdateResult.Error -> throw result.exception.toIoException()
    }

    private fun UpdateException.toIoException(): IOException = when (this) {
        is ChecksumException -> UpdateVerificationException(message ?: "Update checksum mismatch", this)
        else -> IOException(message ?: "Desktop update failed", this)
    }
}
