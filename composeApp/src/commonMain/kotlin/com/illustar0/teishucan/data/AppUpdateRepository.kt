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
import com.illustar0.teishucan.domain.LatestRelease
import com.illustar0.teishucan.domain.UpdateDownload
import com.illustar0.teishucan.domain.UpdateOffer
import com.illustar0.teishucan.domain.UpdateState
import com.illustar0.teishucan.domain.isNewerSemVer
import com.illustar0.teishucan.platform.GeneratedAppBuildInfo
import com.illustar0.teishucan.platform.PlatformFeature
import com.illustar0.teishucan.platform.UpdateEngine
import com.illustar0.teishucan.platform.UpdateInstallResult
import com.illustar0.teishucan.platform.UpdateVerificationException
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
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
import okio.IOException

private val log = Logger.withTag("TeishuCan.Update")

private val AutomaticCheckInterval = 24.hours
private const val UpdateCheckCacheFileName = "update_check_cache.json"

class UpdateCheckException(cause: Throwable) : IOException(cause.toString(), cause)

class UpdateDownloadException(cause: Throwable) : IOException(cause.toString(), cause)

/** 上次成功检查的时间，以及当时发现的比本机新的正式版。 */
@Serializable
internal data class UpdateCheckCache(
    val checkedAt: Instant? = null,
    val release: LatestRelease? = null,
)

/**
 * 协调跨平台应用更新的周期检查、结果缓存、并发去重与下载安装状态。
 *
 * 具体的版本查询、下载校验与安装动作委托给平台注入的 [UpdateEngine]；
 * 由外部商店或系统包管理器接管更新的平台提供 [PlatformFeature.Unavailable]，本仓库静默停用。
 */
