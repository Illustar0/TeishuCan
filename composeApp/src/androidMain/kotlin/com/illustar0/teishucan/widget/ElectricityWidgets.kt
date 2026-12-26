package com.illustar0.teishucan.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.text.format.DateFormat
import androidx.annotation.RequiresApi
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import co.touchlab.kermit.Logger
import com.illustar0.teishucan.concurrency.repeatOnForeground
import com.illustar0.teishucan.data.ElectricityRepository
import com.illustar0.teishucan.data.ElectricityWidgetBindings
import com.illustar0.teishucan.data.ThemeRepository
import com.illustar0.teishucan.data.ZzuSession
import com.illustar0.teishucan.di.ApplicationScope
import com.illustar0.teishucan.domain.AppDeepLink
import com.illustar0.teishucan.domain.ElectricityMeter
import com.illustar0.teishucan.domain.ElectricitySnapshot
import com.illustar0.teishucan.domain.MeterLocation
import com.illustar0.teishucan.domain.MeterReading
import com.illustar0.teishucan.domain.ThemeSettings
import com.illustar0.teishucan.platform.appLocale
import com.illustar0.teishucan.platform.openAppIntent
import com.illustar0.teishucan.shared.R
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

private val log = Logger.withTag("TeishuCan.ElectricityWidget")

private val MaxWidgetEnergyAge = 30.minutes
private const val PreviewKilowattHours = 42.5
private val PreviewFetchedInstant = Instant.parse("2026-10-22T06:30:00Z")

internal class ElectricityWidgetSpec(
    val receiver: KClass<out ElectricityWidgetBaseReceiver>,
    val createWidget: () -> ElectricityWidget,
    val publishesSystemPreview: Boolean = true,
)

internal val ElectricityWidgetSpecs: List<ElectricityWidgetSpec> = listOf(
    ElectricityWidgetSpec(ElectricityWidgetReceiver::class, ::ElectricityWidget),
    ElectricityWidgetSpec(
        MiuiElectricityWidgetReceiver::class,
        ::ElectricityWidget,
        publishesSystemPreview = false,
    ),
)

internal data class ElectricityWidgetContent(
    val meters: List<MeterReading>,
    val meterByWidgetId: Map<Int, String>,
    val fetchedAt: Instant?,
    val isRefreshing: Boolean,
    val isSignedOut: Boolean,
    val theme: ThemeSettings,
    val now: Instant,
    val locale: Locale,
    val is24Hour: Boolean,
) {
    fun boundReadingFor(appWidgetId: Int): MeterReading? {
        val meterId = meterByWidgetId[appWidgetId] ?: return null
        return meters.firstOrNull { it.meter.id == meterId }
    }
}

internal fun resolveElectricityConfigureTarget(
    appWidgetId: Int,
    providerConfigureOf: (Int) -> Pair<String, String>?,
    packageConfigureActivity: () -> Pair<String, String>?,
): Pair<String, String>? {
    if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) return null
    return providerConfigureOf(appWidgetId) ?: packageConfigureActivity()
}

internal fun configureElectricityWidgetIntent(context: Context, appWidgetId: Int): Intent {
    val target = resolveElectricityConfigureTarget(
        appWidgetId = appWidgetId,
        providerConfigureOf = { id ->
            AppWidgetManager.getInstance(context)?.getAppWidgetInfo(id)?.configure?.let {
                it.packageName to it.className
            }
        },
        packageConfigureActivity = {
            val probe = Intent(AppWidgetManager.ACTION_APPWIDGET_CONFIGURE).setPackage(context.packageName)
            context.packageManager.resolveActivity(probe, 0)?.activityInfo?.let {
                it.packageName to it.name
            }
        },
    ) ?: return context.openAppIntent(AppDeepLink.Electricity)

    return Intent(AppWidgetManager.ACTION_APPWIDGET_CONFIGURE)
        .setClassName(target.first, target.second)
        .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
}

/**
 * 让桌面上的电表小组件跟随电表列表、剩余电量快照、刷新状态、绑定关系与主题变化实时重绘，
 * 并在桌面周期唤醒或用户点按右上角刷新按钮时按需向校园电控服务拉取最新读数。
 */
