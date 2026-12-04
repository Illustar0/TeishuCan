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
import com.illustar0.teishucan.domain.LatestRelease
import com.illustar0.teishucan.domain.UpdateAsset
import com.illustar0.teishucan.domain.UpdateDownload
import com.illustar0.teishucan.domain.UpdateOffer
import com.illustar0.teishucan.domain.UpdateState
import com.illustar0.teishucan.domain.isNewerSemVer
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
import io.ktor.client.request.header
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsChannel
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

class UpdateCheckException(cause: Throwable) : IOException(cause.toString(), cause)

class UpdateDownloadException(cause: Throwable) : IOException(cause.toString(), cause)

class UpdateChecksumMismatchException(expected: String, actual: String) :
    IOException("Update package SHA-256 mismatch: expected=$expected, actual=$actual")

/** 上次成功检查的时间，以及当时发现的比本机新的正式版。 */
@Serializable
internal data class UpdateCheckCache(
    val checkedAt: Instant? = null,
    val release: LatestRelease? = null,
)

/**
 * 通过 [releaseSource] 检查最新正式版、缓存已发现的新版本、在前台按周期自动检查，
 * 并按 [delivery] 下载、校验和安装本机能安装的安装包。
 *
 * 检查与下载均运行在应用级 [scope] 中，进出页面不会中断正在执行的请求或丢失更新状态。
 */