@SingleIn(AppScope::class)
class AppUpdateRepository internal constructor(
    engineFeature: PlatformFeature<UpdateEngine>,
    private val preferencesFlow: Flow<AppPreferences>,
    private val cacheStore: JsonDataStore<UpdateCheckCache>,
    private val installedVersion: () -> String,
    private val clock: Clock = Clock.System,
    private val scope: CoroutineScope,
    private val ioDispatcher: CoroutineDispatcher,
) {
    @Inject
    constructor(
        engine: PlatformFeature<UpdateEngine>,
        preferences: AppPreferencesRepository,
        stores: JsonDataStoreFactory,
        @ApplicationScope scope: CoroutineScope,
        @IoDispatcher ioDispatcher: CoroutineDispatcher,
    ) : this(
        engineFeature = engine,
        preferencesFlow = preferences.preferences,
        cacheStore = stores.create(
            name = UpdateCheckCacheFileName,
            defaultValue = UpdateCheckCache(),
            serializer = UpdateCheckCache.serializer(),
        ),
        installedVersion = { GeneratedAppBuildInfo.VERSION_NAME },
        scope = scope,
        ioDispatcher = ioDispatcher,
    )

    private val engine: UpdateEngine? = (engineFeature as? PlatformFeature.Available)?.api
    private val selfInstall: UpdateEngine.SelfInstall? = engine as? UpdateEngine.SelfInstall

    /** 当前运行环境是否由应用自身负责更新检查；外部商店接管时为 `false`。 */
    val isSupported: Boolean = engine != null

    /** 能否在应用内下载并安装新版本；不能时只提示新版本并引导用户前往发布页。 */
    val isSelfInstallSupported: Boolean = selfInstall != null

    private val checkMutex = Mutex()
    private val downloadLock = PlatformLock()
    private val checkTracker = RefreshTracker()
    private var inFlightCheck: Deferred<Result<AppRelease?>>? = null
    private var downloadJob: Job? = null

    /** 远端 API 限流时可以再次请求的时间。只保存在内存中，进程重启后最多多发一次请求。 */
    private val rateLimitedUntil = MutableStateFlow<Instant?>(null)

    /** 正在下载或已下载就绪的安装包属于哪个版本；只有和当前新版本一致时才出现在 [state] 中。 */
    private data class VersionedDownload(val version: String, val download: UpdateDownload)

    private val currentDownload = MutableStateFlow<VersionedDownload?>(null)

    /** 是否正在检查，以及当前可升级的正式版和它的下载进度；已是最新版本、尚未发现更新或由外部接管时无新版本。 */
    val state: StateFlow<UpdateState> = if (!isSupported) {
        MutableStateFlow(UpdateState())
    } else {
        combine(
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
    }

    /** 后台下载安装包等操作失败后等待界面提示的异常，跨页面进出保留。 */
    val failure = PendingFailure()

    /** 应用进入前台或重新开启自动检查时清理旧安装包缓存，并在距离上次成功核对超过 [AutomaticCheckInterval] 时静默检查更新。 */
    fun checkOnForeground(isForeground: Flow<Boolean>) {
        if (!isSupported) return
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
        if (!isSupported) return
        val current = cacheStore.data.first()
        val eligible = current.release?.toEligibleReleaseOrNull()
        val keptLatest = current.release.takeIf { eligible != null }
        if (current.release != null && eligible == null) {
            clearStaleCachedRelease()
            cleanupObsoleteCache(keep = null)
        }
        val isAutoCheckEnabled = preferencesFlow.first().isAutoUpdateCheckEnabled
        if (!isAutoCheckEnabled || !isStaleTimestamp(current.checkedAt, clock.now(), AutomaticCheckInterval)) {
            if (current.release != null || current.checkedAt != null) {
                cleanupObsoleteCache(keep = keptLatest)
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
            cleanupObsoleteCache(keep = keptLatest)
        }
    }

    /**
     * 查询并核对最新正式版；若已有检查正在执行，则直接复用该请求。
     *
     * GitHub API 限流期间不发请求，直接抛出 [UpdateRateLimitedException]。
     */
    suspend fun checkForUpdate(): AppRelease? {
        val activeEngine = engine ?: return null
        rateLimitedUntil.value?.takeIf { clock.now() < it }?.let { retryAt ->
            log.i { "Skipped update check: API rate limited until $retryAt" }
            throw UpdateRateLimitedException(retryAt)
        }
        val deferred = checkMutex.withLock {
            inFlightCheck?.takeIf { it.isActive } ?: scope.async {
                checkTracker.track {
                    try {
                        Result.success(fetchAndCacheUpdate(activeEngine))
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

    /** 在应用内下载当前新版本的安装包；没有新版本、当前设备无可用包或已有下载进行中时忽略。 */
    fun startDownload() {
        val installer = selfInstall ?: return
        val offered = state.value.offer?.release ?: return
        if (!offered.isPackageAvailable) return
        downloadLock.withLock {
            if (downloadJob?.isActive == true) return
            currentDownload.value = VersionedDownload(offered.version, UpdateDownload.InProgress())
            downloadJob = scope.launch {
                runDownload(installer, offered)
            }
        }
    }

    /** 启动已下载就绪的安装流程；只能在 [isSelfInstallSupported] 为 `true` 时调用。 */
    fun install(): UpdateInstallResult {
        val installer = checkNotNull(selfInstall) { "This platform cannot install update packages" }
        return try {
            installer.install()
        } catch (cause: UpdateVerificationException) {
            currentDownload.value = null
            throw cause
        }
    }

    private suspend fun runDownload(installer: UpdateEngine.SelfInstall, offered: AppRelease) {
        var prefs = AppPreferences()
        try {
            prefs = preferencesFlow.first()
            val cachedLatest = cacheStore.data.first().release
                ?.takeIf { it.version == offered.version }
                ?: LatestRelease(
                    version = offered.version,
                    tag = offered.tag,
                    notes = offered.notes,
                    releaseUrl = offered.releaseUrl,
                )
            installer.download(cachedLatest, prefs) { fraction ->
                currentDownload.value = VersionedDownload(offered.version, UpdateDownload.InProgress(fraction))
            }
            currentDownload.value = VersionedDownload(offered.version, UpdateDownload.Ready)
        } catch (cause: CancellationException) {
            currentDownload.value = null
            throw cause
        } catch (cause: Exception) {
            log.w {
                "Could not download update package for ${offered.version} via ${prefs.githubUpdateChannel}: " +
                    cause.sanitizedSummary(prefs.customGithubProxyUrl)
            }
            currentDownload.value = null
            val reported = cause as? UpdateVerificationException ?: UpdateDownloadException(cause)
            failure.capture { throw reported }
        }
    }

    private suspend fun fetchAndCacheUpdate(activeEngine: UpdateEngine): AppRelease? {
        val startedAt = TimeSource.Monotonic.markNow()
        log.i { "Started update check" }
        val latest = try {
            withContext(ioDispatcher) { activeEngine.latestRelease() }
        } catch (cause: CancellationException) {
            throw cause
        } catch (cause: Exception) {
            if (cause is UpdateRateLimitedException) {
                rateLimitedUntil.value = cause.retryAt
            }
            log.w { "Could not check for app updates: $cause" }
            throw cause
        }
        val release = latest?.toEligibleReleaseOrNull()
        val elapsed = startedAt.elapsedNow()
        if (release != null) {
            log.i {
                "Finished update check in $elapsed: found ${release.version} " +
                    "(packageAvailable=${release.isPackageAvailable})"
            }
        } else {
            log.i {
                "Finished update check in $elapsed: up to date at ${installedVersion()} " +
                    "(remote=${latest?.version ?: "none"})"
            }
        }
        val keptLatest = latest.takeIf { release != null }
        val checkedAt = clock.now()
        try {
            cacheStore.update {
                UpdateCheckCache(
                    checkedAt = checkedAt,
                    release = keptLatest,
                )
            }
        } catch (cause: IOException) {
            log.w(cause) { "Could not save update check cache: $cause" }
        }
        cleanupObsoleteCache(keep = keptLatest)
        return release
    }

    private fun LatestRelease.toEligibleReleaseOrNull(): AppRelease? {
        if (!isSupported || !isNewerSemVer(version, installedVersion())) return null
        return AppRelease(
            version = version,
            tag = tag,
            notes = notes,
            releaseUrl = releaseUrl,
            isPackageAvailable = selfInstall?.hasInstallablePackage(this) == true,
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

    private suspend fun cleanupObsoleteCache(keep: LatestRelease?) {
        val installer = selfInstall ?: return
        val isDownloading = downloadLock.withLock { downloadJob?.isActive == true }
        if (isDownloading) return
        installer.cleanupCache(keep)
        if (currentDownload.value?.version != keep?.version) {
            currentDownload.value = null
        }
    }
}

/** 抹除自定义代理地址前缀，避免私有代理域名或路径随网络异常写入日志。 */
private fun Throwable.sanitizedSummary(customProxyUrl: String): String {
    val summary = toString()
    val prefix = customProxyUrl.trim().trimEnd('/')
    return if (prefix.isNotEmpty()) summary.replace(prefix, "<custom-proxy>") else summary
}
