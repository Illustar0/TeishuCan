package com.illustar0.teishucan.data

import android.content.Context
import android.os.Build
import co.touchlab.kermit.DefaultFormatter
import co.touchlab.kermit.LogWriter
import co.touchlab.kermit.Logger
import co.touchlab.kermit.Message
import co.touchlab.kermit.Severity
import co.touchlab.kermit.Tag
import co.touchlab.kermit.io.RollingFileLogWriter
import co.touchlab.kermit.io.RollingFileLogWriterConfig
import com.illustar0.teishucan.BuildConfig
import com.illustar0.teishucan.di.ApplicationScope
import com.illustar0.teishucan.di.IoDispatcher
import com.illustar0.teishucan.domain.AppPreferences
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.concurrent.atomics.AtomicBoolean
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.time.Clock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.datetime.format
import kotlinx.datetime.format.DateTimeComponents
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem

private val log = Logger.withTag("TeishuCan.Logs")

internal const val LogsDirectoryName = "logs"
internal const val LogExportsSubdirName = "exports"
internal const val LogFileBaseName = "teishucan"
internal const val ExportLogFilePrefix = "teishucan-log-"
private const val LogFileSuffix = ".log"
private const val FatalCrashTag = "TeishuCan.Crash"

private const val DefaultRollOnSizeBytes = 1024L * 1024L
private const val DefaultMaxLogFiles = 2
private const val DefaultStartupBufferLimit = 128

private val ExportTimestampFormatter = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss", Locale.ROOT)
private val UnsafeFileNameChars = Regex("[^A-Za-z0-9._-]")

class LogExportException(cause: Throwable) : IOException(cause)

/** 导出日志开头附带的应用版本与设备环境摘要，对应 Issue 反馈所需的基础诊断信息，不含账号数据。 */
internal data class DiagnosticHeader(
    val versionName: String,
    val versionCode: Int,
    val androidRelease: String,
    val sdkInt: Int,
    val device: String,
    val supportedAbis: List<String>,
) {
    fun formatBlock(): String = buildString {
        append("# TeishuCan ").append(versionName).append(" (").append(versionCode).append(")\n")
        append("# Android ").append(androidRelease).append(" (SDK ").append(sdkInt).append(")\n")
        append("# Device ").append(device).append('\n')
        append("# ABIs ").append(supportedAbis.joinToString()).append('\n')
    }
}

/**
 * 在 [AppPreferences] 读出前暂存冷启动早期的日志，偏好就绪后按开关状态转发给 [RollingFileLogWriter] 或直接静默丢弃。
 */
class FileLogWriter internal constructor(
    private val startupBufferLimit: Int = DefaultStartupBufferLimit,
) : LogWriter() {
    private data class BufferedEntry(
        val severity: Severity,
        val message: String,
        val tag: String,
        val throwable: Throwable?,
    )

    private val lock = Any()
    private val startupBuffer = ArrayDeque<BufferedEntry>()

    @Volatile
    private var isAccepting: Boolean = true
    private var isResolved: Boolean = false

    @Volatile
    private var delegate: LogWriter? = null

    init {
        require(startupBufferLimit > 0) { "startupBufferLimit must be positive" }
    }

    override fun isLoggable(tag: String, severity: Severity): Boolean = isAccepting

    override fun log(severity: Severity, message: String, tag: String, throwable: Throwable?) {
        if (!isAccepting) return
        delegate?.let { activeWriter ->
            activeWriter.log(severity, message, tag, throwable)
            return
        }
        val resolvedWriter = synchronized(lock) {
            if (!isResolved) {
                while (startupBuffer.size >= startupBufferLimit) {
                    startupBuffer.removeFirst()
                }
                startupBuffer.addLast(BufferedEntry(severity, message, tag, throwable))
                return
            }
            delegate
        }
        resolvedWriter?.log(severity, message, tag, throwable)
    }

    internal fun attach(writer: LogWriter) {
        val pending = synchronized(lock) {
            isResolved = true
            isAccepting = true
            delegate = writer
            startupBuffer.toList().also { startupBuffer.clear() }
        }
        for (entry in pending) {
            writer.log(entry.severity, entry.message, entry.tag, entry.throwable)
        }
    }

    internal fun detach() {
        synchronized(lock) {
            isResolved = true
            isAccepting = false
            delegate = null
            startupBuffer.clear()
        }
    }
}

