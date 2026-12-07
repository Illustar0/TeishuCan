package com.illustar0.teishucan.widget

import co.touchlab.kermit.Logger
import com.illustar0.teishucan.concurrency.repeatOnForeground
import com.illustar0.teishucan.data.CampusZone
import com.illustar0.teishucan.data.ThemeRepository
import com.illustar0.teishucan.data.TimetableRepository
import com.illustar0.teishucan.data.ZzuSession
import com.illustar0.teishucan.di.ApplicationScope
import com.illustar0.teishucan.di.IoDispatcher
import com.illustar0.teishucan.domain.ConflictChoice
import com.illustar0.teishucan.domain.ThemeSettings
import com.illustar0.teishucan.domain.TimetableTerm
import com.illustar0.teishucan.ui.settings.AppLanguage
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlin.time.Clock
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.datetime.toLocalDateTime

private val log = Logger.withTag("TeishuCan.ClassWidget")

/** 共享目录里保存课表快照的文件名。 */
internal const val WidgetSnapshotFileName = "class-widgets-snapshot.json"

/** 小组件扩展读取的那份快照文件。 */
interface WidgetSnapshotStorage {
    /** 文件里现有的快照；文件不存在或读不到时返回 null。 */
    fun read(): String?

    /** 整份替换成 [payload]，返回是否写成功。 */
    fun write(payload: String): Boolean
}

/**
 * 监听课表、登录状态、主题与语言变化，把最新快照整份替换写给 WidgetKit 的小组件扩展并通知它刷新。
 *
 * 仅在快照内容确实发生变化时写入文件并触发刷新，避免频繁切换前后台消耗系统的小组件刷新配额。
 */
@SingleIn(AppScope::class)
@Inject
class WidgetKitClassWidgets(
    private val timetable: TimetableRepository,
    private val session: ZzuSession,
    private val themes: ThemeRepository,
    private val storage: WidgetSnapshotStorage,
    @ApplicationScope private val scope: CoroutineScope,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) {
    private val resolvedPalette = MutableStateFlow<WidgetPalette?>(null)

    private val writeLock = Mutex()
    private var lastWrittenPayload: String? = null

    /** 由主界面在算出当前主题对应的浅色与深色配色后更新，使小组件配色与主应用一致。 */
    internal fun updatePalette(palette: WidgetPalette) {
        resolvedPalette.value = palette
    }

    /** 启动一次监听；每次数据变更、[appLanguage] 切换或应用回到前台时按当天日期重算快照。 */
    fun syncOnChanges(isForeground: Flow<Boolean>, appLanguage: Flow<AppLanguage>, reloadWidgets: () -> Unit) {
        val inputs = combine(
            timetable.restoredSchedule,
            session.restoredSignedOut,
            themes.settings,
            resolvedPalette,
            appLanguage,
            ::Inputs,
        ).distinctUntilChanged()
        scope.launch {
            inputs.repeatOnForeground(isForeground)
                .collect { publish(it, reloadWidgets) }
        }
    }

    private suspend fun publish(inputs: Inputs, reloadWidgets: () -> Unit) = writeLock.withLock {
        val existing = lastWrittenPayload ?: withContext(ioDispatcher) { storage.read() }
        val cachedPalette = if (inputs.theme.isMonetEnabled && inputs.customPalette == null) {
            existing?.let(::decodeWidgetSnapshotOrNull)?.colors
        } else {
            null
        }
        val palette = resolveWidgetPalette(
            theme = inputs.theme,
            customPalette = inputs.customPalette,
            cachedPalette = cachedPalette,
        )
        val (terms, conflictChoices) = inputs.schedule
        val today = Clock.System.now().toLocalDateTime(CampusZone).date
        val snapshot = ClassWidgetSnapshot(
            isSignedOut = inputs.isSignedOut,
            languageTag = inputs.language.toAppleLanguageTag(),
            colors = palette,
            days = if (inputs.isSignedOut) emptyList() else buildWidgetDays(terms, conflictChoices, today),
        )
        val payload = WidgetSnapshotJson.encodeToString(snapshot)
        if (payload == existing) {
            lastWrittenPayload = payload
            return@withLock
        }

        val didWrite = withContext(ioDispatcher) { storage.write(payload) }
        if (didWrite) {
            lastWrittenPayload = payload
            reloadWidgets()
            log.i { "Published widget snapshot (${snapshot.days.size} days, signedOut=${snapshot.isSignedOut})" }
        }
    }

    private data class Inputs(
        val schedule: Pair<List<TimetableTerm>, List<ConflictChoice>>,
        val isSignedOut: Boolean,
        val theme: ThemeSettings,
        val customPalette: WidgetPalette?,
        val language: AppLanguage,
    )
}

private fun AppLanguage.toAppleLanguageTag(): String? = when (this) {
    AppLanguage.System -> null
    AppLanguage.English -> "en"
    AppLanguage.Chinese -> "zh-Hans"
}
