package com.illustar0.teishucan.platform

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import androidx.core.net.toUri
import com.illustar0.teishucan.domain.AppDeepLink
import com.illustar0.teishucan.domain.StartDestination
import com.illustar0.teishucan.domain.toDeepLink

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
 * 打开应用并跳转到 [link] 对应页面的显式 Intent。
 *
 * 统一使用 `teishucan://` 路由地址与显式包名，供桌面小组件、上课提醒和系统快捷方式共用。
 */
internal fun Context.openAppIntent(link: AppDeepLink): Intent = Intent(Intent.ACTION_VIEW, link.url.toUri())
    .setPackage(packageName)
    .setIdentifier(link.path)
    .addFlags(
        Intent.FLAG_ACTIVITY_NEW_TASK or
            Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED or
            Intent.FLAG_ACTIVITY_CLEAR_TOP or
            Intent.FLAG_ACTIVITY_SINGLE_TOP,
    )

internal fun Context.openAppIntent(destination: StartDestination): Intent =
    openAppIntent(destination.toDeepLink())

/**
 * 从启动 Intent 解析目标深链。
 *
 * 优先解析 `teishucan://` URI（兼容系统日历日程、桌面快捷方式与外部助手拉起），
 * 同时向后兼容旧版桌面小组件已固化的 [ExtraDestination] 附加字段。
 */
fun Intent.requestedLink(): AppDeepLink? =
    dataString?.let(AppDeepLink::parse)
        ?: getStringExtra(ExtraDestination)?.let { legacyName ->
            StartDestination.entries.find { it.name == legacyName }?.toDeepLink()
        }