@SingleIn(AppScope::class)
@Inject
class ElectricityWidgets(
    private val context: Context,
    private val electricity: ElectricityRepository,
    private val bindings: ElectricityWidgetBindings,
    session: ZzuSession,
    private val themes: ThemeRepository,
    @ApplicationScope private val scope: CoroutineScope,
) {
    private val providers: List<ClassWidgetProvider<KClass<out ElectricityWidgetBaseReceiver>, GlanceAppWidget>> =
        ElectricityWidgetSpecs.map { spec -> ClassWidgetProvider(spec.receiver, spec.createWidget()) }

    private val inputs: Flow<Inputs> = combine(
        electricity.restoredElectricity,
        electricity.isRefreshing,
        bindings.bindings,
        session.restoredSignedOut,
        themes.settings,
        ::Inputs,
    ).distinctUntilChanged()

    private val publishLock = Mutex()
    private val latest = MutableStateFlow<ElectricityWidgetContent?>(null)

    internal val updates: Flow<ElectricityWidgetContent> = latest.filterNotNull()

    internal suspend fun currentContent(): ElectricityWidgetContent = publishLock.withLock {
        latest.value ?: buildContent(inputs.first(), context.appLocale(), DateFormat.is24HourFormat(context)).also {
            if (placedElectricityWidgets(context, providers).isNotEmpty()) latest.value = it
        }
    }

    internal suspend fun previewContent(localizedContext: Context): ElectricityWidgetContent =
        previewElectricityWidgetContent(localizedContext, themes.settings.first())

    fun syncOnChanges(isForeground: Flow<Boolean>) {
        syncMiuiProviderComponent()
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

    private fun syncMiuiProviderComponent() {
        val hasMiuiHome = runCatching {
            context.packageManager.getPackageInfo("com.miui.home", 0)
        }.isSuccess
        val desiredState = if (hasMiuiHome) {
            PackageManager.COMPONENT_ENABLED_STATE_DEFAULT
        } else {
            PackageManager.COMPONENT_ENABLED_STATE_DISABLED
        }
        val component = ComponentName(context, MiuiElectricityWidgetReceiver::class.java)
        if (context.packageManager.getComponentEnabledSetting(component) != desiredState) {
            context.packageManager.setComponentEnabledSetting(
                component,
                desiredState,
                PackageManager.DONT_KILL_APP,
            )
        }
    }

    suspend fun bindMeter(appWidgetId: Int, meterId: String) {
        bindings.bind(appWidgetId, meterId)
        publish(inputs.first())
        scope.launch { refreshEnergy(onlyIfStale = true) }
    }

    internal suspend fun onWidgetUpdate(appWidgetIds: IntArray) {
        val migrated = migrateMovedWidgetsFromOptions(appWidgetIds)
        val claimed = bindings.claimPendingInstalls(appWidgetIds, Clock.System.now())
        if (migrated || claimed) {
            publish(inputs.first())
        } else {
            currentContent()
        }
        refreshEnergy(onlyIfStale = true)
    }

    internal suspend fun onWidgetsRestored(
        oldWidgetIds: IntArray,
        newWidgetIds: IntArray,
        onComplete: () -> Unit = {},
    ) {
        bindings.restore(oldWidgetIds, newWidgetIds)
        onComplete()
        publish(inputs.first())
    }

    private suspend fun migrateMovedWidgetsFromOptions(appWidgetIds: IntArray): Boolean {
        val appWidgetManager = AppWidgetManager.getInstance(context) ?: return false
        var migrated = false
        for (appWidgetId in appWidgetIds) {
            val options = appWidgetManager.getAppWidgetOptions(appWidgetId)
            val remap = extractMiuiWidgetIdRemap(appWidgetId, options)
            if (options != null && remap != null) {
                bindings.restore(remap.oldWidgetIds, remap.newWidgetIds)
                acknowledgeMiuiWidgetIdRemap(appWidgetManager, appWidgetId, options)
                migrated = true
            }
        }
        return migrated
    }

    internal suspend fun clearCacheIfEmpty() = publishLock.withLock {
        if (placedElectricityWidgets(context, providers).isEmpty()) latest.value = null
    }

    internal suspend fun refreshFromSystemBroadcast(shouldUpdatePreviews: Boolean) {
        publish(inputs.first())
        if (shouldUpdatePreviews) updatePreviews()
        refreshEnergy(onlyIfStale = true)
    }

    internal suspend fun refreshEnergy(onlyIfStale: Boolean) {
        if (electricity.isRefreshing.value) return
        if (onlyIfStale) {
            if (placedElectricityWidgets(context, providers).isEmpty()) return
            val isStale = try {
                electricity.isStaleAt(Clock.System.now(), MaxWidgetEnergyAge)
            } catch (cause: CancellationException) {
                throw cause
            } catch (_: Exception) {
                false
            }
            if (!isStale) return
        }
        electricity.refreshQuietly()
        publish(inputs.first())
    }

    internal suspend fun updatePreviews(onlyMissing: Boolean = false) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) return
        val appWidgetManager = AppWidgetManager.getInstance(context) ?: return
        val glanceManager = GlanceAppWidgetManager(context)
        for (spec in ElectricityWidgetSpecs.filter { it.publishesSystemPreview }) {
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

    private suspend fun publish(inputs: Inputs) = publishLock.withLock {
        val placed = placedElectricityWidgets(context, providers)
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
                    log.d(cause) { "Skipping electricity widget $appWidgetId removed during refresh" }
                    continue
                }
                group.widget.update(context, glanceId)
            }
        }
    }
}

