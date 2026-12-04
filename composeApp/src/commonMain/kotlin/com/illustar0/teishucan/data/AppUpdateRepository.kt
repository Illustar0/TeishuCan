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
import com.illustar0.teishucan.domain.selectPackage
import com.illustar0.teishucan.platform.GeneratedAppBuildInfo
import com.illustar0.teishucan.platform.InvalidUpdateApkException
import com.illustar0.teishucan.platform.PlatformEnvironment
import com.illustar0.teishucan.platform.UpdateDelivery
import com.illustar0.teishucan.platform.UpdateInstallResult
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

private val ManifestJson = Json { ignoreUnknownKeys = true }

class UpdateCheckException(cause: Throwable) : IOException(cause.toString(), cause)

class UpdateDownloadException(cause: Throwable) : IOException(cause.toString(), cause)

class UpdateChecksumMismatchException(expected: String, actual: String) :
    IOException("Update package SHA-256 mismatch: expected=$expected, actual=$actual")

@Serializable
internal data class UpdateCheckCache(
    val checkedAt: Instant? = null,
    val manifest: UpdateManifest? = null,
)

/**
 * 拉取 `latest.json` 更新清单、缓存已发现的新版本、在前台按周期自动检查，
 * 并按 [delivery] 下载、校验和安装本机能安装的安装包。
 *
 * 检查与下载均运行在应用级 [scope] 中，进出页面不会中断正在执行的请求或丢失更新状态。
 */
