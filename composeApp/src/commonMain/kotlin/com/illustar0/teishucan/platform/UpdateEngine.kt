package com.illustar0.teishucan.platform

import com.illustar0.teishucan.domain.AppPreferences
import com.illustar0.teishucan.domain.LatestRelease
import okio.IOException

/** 下载得到的更新包校验值不匹配、无法解析、包标识不符或版本号倒退时抛出。 */
class UpdateVerificationException(message: String, cause: Throwable? = null) : IOException(message, cause)

class UpdateInstallException(cause: Throwable) : IOException(cause.toString(), cause)

enum class UpdateInstallResult {
    InstallerOpened,
    PermissionRequired,
}

/**
 * 当前平台检查、下载与安装应用更新的实现。
 *
 * 由外部商店或系统包管理器接管更新的运行环境在依赖图中提供 [PlatformFeature.Unavailable]，应用不再自行检查更新。
 */
sealed interface UpdateEngine {
    /** 查询远端最新正式版；当前环境无可用更新时返回 `null`。 */
    suspend fun latestRelease(): LatestRelease?

    /** 不能在应用内下载安装，只提示新版本并引导用户前往发布页面。 */
    interface ReleasePage : UpdateEngine

    /** 能在应用内下载、校验并安装新版本。 */
    interface SelfInstall : UpdateEngine {
        /** 判断 [release] 是否包含适用于当前设备的安装包。 */
        fun hasInstallablePackage(release: LatestRelease): Boolean

        /** 下载并校验 [release] 的安装包，通过 [onProgress] 汇报 `0f..1f` 进度（总大小未知时传 `null`）。 */
        suspend fun download(
            release: LatestRelease,
            preferences: AppPreferences,
            onProgress: suspend (Float?) -> Unit,
        )

        /** 启动已下载就绪的更新安装流程。 */
        fun install(): UpdateInstallResult

        /** 清理除 [keep] 以外已过期的本地安装包缓存。 */
        suspend fun cleanupCache(keep: LatestRelease?) {}
    }
}
