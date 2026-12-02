package com.illustar0.teishucan.data

import android.content.Context
import android.os.Build
import co.touchlab.kermit.Logger
import com.illustar0.teishucan.BuildConfig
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
import com.illustar0.teishucan.platform.verifyUpdateApkArchive
import dagger.hilt.android.qualifiers.ApplicationContext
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
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.security.MessageDigest
import java.time.LocalDate
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

private val log = Logger.withTag("TeishuCan.Update")

private const val DownloadBufferBytes = 64 * 1024
private const val PercentScale = 100
private const val UpdateCacheDirectoryName = "updates"
private const val UpdateCheckCacheFileName = "update_check_cache.json"
private const val PartFileSuffix = ".part"
private const val ApkFileSuffix = ".apk"
private const val Sha256Algorithm = "SHA-256"

private val ManifestJson = Json { ignoreUnknownKeys = true }

class UpdateAssetUnavailableException : IOException("No matching APK asset found for this device")

class UpdateChecksumMismatchException(expected: String, actual: String) :
    IOException("APK SHA-256 mismatch: expected=$expected, actual=$actual")

/** 应用内下载任务结束时的单次事件。 */
sealed interface UpdateDownloadEvent {
    data class Finished(val version: String, val file: File) : UpdateDownloadEvent
    data object AssetUnavailable : UpdateDownloadEvent
    data class Failed(val cause: Exception) : UpdateDownloadEvent
}

@Serializable
internal data class UpdateCheckCache(
    val automaticCheckDate: String? = null,
    val availableForKey: String? = null,
)

/**
 * 负责通过 Ktor 拉取 `latest.json` 更新清单、校验 SemVer、按 ABI 流式下载 APK 并管理每日自动检查缓存。
 *
 * 下载任务运行在应用级 [scope] 中，离开关于页不会中断下载。
 */