@SingleIn(AppScope::class)
class AppUpdateRepository internal constructor(
    private val httpClient: HttpClient,
    private val preferencesFlow: Flow<AppPreferences>,
    private val cacheStore: JsonDataStore<UpdateCheckCache>,
    private val updatesDir: Path,
    private val fileSystem: FileSystem,
    private val delivery: UpdateDelivery,
    private val installedVersion: () -> String,
    private val installedVersionCode: () -> Int = { 0 },
    private val clock: Clock = Clock.System,
    private val scope: CoroutineScope,
    private val ioDispatcher: CoroutineDispatcher,
) {
    @Inject
    constructor(
        environment: PlatformEnvironment,
        delivery: UpdateDelivery,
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
        delivery = delivery,
        installedVersion = { GeneratedAppBuildInfo.VERSION_NAME },
        installedVersionCode = { GeneratedAppBuildInfo.VERSION_CODE },
        scope = scope,
        ioDispatcher = ioDispatcher,
    )

    private val selfInstall = delivery as? UpdateDelivery.SelfInstall

    /** 能否在应用内下载并安装新版本；不能时只提示新版本并引导用户去 Release 页面。 */
    val isSelfInstallSupported: Boolean = selfInstall != null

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

    /** 后台下载安装包等操作失败后等待界面提示的异常，跨页面进出保留。 */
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
            cleanupObsoleteFiles(keep = null)
        }
        val isAutoCheckEnabled = preferencesFlow.first().isAutoUpdateCheckEnabled
        if (!isAutoCheckEnabled || !isStaleTimestamp(current.checkedAt, clock.now(), AutomaticCheckInterval)) {
            if (current.manifest != null || current.checkedAt != null) {
                cleanupObsoleteFiles(keep = eligible)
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
            deleteIdleCachedFiles { it.endsWith(PartFileSuffix) }
        }
    }

    /** 拉取并核对最新版本清单；若已有检查正在执行，则直接复用该请求。 */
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
                    val file = downloadPackage(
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
                        "Could not download update package for ${release.version} via ${prefs.githubUpdateChannel}: " +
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

    /** 把已下载的 [file] 交给系统安装器；只能在 [isSelfInstallSupported] 为 `true` 时调用。 */
    fun install(file: Path): UpdateInstallResult =
        checkNotNull(selfInstall) { "This platform cannot install update packages" }.install(file)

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
                "Finished update check in $elapsed: found ${release.version} (package=${release.asset?.name ?: "none"})"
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
        cleanupObsoleteFiles(keep = release)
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
            asset = selfInstall?.let { selectPackage(assets, version, it.packageSuffixes) },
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

    /** 删掉下载残片和 [keep] 以外的安装包；删掉了别的版本时，它的下载状态随之作废。 */
    private suspend fun cleanupObsoleteFiles(keep: AppRelease?) {
        val keepFileName = keep?.asset?.let(::cachedPackageFileName)
        val hasDeleted = deleteIdleCachedFiles { name -> name != keepFileName }
        if (hasDeleted && mutableDownload.value?.version != keep?.version) {
            mutableDownload.value = null
        }
    }

    private suspend fun deleteIdleCachedFiles(shouldDelete: (fileName: String) -> Boolean): Boolean =
        withContext(ioDispatcher) {
            val isDownloading = downloadLock.withLock { downloadJob?.isActive == true }
            if (isDownloading || fileSystem.metadataOrNull(updatesDir)?.isDirectory != true) return@withContext false
            val obsolete = fileSystem.listOrNull(updatesDir).orEmpty().filter { shouldDelete(it.name) }
            obsolete.forEach { path ->
                fileSystem.delete(path, mustExist = false)
                log.i { "Deleted obsolete cached update file ${path.name}" }
            }
            obsolete.isNotEmpty()
        }

    internal suspend fun downloadPackage(
        release: AppRelease,
        channel: GithubUpdateChannel,
        customProxyUrl: String,
        onProgress: suspend (Float?) -> Unit,
    ): Path = withContext(ioDispatcher) {
        val installer = checkNotNull(selfInstall) { "This platform cannot install update packages" }
        val asset = requireNotNull(release.asset) { "Missing update package for ${release.version}" }
        fileSystem.createDirectories(updatesDir)
        val targetFile = updatesDir / cachedPackageFileName(asset)
        if (isVerifiedCachedPackage(targetFile, asset, installer)) {
            log.i { "Reused cached update package ${asset.name}" }
            onProgress(1f)
            return@withContext targetFile
        }

        val downloadUrl = resolveGithubUrl(asset.url, channel, customProxyUrl)
        val partFile = updatesDir / "${targetFile.name}$PartFileSuffix"
        val startedAt = TimeSource.Monotonic.markNow()
        log.i { "Started update package download for ${asset.name} via $channel" }
        try {
            streamDownloadAndVerify(downloadUrl, asset, partFile, onProgress)
            installer.verify(partFile)
            replaceWithDownloadedPackage(partFile, targetFile)
            log.i { "Finished update package download for ${asset.name} in ${startedAt.elapsedNow()}" }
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
            verifyDownloadedPackage(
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

    private fun verifyDownloadedPackage(
        received: Long,
        expectedBytes: Long?,
        expectedSha256: String,
        actualSha256: String,
    ) {
        if (expectedBytes != null && received != expectedBytes) {
            throw IOException("Incomplete update package download: received=$received, expected=$expectedBytes")
        }
        if (!isValidSha256Hex(expectedSha256) || !actualSha256.equals(expectedSha256, ignoreCase = true)) {
            throw UpdateChecksumMismatchException(expected = expectedSha256, actual = actualSha256)
        }
    }

    private fun replaceWithDownloadedPackage(partFile: Path, targetFile: Path) {
        fileSystem.listOrNull(updatesDir)?.forEach { existing ->
            if (existing != partFile) {
                fileSystem.delete(existing, mustExist = false)
            }
        }
        fileSystem.atomicMove(partFile, targetFile)
    }

    private fun isVerifiedCachedPackage(
        file: Path,
        asset: UpdateAsset,
        installer: UpdateDelivery.SelfInstall,
    ): Boolean {
        val meta = fileSystem.metadataOrNull(file) ?: return false
        if (!meta.isRegularFile) return false
        if (asset.size > 0L && meta.size != asset.size) return false
        if (!isValidSha256Hex(asset.sha256)) return false
        return runCatching { installer.verify(file) }.isSuccess &&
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

/** 缓存文件沿用发布文件名，其中可能来自远端的字符只保留安全的部分。 */
private fun cachedPackageFileName(asset: UpdateAsset): String = asset.name.replace(Regex("[^A-Za-z0-9._+-]"), "_")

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
