package com.illustar0.teishucan.platform

import com.illustar0.teishucan.data.DataStoreSubdirName
import com.illustar0.teishucan.data.DiagnosticHeader
import com.illustar0.teishucan.data.casDeviceId
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlin.experimental.ExperimentalNativeApi
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.toKString
import okio.FileSystem
import okio.Path
import okio.Path.Companion.toPath
import platform.Foundation.NSApplicationSupportDirectory
import platform.Foundation.NSCachesDirectory
import platform.Foundation.NSFileManager
import platform.Foundation.NSSearchPathDirectory
import platform.Foundation.NSThread
import platform.Foundation.NSUserDomainMask
import platform.UIKit.UIDevice
import platform.posix.uname
import platform.posix.utsname

/** Kotlin/Native 只产出 arm64 的 iOS 二进制，模拟器也是 Apple 芯片上的 arm64。 */
private val IosAbis = listOf("arm64")

@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class)
@Inject
class IosPlatformEnvironment : PlatformEnvironment {
    override val buildInfo: AppBuildInfo = currentPlatformAppBuildInfo()

    /** 偏好与快照放在 Application Support，不会像 Caches 那样被系统在空间不足时清掉。 */
    override val storagePaths: StoragePaths = StoragePaths(
        datastoreDir = userDirectory(NSApplicationSupportDirectory) / DataStoreSubdirName,
        cacheDir = userDirectory(NSCachesDirectory),
    )

    override val fileSystem: FileSystem = FileSystem.SYSTEM

    /** identifierForVendor 在同一开发者的应用全部卸载前保持不变；设备重启后尚未解锁时可能暂时取不到。 */
    override fun casDeviceId(): String {
        val vendorId = checkNotNull(UIDevice.currentDevice.identifierForVendor) { "Missing identifierForVendor" }
        return casDeviceId(vendorId.UUIDString)
    }

    override fun diagnosticHeader(): DiagnosticHeader {
        val device = UIDevice.currentDevice
        return DiagnosticHeader(
            versionName = buildInfo.versionName,
            versionCode = buildInfo.versionCode,
            osSummary = "${device.systemName} ${device.systemVersion}",
            device = hardwareModel(),
            supportedAbis = IosAbis,
        )
    }

    override fun supportedUpdateAbis(): List<String> = emptyList()

    @OptIn(ExperimentalNativeApi::class)
    override fun installFatalCrashHook(onFatalCrash: (contextLabel: String, throwable: Throwable) -> Unit) {
        var previous: ReportUnhandledExceptionHook? = null
        previous = setUnhandledExceptionHook { throwable ->
            try {
                onFatalCrash(currentThreadLabel(), throwable)
            } catch (_: Throwable) {
                // 崩溃路径不能掩盖原异常或阻碍运行时终止进程，始终转交给下游处理器。
            } finally {
                previous?.invoke(throwable)
            }
        }
    }
}

private fun userDirectory(directory: NSSearchPathDirectory): Path {
    val url = NSFileManager.defaultManager.URLForDirectory(
        directory = directory,
        inDomain = NSUserDomainMask,
        appropriateForURL = null,
        create = true,
        error = null,
    )
    return checkNotNull(url?.path) { "Missing user directory $directory" }.toPath()
}

/** 机型标识如 `iPhone18,1`；模拟器上是宿主架构 `arm64`。 */
private fun hardwareModel(): String = memScoped {
    val systemInfo = alloc<utsname>()
    uname(systemInfo.ptr)
    systemInfo.machine.toKString()
}

private fun currentThreadLabel(): String {
    val thread = NSThread.currentThread
    return when {
        thread.isMainThread -> "main"
        !thread.name.isNullOrEmpty() -> thread.name.orEmpty()
        else -> "background"
    }
}
