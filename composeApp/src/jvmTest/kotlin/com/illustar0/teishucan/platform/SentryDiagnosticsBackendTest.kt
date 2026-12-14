package com.illustar0.teishucan.platform

import co.touchlab.kermit.Severity
import io.sentry.Hint
import io.sentry.ITransportFactory
import io.sentry.RequestDetails
import io.sentry.Sentry
import io.sentry.SentryEnvelope
import io.sentry.SentryEvent
import io.sentry.SentryLevel
import io.sentry.SentryOptions
import io.sentry.transport.ITransport
import io.sentry.transport.RateLimiter
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import okio.Path.Companion.toOkioPath

class SentryDiagnosticsBackendTest {
    @AfterTest
    fun tearDown() {
        Sentry.close()
    }

    @Test
    fun setCollectionEnabled_trueThenFalseThenTrue_togglesSentryLifecycle() {
        var capturedOptions: SentryOptions? = null
        var proxyInstallCount = 0
        val backend = createBackend(
            versionName = "1.1.0",
            versionCode = 1620,
            onInstallProxy = { proxyInstallCount++ },
            configureExtra = { options -> capturedOptions = options },
        )

        backend.setCollectionEnabled(true)

        assertTrue(Sentry.isEnabled())
        assertEquals(1, proxyInstallCount)
        val options = assertNotNull(capturedOptions)
        assertEquals("com.illustar0.teishucan@1.1.0+1620", options.release)
        assertEquals("1620", options.dist)
        assertEquals("production", options.environment)
        assertEquals(0.1, options.tracesSampleRate)
        assertFalse(options.dataCollectionResolver.isUserInfo)
        assertTrue(options.logs.isEnabled)
        assertTrue("com.illustar0.teishucan" in options.inAppIncludes)

        // Repeated enable is idempotent.
        backend.setCollectionEnabled(true)
        assertEquals(1, proxyInstallCount)

        backend.setCollectionEnabled(false)
        assertFalse(Sentry.isEnabled())

        backend.setCollectionEnabled(true)
        assertTrue(Sentry.isEnabled())
        assertEquals(2, proxyInstallCount)
    }

    @Test
    fun setCollectionEnabled_devVersion_usesDevelopmentEnvironmentAndFullSampling() {
        var capturedOptions: SentryOptions? = null
        val backend = createBackend(
            versionName = "1.1.0-dev.324+ga7b3887",
            versionCode = 1615,
            configureExtra = { options -> capturedOptions = options },
        )

        backend.setCollectionEnabled(true)

        val options = assertNotNull(capturedOptions)
        assertEquals("development", options.environment)
        assertEquals(1.0, options.tracesSampleRate)
    }

    @Test
    fun setCollectionEnabled_blankDsn_keepsSentryDisabled() {
        val backend = createBackend(dsn = "   ")

        backend.setCollectionEnabled(true)

        assertFalse(Sentry.isEnabled())
    }

    @Test
    fun sentryLogWriter_whenDisabled_ignoresErrors() {
        val writer = SentryLogWriter()

        assertFalse(writer.isLoggable("Tag", Severity.Debug))
        assertTrue(writer.isLoggable("Tag", Severity.Info))
        writer.log(Severity.Error, "Should not send", "TeishuCan.Test", IllegalStateException("boom"))

        assertFalse(Sentry.isEnabled())
    }

    @Test
    fun sentryLogWriter_whenEnabled_recordsBreadcrumbsAndCapturesErrors() {
        val capturedEvents = mutableListOf<SentryEvent>()
        val backend = createBackend(
            configureExtra = { options ->
                options.beforeSend = SentryOptions.BeforeSendCallback { event, _ ->
                    capturedEvents += event
                    null
                }
            },
        )
        backend.setCollectionEnabled(true)
        val writer = SentryLogWriter()

        writer.log(Severity.Info, "Loaded timetable", "TeishuCan.Timetable", null)
        writer.log(Severity.Warn, "Retrying request", "TeishuCan.Network", null)
        assertEquals(0, capturedEvents.size)

        writer.log(Severity.Error, "Unexpected failure", "TeishuCan.Test", IllegalStateException("boom"))
        writer.log(Severity.Assert, "Invariant broken", "TeishuCan.Test", null)

        assertEquals(2, capturedEvents.size)

        val exceptionEvent = capturedEvents[0]
        assertEquals(SentryLevel.ERROR, exceptionEvent.level)
        assertEquals("TeishuCan.Test", exceptionEvent.getTag("logger"))
        assertEquals("boom", exceptionEvent.throwable?.message)
        val breadcrumbMessages = exceptionEvent.breadcrumbs.orEmpty().mapNotNull { it.message }
        assertTrue("Loaded timetable" in breadcrumbMessages)
        assertTrue("Retrying request" in breadcrumbMessages)

        val messageEvent = capturedEvents[1]
        assertEquals(SentryLevel.FATAL, messageEvent.level)
        assertEquals("[TeishuCan.Test] Invariant broken", messageEvent.message?.formatted)
    }

    private fun createBackend(
        dsn: String = "https://public@example.ingest.sentry.io/1",
        versionName: String = "1.1.0",
        versionCode: Int = 1620,
        onInstallProxy: () -> Unit = {},
        configureExtra: (SentryOptions) -> Unit = {},
    ): SentryDiagnosticsBackend {
        val tempDir = Files.createTempDirectory("teishucan-sentry-test").apply { toFile().deleteOnExit() }
        return SentryDiagnosticsBackend(
            dsn = { dsn },
            versionName = { versionName },
            versionCode = { versionCode },
            cacheDir = tempDir.toOkioPath(),
            sslSocketFactory = { null },
            installProxy = onInstallProxy,
            configureExtra = { options ->
                options.setTransportFactory(NoOpTransportFactory)
                configureExtra(options)
            },
        )
    }

    private object NoOpTransportFactory : ITransportFactory {
        override fun create(options: SentryOptions, requestDetails: RequestDetails): ITransport = object : ITransport {
            override fun send(envelope: SentryEnvelope, hint: Hint) = Unit
            override fun flush(timeoutMillis: Long) = Unit
            override fun getRateLimiter(): RateLimiter? = null
            override fun close() = Unit
            override fun close(isRestarting: Boolean) = Unit
        }
    }
}
