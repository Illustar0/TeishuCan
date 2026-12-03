package com.illustar0.teishucan.data

import android.annotation.SuppressLint
import android.content.Context
import android.provider.Settings
import co.touchlab.kermit.Logger
import co.touchlab.kermit.Severity
import com.illustar0.teishucan.concurrency.RefreshTracker
import com.illustar0.teishucan.di.ApplicationScope
import com.illustar0.teishucan.domain.AccountState
import com.illustar0.teishucan.domain.CampusFeature
import com.illustar0.teishucan.domain.CampusRequestException
import com.illustar0.teishucan.domain.LoginResult
import com.illustar0.teishucan.domain.StudentProfile
import com.illustar0.zzu.AuthenticationErrorKind
import com.illustar0.zzu.ZzuException
import com.illustar0.zzu.cas.PersonalInfo
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.concurrent.atomics.AtomicLong
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.concurrent.atomics.incrementAndFetch
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Instant
import kotlin.time.TimeSource

private val log = Logger.withTag("TeishuCan.Zzu")

/**
 * 记录 [operation] 的开始与耗时，[operation] 是一个名词短语，例如 “CAS login”。
 * 只有 Started 没有 Finished，就是卡住或失败在这一步。
 */
internal suspend fun <T> logged(operation: String, block: suspend () -> T): T {
    val startedAt = TimeSource.Monotonic.markNow()
    log.i { "Started $operation" }
    return block().also { log.i { "Finished $operation in ${startedAt.elapsedNow()}" } }
}

private val SignInEndingFailures = setOf(
    AuthenticationErrorKind.INVALID_CREDENTIALS,
    AuthenticationErrorKind.TOKEN_EXPIRED,
    AuthenticationErrorKind.NOT_AUTHENTICATED,
    AuthenticationErrorKind.MFA_REQUIRED,
)

/**
 * 校园服务失败该记的日志级别，它决定这次失败是否单独上报。
 *
 * 网络与服务端故障、业务拒绝、密码或验证码错误，重试或改正输入就能恢复，记 [Severity.Warn]，只留作崩溃报告的上下文。
 * 其余说明校园服务改了接口，或 SDK、本应用有缺陷，记 [Severity.Error]，单独上报为非致命异常。
 *
 * [isLoginStep] 区分同一种失败在两种场景下的含义。登录步骤的输入来自用户，无效输入不算缺陷；
 * 登录被放弃时客户端随之关闭，进行中的步骤因此抛出的 [IllegalStateException] 也不算。
 * 请求的参数都由代码拼出，又只在登录期间发出，这两种失败都意味着缺陷。
 */
internal fun campusFailureSeverity(cause: Exception, isLoginStep: Boolean): Severity = when (cause) {
    is ZzuException -> cause.severity(isLoginStep)
    is IllegalStateException -> if (isLoginStep) Severity.Warn else Severity.Error
    else -> Severity.Error
}

/** SDK 新增失败种类时这里不再穷尽，编译失败会提醒为它定级。 */
private fun ZzuException.severity(isLoginStep: Boolean): Severity = when (this) {
    is ZzuException.Transport,
    is ZzuException.Timeout,
    is ZzuException.Http,
    is ZzuException.Remote,
    is ZzuException.NotFound,
    -> Severity.Warn

    is ZzuException.Authentication -> if (kind == AuthenticationErrorKind.UNKNOWN) Severity.Error else Severity.Warn

    is ZzuException.InvalidInput -> if (isLoginStep) Severity.Warn else Severity.Error

    is ZzuException.Decode,
    is ZzuException.Crypto,
    is ZzuException.Runtime,
    is ZzuException.Panic,
    is ZzuException.UnknownMethod,
    is ZzuException.Unknown,
    -> Severity.Error
}

/**
 * 按 [campusFailureSeverity] 记录一次校园服务失败，正文是 [message] 加上 [cause]。
 *
 * 崩溃报告里的日志只有正文，不带异常，所以要把 [cause] 写进正文。SDK 的异常文本里请求地址已脱敏，响应正文只给长度。
 */
private inline fun logCampusFailure(cause: Exception, isLoginStep: Boolean, message: () -> String) {
    log.logBlock(campusFailureSeverity(cause, isLoginStep), log.tag, cause) { "${message()}: $cause" }
}

