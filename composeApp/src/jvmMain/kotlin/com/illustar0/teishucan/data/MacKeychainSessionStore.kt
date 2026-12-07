package com.illustar0.teishucan.data

import co.touchlab.kermit.Logger
import com.illustar0.teishucan.platform.MacKeychainItem
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

private val log = Logger.withTag("TeishuCan.Session")

/**
 * macOS 端的 [SessionStore] 实现：把会话 JSON 存进登录钥匙串的一条通用密码。
 *
 * 应用更新后签名会变（目前是 ad-hoc 签名），第一次读取时 macOS 会弹窗请用户允许，
 * 做不到 [SessionStore] 要求的静默读取；换成 Developer ID 签名以后就不会再弹。
 */
internal class MacKeychainSessionStore(private val ioDispatcher: CoroutineDispatcher) : SessionStore {
    private val item = MacKeychainItem(service = "com.illustar0.teishucan.session", account = "zzu_session")

    override suspend fun read(): StoredSession? = withContext(ioDispatcher) {
        val bytes = item.read() ?: return@withContext null
        try {
            StoreJson.decodeFromString(StoredSession.serializer(), bytes.decodeToString())
        } catch (cause: IllegalArgumentException) {
            log.w(cause) { "Discarded unreadable stored session: $cause" }
            item.delete()
            null
        }
    }

    override suspend fun write(session: StoredSession) = withContext(ioDispatcher) {
        item.write(StoreJson.encodeToString(StoredSession.serializer(), session).encodeToByteArray())
    }

    override suspend fun clear() = withContext(ioDispatcher) { item.delete() }
}
