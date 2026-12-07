package com.illustar0.teishucan.data

/** Windows 和 Linux 还没有接入系统的安全存储，登录会话只留在内存里，退出应用后需要重新登录。 */
internal class InMemorySessionStore : SessionStore {
    @Volatile
    private var session: StoredSession? = null

    override suspend fun read(): StoredSession? = session

    override suspend fun write(session: StoredSession) {
        this.session = session
    }

    override suspend fun clear() {
        session = null
    }
}
