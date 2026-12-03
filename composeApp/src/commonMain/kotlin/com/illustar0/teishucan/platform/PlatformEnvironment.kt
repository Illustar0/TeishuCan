package com.illustar0.teishucan.platform

import com.illustar0.teishucan.data.DiagnosticHeader
import okio.FileSystem
import okio.Path

data class AppBuildInfo(
    val versionName: String,
    val versionCode: Int,
)

data class StoragePaths(
    val datastoreDir: Path,
    val cacheDir: Path,
)

/** 隔离宿主系统的目录规范、版本元信息、设备指纹、更新架构与未捕获崩溃挂钩。 */
interface PlatformEnvironment {
    val buildInfo: AppBuildInfo
    val storagePaths: StoragePaths
    val fileSystem: FileSystem

    /** 统一身份认证信任设备所用的稳定设备标识。 */
    fun casDeviceId(): String

    /** 导出日志头部所需的系统与硬件摘要，不含账号数据。 */
    fun diagnosticHeader(): DiagnosticHeader

    /** 当前平台支持应用内下载安装的二进制架构列表；不支持应用内自更新时返回空列表。 */
    fun supportedUpdateAbis(): List<String>

    /** 在系统终止崩溃进程前挂载同步回调，并始终转交原有全局崩溃处理器。 */
    fun installFatalCrashHook(onFatalCrash: (contextLabel: String, throwable: Throwable) -> Unit)
}
