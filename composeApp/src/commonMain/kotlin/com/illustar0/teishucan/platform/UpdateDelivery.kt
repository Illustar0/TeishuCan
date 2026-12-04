package com.illustar0.teishucan.platform

import okio.IOException
import okio.Path

/** 下载得到的安装包无法解析、包名不匹配或版本号倒退时抛出。 */
class InvalidUpdateApkException(message: String) : IOException(message)

class UpdateInstallException(cause: Throwable) : IOException(cause.toString(), cause)

enum class UpdateInstallResult {
    InstallerOpened,
    PermissionRequired,
}

/** 当前平台把新版本交给用户的方式。 */
sealed interface UpdateDelivery {
    /** 不能在应用内安装，只提示新版本，由用户到 Release 页面自行下载。 */
    data object ReleasePage : UpdateDelivery

    /** 能在应用内下载安装包，校验后交给系统安装器。 */
    interface SelfInstall : UpdateDelivery {
        /**
         * 本机能安装的发布文件名后缀，按偏好排列，如 `arm64-v8a.apk`、`universal.apk`。
         *
         * 发布文件名的格式为 `TeishuCan-<版本号>-<后缀>`。
         */
        val packageSuffixes: List<String>

        /** 确认已下载的 [file] 是本应用可以安装的更新包，否则抛出 [InvalidUpdateApkException]。 */
        fun verify(file: Path)

        fun install(file: Path): UpdateInstallResult
    }
}
