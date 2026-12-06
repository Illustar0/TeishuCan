package com.illustar0.teishucan.platform

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import com.illustar0.teishucan.domain.StartDestination

private const val ExtraDestination = "com.illustar0.teishucan.extra.DESTINATION"

/** 像从桌面点开一样回到应用的 Intent：已有任务时切回去，不叠一个新的页面。 */
internal fun Context.openAppIntent(): Intent {
    val launchIntent = checkNotNull(packageManager.getLaunchIntentForPackage(packageName)) {
        "Missing launcher activity for $packageName"
    }
    val component = checkNotNull(launchIntent.component) { "Missing component on launch intent for $packageName" }
    return Intent.makeMainActivity(ComponentName(component.packageName, component.className))
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
}

/**
 * 回到应用并切到 [destination] 这个分页的 Intent。已有任务时清掉入口 Activity 之上的界面，
 * 由它在 onNewIntent 里切换分页，不重新创建。
 */
internal fun Context.openAppIntent(destination: StartDestination): Intent =
    openAppIntent()
        // extras 和 flags 不参与区分 PendingIntent，按分页标上各自的标识。
        .setIdentifier(destination.name)
        .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        .putExtra(ExtraDestination, destination.name)

/** [openAppIntent] 要求切到的分页。普通启动时为 null；入口 Activity 对外开放，收到认不出的值时也为 null。 */
fun Intent.requestedDestination(): StartDestination? =
    getStringExtra(ExtraDestination)?.let { name -> StartDestination.entries.find { it.name == name } }
