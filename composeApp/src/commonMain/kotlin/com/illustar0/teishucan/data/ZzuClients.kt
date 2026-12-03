package com.illustar0.teishucan.data

import co.touchlab.kermit.Logger
import com.illustar0.teishucan.domain.StudentProfile
import com.illustar0.zzu.AuthenticationErrorKind
import com.illustar0.zzu.ZzuException
import com.illustar0.zzu.cas.CasClient
import com.illustar0.zzu.cas.Tokens
import com.illustar0.zzu.eas.EasClient
import com.illustar0.zzu.ecard.EcardClient
import kotlin.time.Instant
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

private val log = Logger.withTag("TeishuCan.Zzu")

/**
 * 一个账号的全部 SDK 客户端，同生共死。每次登录都是新实例，引用相等即代表同一次登录。
 *
 * SDK 自己保证调用的并发安全，这里的锁只用来避免并发调用方重复登录或重复换新令牌，
 * 都不会跨越业务请求持有。[deviceId] 由 [casDeviceId] 生成。
 */
internal class ZzuClients(
    private val account: String,
    private val password: String,
    deviceId: String,
) : AutoCloseable {
    val cas: CasClient = CasClient(account, password, deviceId)
    private val easClient: EasClient
    private val ecardClient: EcardClient
    private val easLogin = Mutex()
    private val ecardLogin = Mutex()
    private val casAccess = Mutex()

    init {
        var eas: EasClient? = null
        try {
            eas = EasClient(cas)
            ecardClient = EcardClient(cas)
            easClient = eas
        } catch (cause: Throwable) {
            eas?.close()
            cas.close()
            throw cause
        }
    }

    suspend fun eas(): EasClient = easLogin.withLock {
        easClient.apply { if (!isLoggedIn()) logged("EAS login") { login() } }
    }

    suspend fun ecard(): EcardClient = ecardLogin.withLock {
        ecardClient.apply { if (!isLoggedIn()) logged("ecard login") { login() } }
    }

    /**
     * 让 CAS 会话可用：激活恢复出来的令牌，并在令牌将要过期时重新登录。SDK 把这两件事都留给了应用。
     *
     * 令牌因此变化时交给 [saveTokens]，保存完才让后面的调用方进来，新令牌不会被更旧的覆盖。
     */
    suspend fun ensureSignedIn(saveTokens: suspend (Tokens) -> Unit) {
        casAccess.withLock {
            if (!cas.isLoggedIn()) {
                logged("CAS login") { cas.login() }
                saveTokens(currentTokens())
            }
            try {
                cas.userToken()
            } catch (cause: ZzuException.Authentication) {
                if (cause.kind != AuthenticationErrorKind.TOKEN_EXPIRED) throw cause
                logged("CAS reauthentication") { cas.reauthenticate() }
                saveTokens(currentTokens())
            }
        }
    }

    suspend fun presetTokens(tokens: Tokens) {
        try {
            cas.setTokens(tokens)
        } catch (_: ZzuException.InvalidInput) {
            // ensureSignedIn 会改用密码登录。
            log.i { "Discarded saved CAS tokens: no longer valid" }
        }
    }

    @OptIn(ExperimentalUuidApi::class)
    suspend fun storedSession(profile: StudentProfile, profileFetchedAt: Instant) = StoredSession(
        signInId = Uuid.random().toString(),
        account = account,
        password = password,
        tokens = currentTokens(),
        profile = profile,
        profileFetchedAt = profileFetchedAt,
    )

    private suspend fun currentTokens(): Tokens = checkNotNull(cas.tokens()) { "Missing session tokens" }

    override fun close() {
        easClient.close()
        ecardClient.close()
        cas.close()
    }
}

/** 由系统给本应用的稳定标识 [platformDeviceId]（Android 的 ANDROID_ID、iOS 的 identifierForVendor）派生登录设备标识。 */
internal fun casDeviceId(platformDeviceId: String): String = "TeishuCan($platformDeviceId)"
