package com.illustar0.teishucan.data

import co.touchlab.kermit.Logger
import com.illustar0.teishucan.concurrency.PendingFailure
import com.illustar0.teishucan.concurrency.PlatformLock
import com.illustar0.teishucan.concurrency.RefreshTracker
import com.illustar0.teishucan.concurrency.withLock
import com.illustar0.teishucan.di.ApplicationScope
import com.illustar0.teishucan.di.IoDispatcher
import com.illustar0.teishucan.domain.AppPreferences
import com.illustar0.teishucan.domain.AppRelease
import com.illustar0.teishucan.domain.GithubUpdateChannel
import com.illustar0.teishucan.domain.UpdateAsset
import com.illustar0.teishucan.domain.UpdateDownload
import com.illustar0.teishucan.domain.UpdateManifest
import com.illustar0.teishucan.domain.UpdateManifestUrl
import com.illustar0.teishucan.domain.isUpdateEligible
import com.illustar0.teishucan.domain.isValidSha256Hex
import com.illustar0.teishucan.domain.resolveGithubUrl
import com.illustar0.teishucan.domain.selectAssetForAbis
import com.illustar0.teishucan.platform.InvalidUpdateApkException
import com.illustar0.teishucan.platform.PlatformEnvironment
import com.illustar0.teishucan.platform.UpdateInstaller
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsChannel
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.URLProtocol
import io.ktor.http.contentLength
import io.ktor.http.isSuccess
import io.ktor.utils.io.ByteReadChannel
import io.ktor.utils.io.readAvailable
import kotlin.time.Clock
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant
import kotlin.time.TimeSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okio.FileSystem
import okio.HashingSink
import okio.HashingSource
import okio.IOException
import okio.Path
import okio.blackholeSink
import okio.buffer
import okio.use

private val log = Logger.withTag("TeishuCan.Update")

private val AutomaticCheckInterval = 24.hours
private const val DownloadBufferBytes = 64 * 1024
private const val PercentScale = 100
private const val UpdateCacheDirectoryName = "updates"
private const val UpdateCheckCacheFileName = "update_check_cache.json"
private const val PartFileSuffix = ".part"
private const val ApkFileSuffix = ".apk"

private val ManifestJson = Json { ignoreUnknownKeys = true }

class UpdateCheckException(cause: Throwable) : IOException(cause.toString(), cause)

class UpdateDownloadException(cause: Throwable) : IOException(cause.toString(), cause)

class UpdateChecksumMismatchException(expected: String, actual: String) :
    IOException("APK SHA-256 mismatch: expected=$expected, actual=$actual")

@Serializable
internal data class UpdateCheckCache(
    val checkedAt: Instant? = null,
    val manifest: UpdateManifest? = null,
)

/**
 * 负责拉取 `latest.json` 更新清单、维护已发现的新版本缓存、在应用进入前台时按周期自动检查，以及按 ABI 流式下载和校验安装包。
 *
 * 检查与下载任务均运行在应用级 [scope] 中，进出页面不会中断在途请求或丢失已知更新状态。
 */
