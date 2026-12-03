package com.illustar0.teishucan.ui.settings

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CreatePasswordRequest
import androidx.credentials.CredentialManager
import androidx.credentials.PasswordCredential
import androidx.credentials.exceptions.ClearCredentialException
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import co.touchlab.kermit.Logger
import com.illustar0.teishucan.R
import com.illustar0.teishucan.concurrency.PendingFailure
import com.illustar0.teishucan.data.ZzuSession
import com.illustar0.teishucan.domain.AccountState
import com.illustar0.teishucan.domain.LoginResult
import com.illustar0.teishucan.domain.campusReason
import com.illustar0.teishucan.platform.PlatformCapabilities
import com.illustar0.teishucan.ui.component.ActionOutcome
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metro.Inject
import dev.zacsweers.metrox.viewmodel.ViewModelKey
import kotlin.time.TimeMark
import kotlin.time.TimeSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch

private val log = Logger.withTag("TeishuCan.Account")

enum class LoginAction { Login, SavedPasswordLogin, SendCode, VerifyCode }

/**
 * 一次登录尝试，从打开登录面板到面板关闭。
 *
 * 每次打开都是新实例，结束后整体丢弃，因此不必逐项清理，下一次也看不到这一次的任何输入。
 * 由 ViewModel 持有，转屏时验证码流程才不会丢。
 */
class LoginAttempt {
    val account = TextFieldState()
    val password = TextFieldState()
    var activeAction by mutableStateOf<LoginAction?>(null)
    var failure by mutableStateOf<LoginFailure?>(null)
    var passwordManagerFeedback by mutableStateOf<PasswordManagerFeedback?>(null)

    /** 等待短信验证时不为 null，回到账号密码页就丢弃。 */
    var mfa by mutableStateOf<MfaVerification?>(null)

    val isSubmitting: Boolean
        get() = activeAction != null

    internal val canSubmitCredentials: Boolean
        get() = !isSubmitting && mfa == null
}

/** 登录尝试里的短信验证一步。[passwordSave] 等验证通过后才交给系统密码管理器。 */
class MfaVerification(
    internal val passwordSave: CreatePasswordRequest?,
    securePhone: String? = null,
) {
    var securePhone by mutableStateOf(securePhone)
        internal set
    val code = TextFieldState()

    /** 最近一次发出验证码的时刻，还没发过时为 null。界面重建后据此接着倒数重发间隔。 */
    var codeSentAt by mutableStateOf<TimeMark?>(null)
        internal set
    var shouldTrustDevice by mutableStateOf(true)

    val isCodeRequested: Boolean
        get() = codeSentAt != null
}

data class LoginFailure(@param:StringRes val fallbackMessage: Int, val reason: String?)

data class PasswordManagerFeedback(@param:StringRes val messageRes: Int, val isError: Boolean)

