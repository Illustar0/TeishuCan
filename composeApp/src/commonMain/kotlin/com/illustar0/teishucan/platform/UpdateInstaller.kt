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

/** 校验已下载的应用更新包并拉起系统安装器的平台接口。 */
interface UpdateInstaller {
    /** 能在应用内下载安装的二进制架构，按设备偏好排列；不支持应用内自更新的平台为空。 */
    val supportedAbis: List<String>

    val isSelfInstallSupported: Boolean
        get() = supportedAbis.isNotEmpty()

    fun verifyArchive(archive: Path)

    fun install(archive: Path): UpdateInstallResult
}