/**
 * 基于 Kermit `kermit-io` 的 [RollingFileLogWriter] 管理本地调试日志开关、关闭时清理、闪退堆栈同步落盘与分片合并导出。
 */
@OptIn(ExperimentalAtomicApi::class)
@Singleton
class AppLogRepository internal constructor(
    private val logsDir: File,
    private val preferencesFlow: Flow<AppPreferences>,
    private val headerProvider: () -> DiagnosticHeader,
    private val scope: CoroutineScope,
    private val ioDispatcher: CoroutineDispatcher,
    private val rollOnSizeBytes: Long = DefaultRollOnSizeBytes,
    private val maxLogFiles: Int = DefaultMaxLogFiles,
    private val clock: Clock = Clock.System,
    private val writerFactory: (File) -> LogWriter = { dir ->
        createRollingWriter(dir, rollOnSizeBytes, maxLogFiles, clock)
    },
) {
    @Inject
    constructor(
        @ApplicationContext context: Context,
        preferences: AppPreferencesRepository,
        @ApplicationScope scope: CoroutineScope,
        @IoDispatcher ioDispatcher: CoroutineDispatcher,
    ) : this(
        logsDir = File(context.cacheDir, LogsDirectoryName),
        preferencesFlow = preferences.preferences,
        headerProvider = ::defaultDiagnosticHeader,
        scope = scope,
        ioDispatcher = ioDispatcher,
    )

    private val mutex = Mutex()
    private val crashWriteLock = Any()
    private val isStarted = AtomicBoolean(false)
    private val isCrashHookInstalled = AtomicBoolean(false)

    @Volatile
    private var isLoggingActive: Boolean = false

    /** 绑定应用启动时预挂载的 [writer]，随偏好开关动态启停 [RollingFileLogWriter] 并在关闭时清空日志目录。 */
    fun start(writer: FileLogWriter) {
        if (!isStarted.compareAndSet(false, true)) return
        scope.launch {
            preferencesFlow
                .map { it.isFileLoggingEnabled }
                .distinctUntilChanged()
                .collect { isEnabled -> applyEnabled(writer, isEnabled) }
        }
    }

    /**
     * 在原有的全局异常处理器之前同步追加闪退堆栈。
     *
     * [RollingFileLogWriter] 在后台线程异步写盘，来不及赶在系统杀死崩溃进程前刷出，因此致命异常直接同步追加到当前主日志。
     */
    fun installCrashHandler() {
        if (!isCrashHookInstalled.compareAndSet(false, true)) return
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler(wrapUncaughtExceptionHandler(previous))
    }

    internal fun wrapUncaughtExceptionHandler(
        previous: Thread.UncaughtExceptionHandler?,
    ): Thread.UncaughtExceptionHandler = Thread.UncaughtExceptionHandler { thread, throwable ->
        try {
            appendFatalCrashIfEnabled(thread.name, throwable)
        } catch (_: Throwable) {
            // 崩溃路径不能掩盖原异常或阻碍系统终止进程，始终转交给下游处理器。
        } finally {
            previous?.uncaughtException(thread, throwable)
        }
    }

    /** 按时间顺序合并 [RollingFileLogWriter] 的历史滚动分片与诊断头，无日志可导出时返回 `null`。 */
    suspend fun export(): File? = withContext(ioDispatcher) {
        try {
            mutex.withLock {
                writeExportSnapshot()
            }
        } catch (cause: CancellationException) {
            throw cause
        } catch (cause: IOException) {
            log.e(cause) { "Could not export log file: $cause" }
            throw LogExportException(cause)
        }
    }

    private suspend fun applyEnabled(writer: FileLogWriter, isEnabled: Boolean) {
        withContext(ioDispatcher) {
            mutex.withLock {
                if (isEnabled) {
                    SystemFileSystem.createDirectories(Path(logsDir.path))
                    val rollingWriter = writerFactory(logsDir)
                    synchronized(crashWriteLock) {
                        isLoggingActive = true
                    }
                    writer.attach(rollingWriter)
                    log.i { "Turned file logging on" }
                } else {
                    writer.detach()
                    synchronized(crashWriteLock) {
                        isLoggingActive = false
                        logsDir.deleteRecursively()
                    }
                    log.i { "Turned file logging off" }
                }
            }
        }
    }

    private fun appendFatalCrashIfEnabled(threadName: String, throwable: Throwable) {
        if (!isLoggingActive) return
        val formatted = formatFatalEntry(clock, threadName, throwable)
        synchronized(crashWriteLock) {
            if (!isLoggingActive) return
            if (!logsDir.exists() && !logsDir.mkdirs()) return
            val primaryLogFile = logShardFile(0)
            FileOutputStream(primaryLogFile, true).use { output ->
                output.write(formatted.toByteArray(Charsets.UTF_8))
            }
        }
    }

    private fun writeExportSnapshot(): File? = synchronized(crashWriteLock) {
        if (!isLoggingActive) return null
        val shardsOldestFirst = ((maxLogFiles - 1) downTo 0)
            .map(::logShardFile)
            .filter { it.isFile && it.length() > 0L }
        if (shardsOldestFirst.isEmpty()) return null

        val exportsDir = File(logsDir, LogExportsSubdirName)
        exportsDir.deleteRecursively()
        if (!exportsDir.mkdirs() && !exportsDir.isDirectory) {
            throw IOException("Could not create log exports directory")
        }

        val header = headerProvider()
        val exportFile = File(exportsDir, buildExportFileName(header.versionName))
        FileOutputStream(exportFile).buffered().use { output ->
            output.write(header.formatBlock().toByteArray(Charsets.UTF_8))
            output.write('\n'.code)
            for (shard in shardsOldestFirst) {
                shard.inputStream().buffered().use { it.copyTo(output) }
            }
        }
        exportFile
    }

    private fun logShardFile(index: Int): File {
        val fileName = if (index == 0) "$LogFileBaseName$LogFileSuffix" else "$LogFileBaseName-$index$LogFileSuffix"
        return File(logsDir, fileName)
    }

    private fun buildExportFileName(versionName: String): String {
        val safeVersion = versionName.replace(UnsafeFileNameChars, "_").ifBlank { "unknown" }
        val timestamp = java.time.Instant.ofEpochMilli(clock.now().toEpochMilliseconds())
            .atZone(ZoneId.systemDefault())
            .format(ExportTimestampFormatter)
        return "$ExportLogFilePrefix$safeVersion-$timestamp$LogFileSuffix"
    }
}

