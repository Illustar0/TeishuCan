package com.illustar0.teishucan.platform

import co.touchlab.kermit.LogWriter
import co.touchlab.kermit.Severity
import dev.nucleusframework.nativeproxy.NativeProxy
import dev.nucleusframework.nativessl.NativeTrustManager
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import io.sentry.Breadcrumb
import io.sentry.Sentry
import io.sentry.SentryLevel
import io.sentry.SentryOptions
import javax.net.ssl.SSLSocketFactory
import okio.Path

private const val DefaultDesktopSentryDsn =
    "https://3df64a549d4d3659a65e0b325fe1b5fb@o4510990484373504.ingest.us.sentry.io/4512598843719680"
private const val SentryDsnEnvVar = "SENTRY_DSN"
private const val SentryCacheDirName = "sentry"
private const val AppPackagePrefix = "com.illustar0.teishucan"
private const val DevTraceSampleRate = 1.0
private const val ProductionTraceSampleRate = 0.1
private const val DevVersionMarker = "-dev."

internal fun sentryReleaseName(versionName: String, versionCode: Int): String =
    "$AppPackagePrefix@$versionName+$versionCode"

internal fun sentryEnvironmentName(versionName: String): String =
    if (DevVersionMarker in versionName) "development" else "production"

internal fun sentryTraceSampleRate(versionName: String): Double =
    if (DevVersionMarker in versionName) DevTraceSampleRate else ProductionTraceSampleRate

/**
 * 桌面端基于 Sentry Java SDK 的诊断后端，受 [com.illustar0.teishucan.data.DiagnosticsController] 驱动。
 *
 * 仅在官方构建且用户允许诊断上报时初始化 Sentry；关闭时调用 `Sentry.close()` 立即停止采集并恢复原有异常处理器。
 */
@SingleIn(AppScope::class)
class SentryDiagnosticsBackend internal constructor(
    private val dsn: () -> String,
    private val versionName: () -> String,
    private val versionCode: () -> Int,
    private val cacheDir: Path,
    private val sslSocketFactory: () -> SSLSocketFactory?,
    private val installProxy: () -> Unit,
    private val configureExtra: (SentryOptions) -> Unit = {},
) : DiagnosticsBackend {
    @Inject
    constructor(environment: PlatformEnvironment) : this(
        dsn = { System.getenv(SentryDsnEnvVar)?.takeIf(String::isNotBlank) ?: DefaultDesktopSentryDsn },
        versionName = { GeneratedAppBuildInfo.VERSION_NAME },
        versionCode = { GeneratedAppBuildInfo.VERSION_CODE },
        cacheDir = environment.storagePaths.cacheDir / SentryCacheDirName,
        sslSocketFactory = { NativeTrustManager.sslContext.socketFactory },
        installProxy = { NativeProxy.install() },
    )

    private val lock = Any()
    private var isInitialized = false

    override fun setCollectionEnabled(isEnabled: Boolean) {
        synchronized(lock) {
            if (isEnabled) enable() else disable()
        }
    }

    private fun enable() {
        if (isInitialized && Sentry.isEnabled()) return
        val resolvedDsn = dsn().trim()
        if (resolvedDsn.isEmpty()) return

        installProxy()
        val currentVersionName = versionName()
        val currentVersionCode = versionCode()
        Sentry.init { options ->
            options.dsn = resolvedDsn
            options.release = sentryReleaseName(currentVersionName, currentVersionCode)
            options.dist = currentVersionCode.toString()
            options.environment = sentryEnvironmentName(currentVersionName)
            options.tracesSampleRate = sentryTraceSampleRate(currentVersionName)
            options.logs.isEnabled = true
            options.cacheDirPath = cacheDir.toString()
            options.addInAppInclude(AppPackagePrefix)
            sslSocketFactory()?.let { options.sslSocketFactory = it }
            configureExtra(options)
        }
        isInitialized = Sentry.isEnabled()
    }

    private fun disable() {
        if (isInitialized || Sentry.isEnabled()) {
            Sentry.close()
        }
        isInitialized = false
    }
}

/**
 * 将 Kermit 日志桥接到 Sentry：Info 及以上记为面包屑，Warn 及以上写入 Sentry Logs，Error 及以上上报为非致命异常。
 *
 * 诊断关闭时 [Sentry.isEnabled] 为 `false`，所有调用立即返回，不产生额外开销或数据留存。
 */
internal class SentryLogWriter : LogWriter() {
    override fun isLoggable(tag: String, severity: Severity): Boolean = severity >= Severity.Info

    override fun log(severity: Severity, message: String, tag: String, throwable: Throwable?) {
        if (!Sentry.isEnabled()) return

        val level = severity.toSentryLevel()
        val breadcrumb = Breadcrumb().apply {
            this.category = tag
            this.message = message
            this.level = level
            if (throwable != null) {
                setData("throwable", throwable.toString())
            }
        }
        Sentry.addBreadcrumb(breadcrumb)

        when (severity) {
            Severity.Warn -> Sentry.logger().warn("[%s] %s", tag, message)
            Severity.Error -> Sentry.logger().error("[%s] %s", tag, message)
            Severity.Assert -> Sentry.logger().fatal("[%s] %s", tag, message)
            else -> Unit
        }

        if (severity >= Severity.Error) {
            Sentry.withScope { scope ->
                scope.level = level
                scope.setTag("logger", tag)
                if (throwable != null) {
                    scope.setExtra("log_message", message)
                    Sentry.captureException(throwable)
                } else {
                    Sentry.captureMessage("[$tag] $message", level)
                }
            }
        }
    }
}

private fun Severity.toSentryLevel(): SentryLevel = when (this) {
    Severity.Verbose, Severity.Debug -> SentryLevel.DEBUG
    Severity.Info -> SentryLevel.INFO
    Severity.Warn -> SentryLevel.WARNING
    Severity.Error -> SentryLevel.ERROR
    Severity.Assert -> SentryLevel.FATAL
}
