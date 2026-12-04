package com.illustar0.teishucan.platform

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn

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