internal sealed interface SessionState : SnapshotSession {
    /** 这个状态持有的客户端。它的身份区分不同的登录，没有登录时为 null。 */
    val clients: ZzuClients?
        get() = null

    override val isRestoring: Boolean
        get() = this == Restoring

    override val snapshotOwner: Any?
        get() = null

    override val snapshotSignInId: String?
        get() = null

    data object Restoring : SessionState

    data object SignedOut : SessionState

    /** 一次尚未完成的登录，可能正在等待短信验证。 */
    class LoggingIn(override val clients: ZzuClients) : SessionState
}

/** 一次已完成的登录，[session] 与磁盘上的存档相同。存档更新时实例随之替换，[clients] 不变。 */
internal class SignIn(override val clients: ZzuClients, val session: StoredSession) : SessionState {
    val id: String get() = session.signInId

    override val snapshotOwner: Any get() = clients

    override val snapshotSignInId: String get() = id
}

/**
 * 账号的登录状态机，也是各功能仓库访问校园服务的唯一入口 [request]。
 *
 * 保存的会话与登录状态始终一致：已登录才有存档，登录结束即删除。因此启动时
 * 只读本机就能恢复登录，离线启动不会掉线，令牌留到第一次请求时再激活。
 *
 * 这里也是学生资料的唯一来源：资料与令牌一起存在 [SignIn.session] 中，界面从 [account] 读取。
 * 其余数据的快照由各仓库的 [SnapshotStore] 跟随 [state] 自行保存，登录结束时它们各自删除。
 */