@SingleIn(AppScope::class)
class AppUpdateRepository internal constructor(
    private val httpClient: HttpClient,
    private val releaseSource: GithubReleaseSource,
    private val preferencesFlow: Flow<AppPreferences>,
    private val cacheStore: JsonDataStore<UpdateCheckCache>,
    private val updatesDir: Path,
    private val fileSystem: FileSystem,
    delivery: UpdateDelivery,
    private val installedVersion: () -> String,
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
        releaseSource = GithubReleaseSource(httpClient),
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

    /** GitHub API 限流时可以再次请求的时间。只保存在内存里：进程重启后最多多发一次请求，不值得为此改缓存格式。 */
    private val rateLimitedUntil = MutableStateFlow<Instant?>(null)

    /** 正在下载或已下载完的安装包属于哪个版本；只有和当前新版本一致时才出现在 [state] 里。 */
    private data class VersionedDownload(val version: String, val download: UpdateDownload)

    private val currentDownload = MutableStateFlow<VersionedDownload?>(null)

    /** 是否正在检查，以及当前可升级的正式版和它的下载进度；已是最新版本或尚未发现更新时没有新版本。 */
    val state: StateFlow<UpdateState> = combine(
        checkTracker.isRefreshing,
        cacheStore.data.map { cache -> cache.release?.toEligibleReleaseOrNull() },
        currentDownload,
    ) { isChecking, release, download ->
        val offer = release?.let { offered ->
            val offeredDownload = download?.takeIf { it.version == offered.version }?.download
            UpdateOffer(release = offered, download = offeredDownload)
        }
        UpdateState(isChecking = isChecking, offer = offer)
    }.stateIn(scope, SharingStarted.Eagerly, UpdateState())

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
        val eligible = current.release?.toEligibleReleaseOrNull()
        if (current.release != null && eligible == null) {
            clearStaleCachedRelease()
            cleanupObsoleteFiles(keep = null)
        }
        val isAutoCheckEnabled = preferencesFlow.first().isAutoUpdateCheckEnabled
        if (!isAutoCheckEnabled || !isStaleTimestamp(current.checkedAt, clock.now(), AutomaticCheckInterval)) {
            if (current.release != null || current.checkedAt != null) {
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

    /**
     * 查询并核对最新正式版；若已有检查正在执行，则直接复用该请求。
     *
     * GitHub API 限流期间不发请求，直接抛出 [UpdateRateLimitedException]。
     */
    suspend fun checkForUpdate(): AppRelease? {
        rateLimitedUntil.value?.takeIf { clock.now() < it }?.let { retryAt ->
            log.i { "Skipped update check: GitHub API rate limited until $retryAt" }
            throw UpdateRateLimitedException(retryAt)
        }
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

    /** 在应用内流式下载当前新版本的安装包；没有新版本、没有可安装的安装包或已有下载进行中时忽略。 */
    fun startDownload() {
        val release = state.value.offer?.release ?: return
        if (release.asset == null) return
        downloadLock.withLock {
            if (downloadJob?.isActive == true) return
            currentDownload.value = VersionedDownload(release.version, UpdateDownload.InProgress())
            downloadJob = scope.launch {
                var prefs = AppPreferences()
                try {
                    prefs = preferencesFlow.first()
                    val file = downloadPackage(
                        release = release,
                        channel = prefs.githubUpdateChannel,
                        customProxyUrl = prefs.customGithubProxyUrl,
                    ) { fraction ->
                        currentDownload.value = VersionedDownload(release.version, UpdateDownload.InProgress(fraction))
                    }
                    currentDownload.value = VersionedDownload(release.version, UpdateDownload.Ready(file))
                } catch (cause: CancellationException) {
                    currentDownload.value = null
                    throw cause
                } catch (cause: Exception) {
                    log.w {
                        "Could not download update package for ${release.version} via ${prefs.githubUpdateChannel}: " +
                            cause.sanitizedSummary(prefs.customGithubProxyUrl)
                    }
                    currentDownload.value = null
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
        val startedAt = TimeSource.Monotonic.markNow()
        log.i { "Started update check" }
        val latest = try {
            withContext(ioDispatcher) { releaseSource.latest() }
        } catch (cause: CancellationException) {
            throw cause
        } catch (cause: Exception) {
            if (cause is UpdateRateLimitedException) {
                rateLimitedUntil.value = cause.retryAt
            }
            log.w { "Could not check for app updates: $cause" }
            throw cause
        }
        val release = latest.toEligibleReleaseOrNull()
        val elapsed = startedAt.elapsedNow()
        if (release != null) {
            log.i {
                "Finished update check in $elapsed: found ${release.version} (package=${release.asset?.name ?: "none"})"
            }
        } else {
            log.i {
                "Finished update check in $elapsed: up to date at ${installedVersion()} (remote=${latest.version})"
            }
        }
        val checkedAt = clock.now()
        try {
            cacheStore.update {
                UpdateCheckCache(
                    checkedAt = checkedAt,
                    release = latest.takeIf { release != null },
                )
            }
        } catch (cause: IOException) {
            log.w(cause) { "Could not save update check cache: $cause" }
        }
        cleanupObsoleteFiles(keep = release)
        return release
    }

    private fun LatestRelease.toEligibleReleaseOrNull(): AppRelease? {
        if (!isNewerSemVer(version, installedVersion())) return null
        return AppRelease(
            version = version,
            tag = tag,
            notes = notes,
            releaseUrl = releaseUrl,
            asset = selfInstall?.let { selectPackage(assets, version, it.packageSuffixes) },
        )
    }

    private suspend fun clearStaleCachedRelease() {
        try {
            cacheStore.update { it.copy(release = null) }
            log.i { "Cleared stale cached release" }
        } catch (cause: IOException) {
            log.w(cause) { "Could not clear stale cached release: $cause" }
        }
    }

    /** 删掉下载残片和 [keep] 以外的安装包；删掉了别的版本时，它的下载状态随之作废。 */
    private suspend fun cleanupObsoleteFiles(keep: AppRelease?) {
        val keepFileName = keep?.asset?.let(::cachedPackageFileName)
        val hasDeleted = deleteIdleCachedFiles { name -> name != keepFileName }
        if (hasDeleted && currentDownload.value?.version != keep?.version) {
            currentDownload.value = null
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

internal fun ensureSecureSuccess(response: HttpResponse) {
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
