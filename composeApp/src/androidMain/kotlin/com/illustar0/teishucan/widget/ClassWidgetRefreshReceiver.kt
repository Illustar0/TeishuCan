package com.illustar0.teishucan.widget

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import co.touchlab.kermit.Logger
import com.illustar0.teishucan.di.AndroidAppGraphOwner
import kotlinx.coroutines.launch

private const val ActionRefresh = "com.illustar0.teishucan.action.REFRESH_CLASS_WIDGETS"

private val PreviewRefreshActions = setOf(
    Intent.ACTION_LOCALE_CHANGED,
    Intent.ACTION_MY_PACKAGE_REPLACED,
    Intent.ACTION_TIME_CHANGED,
)

private val log = Logger.withTag("TeishuCan.ClassWidget")

/**
 * 应用进程不在时替 [ClassWidgets] 接住时间与系统状态的推移：闹钟到点、开机、应用更新、用户调了时钟、
 * 切换了系统语言或允许了精确闹钟时，重绘小组件并排上下一次闹钟。
 */
class ClassWidgetRefreshReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        log.i { "Received ${intent.action}" }
        val appGraph = (context.applicationContext as AndroidAppGraphOwner).appGraph
        val shouldUpdatePreviews = intent.action in PreviewRefreshActions
        val isSystemBroadcast = intent.action != ActionRefresh
        val pendingResult = goAsync()
        appGraph.applicationScope.launch {
            try {
                appGraph.classWidgets.refresh()
                if (shouldUpdatePreviews) appGraph.classWidgets.updatePreviews()
                if (isSystemBroadcast) {
                    appGraph.electricityWidgets.refreshFromSystemBroadcast(shouldUpdatePreviews)
                    appGraph.campusCardWidgets.refreshFromSystemBroadcast(shouldUpdatePreviews)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        /** 唤起刷新的闹钟。只有这一个，重新设定时替换掉前一个。 */
        internal fun refreshIntent(context: Context): PendingIntent {
            val intent = Intent(context, ClassWidgetRefreshReceiver::class.java).setAction(ActionRefresh)
            return PendingIntent.getBroadcast(context, 0, intent, PendingIntent.FLAG_IMMUTABLE)
        }
    }
}
