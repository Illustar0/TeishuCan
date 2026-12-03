package com.illustar0.teishucan.data

import com.illustar0.teishucan.domain.StudentProfile
import com.illustar0.zzu.cas.Tokens
import kotlin.time.Instant
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient

/**
 * 一次登录的全部存档。账号与密码也在其中：令牌失效时要靠它们静默重新登录。
 *
 * [profileRefreshVersion] 是写下 [profile] 的那次查询开始的顺序，只在进程内有意义，所以不落盘，从磁盘读回时为 0。
 */
@Serializable
data class StoredSession(
    val signInId: String,
    val account: String,
    val password: String,
    val tokens: Tokens,
    val profile: StudentProfile,
    val profileFetchedAt: Instant? = null,
    @Transient val profileRefreshVersion: Long = 0,
) {
    override fun toString(): String = "StoredSession(<redacted>)"
}

/**
 * 依托平台硬件凭据设施（Android Keystore、iOS Keychain、桌面凭据库）保存登录会话。
 *
 * 读取或解密失败时自愈清理并返回 `null`；冷启动静默恢复，不弹生物识别验证；存档不进入云备份与设备迁移。
 */
interface SessionStore {
    suspend fun read(): StoredSession?

    suspend fun write(session: StoredSession)

    suspend fun clear()
}
