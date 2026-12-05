package com.illustar0.teishucan.platform

import android.content.ComponentName
import android.content.Context
import android.content.Intent

/** 像从桌面点开一样回到应用的 Intent：已有任务时切回去，不叠一个新的页面。 */
internal fun Context.openAppIntent(): Intent {
    val launchIntent = checkNotNull(packageManager.getLaunchIntentForPackage(packageName)) {
        "Missing launcher activity for $packageName"
    }
    val component = checkNotNull(launchIntent.component) { "Missing component on launch intent for $packageName" }
    return Intent.makeMainActivity(ComponentName(component.packageName, component.className))
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
}
