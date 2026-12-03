package com.illustar0.teishucan.platform

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import okio.Path

/** App Store 之外不能自行安装应用：iOS 只提示新版本，设置页据 [isSelfInstallSupported] 隐藏下载安装入口。 */
@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class)
@Inject
class IosUpdateInstaller : UpdateInstaller {
    override val isSelfInstallSupported: Boolean = false

    override fun verifyArchive(archive: Path) {
        throw UnsupportedOperationException("iOS cannot install downloaded app archives")
    }

    override fun install(archive: Path): UpdateInstallResult =
        throw UnsupportedOperationException("iOS cannot install downloaded app archives")
}

/** iOS 不允许应用主动拉起密码面板，存取密码都交给键盘上方的系统自动填充。 */
@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class)
@Inject
class IosSystemPasswordManager : SystemPasswordManager {
    override val isSupported: Boolean = false

    override suspend fun pickPassword(): PickPasswordResult = PickPasswordResult.Unavailable

    override suspend fun savePassword(credential: PasswordCredentialData) = Unit

    override suspend fun clearCredentialState() = Unit
}

/** 在接入 Firebase 之前 iOS 不收集遥测，设置页据 [isSupported] 隐藏诊断上报开关。 */
@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class)
@Inject
class IosDiagnosticsBackend : DiagnosticsBackend {
    override val isSupported: Boolean = false

    override fun setCollectionEnabled(isEnabled: Boolean) = Unit
}