@OptIn(ExperimentalAtomicApi::class)
@Singleton
class ZzuSession @Inject constructor(
    @ApplicationContext private val context: Context,
    private val store: EncryptedSessionStore,
    @ApplicationScope private val scope: CoroutineScope,
) {
    private val mutableState = MutableStateFlow<SessionState>(SessionState.Restoring)

    internal val state: StateFlow<SessionState> = mutableState.asStateFlow()

    private val deviceId: String by lazy {
        @SuppressLint("HardwareIds") // 只用来派生登录设备标识，见 casDeviceId。
        val androidId = Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID)
        casDeviceId(checkNotNull(androidId) { "Missing ANDROID_ID" })
    }

    /** 串行化状态切换与存档读写，两者才能保持一致。持有期间只做本地操作，不等待网络。 */
    private val transitionLock = Mutex()
    private val profileRefresh = RefreshTracker()
    private val profileRefreshVersions = AtomicLong(0L)

    val isProfileRefreshing: StateFlow<Boolean> = profileRefresh.isRefreshing

    val account: StateFlow<AccountState> = mutableState
        .map { state ->
            when (state) {
                SessionState.Restoring -> AccountState.Restoring
                SessionState.SignedOut, is SessionState.LoggingIn -> AccountState.SignedOut
                is SignIn -> AccountState.SignedIn(account = state.session.account, profile = state.session.profile)
            }
        }
        .stateIn(scope, SharingStarted.Eagerly, AccountState.Restoring)

    init {
        scope.launch {
            val restored = try {
                restoredState()
            } catch (cause: CancellationException) {
                throw cause
            } catch (cause: Exception) {
                log.e(cause) { "Could not restore saved session: $cause" }
                SessionState.SignedOut
            }
            mutableState.value = restored
        }
    }

    private suspend fun restoredState(): SessionState {
        val saved = store.read()
        if (saved == null) {
            log.i { "Found no saved session" }
            return SessionState.SignedOut
        }
        val clients = newClients(saved.account, saved.password)
        try {
            clients.presetTokens(saved.tokens)
        } catch (cause: Throwable) {
            clients.close()
            throw cause
        }
        log.i { "Restored saved session" }
        return SignIn(clients, saved)
    }

    /**
     * 在后台线程创建一次登录的客户端：进程内第一次创建时 SDK 要加载 libzzu 并读出全部系统根证书，不能占着主线程。
     *
     * 客户端建好时调用方已被取消的话，[withContext] 会丢弃结果，所以由这里关掉它。
     */
    private suspend fun newClients(account: String, password: String): ZzuClients {
        var created: ZzuClients? = null
        try {
            return withContext(Dispatchers.IO) {
                ZzuClients(account, password, deviceId).also { created = it }
            }
        } catch (cause: CancellationException) {
            created?.close()
            throw cause
        }
    }

    suspend fun login(account: String, password: String): LoginResult = accountStep("sign in") {
        require(account.isNotBlank() && password.isNotEmpty())
        awaitRestored()
        val clients = newClients(account, password)
        replaceState(SessionState.LoggingIn(clients))
        try {
            authenticate(clients)
        } catch (cause: Throwable) {
            end(clients)
            throw cause
        }
    }

    private suspend fun authenticate(clients: ZzuClients): LoginResult = try {
        logged("CAS login") { clients.cas.login() }
        finishLogin(clients)
        LoginResult.SignedIn
    } catch (cause: ZzuException.Authentication) {
        if (cause.kind != AuthenticationErrorKind.MFA_REQUIRED) throw cause
        val challenge = logged("MFA preparation") { clients.cas.prepareSms() }
        log.i { "Login requires MFA" }
        LoginResult.MfaRequired(challenge.securePhone.normalizedPhone())
    }

    /** 为返回 [LoginResult.MfaRequired] 的登录发送验证码，返回脱敏安全手机号（未提供时为 null）。 */
    suspend fun sendMfaCode(): String? = accountStep("send MFA code") {
        val clients = awaitingMfa()
        logged("MFA code delivery") { clients.cas.sendSms() }.securePhone.normalizedPhone()
    }

    /** 用 [code] 完成返回 [LoginResult.MfaRequired] 的登录。[shouldTrustDevice] 为 true 时同时标记本设备为受信任设备。 */
    suspend fun verifyMfa(code: String, shouldTrustDevice: Boolean = false) {
        accountStep("verify MFA code") {
            val clients = awaitingMfa()
            logged("MFA verification") {
                clients.cas.verifySms(code)
                clients.cas.login()
            }
            if (shouldTrustDevice) {
                trustCurrentDevice(clients)
            }
            finishLogin(clients)
        }
    }

    private suspend fun trustCurrentDevice(clients: ZzuClients) {
        try {
            logged("device trust update") { clients.cas.setDeviceTrust(deviceId, isTrusted = true) }
        } catch (cause: ZzuException) {
            logCampusFailure(cause, isLoginStep = true) { "Could not mark device as trusted" }
        }
    }

    /**
     * 放弃尚未完成的登录并释放它的客户端，例如用户在等待短信验证时离开。
     *
     * 只结束调用这一刻的那次登录。结束在后台完成，调用方不必等待，之后发起的登录也不会被它误伤。
     */
    fun abandonLogin() {
        val pending = mutableState.value as? SessionState.LoggingIn ?: return
        log.i { "Abandoned pending login" }
        scope.launch { end(pending.clients) }
    }

    /** 结束当前登录。SDK 的退出也只清除本地状态，所以删除存档并释放客户端就够了。 */
    suspend fun logout() {
        val ended = awaitRestored() as? SignIn ?: return
        end(ended.clients)
        log.i { "Signed out" }
    }

    /**
     * 以已登录账号运行 [block]，并保证令牌可用。失败统一包装成 [CampusRequestException]，
     * 只在这里记录一次日志。
     */
    internal suspend fun <T> request(feature: CampusFeature, block: suspend ZzuClients.() -> T): T {
        val clients = (awaitRestored() as? SignIn)?.clients ?: run {
            log.w { "Rejected $feature request: not signed in" }
            throw CampusRequestException(feature, reason = null, IllegalStateException("Sign in first"))
        }
        try {
            return logged("$feature request") {
                clients.ensureSignedIn { tokens -> updateSession(clients) { it.copy(tokens = tokens) } }
                clients.block()
            }
        } catch (cause: CancellationException) {
            throw cause
        } catch (cause: Exception) {
            endOnAuthenticationFailure(clients, cause)
            logCampusFailure(cause, isLoginStep = false) { "Could not complete $feature request" }
            throw CampusRequestException(feature, (cause as? ZzuException)?.message, cause)
        }
    }

    /** 当前登录的学生资料在 [now] 是否超过 [maxAge] 未核对。未登录时不算过期。 */
    suspend fun isProfileStaleAt(now: Instant, maxAge: Duration): Boolean {
        val signIn = awaitRestored() as? SignIn ?: return false
        return isStaleTimestamp(signIn.session.profileFetchedAt, now, maxAge)
    }

    /** 独立刷新统一身份认证里的个人资料，并推进它自身的核对时间。 */
    suspend fun refreshProfile() = profileRefresh.track {
        val refreshVersion = profileRefreshVersions.incrementAndFetch()
        request(CampusFeature.Profile) {
            val profile = cas.userInfo().toStudentProfile()
            saveProfile(this, refreshVersion, profile, Clock.System.now())
        }
    }

    private suspend fun saveProfile(
        owner: ZzuClients,
        refreshVersion: Long,
        profile: StudentProfile,
        fetchedAt: Instant,
    ) {
        updateSession(owner) { session ->
            if (session.profileRefreshVersion > refreshVersion) {
                session
            } else {
                session.copy(profile = profile, profileFetchedAt = fetchedAt, profileRefreshVersion = refreshVersion)
            }
        }
    }

    /**
     * 运行登录的一个步骤 [step]，失败时记一次日志，[action] 是这一步要做的事，接在 “Could not” 之后。
     * 校园服务的失败包装成 [CampusRequestException]，带上它给出的原因。
     */
    private inline fun <T> accountStep(action: String, step: () -> T): T = try {
        step()
    } catch (cause: CancellationException) {
        throw cause
    } catch (cause: Exception) {
        logCampusFailure(cause, isLoginStep = true) { "Could not $action" }
        throw if (cause is ZzuException) CampusRequestException(CampusFeature.Account, cause.message, cause) else cause
    }

    private suspend fun finishLogin(clients: ZzuClients) {
        val refreshVersion = profileRefreshVersions.incrementAndFetch()
        val profile = logged("profile query") { clients.cas.userInfo().toStudentProfile() }
        val saved = clients.storedSession(profile, Clock.System.now()).copy(profileRefreshVersion = refreshVersion)
        transition {
            check(mutableState.value.clients === clients) { "The login was abandoned" }
            store.write(saved)
            mutableState.value = SignIn(clients, saved)
        }
        log.i { "Signed in" }
    }

    private suspend fun awaitRestored(): SessionState = mutableState.first { it != SessionState.Restoring }

    private fun awaitingMfa(): ZzuClients =
        checkNotNull((mutableState.value as? SessionState.LoggingIn)?.clients) { "Verification has expired" }

    /** 同步更新 [owner] 的存档与内存状态。[owner] 已结束时什么也不做，迟到的写入不会碰到下一次登录。 */
    private suspend fun updateSession(owner: ZzuClients, transform: (StoredSession) -> StoredSession) {
        transition<Unit> {
            val current = mutableState.value as? SignIn
            if (current == null || current.clients !== owner) return@transition
            val updated = transform(current.session)
            if (updated != current.session) {
                store.write(updated)
                mutableState.value = SignIn(owner, updated)
            }
        }
    }

    private suspend fun end(owner: ZzuClients) {
        replaceState(SessionState.SignedOut) { it.clients === owner }
    }

    private suspend fun endOnAuthenticationFailure(owner: ZzuClients, cause: Exception) {
        if (cause !is ZzuException.Authentication || cause.kind !in SignInEndingFailures) return
        try {
            end(owner)
            log.w { "Signed out after authentication failure: ${cause.kind}" }
        } catch (cleanupFailure: CancellationException) {
            throw cleanupFailure
        } catch (cleanupFailure: Exception) {
            cause.addSuppressed(cleanupFailure)
        }
    }

    /**
     * 当前状态满足 [condition] 时切换到 [next]，同时删除被替换登录的存档并释放它的客户端。
     * 被替换登录的快照由各 [SnapshotStore] 看到状态切换后删除。
     */
    private suspend fun replaceState(next: SessionState, condition: (SessionState) -> Boolean = { true }) {
        val replaced = transition {
            mutableState.value.takeIf(condition)?.also { current ->
                if (current is SignIn) store.clear()
                mutableState.value = next
            }
        }
        replaced?.clients?.close()
    }

    /** 在 [transitionLock] 内运行 [block]。调用方取消也要做完，否则状态会和存档不一致。 */
    private suspend fun <T> transition(block: suspend () -> T): T =
        withContext(NonCancellable) { transitionLock.withLock { block() } }
}

private fun PersonalInfo.toStudentProfile() = StudentProfile(
    name = name,
    faculty = organizationName,
    identityType = identityTypeName,
    uid = uid.trim().takeIf(String::isNotEmpty),
)

private fun String?.normalizedPhone(): String? = this?.trim()?.takeIf(String::isNotEmpty)