@Singleton
class AppUpdateRepository internal constructor(
    private val httpClient: HttpClient,
    private val preferencesFlow: Flow<AppPreferences>,
    private val cacheStore: JsonDataStore<UpdateCheckCache>,
    private val updatesDir: File,
    private val supportedAbis: () -> List<String>,
    private val installedVersion: () -> String,
    private val installedVersionCode: () -> Int = { 0 },
    private val verifyApkArchive: (File) -> Unit = {},
    private val scope: CoroutineScope,
    private val ioDispatcher: CoroutineDispatcher,
) {
    @Inject
    constructor(
        @ApplicationContext context: Context,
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
        updatesDir = File(context.cacheDir, UpdateCacheDirectoryName),
        supportedAbis = { Build.SUPPORTED_ABIS.toList() },
        installedVersion = { BuildConfig.VERSION_NAME },
        installedVersionCode = { BuildConfig.VERSION_CODE },
        verifyApkArchive = { apk -> verifyUpdateApkArchive(context, apk) },
        scope = scope,
        ioDispatcher = ioDispatcher,
    )

    private val autoCheckMutex = Mutex()
    private val mutableDownload = MutableStateFlow<UpdateDownload?>(null)
    val downloadState: StateFlow<UpdateDownload?> = mutableDownload.asStateFlow()

    private val mutableEvents = MutableSharedFlow<UpdateDownloadEvent>(extraBufferCapacity = 1)
    val downloadEvents: SharedFlow<UpdateDownloadEvent> = mutableEvents.asSharedFlow()

    /** 当天首次进入时认领自动检查配额，避免同一自然日重复请求。 */
    suspend fun claimAutomaticCheck(date: LocalDate): Boolean = autoCheckMutex.withLock {
        val dateKey = date.toString()
        val current = cacheStore.data.first()
        if (current.automaticCheckDate == dateKey) return false
        try {
            cacheStore.update { it.copy(automaticCheckDate = dateKey) }
        } catch (cause: IOException) {
            log.w(cause) { "Could not persist automatic update check date: $cause" }
        }
        true
    }

    suspend fun cachedUpdateAvailable(date: LocalDate): Boolean =
        cacheStore.data.first().availableForKey == availabilityKey(date)

    suspend fun cacheAvailability(date: LocalDate, isAvailable: Boolean) {
        val nextKey = if (isAvailable) availabilityKey(date) else null
        try {
            cacheStore.update { it.copy(availableForKey = nextKey) }
        } catch (cause: IOException) {
            log.w(cause) { "Could not persist update availability cache: $cause" }
        }
    }

    /** 拉取并解析最新正式版清单；当远端 SemVer 严格高于本机版本时返回 [AppRelease]，否则返回 `null`。 */
    suspend fun checkForUpdate(): AppRelease? {
        val prefs = preferencesFlow.first()
        return checkForUpdate(prefs.githubUpdateChannel, prefs.customGithubProxyUrl)
    }

    suspend fun checkForUpdate(
        channel: GithubUpdateChannel,
        customProxyUrl: String,
    ): AppRelease? = withContext(ioDispatcher) {
        val requestUrl = resolveGithubUrl(UpdateManifestUrl, channel, customProxyUrl)
        log.i { "Checking app updates via $channel" }
        val response = httpClient.get(requestUrl) {
            header(HttpHeaders.Accept, "application/json")
        }
        ensureSecureSuccess(response)
        val manifest = ManifestJson.decodeFromString<UpdateManifest>(response.bodyAsText())
        val currentVersion = installedVersion()
        if (!isUpdateEligible(manifest, currentVersion, installedVersionCode())) {
            log.i { "App is up to date: local=$currentVersion, remote=${manifest.version}" }
            return@withContext null
        }
        val asset = selectAssetForAbis(manifest.assets, supportedAbis())
        log.i { "Update available: local=$currentVersion, remote=${manifest.version}, abi=${asset?.abi}" }
        AppRelease(
            version = manifest.version,
            tag = manifest.tag,
            notes = manifest.notes,
            releaseUrl = manifest.releaseUrl,
            asset = asset,
        )
    }

    /** 启动应用内流式下载；若已有下载进行中则忽略重复触发。 */
    fun startDownload(release: AppRelease): Boolean {
        if (mutableDownload.value?.isDownloading == true) return false
        mutableDownload.value = UpdateDownload(version = release.version, isDownloading = true)
        scope.launch {
            try {
                val prefs = preferencesFlow.first()
                val file = downloadApk(
                    release = release,
                    channel = prefs.githubUpdateChannel,
                    customProxyUrl = prefs.customGithubProxyUrl,
                ) { fraction ->
                    mutableDownload.value = UpdateDownload(
                        version = release.version,
                        progress = fraction,
                        isDownloading = true,
                    )
                }
                mutableDownload.value = UpdateDownload(version = release.version, progress = 1f, file = file)
                mutableEvents.emit(UpdateDownloadEvent.Finished(release.version, file))
            } catch (cause: CancellationException) {
                mutableDownload.value = null
                throw cause
            } catch (cause: UpdateAssetUnavailableException) {
                log.w(cause) { "Update asset unavailable for ${release.version}" }
                mutableDownload.value = null
                mutableEvents.emit(UpdateDownloadEvent.AssetUnavailable)
            } catch (cause: Exception) {
                log.e(cause) { "Update download failed for ${release.version}: $cause" }
                mutableDownload.value = null
                mutableEvents.emit(UpdateDownloadEvent.Failed(cause))
            }
        }
        return true
    }

    internal suspend fun downloadApk(
        release: AppRelease,
        channel: GithubUpdateChannel,
        customProxyUrl: String,
        onProgress: suspend (Float?) -> Unit,
    ): File = withContext(ioDispatcher) {
        val asset = release.asset ?: throw UpdateAssetUnavailableException()
        if (!updatesDir.exists() && !updatesDir.mkdirs()) {
            throw IOException("Could not create update cache directory: $updatesDir")
        }
        val targetFile = File(updatesDir, safeApkFileName(release.version))
        if (isVerifiedCachedApk(targetFile, asset)) {
            onProgress(1f)
            return@withContext targetFile
        }

        val downloadUrl = resolveGithubUrl(asset.url, channel, customProxyUrl)
        val partFile = File(updatesDir, "${targetFile.name}$PartFileSuffix")
        try {
            streamDownloadAndVerify(downloadUrl, asset, partFile, onProgress)
            verifyApkArchive(partFile)
            replaceWithDownloadedApk(partFile, targetFile)
            targetFile
        } catch (cause: Exception) {
            partFile.delete()
            throw cause
        }
    }

    private suspend fun streamDownloadAndVerify(
        downloadUrl: String,
        asset: UpdateAsset,
        partFile: File,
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

            val digest = MessageDigest.getInstance(Sha256Algorithm)
            val received = copyChannelToFile(
                channel = response.bodyAsChannel(),
                partFile = partFile,
                digest = digest,
                totalBytes = expectedBytes,
                onProgress = onProgress,
            )
            verifyDownloadedApk(
                received = received,
                expectedBytes = expectedBytes,
                expectedSha256 = asset.sha256,
                digest = digest,
            )
        }
    }

    private suspend fun copyChannelToFile(
        channel: ByteReadChannel,
        partFile: File,
        digest: MessageDigest,
        totalBytes: Long?,
        onProgress: suspend (Float?) -> Unit,
    ): Long {
        val buffer = ByteArray(DownloadBufferBytes)
        var received = 0L
        var reportedPercent = 0

        FileOutputStream(partFile).use { output ->
            while (true) {
                kotlin.coroutines.coroutineContext.ensureActive()
                val count = channel.readAvailable(buffer)
                if (count < 0) break
                if (count > 0) {
                    output.write(buffer, 0, count)
                    digest.update(buffer, 0, count)
                    received += count
                    reportedPercent = reportDownloadProgress(received, totalBytes, reportedPercent, onProgress)
                }
            }
        }
        return received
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
        digest: MessageDigest,
    ) {
        if (expectedBytes != null && received != expectedBytes) {
            throw IOException("Incomplete APK download: received=$received, expected=$expectedBytes")
        }
        val actual = digest.digest().toLowerHex()
        if (!isValidSha256Hex(expectedSha256) || !actual.equals(expectedSha256, ignoreCase = true)) {
            throw UpdateChecksumMismatchException(expected = expectedSha256, actual = actual)
        }
    }

    private fun replaceWithDownloadedApk(partFile: File, targetFile: File) {
        updatesDir.listFiles()?.forEach { existing ->
            if (existing != partFile && existing.name.endsWith(ApkFileSuffix)) {
                existing.delete()
            }
        }
        if (targetFile.exists()) targetFile.delete()
        if (!partFile.renameTo(targetFile)) {
            partFile.copyTo(targetFile, overwrite = true)
            partFile.delete()
        }
    }

    private fun isVerifiedCachedApk(file: File, asset: UpdateAsset): Boolean {
        if (!file.isFile) return false
        if (asset.size > 0L && file.length() != asset.size) return false
        if (!isValidSha256Hex(asset.sha256)) return false
        return runCatching { verifyApkArchive(file) }.isSuccess &&
            sha256Of(file).equals(asset.sha256, ignoreCase = true)
    }

    private fun availabilityKey(date: LocalDate): String = "$date/${installedVersion()}"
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

internal fun sha256Of(file: File): String {
    val digest = MessageDigest.getInstance(Sha256Algorithm)
    val buffer = ByteArray(DownloadBufferBytes)
    file.inputStream().use { input ->
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            digest.update(buffer, 0, count)
        }
    }
    return digest.digest().toLowerHex()
}

private fun ByteArray.toLowerHex(): String = joinToString(separator = "") { byte ->
    "%02x".format(Locale.ROOT, byte)
}
