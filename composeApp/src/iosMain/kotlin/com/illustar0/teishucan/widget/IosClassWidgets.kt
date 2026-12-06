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
import com.illustar0.teishucan.platform.selectedAppLanguage
import com.illustar0.teishucan.platform.toNSData
import com.illustar0.teishucan.ui.settings.AppLanguage
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlin.time.Clock
import kotlinx.cinterop.ObjCObjectVar
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.value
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
import platform.Foundation.NSDataWritingAtomic
import platform.Foundation.NSError
import platform.Foundation.NSFileManager
import platform.Foundation.NSString
import platform.Foundation.NSURL
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.stringWithContentsOfURL
import platform.Foundation.writeToURL

private val log = Logger.withTag("TeishuCan.IosClassWidget")

/** 宿主应用与 WidgetKit 扩展共用的 App Group 标识，须与两侧 entitlements 保持一致。 */
internal const val WidgetAppGroupId = "group.com.illustar0.teishucan"

/** 共享容器内保存课表快照的文件名。 */
internal const val WidgetSnapshotFileName = "class-widgets-snapshot.json"

/**
 * 监听课表、登录状态、主题与语言变化，把最新快照整份替换写入 App Group 容器并通知 WidgetKit 刷新。
 *
 * 仅在快照内容确实发生变化时写入文件并触发刷新，避免频繁切换前后台消耗系统的小组件刷新配额。
 */
@SingleIn(AppScope::class)
@Inject
class IosClassWidgets(
    timetable: TimetableRepository,
    session: ZzuSession,
    themes: ThemeRepository,
    @ApplicationScope private val scope: CoroutineScope,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) {
    private val resolvedPalette = MutableStateFlow<WidgetPalette?>(null)

    private val inputs: Flow<Inputs> = combine(
        timetable.restoredSchedule,
        session.restoredSignedOut,
        themes.settings,
        resolvedPalette,
        selectedAppLanguage,
        ::Inputs,
    ).distinctUntilChanged()

    private val writeLock = Mutex()
    private var lastWrittenPayload: String? = null

    /** 由主界面在算出当前主题对应的浅色与深色配色后更新，使小组件配色与主应用一致。 */
    internal fun updatePalette(palette: WidgetPalette) {
        resolvedPalette.value = palette
    }

    /** 启动一次监听；每次数据变更或应用回到前台时按当天日期重算快照。 */
    fun syncOnChanges(isForeground: Flow<Boolean>, reloadWidgets: () -> Unit) {
        scope.launch {
            inputs.repeatOnForeground(isForeground)
                .collect { publish(it, reloadWidgets) }
        }
    }

    private suspend fun publish(inputs: Inputs, reloadWidgets: () -> Unit) = writeLock.withLock {
        val existing = lastWrittenPayload ?: withContext(ioDispatcher) { readExistingPayload() }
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

        val didWrite = withContext(ioDispatcher) { writeSnapshot(payload) }
        if (didWrite) {
            lastWrittenPayload = payload
            reloadWidgets()
            log.i { "Published iOS widget snapshot (${snapshot.days.size} days, signedOut=${snapshot.isSignedOut})" }
        }
    }

    private fun readExistingPayload(): String? {
        val fileUrl = snapshotFileUrl() ?: return null
        return memScoped {
            val errorPtr = alloc<ObjCObjectVar<NSError?>>()
            NSString.stringWithContentsOfURL(fileUrl, encoding = NSUTF8StringEncoding, error = errorPtr.ptr)
        }
    }

    private fun writeSnapshot(payload: String): Boolean {
        val fileUrl = snapshotFileUrl() ?: return false
        val data = payload.encodeToByteArray().toNSData()
        return memScoped {
            val errorPtr = alloc<ObjCObjectVar<NSError?>>()
            val ok = data.writeToURL(fileUrl, options = NSDataWritingAtomic, error = errorPtr.ptr)
            if (!ok) {
                log.w { "Failed to write widget snapshot: ${errorPtr.value?.localizedDescription}" }
            }
            ok
        }
    }

    private fun snapshotFileUrl(): NSURL? {
        val containerUrl = NSFileManager.defaultManager
            .containerURLForSecurityApplicationGroupIdentifier(WidgetAppGroupId)
        if (containerUrl == null) {
            log.w { "App Group container '$WidgetAppGroupId' is unavailable; skipped widget snapshot access" }
            return null
        }
        return containerUrl.URLByAppendingPathComponent(WidgetSnapshotFileName)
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
