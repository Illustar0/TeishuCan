package com.illustar0.teishucan.platform

import android.content.Context
import android.os.Build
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

@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class)
@Inject
class AndroidSystemPasswordManager(private val appContext: Context) : SystemPasswordManager {
    /** Android 14 起系统密码管理器才能主动拉起选择面板保存和填入密码。 */
    override val isSupported: Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE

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
