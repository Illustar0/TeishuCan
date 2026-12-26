package com.illustar0.teishucan.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.os.Build
import android.text.format.DateFormat
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import co.touchlab.kermit.Logger
import com.illustar0.teishucan.concurrency.repeatOnForeground
import com.illustar0.teishucan.data.CampusCardRepository
import com.illustar0.teishucan.data.ThemeRepository
import com.illustar0.teishucan.data.ZzuSession
import com.illustar0.teishucan.di.ApplicationScope
import com.illustar0.teishucan.domain.CampusCardSnapshot
import com.illustar0.teishucan.domain.ThemeSettings
import com.illustar0.teishucan.platform.appLocale
import com.illustar0.zzu.Decimal
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import java.util.Locale
import kotlin.reflect.KClass
import kotlin.time.Clock
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

private val log = Logger.withTag("TeishuCan.CampusCardWidget")

private val MaxWidgetBalanceAge = 30.minutes
private val PreviewBalanceYuan = Decimal.parse("56.78")
private val PreviewFetchedInstant = Instant.parse("2026-10-22T06:30:00Z")

internal class CampusCardWidgetSpec(
    val receiver: KClass<out CampusCardWidgetBaseReceiver>,
    val createWidget: () -> CampusCardWidget,
    val publishesSystemPreview: Boolean = true,
)

internal val CampusCardWidgetSpecs: List<CampusCardWidgetSpec> = listOf(
    CampusCardWidgetSpec(CampusCardWidgetReceiver::class, ::CampusCardWidget),
    CampusCardWidgetSpec(
        MiuiCampusCardWidgetReceiver::class,
        ::CampusCardWidget,
        publishesSystemPreview = false,
    ),
)

internal data class CampusCardWidgetContent(
    val balanceYuan: Decimal?,
    val fetchedAt: Instant?,
    val isRefreshing: Boolean,
    val isSignedOut: Boolean,
    val theme: ThemeSettings,
    val now: Instant,
    val locale: Locale,
    val is24Hour: Boolean,
)

/**
 * 让桌面上的校园卡余额小组件跟随余额快照、刷新状态、登录态与主题变化实时重绘，
 * 并在桌面周期唤醒、澎湃曝光回调或用户点按右上角刷新按钮时按需向一卡通服务拉取最新余额。
 */
