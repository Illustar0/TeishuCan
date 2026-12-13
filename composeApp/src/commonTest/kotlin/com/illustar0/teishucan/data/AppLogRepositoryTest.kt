package com.illustar0.teishucan.data

import co.touchlab.kermit.LogWriter
import co.touchlab.kermit.Severity
import com.illustar0.teishucan.domain.AppPreferences
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlin.time.TimeSource
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.IO
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import okio.FileSystem
import okio.ForwardingFileSystem
import okio.IOException
import okio.Path
import okio.Path.Companion.toPath
import okio.buffer
import okio.fakefilesystem.FakeFileSystem
import okio.use

@OptIn(ExperimentalCoroutinesApi::class, ExperimentalUuidApi::class)
class AppLogRepositoryTest {
    private class MutableClock(var now: Instant) : Clock {
        override fun now(): Instant = now
    }

    private fun sampleHeader() = DiagnosticHeader(
        versionName = "0.3.0-dev.5+gfa4b11e",
        versionCode = 1234,
        osSummary = "Android 16 (SDK 36)",
        device = "Xiaomi 24129PN74C",
        supportedAbis = listOf("arm64-v8a", "armeabi-v7a"),
    )

    private class ImmediateShardWriter(
        private val fileSystem: FileSystem,
        private val dir: Path,
    ) : LogWriter() {
        override fun log(severity: Severity, message: String, tag: String, throwable: Throwable?) {
            fileSystem.appendingSink(dir / "$LogFileBaseName.log").buffer().use { sink ->
                sink.writeUtf8("$severity: ($tag) $message\n")
            }
        }
    }

    private fun FileSystem.readUtf8(path: Path): String = source(path).buffer().use { it.readUtf8() }

    private fun FileSystem.readUtf8OrNull(path: Path): String? = try {
        readUtf8(path)
    } catch (_: IOException) {
        null
    }

    @Test
    fun start_whenDisabled_discardsStartupBufferWithoutCreatingLogDirectory() = runTest {
        val fs = FakeFileSystem()
        val logsDir = "/cache/logs".toPath()
        val preferencesFlow = MutableStateFlow(AppPreferences(isFileLoggingEnabled = false))
        val writer = FileLogWriter()
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val repository = AppLogRepository(
            logsDir = logsDir,
            fileSystem = fs,
            preferencesFlow = preferencesFlow,
            headerProvider = ::sampleHeader,
            scope = backgroundScope,
            ioDispatcher = dispatcher,
            writerFactory = { dir -> ImmediateShardWriter(fs, dir) },
        )
        writer.log(Severity.Info, "Restored saved session", "TeishuCan.Zzu", null)

        repository.start(writer)
        runCurrent()

        assertFalse(writer.isLoggable("TeishuCan.Zzu", Severity.Info))
        assertFalse(fs.exists(logsDir))
        assertNull(repository.export())
    }

    @Test
    fun start_whenEnabled_replaysStartupBufferWithinCapacity() = runTest {
        val fs = FakeFileSystem()
        val logsDir = "/cache/logs".toPath()
        val preferencesFlow = MutableStateFlow(AppPreferences(isFileLoggingEnabled = true))
        val writer = FileLogWriter(startupBufferLimit = 2)
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val repository = AppLogRepository(
            logsDir = logsDir,
            fileSystem = fs,
            preferencesFlow = preferencesFlow,
            headerProvider = ::sampleHeader,
            scope = backgroundScope,
            ioDispatcher = dispatcher,
            writerFactory = { dir -> ImmediateShardWriter(fs, dir) },
        )
        writer.log(Severity.Info, "Startup step 1", "TeishuCan.App", null)
        writer.log(Severity.Info, "Startup step 2", "TeishuCan.App", null)
        writer.log(Severity.Info, "Startup step 3", "TeishuCan.App", null)

        repository.start(writer)
        runCurrent()
        val exported = repository.export()

        assertNotNull(exported)
        val content = fs.readUtf8(exported)
        assertFalse(content.contains("Startup step 1"))
        val step2Index = content.indexOf("Startup step 2")
        val step3Index = content.indexOf("Startup step 3")
        assertTrue(step2Index >= 0 && step3Index > step2Index)
    }

