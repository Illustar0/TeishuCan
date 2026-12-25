package com.illustar0.teishucan.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.glance.appwidget.GlanceAppWidget

internal const val MiuiAppWidgetUpdateAction = "miui.appwidget.action.APPWIDGET_UPDATE"
internal const val MiuiOptionIdChanged = "miuiIdChanged"
internal const val MiuiOptionIdChangedComplete = "miuiIdChangedComplete"
internal const val MiuiOptionOldIds = "miuiOldIds"
internal const val MiuiOptionNewIds = "miuiNewIds"

internal sealed interface MiuiWidgetBroadcast {
    data object PassThrough : MiuiWidgetBroadcast
    data object Ignore : MiuiWidgetBroadcast
    class Update(val appWidgetIds: IntArray) : MiuiWidgetBroadcast
}

internal class MiuiWidgetIdRemap(
    val oldWidgetIds: IntArray,
    val newWidgetIds: IntArray,
)

internal fun resolveMiuiWidgetBroadcast(action: String?, placedIds: () -> IntArray?): MiuiWidgetBroadcast {
    if (action != MiuiAppWidgetUpdateAction) return MiuiWidgetBroadcast.PassThrough
    val ids = placedIds()
    return if (ids == null || ids.isEmpty()) MiuiWidgetBroadcast.Ignore else MiuiWidgetBroadcast.Update(ids)
}

internal fun extractMiuiWidgetIdRemap(
    appWidgetId: Int,
    isIdChanged: Boolean,
    isIdChangedComplete: Boolean,
    oldWidgetIds: IntArray?,
    newWidgetIds: IntArray?,
): MiuiWidgetIdRemap? {
    if (!isIdChanged || isIdChangedComplete) return null
    if (oldWidgetIds == null || oldWidgetIds.isEmpty()) return null
    val resolvedNewIds = if (newWidgetIds == null || newWidgetIds.isEmpty()) {
        intArrayOf(appWidgetId)
    } else {
        newWidgetIds
    }
    return MiuiWidgetIdRemap(oldWidgetIds = oldWidgetIds, newWidgetIds = resolvedNewIds)
}

internal fun extractMiuiWidgetIdRemap(appWidgetId: Int, options: Bundle?): MiuiWidgetIdRemap? {
    if (options == null) return null
    return extractMiuiWidgetIdRemap(
        appWidgetId = appWidgetId,
        isIdChanged = options.getBoolean(MiuiOptionIdChanged),
        isIdChangedComplete = options.getBoolean(MiuiOptionIdChangedComplete),
        oldWidgetIds = options.getIntArray(MiuiOptionOldIds),
        newWidgetIds = options.getIntArray(MiuiOptionNewIds),
    )
}

internal fun acknowledgeMiuiWidgetIdRemap(
    appWidgetManager: AppWidgetManager,
    appWidgetId: Int,
    options: Bundle,
) {
    val updated = Bundle(options).apply {
        putBoolean(MiuiOptionIdChanged, false)
        putBoolean(MiuiOptionIdChangedComplete, true)
    }
    appWidgetManager.updateAppWidgetOptions(appWidgetId, updated)
}

abstract class MiuiClassWidgetReceiver : ClassWidgetReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val component = ComponentName(context, javaClass)
        val broadcast = resolveMiuiWidgetBroadcast(intent.action) {
            AppWidgetManager.getInstance(context)?.getAppWidgetIds(component)
        }
        when (broadcast) {
            MiuiWidgetBroadcast.PassThrough -> super.onReceive(context, intent)
            MiuiWidgetBroadcast.Ignore -> return
            is MiuiWidgetBroadcast.Update -> {
                val translated = Intent(AppWidgetManager.ACTION_APPWIDGET_UPDATE)
                    .setComponent(component)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, broadcast.appWidgetIds)
                super.onReceive(context, translated)
            }
        }
    }
}

class MiuiNextClassWidgetReceiver : MiuiClassWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = NextClassWidget()
}

class MiuiNextClassTimeWidgetReceiver : MiuiClassWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = NextClassTimeWidget()
}

class MiuiTodayClassesWidgetReceiver : MiuiClassWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = TodayClassesWidget()
}