@SingleIn(AppScope::class)
class AppUpdateRepository internal constructor(
    private val httpClient: HttpClient,
    private val preferencesFlow: Flow<AppPreferences>,
    private val cacheStore: JsonDataStore<UpdateCheckCache>,
    private val updatesDir: Path,
    private val fileSystem: FileSystem,
    private val supportedAbis: () -> List<String>,
    private val installedVersion: () -> String,
    private val installedVersionCode: () -> Int = { 0 },
    private val verifyApkArchive: (Path) -> Unit = {},
    private val clock: Clock = Clock.System,
    private val scope: CoroutineScope,
    private val ioDispatcher: CoroutineDispatcher,
) {
    @Inject
    constructor(
        environment: PlatformEnvironment,
        installer: UpdateInstaller,
        httpClient: HttpClient,
        preferences: AppPreferencesRepository,
        stores: JsonDataStoreFactory,
        @ApplicationScope scope: CoroutineScope,
        @IoDispatcher ioDispatcher: CoroutineDispatcher,
    ) : this(
        httpClient = httpClient,
        preferencesFlow = preferences.preferences,
        cacheStore = stores.create(
            name = UpdateCheckCacheFileName,
            defaultValue = UpdateCheckCache(),
            serializer = UpdateCheckCache.serializer(),
        ),
        updatesDir = environment.storagePaths.cacheDir / UpdateCacheDirectoryName,
        fileSystem = environment.fileSystem,
        supportedAbis = environment::supportedUpdateAbis,
        installedVersion = { environment.buildInfo.versionName },
        installedVersionCode = { environment.buildInfo.versionCode },
        verifyApkArchive = installer::verifyArchive,
        scope = scope,
        ioDispatcher = ioDispatcher,
    )

    private val checkMutex = Mutex()
    private val downloadLock = PlatformLock()
    private val checkTracker = RefreshTracker()
    private var inFlightCheck: Deferred<Result<AppRelease?>>? = null
    private var downloadJob: Job? = null

    private val mutableDownload = MutableStateFlow<UpdateDownload?>(null)
    val downloadState: StateFlow<UpdateDownload?> = mutableDownload.asStateFlow()

    val isChecking: StateFlow<Boolean> = checkTracker.isRefreshing

    /** 当前可升级的目标正式版；已安装最新版本或尚未发现更新时为 `null`。 */
    val availableRelease: StateFlow<AppRelease?> = cacheStore.data
        .map { cache -> cache.manifest?.toEligibleReleaseOrNull() }
        .stateIn(scope, SharingStarted.Eagerly, null)

    val isUpdateAvailable: StateFlow<Boolean> = availableRelease
        .map { it != null }
        .stateIn(scope, SharingStarted.Eagerly, false)

    /** 手动检查更新或后台下载安装包失败时等待界面提示的失败。 */
    val failure = PendingFailure()

    /** 应用进入前台或重新开启自动检查时清理已安装过的旧安装包，并在距离上次成功核对超过 [AutomaticCheckInterval] 时静默检查更新。 */
    fun checkOnForeground(isForeground: Flow<Boolean>) {
        scope.launch {
            combine(
                isForeground.distinctUntilChanged(),
                preferencesFlow.map { it.isAutoUpdateCheckEnabled }.distinctUntilChanged(),
            ) { foreground, autoCheckEnabled -> foreground to autoCheckEnabled }
                .distinctUntilChanged()
                .collect { (foreground, _) ->
                    if (foreground) {
                        checkIfStale()
                    }
                }
        }
    }

    internal suspend fun checkIfStale() {
        val current = cacheStore.data.first()
        val eligible = current.manifest?.toEligibleReleaseOrNull()
        if (current.manifest != null && eligible == null) {
            clearStaleCachedManifest()
            cleanupObsoleteFiles(keepVersion = null)
        }
        val isAutoCheckEnabled = preferencesFlow.first().isAutoUpdateCheckEnabled
        if (!isAutoCheckEnabled || !isStaleTimestamp(current.checkedAt, clock.now(), AutomaticCheckInterval)) {
            if (current.manifest != null || current.checkedAt != null) {
                cleanupObsoleteFiles(keepVersion = eligible?.version)
            }
            return
        }
        log.i { "Checking stale update state: app entered foreground" }
        try {
            checkForUpdate()
        } catch (cause: CancellationException) {
            throw cause
        } catch (_: Exception) {
            // 自动检查失败不打扰用户，保留上次已知结果并在下次进入前台时重试。
            cleanupPartFiles()
        }
    }

    /** 拉取并核对最新正式版清单；已有在途检查时直接复用同一请求。 */
    suspend fun checkForUpdate(): AppRelease? {
        val deferred = checkMutex.withLock {
            inFlightCheck?.takeIf { it.isActive } ?: scope.async {
                checkTracker.track {
                    try {
                        Result.success(fetchAndCacheUpdate())
                    } catch (cause: CancellationException) {
                        throw cause
                    } catch (cause: Exception) {
                        Result.failure(cause)
                    }
                }
            }.also { inFlightCheck = it }
        }
        return deferred.await().getOrThrow()
    }

    suspend fun checkForUpdate(
        channel: GithubUpdateChannel,
        customProxyUrl: String,
    ): AppRelease? = fetchManifest(channel, customProxyUrl).toEligibleReleaseOrNull()

    /** 启动应用内流式下载；若已有下载进行中则忽略重复触发。 */
    fun startDownload(release: AppRelease) {
        if (release.asset == null) return
        downloadLock.withLock {
            if (downloadJob?.isActive == true) return
            mutableDownload.value = UpdateDownload.InProgress(version = release.version)
            downloadJob = scope.launch {
                var prefs = AppPreferences()
                try {
                    prefs = preferencesFlow.first()
                    val file = downloadApk(
                        release = release,
                        channel = prefs.githubUpdateChannel,
                        customProxyUrl = prefs.customGithubProxyUrl,
                    ) { fraction ->
                        mutableDownload.value = UpdateDownload.InProgress(
                            version = release.version,
                            progress = fraction,
                        )
                    }
                    mutableDownload.value = UpdateDownload.Ready(version = release.version, file = file)
                } catch (cause: CancellationException) {
                    mutableDownload.value = null
                    throw cause
                } catch (cause: Exception) {
                    log.w {
                        "Could not download update APK for ${release.version} via ${prefs.githubUpdateChannel}: " +
                            cause.sanitizedSummary(prefs.customGithubProxyUrl)
                    }
                    mutableDownload.value = null
                    val reported = when (cause) {
                        is UpdateChecksumMismatchException,
                        is InvalidUpdateApkException,
                        -> cause

                        else -> UpdateDownloadException(cause)
                    }
                    failure.capture { throw reported }
                }
            }
        }
    }

    private suspend fun fetchAndCacheUpdate(): AppRelease? {
        val prefs = preferencesFlow.first()
        val startedAt = TimeSource.Monotonic.markNow()
        log.i { "Started update check via ${prefs.githubUpdateChannel}" }
        val manifest = try {
            fetchManifest(prefs.githubUpdateChannel, prefs.customGithubProxyUrl)
        } catch (cause: CancellationException) {
            throw cause
        } catch (cause: Exception) {
            log.w {
                "Could not check for app updates via ${prefs.githubUpdateChannel}: " +
                    cause.sanitizedSummary(prefs.customGithubProxyUrl)
            }
            throw cause
        }
        val release = manifest.toEligibleReleaseOrNull()
        val elapsed = startedAt.elapsedNow()
        if (release != null) {
            log.i {
                "Finished update check in $elapsed: found ${release.version} (abi=${release.asset?.abi ?: "none"})"
            }
        } else {
            log.i {
                "Finished update check in $elapsed: up to date at ${installedVersion()} (remote=${manifest.version})"
            }
        }
        val checkedAt = clock.now()
        try {
            cacheStore.update {
                UpdateCheckCache(
                    checkedAt = checkedAt,
                    manifest = manifest.takeIf { release != null },
                )
            }
        } catch (cause: IOException) {
            log.w(cause) { "Could not save update check cache: $cause" }
        }
        cleanupObsoleteFiles(keepVersion = release?.version)
        return release
    }

    private suspend fun fetchManifest(
        channel: GithubUpdateChannel,
        customProxyUrl: String,
    ): UpdateManifest = withContext(ioDispatcher) {
        val requestUrl = resolveGithubUrl(UpdateManifestUrl, channel, customProxyUrl)
        val response = httpClient.get(requestUrl) {
            header(HttpHeaders.Accept, "application/json")
        }
        ensureSecureSuccess(response)
        ManifestJson.decodeFromString<UpdateManifest>(response.bodyAsText())
    }

    private fun UpdateManifest.toEligibleReleaseOrNull(): AppRelease? {
        if (!isUpdateEligible(this, installedVersion(), installedVersionCode())) return null
        return AppRelease(
            version = version,
            tag = tag,
            notes = notes,
            releaseUrl = releaseUrl,
            asset = selectAssetForAbis(assets, supportedAbis()),
        )
    }

    private suspend fun clearStaleCachedManifest() {
        try {
            cacheStore.update { it.copy(manifest = null) }
            log.i { "Cleared stale cached update manifest" }
        } catch (cause: IOException) {
            log.w(cause) { "Could not clear stale update manifest: $cause" }
        }
    }

    private suspend fun cleanupObsoleteFiles(keepVersion: String?) = withContext(ioDispatcher) {
        val isDownloading = downloadLock.withLock { downloadJob?.isActive == true }
        if (isDownloading || fileSystem.metadataOrNull(updatesDir)?.isDirectory != true) return@withContext
        val keepFileName = keepVersion?.let(::safeApkFileName)
        fileSystem.listOrNull(updatesDir)?.forEach { path ->
            val shouldDelete = path.name.endsWith(PartFileSuffix) ||
                (path.name.endsWith(ApkFileSuffix) && path.name != keepFileName)
            if (shouldDelete) {
                fileSystem.delete(path, mustExist = false)
                log.i { "Deleted obsolete cached update file ${path.name}" }
                if (mutableDownload.value?.version != keepVersion) {
                    mutableDownload.value = null
                }
            }
        }
    }

    private suspend fun cleanupPartFiles() = withContext(ioDispatcher) {
        val isDownloading = downloadLock.withLock { downloadJob?.isActive == true }
        if (isDownloading || fileSystem.metadataOrNull(updatesDir)?.isDirectory != true) return@withContext
        fileSystem.listOrNull(updatesDir)?.forEach { path ->
            if (path.name.endsWith(PartFileSuffix)) {
                fileSystem.delete(path, mustExist = false)
                log.i { "Deleted obsolete cached update file ${path.name}" }
            }
        }
    }

    internal suspend fun downloadApk(
        release: AppRelease,
        channel: GithubUpdateChannel,
        customProxyUrl: String,
        onProgress: suspend (Float?) -> Unit,
    ): Path = withContext(ioDispatcher) {
        val asset = requireNotNull(release.asset) { "Missing APK asset for ${release.version}" }
        fileSystem.createDirectories(updatesDir)
        val targetFile = updatesDir / safeApkFileName(release.version)
        if (isVerifiedCachedApk(targetFile, asset)) {
            log.i { "Reused cached update APK for ${release.version} (${asset.abi})" }
            onProgress(1f)
            return@withContext targetFile
        }

        val downloadUrl = resolveGithubUrl(asset.url, channel, customProxyUrl)
        val partFile = updatesDir / "${targetFile.name}$PartFileSuffix"
        val startedAt = TimeSource.Monotonic.markNow()
        log.i { "Started update APK download for ${release.version} (${asset.abi}) via $channel" }
        try {
            streamDownloadAndVerify(downloadUrl, asset, partFile, onProgress)
            verifyApkArchive(partFile)
            replaceWithDownloadedApk(partFile, targetFile)
            log.i { "Finished update APK download for ${release.version} in ${startedAt.elapsedNow()}" }
            targetFile
        } catch (cause: Exception) {
            fileSystem.delete(partFile, mustExist = false)
            throw cause
        }
    }

    private suspend fun streamDownloadAndVerify(
        downloadUrl: String,
        asset: UpdateAsset,
        partFile: Path,
        onProgress: suspend (Float?) -> Unit,
    ) {
        httpClient.prepareGet(downloadUrl) {
            header(HttpHeaders.Accept, "application/octet-stream")
            header(HttpHeaders.AcceptEncoding, "identity")
        }.execute { response ->
            ensureSecureSuccess(response)
            val expectedBytes = asset.size.takeIf { it > 0L }
                ?: response.contentLength()?.takeIf { it > 0L }
            onProgress(if (expectedBytes != null) 0f else null)

            val (received, actualSha256) = copyChannelToFile(
                channel = response.bodyAsChannel(),
                partFile = partFile,
                totalBytes = expectedBytes,
                onProgress = onProgress,
            )
            verifyDownloadedApk(
                received = received,
                expectedBytes = expectedBytes,
                expectedSha256 = asset.sha256,
                actualSha256 = actualSha256,
            )
        }
    }

    private suspend fun copyChannelToFile(
        channel: ByteReadChannel,
        partFile: Path,
        totalBytes: Long?,
        onProgress: suspend (Float?) -> Unit,
    ): Pair<Long, String> {
        val buffer = ByteArray(DownloadBufferBytes)
        var received = 0L
        var reportedPercent = 0

        val hashingSink = HashingSink.sha256(fileSystem.sink(partFile))
        hashingSink.buffer().use { output ->
            while (true) {
                kotlin.coroutines.coroutineContext.ensureActive()
                val count = channel.readAvailable(buffer)
                if (count < 0) break
                if (count > 0) {
                    output.write(buffer, 0, count)
                    received += count
                    reportedPercent = reportDownloadProgress(received, totalBytes, reportedPercent, onProgress)
                }
            }
        }
        return received to hashingSink.hash.hex()
    }

    private suspend fun reportDownloadProgress(
        received: Long,
        totalBytes: Long?,
        reportedPercent: Int,
        onProgress: suspend (Float?) -> Unit,
    ): Int {
        if (totalBytes == null) return reportedPercent
        val percent = (received * PercentScale / totalBytes).toInt().coerceAtMost(PercentScale)
        if (percent == reportedPercent) return reportedPercent
        onProgress(percent / PercentScale.toFloat())
        return percent
    }

    private fun verifyDownloadedApk(
        received: Long,
        expectedBytes: Long?,
        expectedSha256: String,
        actualSha256: String,
    ) {
        if (expectedBytes != null && received != expectedBytes) {
            throw IOException("Incomplete APK download: received=$received, expected=$expectedBytes")
        }
        if (!isValidSha256Hex(expectedSha256) || !actualSha256.equals(expectedSha256, ignoreCase = true)) {
            throw UpdateChecksumMismatchException(expected = expectedSha256, actual = actualSha256)
        }
    }

    private fun replaceWithDownloadedApk(partFile: Path, targetFile: Path) {
        fileSystem.listOrNull(updatesDir)?.forEach { existing ->
            if (existing != partFile && existing.name.endsWith(ApkFileSuffix)) {
                fileSystem.delete(existing, mustExist = false)
            }
        }
        fileSystem.delete(targetFile, mustExist = false)
        fileSystem.atomicMove(partFile, targetFile)
    }

    private fun isVerifiedCachedApk(file: Path, asset: UpdateAsset): Boolean {
        val meta = fileSystem.metadataOrNull(file) ?: return false
        if (!meta.isRegularFile) return false
        if (asset.size > 0L && meta.size != asset.size) return false
        if (!isValidSha256Hex(asset.sha256)) return false
        return runCatching { verifyApkArchive(file) }.isSuccess &&
            sha256Of(file, fileSystem).equals(asset.sha256, ignoreCase = true)
    }
}

private fun ensureSecureSuccess(response: HttpResponse) {
    if (!response.status.isSuccess()) {
        throw IOException("HTTP ${response.status.value}")
    }
    if (response.call.request.url.protocol != URLProtocol.HTTPS) {
        throw IOException("HTTPS required")
    }
}

private fun safeApkFileName(version: String): String {
    val sanitized = version.replace(Regex("[^A-Za-z0-9._+-]"), "_")
    return "TeishuCan-$sanitized$ApkFileSuffix"
}

internal fun sha256Of(file: Path, fileSystem: FileSystem): String {
    val hashingSource = HashingSource.sha256(fileSystem.source(file))
    hashingSource.buffer().use { source ->
        source.readAll(blackholeSink())
    }
    return hashingSource.hash.hex()
}

/** 抹除自定义代理地址前缀，避免私有代理域名或路径随网络异常写入日志。 */
private fun Throwable.sanitizedSummary(customProxyUrl: String): String {
    val summary = toString()
    val prefix = customProxyUrl.trim().trimEnd('/')
    return if (prefix.isNotEmpty()) summary.replace(prefix, "<custom-proxy>") else summary
}
