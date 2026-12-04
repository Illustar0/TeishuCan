package com.illustar0.teishucan.platform

import com.illustar0.teishucan.data.DiagnosticHeader
import okio.FileSystem
import okio.Path

data class StoragePaths(
    val datastoreDir: Path,
    val cacheDir: Path,
)

/** 提供平台文件目录、设备标识、诊断环境信息与全局崩溃监听的宿主接口。 */
interface PlatformEnvironment {
    val storagePaths: StoragePaths
    val fileSystem: FileSystem

    /** 统一身份认证信任设备所用的稳定设备标识。 */
    fun casDeviceId(): String

    /** 导出日志头部所需的系统与硬件摘要，不含账号数据。 */
    fun diagnosticHeader(): DiagnosticHeader

    /** 在系统终止崩溃进程前挂载同步回调，并始终转交原有全局崩溃处理器。 */
    fun installFatalCrashHook(onFatalCrash: (contextLabel: String, throwable: Throwable) -> Unit)
}
