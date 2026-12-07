package com.illustar0.teishucan.platform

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

/**
 * 调用系统密码管理器存取账号密码的平台接口。
 *
 * 不能主动拉起凭据面板的平台提供 [PlatformFeature.Unavailable]，存取密码交给键盘自动填充。
 */
interface SystemPasswordManager {
    suspend fun pickPassword(): PickPasswordResult

    suspend fun savePassword(credential: PasswordCredentialData)

    suspend fun clearCredentialState()
}
