package com.illustar0.teishucan.data

import com.google.crypto.tink.Aead
import com.google.crypto.tink.integration.android.AndroidKeystore
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.flow.first
import kotlinx.serialization.builtins.nullable

private const val SessionFileName = "zzu_session.enc"
private const val SessionKeyAlias = "teishucan.zzu.session"

/**
 * Android 端的 [SessionStore] 实现：把会话保存在 DataStore 中，内容用 Android Keystore 里的 AES-256-GCM 密钥加密。
 *
 * 密钥不能导出，备份或迁移到别的设备的密文也就无法解密，所以该文件不在备份白名单里。
 */
@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class)
@Inject
class EncryptedSessionStore(stores: JsonDataStoreFactory) : SessionStore {
    private val store = stores.createEncrypted(
        name = SessionFileName,
        defaultValue = null,
        serializer = StoredSession.serializer().nullable,
        createAead = ::sessionAead,
    )

    override suspend fun read(): StoredSession? = store.data.first()

    override suspend fun write(session: StoredSession) {
        store.update { session }
    }

    override suspend fun clear() {
        store.update { null }
    }
}

/** 不要求用户认证：启动时要静默恢复登录，每次解密都验证身份会让保存会话失去意义。 */
private fun sessionAead(): Aead {
    if (!AndroidKeystore.hasKey(SessionKeyAlias)) AndroidKeystore.generateNewAes256GcmKey(SessionKeyAlias)
    return AndroidKeystore.getAead(SessionKeyAlias)
}
