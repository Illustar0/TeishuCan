package com.illustar0.teishucan.platform

import com.illustar0.teishucan.data.DataStoreSubdirName
import com.illustar0.teishucan.data.DiagnosticHeader
import com.illustar0.teishucan.data.casDeviceId
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import java.util.UUID
import okio.FileSystem
import okio.Path
import okio.Path.Companion.toPath

private const val AppDirName = "TeishuCan"
private const val DeviceIdFileName = "device-id"

@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class)
@Inject
class JvmPlatformEnvironment : PlatformEnvironment {
    private val appDirectories = currentOsAppDirectories()

    override val storagePaths: StoragePaths = StoragePaths(
        datastoreDir = appDirectories.data / DataStoreSubdirName,
        cacheDir = appDirectories.cache,
    )

    override val fileSystem: FileSystem = FileSystem.SYSTEM

    /** 桌面系统不给应用提供设备标识，首次使用时生成一个随机 UUID 存进数据目录。 */
    private val deviceId: String by lazy { readOrCreateDeviceId(appDirectories.data / DeviceIdFileName) }

    override fun casDeviceId(): String = casDeviceId(deviceId)

    override fun diagnosticHeader(): DiagnosticHeader {
        val runtimeVersion = System.getProperty("java.runtime.version") ?: System.getProperty("java.version")
        val device = listOfNotNull(System.getProperty("java.vm.name"), runtimeVersion)
            .filter(String::isNotBlank)
            .joinToString(" ")
            .ifBlank { "JVM" }
        return DiagnosticHeader(
            versionName = GeneratedAppBuildInfo.VERSION_NAME,
            versionCode = GeneratedAppBuildInfo.VERSION_CODE,
            osSummary = "${System.getProperty("os.name")} ${System.getProperty("os.version")}",
            // 桌面端读不到机型，改记运行时版本；Native Image 下 java.runtime.version 可能为空。
            device = device,
            supportedAbis = listOf(System.getProperty("os.arch")),
        )
    }

    override fun installFatalCrashHook(onFatalCrash: (contextLabel: String, throwable: Throwable) -> Unit) =
        installThreadFatalCrashHook(onFatalCrash)

    private fun readOrCreateDeviceId(file: Path): String {
        if (fileSystem.exists(file)) return fileSystem.read(file) { readUtf8() }
        val id = UUID.randomUUID().toString()
        fileSystem.createDirectories(checkNotNull(file.parent))
        fileSystem.write(file) { writeUtf8(id) }
        return id
    }
}

private class AppDirectories(val data: Path, val cache: Path)

/** 按各桌面系统的惯例取应用数据目录和缓存目录。 */
private fun currentOsAppDirectories(): AppDirectories {
    val home = System.getProperty("user.home").toPath()
    val osName = System.getProperty("os.name").lowercase()
    return when {
        osName.startsWith("mac") -> AppDirectories(
            data = home / "Library" / "Application Support" / AppDirName,
            cache = home / "Library" / "Caches" / AppDirName,
        )
        osName.startsWith("windows") -> AppDirectories(
            data = checkNotNull(System.getenv("APPDATA")) { "Missing APPDATA" }.toPath() / AppDirName,
            cache = checkNotNull(System.getenv("LOCALAPPDATA")) { "Missing LOCALAPPDATA" }.toPath() / AppDirName,
        )
        else -> AppDirectories(
            data = (System.getenv("XDG_DATA_HOME")?.toPath() ?: home / ".local" / "share") / AppDirName,
            cache = (System.getenv("XDG_CACHE_HOME")?.toPath() ?: home / ".cache") / AppDirName,
        )
    }
}
