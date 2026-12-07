package com.illustar0.teishucan.data

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn

/** 桌面端还没有接入系统钥匙串，登录会话只留在内存里，退出应用后需要重新登录。 */
@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class)
@Inject
class InMemorySessionStore : SessionStore {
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
