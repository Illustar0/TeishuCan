package com.illustar0.teishucan.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import androidx.glance.appwidget.GlanceAppWidget

internal const val MiuiAppWidgetUpdateAction = "miui.appwidget.action.APPWIDGET_UPDATE"

internal sealed interface MiuiWidgetBroadcast {
    data object PassThrough : MiuiWidgetBroadcast
    data object Ignore : MiuiWidgetBroadcast
    class Update(val appWidgetIds: IntArray) : MiuiWidgetBroadcast
}

internal fun resolveMiuiWidgetBroadcast(action: String?, placedIds: () -> IntArray?): MiuiWidgetBroadcast {
    if (action != MiuiAppWidgetUpdateAction) return MiuiWidgetBroadcast.PassThrough
    val ids = placedIds()
    return if (ids == null || ids.isEmpty()) MiuiWidgetBroadcast.Ignore else MiuiWidgetBroadcast.Update(ids)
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
