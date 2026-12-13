package com.illustar0.teishucan.data

import co.touchlab.kermit.DefaultFormatter
import co.touchlab.kermit.LogWriter
import co.touchlab.kermit.Logger
import co.touchlab.kermit.Message
import co.touchlab.kermit.Severity
import co.touchlab.kermit.Tag
import co.touchlab.kermit.io.RollingFileLogWriter
import co.touchlab.kermit.io.RollingFileLogWriterConfig
import com.illustar0.teishucan.concurrency.PlatformLock
import com.illustar0.teishucan.concurrency.withLock
import com.illustar0.teishucan.di.ApplicationScope
import com.illustar0.teishucan.di.IoDispatcher
import com.illustar0.teishucan.domain.AppPreferences
import com.illustar0.teishucan.platform.PlatformEnvironment
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlin.concurrent.Volatile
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
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.format
import kotlinx.datetime.format.DateTimeComponents
import kotlinx.datetime.format.char
import kotlinx.datetime.toLocalDateTime
import kotlinx.io.files.Path as KotlinxPath
import okio.FileSystem
import okio.IOException
import okio.Path
import okio.buffer
import okio.use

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

private val ExportTimestampFormat = LocalDateTime.Format {
    year()
    monthNumber()
    day()
    char('-')
    hour()
    minute()
    second()
}
private val UnsafeFileNameChars = Regex("[^A-Za-z0-9._-]")

class LogExportException(cause: Throwable) : IOException(cause.toString(), cause)

/** 导出日志开头附带的应用版本与设备环境摘要，对应 Issue 反馈所需的基础诊断信息，不含账号数据。 */
data class DiagnosticHeader(
    val versionName: String,
    val versionCode: Int,
    val osSummary: String,
    val device: String,
    val supportedAbis: List<String>,
) {
    fun formatBlock(): String = buildString {
        append("# TeishuCan ").append(versionName).append(" (").append(versionCode).append(")\n")
        append("# ").append(osSummary).append('\n')
        append("# Device ").append(device).append('\n')
        append("# ABIs ").append(supportedAbis.joinToString()).append('\n')
    }
}

/**
 * 在 [AppPreferences] 读出前暂存冷启动早期的日志，偏好就绪后按开关状态转发给 [RollingFileLogWriter] 或直接静默丢弃。
 */