@SingleIn(AppScope::class)
@Inject
class CampusCardWidgets(
    private val context: Context,
    private val campusCard: CampusCardRepository,
    session: ZzuSession,
    private val themes: ThemeRepository,
    @ApplicationScope private val scope: CoroutineScope,
) {
    private val providers: List<ClassWidgetProvider<KClass<out CampusCardWidgetBaseReceiver>, GlanceAppWidget>> =
        CampusCardWidgetSpecs.map { spec -> ClassWidgetProvider(spec.receiver, spec.createWidget()) }

    private val inputs: Flow<CampusCardInputs> = combine(
        campusCard.restoredCampusCard,
        campusCard.isRefreshing,
        session.restoredSignedOut,
        themes.settings,
        ::CampusCardInputs,
    ).distinctUntilChanged()

    private val publishLock = Mutex()
    private val latest = MutableStateFlow<CampusCardWidgetContent?>(null)

    internal val updates: Flow<CampusCardWidgetContent> = latest.filterNotNull()

    internal suspend fun currentContent(): CampusCardWidgetContent = publishLock.withLock {
        latest.value ?: buildContent(inputs.first(), context.appLocale(), DateFormat.is24HourFormat(context)).also {
            if (placedCampusCardWidgets(context, providers).isNotEmpty()) latest.value = it
        }
    }

    internal suspend fun previewContent(localizedContext: Context): CampusCardWidgetContent =
        previewCampusCardWidgetContent(localizedContext, themes.settings.first())

    fun syncOnChanges(isForeground: Flow<Boolean>) {
        context.syncMiuiWidgetComponentEnabled(MiuiCampusCardWidgetReceiver::class.java)
        scope.launch {
            inputs.repeatOnForeground(isForeground).collect { publish(it) }
        }
        scope.launch {
            updatePreviews(onlyMissing = true)
            themes.settings
                .distinctUntilChangedBy { it.widgetColorKey() }
                .drop(1)
                .collect { updatePreviews() }
        }
    }

    internal suspend fun onWidgetUpdate() {
        currentContent()
        refreshBalance(onlyIfStale = true)
    }

    internal suspend fun clearCacheIfEmpty() = publishLock.withLock {
        if (placedCampusCardWidgets(context, providers).isEmpty()) latest.value = null
    }

    internal suspend fun refreshFromSystemBroadcast(shouldUpdatePreviews: Boolean) {
        publish(inputs.first())
        if (shouldUpdatePreviews) updatePreviews()
        refreshBalance(onlyIfStale = true)
    }

    internal suspend fun refreshBalance(onlyIfStale: Boolean) {
        if (campusCard.isRefreshing.value) return
        if (onlyIfStale) {
            if (placedCampusCardWidgets(context, providers).isEmpty()) return
            val isStale = try {
                campusCard.isStaleAt(Clock.System.now(), MaxWidgetBalanceAge)
            } catch (cause: CancellationException) {
                throw cause
            } catch (_: Exception) {
                false
            }
            if (!isStale) return
        }
        campusCard.refreshQuietly()
        publish(inputs.first())
    }

    internal suspend fun updatePreviews(onlyMissing: Boolean = false) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) return
        val appWidgetManager = AppWidgetManager.getInstance(context) ?: return
        val glanceManager = GlanceAppWidgetManager(context)
        for (spec in CampusCardWidgetSpecs.filter { it.publishesSystemPreview }) {
            val receiver = spec.receiver
            if (onlyMissing && appWidgetManager.hasHomeScreenPreview(ComponentName(context, receiver.java))) {
                continue
            }
            try {
                val result = glanceManager.setWidgetPreviews(receiver)
                if (result == GlanceAppWidgetManager.SET_WIDGET_PREVIEWS_RESULT_RATE_LIMITED) {
                    log.w { "Rate-limited while updating widget preview for ${receiver.simpleName}" }
                }
            } catch (cause: CancellationException) {
                throw cause
            } catch (cause: Exception) {
                log.w(cause) { "Could not update widget preview for ${receiver.simpleName}: $cause" }
            }
        }
    }

    private suspend fun publish(inputs: CampusCardInputs) = publishLock.withLock {
        val placed = placedCampusCardWidgets(context, providers)
        if (placed.isEmpty()) {
            latest.value = null
            return@withLock
        }
        val content = buildContent(inputs, context.appLocale(), DateFormat.is24HourFormat(context))
        latest.value = content
        val glanceManager = GlanceAppWidgetManager(context)
        for (group in placed) {
            for (appWidgetId in group.appWidgetIds) {
                val glanceId = try {
                    glanceManager.getGlanceIdBy(appWidgetId)
                } catch (cause: IllegalArgumentException) {
                    log.d(cause) { "Skipping campus card widget $appWidgetId removed during refresh" }
                    continue
                }
                group.widget.update(context, glanceId)
            }
        }
    }
}

private fun previewCampusCardWidgetContent(
    localizedContext: Context,
    theme: ThemeSettings,
): CampusCardWidgetContent = CampusCardWidgetContent(
    balanceYuan = PreviewBalanceYuan,
    fetchedAt = PreviewFetchedInstant,
    isRefreshing = false,
    isSignedOut = false,
    theme = theme,
    now = PreviewFetchedInstant,
    locale = localizedContext.resources.configuration.locales[0],
    is24Hour = DateFormat.is24HourFormat(localizedContext),
)

private fun placedCampusCardWidgets(
    context: Context,
    providers: List<ClassWidgetProvider<KClass<out CampusCardWidgetBaseReceiver>, GlanceAppWidget>>,
): List<PlacedClassWidget<GlanceAppWidget>> {
    val appWidgetManager = AppWidgetManager.getInstance(context) ?: return emptyList()
    return resolvePlacedWidgets(providers) { receiver ->
        appWidgetManager.getAppWidgetIds(ComponentName(context, receiver.java))
    }
}

private data class CampusCardInputs(
    val snapshot: CampusCardSnapshot,
    val isRefreshing: Boolean,
    val isSignedOut: Boolean,
    val theme: ThemeSettings,
)

private fun buildContent(
    inputs: CampusCardInputs,
    locale: Locale,
    is24Hour: Boolean,
): CampusCardWidgetContent = CampusCardWidgetContent(
    balanceYuan = inputs.snapshot.balanceYuan,
    fetchedAt = inputs.snapshot.fetchedAt,
    isRefreshing = inputs.isRefreshing,
    isSignedOut = inputs.isSignedOut,
    theme = inputs.theme,
    now = Clock.System.now(),
    locale = locale,
    is24Hour = is24Hour,
)

private suspend fun CampusCardRepository.refreshQuietly() {
    try {
        refresh()
    } catch (cause: CancellationException) {
        throw cause
    } catch (_: Exception) {
        // 仓库与会话层已记录失败日志，小组件保留上次余额与核对时间。
    }
}
