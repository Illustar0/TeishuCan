package com.illustar0.teishucan.platform

/** 待保存或从系统密码管理器取回的账号密码值对象。 */
data class PasswordCredentialData(
    val account: String,
    val password: String,
) {
    override fun toString(): String = "PasswordCredentialData(<redacted>)"
}

sealed interface PickPasswordResult {
    data class Picked(val credential: PasswordCredentialData) : PickPasswordResult

    data object Cancelled : PickPasswordResult

    data object NoSavedPassword : PickPasswordResult

    data object Unavailable : PickPasswordResult
}

/** 调用系统密码管理器存取账号密码的平台接口；不支持主动拉起凭据面板的平台返回 [isSupported] 为 `false`，交由键盘自动填充处理。 */
interface SystemPasswordManager {
    val isSupported: Boolean

    suspend fun pickPassword(): PickPasswordResult

    suspend fun savePassword(credential: PasswordCredentialData)

    suspend fun clearCredentialState()
}
