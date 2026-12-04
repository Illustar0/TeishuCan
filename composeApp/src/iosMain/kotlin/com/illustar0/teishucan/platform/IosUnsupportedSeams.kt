package com.illustar0.teishucan.platform

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import okio.Path

/** iOS 沙盒不允许应用自行安装下载的升级包；[supportedAbis] 返回空列表以关闭应用内自更新。 */
@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class)
@Inject
class IosUpdateInstaller : UpdateInstaller {
    override val supportedAbis: List<String> = emptyList()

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
