package com.illustar0.teishucan.platform

import android.content.Context
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CreatePasswordRequest
import androidx.credentials.CredentialManager
import androidx.credentials.GetCredentialRequest
import androidx.credentials.GetPasswordOption
import androidx.credentials.PasswordCredential
import androidx.credentials.exceptions.ClearCredentialException
import androidx.credentials.exceptions.CreateCredentialCancellationException
import androidx.credentials.exceptions.CreateCredentialException
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import co.touchlab.kermit.Logger
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn

private val log = Logger.withTag("TeishuCan.Account")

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

/** 面向系统密码管理器的窄接缝；不支持主动拉起凭据面板的平台返回 [isSupported] = `false`，由键盘自动填充接管。 */
interface SystemPasswordManager {
    val isSupported: Boolean

    suspend fun pickPassword(): PickPasswordResult

    suspend fun savePassword(credential: PasswordCredentialData)

    suspend fun clearCredentialState()
}

@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class)
@Inject
class AndroidSystemPasswordManager(private val appContext: Context) : SystemPasswordManager {
    override val isSupported: Boolean
        get() = PlatformCapabilities.isSystemPasswordManagerSupported

    override suspend fun pickPassword(): PickPasswordResult {
        if (!isSupported) return PickPasswordResult.Unavailable
        val activity = AndroidActivityHolder.activity ?: return PickPasswordResult.Unavailable
        val manager = CredentialManager.create(appContext)
        return try {
            val response = manager.getCredential(activity, GetCredentialRequest(listOf(GetPasswordOption())))
            val credential = response.credential
            if (credential is PasswordCredential) {
                PickPasswordResult.Picked(PasswordCredentialData(credential.id, credential.password))
            } else {
                PickPasswordResult.Unavailable
            }
        } catch (_: GetCredentialCancellationException) {
            PickPasswordResult.Cancelled
        } catch (_: NoCredentialException) {
            PickPasswordResult.NoSavedPassword
        } catch (cause: GetCredentialException) {
            log.w { "Could not get saved password from password manager: ${cause.javaClass.simpleName}" }
            PickPasswordResult.Unavailable
        }
    }

    override suspend fun savePassword(credential: PasswordCredentialData) {
        if (!isSupported) return
        val activity = AndroidActivityHolder.activity ?: return
        try {
            CredentialManager.create(appContext).createCredential(
                activity,
                CreatePasswordRequest(credential.account, credential.password),
            )
        } catch (cause: CreateCredentialException) {
            if (cause !is CreateCredentialCancellationException) {
                log.w { "Could not save password to password manager: ${cause.javaClass.simpleName}" }
            }
        }
    }

    override suspend fun clearCredentialState() {
        if (!isSupported) return
        try {
            CredentialManager.create(appContext).clearCredentialState(ClearCredentialStateRequest())
        } catch (cause: ClearCredentialException) {
            log.w { "Could not clear credential state: ${cause.javaClass.simpleName}" }
        }
    }
}
