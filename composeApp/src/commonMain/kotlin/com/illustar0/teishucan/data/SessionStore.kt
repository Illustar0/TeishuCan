package com.illustar0.teishucan.data

import com.illustar0.teishucan.domain.StudentProfile
import com.illustar0.zzu.cas.Tokens
import kotlin.time.Instant
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient

/**
 * 一次登录的完整存档。包含账号与密码，供令牌失效时静默重新登录。
 *
 * [profileRefreshVersion] 记录拉取 [profile] 时的请求序号，仅在当前进程内防止旧响应覆盖新结果，不写入本地文件，读取时默认为 `0`。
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
 * 使用平台安全存储保存登录会话。
 *
 * 读取或解密失败时自动清理损坏数据并返回 `null`；冷启动时静默读取，不触发系统身份验证弹窗；存档不纳入云备份与设备迁移。
 */
interface SessionStore {
    suspend fun read(): StoredSession?

    suspend fun write(session: StoredSession)

    suspend fun clear()
}