class FileLogWriter internal constructor(
    private val startupBufferLimit: Int,
) : LogWriter() {
    constructor() : this(DefaultStartupBufferLimit)
    private data class BufferedEntry(
        val severity: Severity,
        val message: String,
        val tag: String,
        val throwable: Throwable?,
    )

    private val lock = PlatformLock()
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
        val resolvedWriter = lock.withLock {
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
        val pending = lock.withLock {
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
        lock.withLock {
            isResolved = true
            isAccepting = false
            delegate = null
            startupBuffer.clear()
        }
    }
}

/** 管理本地调试日志的启停与清理、崩溃堆栈同步写入，以及滚动日志合并导出。 */
@OptIn(ExperimentalAtomicApi::class)
@SingleIn(AppScope::class)
class AppLogRepository internal constructor(
    private val logsDir: Path,
    private val fileSystem: FileSystem,
    private val preferencesFlow: Flow<AppPreferences>,
    private val headerProvider: () -> DiagnosticHeader,
    private val scope: CoroutineScope,
    private val ioDispatcher: CoroutineDispatcher,
    private val rollOnSizeBytes: Long = DefaultRollOnSizeBytes,
    private val maxLogFiles: Int = DefaultMaxLogFiles,
    private val clock: Clock = Clock.System,
    private val installPlatformCrashHook: ((contextLabel: String, throwable: Throwable) -> Unit) -> Unit = {},
    private val writerFactory: (Path) -> LogWriter = { dir ->
        createRollingWriter(dir, rollOnSizeBytes, maxLogFiles, clock)
    },
) {
    @Inject
    constructor(
        environment: PlatformEnvironment,
        preferences: AppPreferencesRepository,
        @ApplicationScope scope: CoroutineScope,
        @IoDispatcher ioDispatcher: CoroutineDispatcher,
    ) : this(
        logsDir = environment.storagePaths.cacheDir / LogsDirectoryName,
        fileSystem = environment.fileSystem,
        preferencesFlow = preferences.preferences,
        headerProvider = environment::diagnosticHeader,
        scope = scope,
        ioDispatcher = ioDispatcher,
        installPlatformCrashHook = environment::installFatalCrashHook,
    )

    private val mutex = Mutex()
    private val crashWriteLock = PlatformLock()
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
        installPlatformCrashHook(::recordFatalCrash)
    }

    internal fun wrapCrashReporter(
        previous: ((contextLabel: String, throwable: Throwable) -> Unit)?,
    ): (contextLabel: String, throwable: Throwable) -> Unit = { contextLabel, throwable ->
        try {
            recordFatalCrash(contextLabel, throwable)
        } catch (_: Throwable) {
            // 崩溃路径不能掩盖原异常或阻碍系统终止进程，始终转交给下游处理器。
        } finally {
            previous?.invoke(contextLabel, throwable)
        }
    }

    /** 将致命异常 [throwable] 同步追加到当前主日志分片（仅在文件日志开启时生效）。 */
    fun recordFatalCrash(contextLabel: String, throwable: Throwable) {
        if (!isLoggingActive) return
        val formatted = formatFatalEntry(clock, contextLabel, throwable)
        crashWriteLock.withLock {
            if (!isLoggingActive) return
            fileSystem.createDirectories(logsDir)
            val primaryLogFile = logShardFile(0)
            fileSystem.appendingSink(primaryLogFile).buffer().use { output ->
                output.writeUtf8(formatted)
            }
        }
    }

    /** 按时间顺序合并 [RollingFileLogWriter] 的历史滚动分片与诊断头，无日志可导出时返回 `null`。 */
    suspend fun export(): Path? = withContext(ioDispatcher) {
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
                    fileSystem.createDirectories(logsDir)
                    val rollingWriter = writerFactory(logsDir)
                    crashWriteLock.withLock {
                        isLoggingActive = true
                    }
                    writer.attach(rollingWriter)
                    log.i { "Turned file logging on" }
                } else {
                    writer.detach()
                    val cleanupFailure = crashWriteLock.withLock {
                        isLoggingActive = false
                        try {
                            fileSystem.deleteRecursively(logsDir, mustExist = false)
                            null
                        } catch (cause: IOException) {
                            cause
                        }
                    }
                    if (cleanupFailure != null) {
                        log.w(cleanupFailure) { "Could not clear log directory: $cleanupFailure" }
                    }
                    log.i { "Turned file logging off" }
                }
            }
        }
    }

    private fun writeExportSnapshot(): Path? = crashWriteLock.withLock {
        if (!isLoggingActive) return null
        val shardsOldestFirst = ((maxLogFiles - 1) downTo 0)
            .map(::logShardFile)
            .filter { shard ->
                val meta = fileSystem.metadataOrNull(shard)
                meta != null && meta.isRegularFile && (meta.size ?: 0L) > 0L
            }
        if (shardsOldestFirst.isEmpty()) return null

        val exportsDir = logsDir / LogExportsSubdirName
        fileSystem.deleteRecursively(exportsDir, mustExist = false)
        fileSystem.createDirectories(exportsDir)

        val header = headerProvider()
        val exportFile = exportsDir / buildExportFileName(header.versionName)
        fileSystem.sink(exportFile).buffer().use { output ->
            output.writeUtf8(header.formatBlock())
            output.writeByte('\n'.code)
            for (shard in shardsOldestFirst) {
                fileSystem.source(shard).use { source -> output.writeAll(source) }
            }
        }
        exportFile
    }

    private fun logShardFile(index: Int): Path {
        val fileName = if (index == 0) "$LogFileBaseName$LogFileSuffix" else "$LogFileBaseName-$index$LogFileSuffix"
        return logsDir / fileName
    }

    private fun buildExportFileName(versionName: String): String {
        val safeVersion = versionName.replace(UnsafeFileNameChars, "_").ifBlank { "unknown" }
        val timestamp = clock.now()
            .toLocalDateTime(TimeZone.currentSystemDefault())
            .format(ExportTimestampFormat)
        return "$ExportLogFilePrefix$safeVersion-$timestamp$LogFileSuffix"
    }
}

private fun createRollingWriter(
    logsDir: Path,
    rollOnSizeBytes: Long,
    maxLogFiles: Int,
    clock: Clock,
): RollingFileLogWriter = RollingFileLogWriter(
    config = RollingFileLogWriterConfig(
        logFileName = LogFileBaseName,
        logFilePath = KotlinxPath(logsDir.toString()),
        rollOnSize = rollOnSizeBytes,
        maxLogFiles = maxLogFiles,
    ),
    clock = clock,
)

private fun formatFatalEntry(clock: Clock, contextLabel: String, throwable: Throwable): String = buildString {
    append(clock.now().format(DateTimeComponents.Formats.ISO_DATE_TIME_OFFSET))
    append(' ')
    appendLine(
        DefaultFormatter.formatMessage(
            severity = Severity.Assert,
            tag = Tag(FatalCrashTag),
            message = Message("Uncaught exception on $contextLabel"),
        ),
    )
    appendLine(throwable.stackTraceToString())
}