@Inject
@ViewModelKey
@ContributesIntoMap(AppScope::class)
class AccountViewModel(
    private val session: ZzuSession,
    private val appContext: Context,
) : ViewModel() {
    private val outcomes = Channel<ActionOutcome>(Channel.CONFLATED)

    val account: StateFlow<AccountState> = session.account
    val loginOutcomes: Flow<ActionOutcome> = outcomes.receiveAsFlow()
    val logoutFailure = PendingFailure()

    /**
     * 等待交给系统密码管理器保存的账号密码，没有时为 null。
     *
     * 用状态而不是事件保存：界面在保存途中重建时会重新发起，处理完后由界面用 [consumePasswordSave] 确认。
     */
    var pendingPasswordSave by mutableStateOf<CreatePasswordRequest?>(null)
        private set

    /** 进行中的登录尝试，只在登录面板打开期间存在。 */
    var login by mutableStateOf<LoginAttempt?>(null)
        private set

    fun startLogin() {
        if (login == null) login = LoginAttempt()
    }

    /** 用户关闭登录面板，尝试就此结束，服务端那次未完成的登录也一并放弃。 */
    fun cancelLogin() {
        val attempt = login ?: return
        if (attempt.isSubmitting) return
        login = null
        session.abandonLogin()
    }

    fun submitCredentials() {
        val attempt = login ?: return
        authenticate(
            attempt,
            attempt.account.text.toString().trim(),
            attempt.password.text.toString(),
            LoginAction.Login,
        )
    }

    fun submitSavedPassword(credential: PasswordCredential) {
        val attempt = login ?: return
        if (!attempt.canSubmitCredentials) return
        attempt.password.clearText()
        authenticate(attempt, credential.id.trim(), credential.password, LoginAction.SavedPasswordLogin)
    }

    private fun authenticate(
        attempt: LoginAttempt,
        account: String,
        password: String,
        action: LoginAction,
    ) {
        if (!attempt.canSubmitCredentials) return
        if (account.isEmpty() || password.isEmpty()) {
            attempt.failure = LoginFailure(R.string.login_failed, reason = null)
            return
        }
        attempt.account.setTextAndPlaceCursorAtEnd(account)
        val shouldOfferPasswordSave =
            action == LoginAction.Login && PlatformCapabilities.isSystemPasswordManagerSupported
        submit(attempt, action, R.string.login_failed, onFailure = { attempt.password.clearText() }) {
            val passwordSave = if (shouldOfferPasswordSave) CreatePasswordRequest(account, password) else null
            when (val result = session.login(account, password)) {
                LoginResult.SignedIn -> finishLogin(passwordSave)
                is LoginResult.MfaRequired -> attempt.mfa = MfaVerification(passwordSave, result.securePhone)
            }
        }
    }

    fun sendMfaCode() {
        val attempt = login ?: return
        val mfa = attempt.mfa ?: return
        submit(attempt, LoginAction.SendCode, R.string.mfa_send_failed) {
            session.sendMfaCode()?.let { mfa.securePhone = it }
            mfa.codeSentAt = TimeSource.Monotonic.markNow()
        }
    }

    fun verifyMfa() {
        val attempt = login ?: return
        val mfa = attempt.mfa ?: return
        submit(attempt, LoginAction.VerifyCode, R.string.mfa_failed, onFailure = { mfa.code.clearText() }) {
            session.verifyMfa(mfa.code.text.toString(), shouldTrustDevice = mfa.shouldTrustDevice)
            finishLogin(mfa.passwordSave)
        }
    }

    /** 从验证码页回到账号密码页。等待验证的那次登录随之放弃，重新提交会开始新的一次。 */
    fun leaveMfa() {
        val attempt = login ?: return
        if (attempt.mfa == null || attempt.isSubmitting) return
        attempt.mfa = null
        attempt.failure = null
        session.abandonLogin()
    }

    fun logout() {
        viewModelScope.launch {
            logoutFailure.capture {
                session.logout()
                pendingPasswordSave = null
                if (PlatformCapabilities.isSystemPasswordManagerSupported) {
                    try {
                        CredentialManager.create(appContext).clearCredentialState(ClearCredentialStateRequest())
                    } catch (cause: ClearCredentialException) {
                        log.w { "Could not clear credential state: ${cause.javaClass.simpleName}" }
                    }
                }
            }
        }
    }

    override fun onCleared() {
        // 尝试活不过持有它的界面，界面销毁时服务端那次未完成的登录也不该留下。
        session.abandonLogin()
    }

    private fun finishLogin(passwordSave: CreatePasswordRequest?) {
        outcomes.trySend(ActionOutcome.Succeeded)
        login = null
        if (passwordSave != null) {
            pendingPasswordSave = passwordSave
        }
    }

    /** 确认 [request] 已交给系统密码管理器处理过，不论用户是否保存。这期间又到来的新请求会保留。 */
    fun consumePasswordSave(request: CreatePasswordRequest) {
        if (pendingPasswordSave === request) pendingPasswordSave = null
    }

    private fun submit(
        attempt: LoginAttempt,
        action: LoginAction,
        @StringRes failureMessage: Int,
        onFailure: () -> Unit = {},
        step: suspend () -> Unit,
    ) {
        if (attempt.isSubmitting) return
        attempt.failure = null
        attempt.passwordManagerFeedback = null
        attempt.activeAction = action
        viewModelScope.launch {
            try {
                step()
            } catch (cause: CancellationException) {
                throw cause
            } catch (cause: Exception) {
                // ZzuSession 已按失败种类记录了日志。
                onFailure()
                attempt.failure = LoginFailure(failureMessage, cause.campusReason)
                outcomes.trySend(ActionOutcome.Failed)
            } finally {
                attempt.activeAction = null
            }
        }
    }
}