    @Test
    fun export_withKermitRollingFileLogWriter_mergesRolledShardsChronologically() = runTest {
        withContext(Dispatchers.Default) {
            val sysFs = testSystemFileSystem
            val logsDir = testSystemTempDir / "teishucan-rolling-${Uuid.random()}"
            val clock = MutableClock(Instant.parse("2026-12-02T06:00:00Z"))
            val writer = FileLogWriter()
            val scopeJob = SupervisorJob()
            val scope = CoroutineScope(scopeJob)
            try {
                val repository = AppLogRepository(
                    logsDir = logsDir,
                    fileSystem = sysFs,
                    preferencesFlow = MutableStateFlow(AppPreferences(isFileLoggingEnabled = true)),
                    headerProvider = ::sampleHeader,
                    scope = scope,
                    ioDispatcher = Dispatchers.IO,
                    rollOnSizeBytes = 60L,
                    maxLogFiles = 2,
                    clock = clock,
                )
                repository.start(writer)
                awaitCondition {
                    sysFs.metadataOrNull(logsDir)?.isDirectory == true && writer.isLoggable("Tag", Severity.Info)
                }

                val primaryLog = logsDir / "$LogFileBaseName.log"
                val rolledLog = logsDir / "$LogFileBaseName-1.log"
                writer.log(Severity.Info, "First message long enough to trigger rollover soon", "TeishuCan.Zzu", null)
                awaitCondition { (sysFs.metadataOrNull(primaryLog)?.size ?: 0L) > 60L }
                writer.log(Severity.Info, "Second message that pushes first into rolled shard", "TeishuCan.Zzu", null)
                awaitCondition { sysFs.metadataOrNull(rolledLog)?.isRegularFile == true }
                writer.log(Severity.Warn, "Third message remaining in primary shard", "TeishuCan.Zzu", null)
                awaitCondition {
                    sysFs.readUtf8OrNull(primaryLog)?.contains("Third message remaining in primary shard") == true
                }

                val firstExport = assertNotNull(repository.export())
                val text = sysFs.readUtf8(firstExport)
                assertTrue(text.startsWith("# TeishuCan 0.3.0-dev.5+gfa4b11e (1234)\n# Android 16 (SDK 36)\n"))
                assertTrue(text.contains("# Device Xiaomi 24129PN74C\n# ABIs arm64-v8a, armeabi-v7a\n"))
                assertFalse(text.contains("First message long enough to trigger rollover soon"))
                val secondIndex = text.indexOf("Second message that pushes first into rolled shard")
                val thirdIndex = text.indexOf("Third message remaining in primary shard")
                assertTrue(secondIndex >= 0 && thirdIndex > secondIndex)

                clock.now += 5.seconds
                val secondExport = assertNotNull(repository.export())
                val exportFiles = sysFs.listOrNull(logsDir / LogExportsSubdirName).orEmpty().map(Path::name)
                assertEquals(listOf(secondExport.name), exportFiles)
            } finally {
                withContext(NonCancellable) {
                    writer.detach()
                    scopeJob.cancelAndJoin()
                    try {
                        sysFs.deleteRecursively(logsDir, mustExist = false)
                    } catch (_: IOException) {
                        // Windows 上 RollingFileLogWriter 后台句柄尚未释放时忽略临时目录清理失败。
                    }
                }
            }
        }
    }

    @Test
    fun preferencesUpdate_turningOffLogging_deletesLogsAndExportsDirectories() = runTest {
        val fs = FakeFileSystem()
        val logsDir = "/cache/logs".toPath()
        val preferencesFlow = MutableStateFlow(AppPreferences(isFileLoggingEnabled = true))
        val writer = FileLogWriter()
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val repository = AppLogRepository(
            logsDir = logsDir,
            fileSystem = fs,
            preferencesFlow = preferencesFlow,
            headerProvider = ::sampleHeader,
            scope = backgroundScope,
            ioDispatcher = dispatcher,
            writerFactory = { dir -> ImmediateShardWriter(fs, dir) },
        )
        repository.start(writer)
        runCurrent()
        writer.log(Severity.Info, "Recorded while enabled", "TeishuCan.Zzu", null)
        assertNotNull(repository.export())
        assertTrue(fs.exists(logsDir))

        preferencesFlow.value = AppPreferences(isFileLoggingEnabled = false)
        runCurrent()

        assertFalse(fs.exists(logsDir))
        assertFalse(writer.isLoggable("TeishuCan.Zzu", Severity.Info))
        writer.log(Severity.Error, "Ignored after disable", "TeishuCan.Zzu", null)
        assertFalse(fs.exists(logsDir))
        assertNull(repository.export())
    }