private fun createRollingWriter(
    logsDir: File,
    rollOnSizeBytes: Long,
    maxLogFiles: Int,
    clock: Clock,
): RollingFileLogWriter = RollingFileLogWriter(
    config = RollingFileLogWriterConfig(
        logFileName = LogFileBaseName,
        logFilePath = Path(logsDir.path),
        rollOnSize = rollOnSizeBytes,
        maxLogFiles = maxLogFiles,
    ),
    clock = clock,
)

private fun formatFatalEntry(clock: Clock, threadName: String, throwable: Throwable): String = buildString {
    append(clock.now().format(DateTimeComponents.Formats.ISO_DATE_TIME_OFFSET))
    append(' ')
    appendLine(
        DefaultFormatter.formatMessage(
            severity = Severity.Assert,
            tag = Tag(FatalCrashTag),
            message = Message("Uncaught exception on thread $threadName"),
        ),
    )
    appendLine(throwable.stackTraceToString())
}

private fun defaultDiagnosticHeader(): DiagnosticHeader = DiagnosticHeader(
    versionName = BuildConfig.VERSION_NAME,
    versionCode = BuildConfig.VERSION_CODE,
    androidRelease = Build.VERSION.RELEASE.orEmpty(),
    sdkInt = Build.VERSION.SDK_INT,
    device = "${Build.MANUFACTURER} ${Build.MODEL}".trim(),
    supportedAbis = Build.SUPPORTED_ABIS.toList(),
)
