package com.illustar0.teishucan.data

import co.touchlab.kermit.LogWriter
import co.touchlab.kermit.Severity
import com.illustar0.teishucan.domain.AppPreferences
import java.io.File
import kotlin.time.Clock
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlin.time.TimeSource
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

@OptIn(ExperimentalCoroutinesApi::class)
class AppLogRepositoryTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private class MutableClock(var now: Instant) : Clock {
        override fun now(): Instant = now
    }

    private fun sampleHeader() = DiagnosticHeader(
        versionName = "0.3.0-dev.5+gfa4b11e",
        versionCode = 1234,
        androidRelease = "16",
        sdkInt = 36,
        device = "Xiaomi 24129PN74C",
        supportedAbis = listOf("arm64-v8a", "armeabi-v7a"),
    )

    private class ImmediateShardWriter(private val dir: File) : LogWriter() {
        override fun log(severity: Severity, message: String, tag: String, throwable: Throwable?) {
            File(dir, "$LogFileBaseName.log").appendText("$severity: ($tag) $message\n")
        }
    }

    @Test
    fun start_whenDisabled_discardsStartupBufferWithoutCreatingLogDirectory() = runTest {
        val logsDir = temporaryFolder.root.resolve("logs")
        val preferencesFlow = MutableStateFlow(AppPreferences(isFileLoggingEnabled = false))
        val writer = FileLogWriter()
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val repository = AppLogRepository(
            logsDir = logsDir,
            preferencesFlow = preferencesFlow,
            headerProvider = ::sampleHeader,
            scope = backgroundScope,
            ioDispatcher = dispatcher,
            writerFactory = ::ImmediateShardWriter,
        )
        writer.log(Severity.Info, "Restored saved session", "TeishuCan.Zzu", null)

        repository.start(writer)
        runCurrent()

        assertFalse(writer.isLoggable("TeishuCan.Zzu", Severity.Info))
        assertFalse(logsDir.exists())
        assertNull(repository.export())
    }

    @Test
    fun start_whenEnabled_replaysStartupBufferWithinCapacity() = runTest {
        val logsDir = temporaryFolder.root.resolve("logs")
        val preferencesFlow = MutableStateFlow(AppPreferences(isFileLoggingEnabled = true))
        val writer = FileLogWriter(startupBufferLimit = 2)
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val repository = AppLogRepository(
            logsDir = logsDir,
            preferencesFlow = preferencesFlow,
            headerProvider = ::sampleHeader,
            scope = backgroundScope,
            ioDispatcher = dispatcher,
            writerFactory = ::ImmediateShardWriter,
        )
        writer.log(Severity.Info, "Startup step 1", "TeishuCan.App", null)
        writer.log(Severity.Info, "Startup step 2", "TeishuCan.App", null)
        writer.log(Severity.Info, "Startup step 3", "TeishuCan.App", null)

        repository.start(writer)
        runCurrent()
        val exported = repository.export()

        assertNotNull(exported)
        val content = exported!!.readText()
        assertFalse(content.contains("Startup step 1"))
        val step2Index = content.indexOf("Startup step 2")
        val step3Index = content.indexOf("Startup step 3")
        assertTrue(step2Index >= 0 && step3Index > step2Index)
    }

    @Test
    fun export_withKermitRollingFileLogWriter_mergesRolledShardsChronologically() = runBlocking {
        val logsDir = temporaryFolder.root.resolve("rolling-logs")
        val clock = MutableClock(Instant.parse("2026-12-02T06:00:00Z"))
        val preferencesFlow = MutableStateFlow(AppPreferences(isFileLoggingEnabled = true))
        val writer = FileLogWriter()
        val scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob())
        try {
            val repository = AppLogRepository(
                logsDir = logsDir,
                preferencesFlow = preferencesFlow,
                headerProvider = ::sampleHeader,
                scope = scope,
                ioDispatcher = kotlinx.coroutines.Dispatchers.IO,
                rollOnSizeBytes = 60L,
                maxLogFiles = 2,
                clock = clock,
            )
            repository.start(writer)
            awaitCondition { logsDir.isDirectory && writer.isLoggable("Tag", Severity.Info) }

            // 连续写入触发 kermit-io 的 RollingFileLogWriter 将旧分片滚动为 teishucan-1.log 并淘汰更早分片。
            writer.log(Severity.Info, "First message long enough to trigger rollover soon", "TeishuCan.Zzu", null)
            awaitCondition { File(logsDir, "$LogFileBaseName.log").length() > 60L }
            writer.log(Severity.Info, "Second message that pushes first into rolled shard", "TeishuCan.Zzu", null)
            awaitCondition { File(logsDir, "$LogFileBaseName-1.log").isFile }
            writer.log(Severity.Warn, "Third message remaining in primary shard", "TeishuCan.Zzu", null)
            awaitCondition {
                File(logsDir, "$LogFileBaseName.log").takeIf(File::isFile)?.readText()
                    ?.contains("Third message remaining in primary shard") == true
            }

            val firstExport = repository.export()
            assertNotNull(firstExport)
            val text = firstExport!!.readText()
            assertTrue(text.startsWith("# TeishuCan 0.3.0-dev.5+gfa4b11e (1234)\n# Android 16 (SDK 36)\n"))
            assertTrue(text.contains("# Device Xiaomi 24129PN74C\n# ABIs arm64-v8a, armeabi-v7a\n"))
            assertFalse(text.contains("First message long enough to trigger rollover soon"))
            val secondIndex = text.indexOf("Second message that pushes first into rolled shard")
            val thirdIndex = text.indexOf("Third message remaining in primary shard")
            assertTrue(secondIndex >= 0 && thirdIndex > secondIndex)

            clock.now += 5.seconds
            val secondExport = repository.export()
            assertNotNull(secondExport)
            val exportFiles = File(logsDir, LogExportsSubdirName).listFiles().orEmpty().map(File::getName)
            assertEquals(listOf(secondExport!!.name), exportFiles)
        } finally {
            preferencesFlow.value = AppPreferences(isFileLoggingEnabled = false)
            scope.coroutineContext[kotlinx.coroutines.Job]?.cancel()
        }
    }

    @Test
    fun preferencesUpdate_turningOffLogging_deletesLogsAndExportsDirectories() = runTest {
        val logsDir = temporaryFolder.root.resolve("logs")
        val preferencesFlow = MutableStateFlow(AppPreferences(isFileLoggingEnabled = true))
        val writer = FileLogWriter()
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val repository = AppLogRepository(
            logsDir = logsDir,
            preferencesFlow = preferencesFlow,
            headerProvider = ::sampleHeader,
            scope = backgroundScope,
            ioDispatcher = dispatcher,
            writerFactory = ::ImmediateShardWriter,
        )
        repository.start(writer)
        runCurrent()
        writer.log(Severity.Info, "Recorded while enabled", "TeishuCan.Zzu", null)
        assertNotNull(repository.export())
        assertTrue(logsDir.exists())

        preferencesFlow.value = AppPreferences(isFileLoggingEnabled = false)
        runCurrent()

        assertFalse(logsDir.exists())
        assertFalse(writer.isLoggable("TeishuCan.Zzu", Severity.Info))
        writer.log(Severity.Error, "Ignored after disable", "TeishuCan.Zzu", null)
        assertFalse(logsDir.exists())
        assertNull(repository.export())
    }

    @Test
    fun uncaughtExceptionHandler_whenEnabled_appendsFatalStackTraceAndDelegates() = runTest {
        val logsDir = temporaryFolder.root.resolve("logs")
        val preferencesFlow = MutableStateFlow(AppPreferences(isFileLoggingEnabled = true))
        val writer = FileLogWriter()
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val repository = AppLogRepository(
            logsDir = logsDir,
            preferencesFlow = preferencesFlow,
            headerProvider = ::sampleHeader,
            scope = backgroundScope,
            ioDispatcher = dispatcher,
            writerFactory = ::ImmediateShardWriter,
        )
        repository.start(writer)
        runCurrent()
        writer.log(Severity.Info, "Breadcrumb before crash", "TeishuCan.UI", null)

        var delegatedThread: Thread? = null
        var delegatedThrowable: Throwable? = null
        val handler = repository.wrapUncaughtExceptionHandler { thread, throwable ->
            delegatedThread = thread
            delegatedThrowable = throwable
        }
        val crashThread = Thread.currentThread()
        val crash = IllegalStateException("Fatal boom")

        handler.uncaughtException(crashThread, crash)

        assertSame(crashThread, delegatedThread)
        assertSame(crash, delegatedThrowable)
        val exported = repository.export()
        assertNotNull(exported)
        val content = exported!!.readText()
        val breadcrumbIndex = content.indexOf("Breadcrumb before crash")
        val fatalIndex = content.indexOf("Assert: (TeishuCan.Crash)")
        assertTrue(breadcrumbIndex >= 0 && fatalIndex > breadcrumbIndex)
        assertTrue(content.contains("IllegalStateException: Fatal boom"))
    }

    @Test
    fun uncaughtExceptionHandler_whenDisabled_delegatesWithoutWritingToDisk() = runTest {
        val logsDir = temporaryFolder.root.resolve("logs")
        val preferencesFlow = MutableStateFlow(AppPreferences(isFileLoggingEnabled = false))
        val writer = FileLogWriter()
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val repository = AppLogRepository(
            logsDir = logsDir,
            preferencesFlow = preferencesFlow,
            headerProvider = ::sampleHeader,
            scope = backgroundScope,
            ioDispatcher = dispatcher,
            writerFactory = ::ImmediateShardWriter,
        )
        repository.start(writer)
        runCurrent()

        var wasDelegated = false
        val handler = repository.wrapUncaughtExceptionHandler { _, _ ->
            wasDelegated = true
        }

        handler.uncaughtException(Thread.currentThread(), RuntimeException("Crash while disabled"))

        assertTrue(wasDelegated)
        assertFalse(logsDir.exists())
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
