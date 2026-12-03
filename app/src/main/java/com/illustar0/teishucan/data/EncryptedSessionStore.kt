package com.illustar0.teishucan.data

import androidx.datastore.core.CorruptionException
import androidx.datastore.core.okio.OkioSerializer
import com.google.crypto.tink.Aead
import com.google.crypto.tink.integration.android.AndroidKeystore
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import java.security.GeneralSecurityException
import java.security.ProviderException
import kotlinx.coroutines.flow.first
import kotlinx.serialization.builtins.nullable
import okio.Buffer
import okio.BufferedSink
import okio.BufferedSource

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
    private val store = stores.createWithSerializer(
        name = SessionFileName,
        serializer = EncryptedSerializer(
            plain = JsonSerializer(defaultValue = null, serializer = StoredSession.serializer().nullable),
            associatedData = SessionFileName.encodeToByteArray(),
            createAead = ::sessionAead,
        ),
    )

    override suspend fun read(): StoredSession? = store.data.first()

    override suspend fun write(session: StoredSession) {
        store.update { session }
    }

    override suspend fun clear() {
        store.update { null }
    }
}

/**
 * 用 AEAD 加密 [plain] 写下的内容，[associatedData] 把密文绑定到它的用途上。
 *
 * 密文无法解密时抛出 [CorruptionException]，DataStore 随即把文件换回默认值，损坏或换过密钥的文件就此自愈。
 * 取不到密钥本身不算损坏，原样抛出，文件留待下次再试。
 */
internal class EncryptedSerializer<T>(
    private val plain: OkioSerializer<T>,
    private val associatedData: ByteArray,
    createAead: () -> Aead,
) : OkioSerializer<T> {
    private val aead by lazy(createAead)

    override val defaultValue: T
        get() = plain.defaultValue

    override suspend fun readFrom(source: BufferedSource): T {
        val plaintext = decrypt(aead, source.readByteArray())
        return plain.readFrom(Buffer().write(plaintext))
    }

    override suspend fun writeTo(t: T, sink: BufferedSink) {
        val plaintext = Buffer().also { plain.writeTo(t, it) }.readByteArray()
        sink.write(aead.encrypt(plaintext, associatedData))
    }

    private fun decrypt(key: Aead, ciphertext: ByteArray): ByteArray = try {
        key.decrypt(ciphertext, associatedData)
    } catch (cause: GeneralSecurityException) {
        throw CorruptionException("Cannot decrypt the stored data", cause)
    } catch (cause: ProviderException) {
        // Android Keystore 的硬件实现以 ProviderException 报告解密失败。
        throw CorruptionException("Cannot decrypt the stored data", cause)
    }
}

/** 不要求用户认证：启动时要静默恢复登录，每次解密都验证身份会让保存会话失去意义。 */
private fun sessionAead(): Aead {
    if (!AndroidKeystore.hasKey(SessionKeyAlias)) AndroidKeystore.generateNewAes256GcmKey(SessionKeyAlias)
    return AndroidKeystore.getAead(SessionKeyAlias)
}
