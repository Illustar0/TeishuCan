package com.illustar0.teishucan.ui.settings

import co.touchlab.kermit.LogWriter
import co.touchlab.kermit.Severity
import com.illustar0.teishucan.data.AppLogRepository
import com.illustar0.teishucan.data.AppUpdateRepository
import com.illustar0.teishucan.data.DiagnosticHeader
import com.illustar0.teishucan.data.FileLogWriter
import com.illustar0.teishucan.data.GithubReleaseSource
import com.illustar0.teishucan.data.JsonDataStore
import com.illustar0.teishucan.data.JsonSerializer
import com.illustar0.teishucan.data.LogExportException
import com.illustar0.teishucan.data.UpdateCheckCache
import com.illustar0.teishucan.data.UpdateCheckException
import com.illustar0.teishucan.domain.AppPreferences
import com.illustar0.teishucan.platform.DocumentExporter
import com.illustar0.teishucan.platform.UpdateDelivery
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respondError
import io.ktor.http.HttpStatusCode
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import okio.FileSystem
import okio.IOException
import okio.Path
import okio.Path.Companion.toPath
import okio.buffer
import okio.fakefilesystem.FakeFileSystem
import okio.use

@OptIn(ExperimentalCoroutinesApi::class, ExperimentalUuidApi::class)
class AboutViewModelTest {
    private val mainDispatcher = UnconfinedTestDispatcher()

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(mainDispatcher)
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun exportLogs_shareFailure_capturesInLogExportFailureWithoutTouchingUpdateFailure() = runTest(mainDispatcher) {
        val fs = FakeFileSystem()
        val logsDir = "/cache/logs".toPath()
        val updates = createUpdates(
            engine = MockEngine { respondError(HttpStatusCode.ServiceUnavailable) },
            fileSystem = fs,
            scope = backgroundScope,
        )
        val logs = createLogs(fileSystem = fs, logsDir = logsDir, scope = backgroundScope)
        logs.start(FileLogWriter())
        fs.createDirectories(logsDir)
        fs.sink(logsDir / "teishucan.log").buffer().use { it.writeUtf8("sample log line\n") }

        val exporter = object : DocumentExporter {
            override suspend fun saveTextDocument(suggestedName: String, extension: String, content: String): Boolean =
                false

            override suspend fun shareFile(path: Path) {
                throw IOException("share failed")
            }
        }
        val viewModel = AboutViewModel(updates = updates, logs = logs, documentExporter = exporter)

        viewModel.exportLogs()

        val failure = viewModel.logExportFailure.failure.first { it != null }
        assertIs<LogExportException>(failure)
        assertNull(updates.failure.failure.value)
    }

    @Test
    fun checkManually_httpFailure_capturesInGlobalUpdateFailure() = runTest(mainDispatcher) {
        val fs = FakeFileSystem()
        val updates = createUpdates(
            engine = MockEngine { respondError(HttpStatusCode.ServiceUnavailable) },
            fileSystem = fs,
            scope = backgroundScope,
        )
        val logs = createLogs(fileSystem = fs, logsDir = "/cache/logs".toPath(), scope = backgroundScope)
        val exporter = object : DocumentExporter {
            override suspend fun saveTextDocument(suggestedName: String, extension: String, content: String): Boolean =
                false

            override suspend fun shareFile(path: Path) = Unit
        }
        val viewModel = AboutViewModel(updates = updates, logs = logs, documentExporter = exporter)

        viewModel.checkManually()

        val failure = updates.failure.failure.first { it != null }
        assertIs<UpdateCheckException>(failure)
        assertNull(viewModel.logExportFailure.failure.value)
    }

    private fun createUpdates(
        engine: MockEngine,
        fileSystem: FileSystem,
        scope: CoroutineScope,
    ): AppUpdateRepository {
        val httpClient = HttpClient(engine)
        val cacheStore = JsonDataStore(
            path = "/datastore/about_vm_${Uuid.random()}.json".toPath(),
            serializer = JsonSerializer(UpdateCheckCache(), UpdateCheckCache.serializer()),
            scope = scope,
            fileSystem = fileSystem,
        )
        return AppUpdateRepository(
            httpClient = httpClient,
            releaseSource = GithubReleaseSource(httpClient),
            preferencesFlow = MutableStateFlow(AppPreferences()),
            cacheStore = cacheStore,
            updatesDir = "/cache/updates".toPath(),
            fileSystem = fileSystem,
            delivery = UpdateDelivery.ReleasePage,
            installedVersion = { "0.1.0" },
            scope = scope,
            ioDispatcher = mainDispatcher,
        )
    }

    private fun createLogs(
        fileSystem: FileSystem,
        logsDir: Path,
        scope: CoroutineScope,
    ): AppLogRepository = AppLogRepository(
        logsDir = logsDir,
        fileSystem = fileSystem,
        preferencesFlow = MutableStateFlow(AppPreferences(isFileLoggingEnabled = true)),
        headerProvider = {
            DiagnosticHeader(
                versionName = "0.1.0",
                versionCode = 1001,
                osSummary = "Test OS",
                device = "Test Device",
                supportedAbis = emptyList(),
            )
        },
        scope = scope,
        ioDispatcher = mainDispatcher,
        writerFactory = {
            object : LogWriter() {
                override fun log(severity: Severity, message: String, tag: String, throwable: Throwable?) = Unit
            }
        },
    )
}
