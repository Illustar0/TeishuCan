package com.illustar0.teishucan.data

import co.touchlab.kermit.Logger
import com.illustar0.teishucan.concurrency.PlatformLock
import com.illustar0.teishucan.concurrency.withLock
import com.illustar0.teishucan.domain.AppPreferences
import com.illustar0.teishucan.domain.LatestRelease
import com.illustar0.teishucan.domain.UpdateAsset
import com.illustar0.teishucan.domain.isValidSha256Hex
import com.illustar0.teishucan.domain.resolveGithubUrl
import com.illustar0.teishucan.domain.selectPackage
import com.illustar0.teishucan.platform.PlatformEnvironment
import com.illustar0.teishucan.platform.UpdateEngine
import com.illustar0.teishucan.platform.UpdateInstallResult
import com.illustar0.teishucan.platform.UpdateVerificationException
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
import kotlin.time.TimeSource
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okio.FileSystem
import okio.HashingSink
import okio.HashingSource
import okio.IOException
import okio.Path
import okio.blackholeSink
import okio.buffer
import okio.use

private val log = Logger.withTag("TeishuCan.Update")

private const val DownloadBufferBytes = 64 * 1024
private const val PercentScale = 100
private const val UpdateCacheDirectoryName = "updates"
private const val PartFileSuffix = ".part"

/** 本地安装包的匹配后缀、安装前核验与系统安装器调用。 */
interface LocalPackageInstaller {
    /**
     * 本机能安装的发布文件名后缀，按偏好排列，如 `arm64-v8a.apk`、`universal.apk`。
     *
     * 发布文件名的格式为 `TeishuCan-<版本号>-<后缀>`。
     */
    val packageSuffixes: List<String>

    /** 确认已下载的 [file] 是本应用可以安装的更新包，否则抛出 [UpdateVerificationException]。 */
    fun verify(file: Path)

    fun install(file: Path): UpdateInstallResult
}

/** 仅通过 GitHub Releases API 查询最新版本，引导用户前往浏览器下载。 */
internal class GithubReleasePageEngine(
    private val releaseSource: GithubReleaseSource,
) : UpdateEngine.ReleasePage {
    override suspend fun latestRelease(): LatestRelease = releaseSource.latest()
}

/** 通过 GitHub Releases API 发现更新，并流式下载、校验 SHA-256 与调用本地安装器完成自更新。 */
internal class GithubPackageUpdateEngine(
    private val httpClient: HttpClient,
    private val releaseSource: GithubReleaseSource,
    private val updatesDir: Path,
    private val fileSystem: FileSystem,
    private val installer: LocalPackageInstaller,
    private val ioDispatcher: CoroutineDispatcher,
) : UpdateEngine.SelfInstall {
    private val stateLock = PlatformLock()
    private var isDownloading: Boolean = false
    private var preparedPackage: Path? = null

    override suspend fun latestRelease(): LatestRelease = releaseSource.latest()

    override fun hasInstallablePackage(release: LatestRelease): Boolean =
        selectPackage(release.assets, release.version, installer.packageSuffixes) != null

    override suspend fun download(
        release: LatestRelease,
        preferences: AppPreferences,
        onProgress: suspend (Float?) -> Unit,
    ) {
        withContext(ioDispatcher) {
            val asset = requireNotNull(selectPackage(release.assets, release.version, installer.packageSuffixes)) {
                "Missing update package for ${release.version}"
            }
            stateLock.withLock { isDownloading = true }
            try {
                val downloaded = downloadPackage(asset, preferences, onProgress)
                stateLock.withLock { preparedPackage = downloaded }
            } finally {
                stateLock.withLock { isDownloading = false }
            }
        }
    }

    override fun install(): UpdateInstallResult {
        val packageFile = stateLock.withLock { preparedPackage }
        if (packageFile == null || fileSystem.metadataOrNull(packageFile)?.isRegularFile != true) {
            stateLock.withLock { preparedPackage = null }
            throw UpdateVerificationException("Prepared update package is missing")
        }
        return installer.install(packageFile)
    }

    override suspend fun cleanupCache(keep: LatestRelease?) {
        withContext(ioDispatcher) {
            val activeDownload = stateLock.withLock { isDownloading }
            if (activeDownload || fileSystem.metadataOrNull(updatesDir)?.isDirectory != true) return@withContext
            val keepFileName = keep
                ?.let { selectPackage(it.assets, it.version, installer.packageSuffixes) }
                ?.let(::cachedPackageFileName)
            val obsolete = fileSystem.listOrNull(updatesDir).orEmpty().filter { it.name != keepFileName }
            obsolete.forEach { path ->
                fileSystem.delete(path, mustExist = false)
                log.i { "Deleted obsolete cached update file ${path.name}" }
            }
            if (obsolete.isNotEmpty()) {
                stateLock.withLock {
                    if (preparedPackage?.name != keepFileName) {
                        preparedPackage = null
                    }
                }
            }
        }
    }

    private suspend fun downloadPackage(
        asset: UpdateAsset,
        preferences: AppPreferences,
        onProgress: suspend (Float?) -> Unit,
    ): Path {
        fileSystem.createDirectories(updatesDir)
        val targetFile = updatesDir / cachedPackageFileName(asset)
        if (isVerifiedCachedPackage(targetFile, asset)) {
            log.i { "Reused cached update package ${asset.name}" }
            onProgress(1f)
            return targetFile
        }

        val downloadUrl = resolveGithubUrl(
            rawUrl = asset.url,
            channel = preferences.githubUpdateChannel,
            customProxyUrl = preferences.customGithubProxyUrl,
        )
        val partFile = updatesDir / "${targetFile.name}$PartFileSuffix"
        val startedAt = TimeSource.Monotonic.markNow()
        log.i { "Started update package download for ${asset.name} via ${preferences.githubUpdateChannel}" }
        return try {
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
            throw UpdateVerificationException(
                "Update package SHA-256 mismatch: expected=$expectedSha256, actual=$actualSha256",
            )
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

    private fun isVerifiedCachedPackage(file: Path, asset: UpdateAsset): Boolean {
        val meta = fileSystem.metadataOrNull(file) ?: return false
        if (!meta.isRegularFile) return false
        if (asset.size > 0L && meta.size != asset.size) return false
        if (!isValidSha256Hex(asset.sha256)) return false
        return runCatching { installer.verify(file) }.isSuccess &&
            sha256Of(file, fileSystem).equals(asset.sha256, ignoreCase = true)
    }
}

internal fun createGithubPackageUpdateEngine(
    environment: PlatformEnvironment,
    httpClient: HttpClient,
    installer: LocalPackageInstaller,
    ioDispatcher: CoroutineDispatcher,
): GithubPackageUpdateEngine = GithubPackageUpdateEngine(
    httpClient = httpClient,
    releaseSource = GithubReleaseSource(httpClient),
    updatesDir = environment.storagePaths.cacheDir / UpdateCacheDirectoryName,
    fileSystem = environment.fileSystem,
    installer = installer,
    ioDispatcher = ioDispatcher,
)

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