private fun previewElectricityWidgetContent(
    localizedContext: Context,
    theme: ThemeSettings,
): ElectricityWidgetContent {
    val sampleMeter = ElectricityMeter(
        id = "preview",
        name = localizedContext.getString(R.string.widget_preview_meter_name),
        location = MeterLocation(
            meterId = "preview-room",
            path = localizedContext.getString(R.string.widget_preview_meter_path),
        ),
    )
    return ElectricityWidgetContent(
        meters = listOf(MeterReading(sampleMeter, PreviewKilowattHours)),
        meterByWidgetId = mapOf(AppWidgetManager.INVALID_APPWIDGET_ID to sampleMeter.id),
        fetchedAt = PreviewFetchedInstant,
        isRefreshing = false,
        isSignedOut = false,
        theme = theme,
        now = PreviewFetchedInstant,
        locale = localizedContext.resources.configuration.locales[0],
        is24Hour = DateFormat.is24HourFormat(localizedContext),
    )
}

private fun placedElectricityWidgets(
    context: Context,
    providers: List<ClassWidgetProvider<KClass<out ElectricityWidgetBaseReceiver>, GlanceAppWidget>>,
): List<PlacedClassWidget<GlanceAppWidget>> {
    val appWidgetManager = AppWidgetManager.getInstance(context) ?: return emptyList()
    return resolvePlacedWidgets(providers) { receiver ->
        appWidgetManager.getAppWidgetIds(ComponentName(context, receiver.java))
    }
}

private data class Inputs(
    val snapshot: ElectricitySnapshot,
    val isRefreshing: Boolean,
    val meterByWidgetId: Map<Int, String>,
    val isSignedOut: Boolean,
    val theme: ThemeSettings,
)

private fun buildContent(
    inputs: Inputs,
    locale: Locale,
    is24Hour: Boolean,
): ElectricityWidgetContent = ElectricityWidgetContent(
    meters = inputs.snapshot.meters,
    meterByWidgetId = inputs.meterByWidgetId,
    fetchedAt = inputs.snapshot.fetchedAt,
    isRefreshing = inputs.isRefreshing,
    isSignedOut = inputs.isSignedOut,
    theme = inputs.theme,
    now = Clock.System.now(),
    locale = locale,
    is24Hour = is24Hour,
)

@RequiresApi(Build.VERSION_CODES.VANILLA_ICE_CREAM)
private fun AppWidgetManager.hasHomeScreenPreview(provider: ComponentName): Boolean {
    val info = installedProviders.firstOrNull { it.provider == provider } ?: return false
    return info.generatedPreviewCategories and AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN != 0
}

private suspend fun ElectricityRepository.refreshQuietly() {
    try {
        refresh()
    } catch (cause: CancellationException) {
        throw cause
    } catch (_: Exception) {
        // 仓库与会话层已记录失败日志，小组件保留上次读数与核对时间。
    }
}

private fun ThemeSettings.widgetColorKey() = listOf(
    mode,
    isMonetEnabled,
    isWallpaperColorEnabled,
    seedColor,
    paletteStyle,
    effectiveColorSpec,
)