    @Test
    fun preferencesUpdate_whenCleanupFails_keepsObservingSubsequentToggles() = runTest {
        val backingFs = FakeFileSystem()
        val logsDir = "/cache/logs".toPath()
        var shouldFailDelete = true
        val fs = object : ForwardingFileSystem(backingFs) {
            override fun delete(path: Path, mustExist: Boolean) {
                if (shouldFailDelete && path == logsDir) {
                    throw IOException("Directory busy while background writer flushes")
                }
                super.delete(path, mustExist)
            }
        }
        val preferencesFlow = MutableStateFlow(AppPreferences(isFileLoggingEnabled = true))
        val writer = FileLogWriter()
        val repository = AppLogRepository(
            logsDir = logsDir,
            fileSystem = fs,
            preferencesFlow = preferencesFlow,
            headerProvider = ::sampleHeader,
            scope = backgroundScope,
            ioDispatcher = UnconfinedTestDispatcher(testScheduler),
            writerFactory = { dir -> ImmediateShardWriter(fs, dir) },
        )
        repository.start(writer)
        runCurrent()
        writer.log(Severity.Info, "Before transient delete failure", "TeishuCan.Zzu", null)

        preferencesFlow.value = AppPreferences(isFileLoggingEnabled = false)
        runCurrent()
        assertFalse(writer.isLoggable("TeishuCan.Zzu", Severity.Info))
        assertNull(repository.export())

        shouldFailDelete = false
        preferencesFlow.value = AppPreferences(isFileLoggingEnabled = true)
        runCurrent()
        writer.log(Severity.Info, "Recorded after re-enabling", "TeishuCan.Zzu", null)
        val exported = assertNotNull(repository.export())
        assertTrue(backingFs.readUtf8(exported).contains("Recorded after re-enabling"))
    }

    @Test
    fun uncaughtExceptionHandler_whenEnabled_appendsFatalStackTraceAndDelegates() = runTest {
        val fs = FakeFileSystem()
        val logsDir = "/cache/logs".toPath()
        val preferencesFlow = MutableStateFlow(AppPreferences(isFileLoggingEnabled = true))
        val writer = FileLogWriter()
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val repository = AppLogRepository(
            logsDir = logsDir,
            fileSystem = fs,
            preferencesFlow = preferencesFlow,
            headerProvider = ::sampleHeader,
            scope = backgroundScope,
            ioDispatcher = dispatcher,
            writerFactory = { dir -> ImmediateShardWriter(fs, dir) },
        )
        repository.start(writer)
        runCurrent()
        writer.log(Severity.Info, "Breadcrumb before crash", "TeishuCan.UI", null)

        var delegatedLabel: String? = null
        var delegatedThrowable: Throwable? = null
        val handler = repository.wrapCrashReporter { label, throwable ->
            delegatedLabel = label
            delegatedThrowable = throwable
        }
        val crash = IllegalStateException("Fatal boom")

        handler("main", crash)

        assertEquals("main", delegatedLabel)
        assertSame(crash, delegatedThrowable)
        val exported = repository.export()
        assertNotNull(exported)
        val content = fs.readUtf8(exported)
        val breadcrumbIndex = content.indexOf("Breadcrumb before crash")
        val fatalIndex = content.indexOf("Assert: (TeishuCan.Crash)")
        assertTrue(breadcrumbIndex >= 0 && fatalIndex > breadcrumbIndex)
        assertTrue(content.contains("IllegalStateException: Fatal boom"))
    }

    @Test
    fun uncaughtExceptionHandler_whenDisabled_delegatesWithoutWritingToDisk() = runTest {
        val fs = FakeFileSystem()
        val logsDir = "/cache/logs".toPath()
        val preferencesFlow = MutableStateFlow(AppPreferences(isFileLoggingEnabled = false))
        val writer = FileLogWriter()
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val repository = AppLogRepository(
            logsDir = logsDir,
            fileSystem = fs,
            preferencesFlow = preferencesFlow,
            headerProvider = ::sampleHeader,
            scope = backgroundScope,
            ioDispatcher = dispatcher,
            writerFactory = { dir -> ImmediateShardWriter(fs, dir) },
        )
        repository.start(writer)
        runCurrent()

        var wasDelegated = false
        val handler = repository.wrapCrashReporter { _, _ ->
            wasDelegated = true
        }

        handler("main", RuntimeException("Crash while disabled"))

        assertTrue(wasDelegated)
        assertFalse(fs.exists(logsDir))
    }

    private suspend fun awaitCondition(predicate: () -> Boolean) {
        val deadline = TimeSource.Monotonic.markNow() + 3.seconds
        while (!predicate()) {
            if (deadline.hasPassedNow()) {
                throw AssertionError("Timed out waiting for rolling file writer")
            }
            delay(10.milliseconds)
        }
    }
}
