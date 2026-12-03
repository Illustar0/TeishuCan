package com.illustar0.teishucan.data

import androidx.compose.ui.graphics.ImageBitmap
import co.touchlab.kermit.Logger
import com.illustar0.teishucan.concurrency.RefreshTracker
import com.illustar0.teishucan.di.ApplicationScope
import com.illustar0.teishucan.domain.CampusFeature
import com.illustar0.teishucan.platform.decodeImageBitmapOrNull
import com.illustar0.zzu.cas.Portrait
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.serialization.builtins.nullable
import kotlin.time.Duration
import kotlin.time.Instant

internal const val PortraitSnapshotFileName = "portrait_snapshot.json"

private val log = Logger.withTag("TeishuCan.Portrait")

/** 统一身份认证个人中心里的头像，独立维护自身的刷新状态和快照核对时间。 */
@SingleIn(AppScope::class)
@Inject
class PortraitRepository(
    private val session: ZzuSession,
    stores: JsonDataStoreFactory,
    @ApplicationScope scope: CoroutineScope,
) {
    private val snapshot = stores.createSnapshotStore(
        name = PortraitSnapshotFileName,
        initial = null,
        serializer = Portrait.serializer().nullable,
        session = session.state,
    )
    private val refreshTracker = RefreshTracker()

    /** 解码后的当前账号头像；未登录、尚未查询、账号未设置头像或图像无法解码时为 null。 */
    val portrait: StateFlow<ImageBitmap?> = snapshot.value
        .map { it?.decodeImageBitmap() }
        .stateIn(scope, SharingStarted.Eagerly, null)

    val isRefreshing: StateFlow<Boolean> = refreshTracker.isRefreshing

    suspend fun isStaleAt(now: Instant, maxAge: Duration): Boolean = snapshot.isStaleAt(now, maxAge)

    suspend fun refresh() = refreshTracker.track {
        val refreshVersion = snapshot.nextRefreshVersion()
        session.request(CampusFeature.Profile) {
            val portrait = cas.portrait()
            snapshot.update(this, refreshVersion) { portrait }
        }
    }

    suspend fun clearCache() {
        snapshot.clear()
    }
}

private fun Portrait.decodeImageBitmap(): ImageBitmap? =
    decodeImageBitmapOrNull(bytes) ?: run {
        log.w { "Could not decode portrait image of ${bytes.size} bytes" }
        null
    }
