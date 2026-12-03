package com.illustar0.teishucan.platform

import okio.IOException
import okio.Path

/** 下载得到的安装包无法解析、包名不匹配或版本号倒退时抛出。 */
class InvalidUpdateApkException(message: String) : IOException(message)

/** 拉起系统安装器失败时抛出。 */
class UpdateInstallException(cause: Throwable) : IOException(cause.toString(), cause)

/** 拉起更新安装包的结果。 */
enum class UpdateInstallResult {
    InstallerOpened,
    PermissionRequired,
}

/** 校验并拉起已下载应用安装包的平台出口；不支持应用内自更新的平台将 [isSelfInstallSupported] 置为 `false`。 */
interface UpdateInstaller {
    val isSelfInstallSupported: Boolean

    fun verifyArchive(archive: Path)

    fun install(archive: Path): UpdateInstallResult
}
