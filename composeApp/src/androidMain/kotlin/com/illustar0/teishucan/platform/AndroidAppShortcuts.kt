package com.illustar0.teishucan.platform

import android.content.Context
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import co.touchlab.kermit.Logger
import com.illustar0.teishucan.concurrency.repeatOnForeground
import com.illustar0.teishucan.data.ZzuSession
import com.illustar0.teishucan.di.ApplicationScope
import com.illustar0.teishucan.di.IoDispatcher
import com.illustar0.teishucan.domain.AppDeepLink
import com.illustar0.teishucan.shared.R
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val log = Logger.withTag("TeishuCan.Shortcuts")

private data class ShortcutSpec(
    val id: String,
    val link: AppDeepLink,
    @param:StringRes val shortLabelRes: Int,
    @param:StringRes val longLabelRes: Int,
    @param:DrawableRes val iconRes: Int,
)

private val SignedInShortcuts = listOf(
    ShortcutSpec(
        id = "open_timetable",
        link = AppDeepLink.Timetable,
        shortLabelRes = R.string.shortcut_timetable_short,
        longLabelRes = R.string.shortcut_timetable_long,
        iconRes = R.drawable.ic_shortcut_timetable,
    ),
    ShortcutSpec(
        id = "open_available_classrooms",
        link = AppDeepLink.AvailableClassrooms,
        shortLabelRes = R.string.shortcut_classrooms_short,
        longLabelRes = R.string.shortcut_classrooms_long,
        iconRes = R.drawable.ic_shortcut_classrooms,
    ),
    ShortcutSpec(
        id = "open_electricity",
        link = AppDeepLink.Electricity,
        shortLabelRes = R.string.shortcut_electricity_short,
        longLabelRes = R.string.shortcut_electricity_long,
        iconRes = R.drawable.ic_shortcut_electricity,
    ),
    ShortcutSpec(
        id = "open_services",
        link = AppDeepLink.Services,
        shortLabelRes = R.string.shortcut_services_short,
        longLabelRes = R.string.shortcut_services_long,
        iconRes = R.drawable.ic_shortcut_services,
    ),
)

/**
 * 随登录态与当前应用语言同步 Android 动态快捷方式。
 *
 * 已登录时把课表、空闲教室、宿舍电量与校园服务暴露给桌面长按菜单、系统全局搜索与外部助手；
 * 退出登录时移除动态快捷方式，避免点击后落空。
 */
@SingleIn(AppScope::class)
@Inject
class AndroidAppShortcuts(
    private val context: Context,
    private val session: ZzuSession,
    @ApplicationScope private val scope: CoroutineScope,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) {
    fun syncOnChanges(isForeground: Flow<Boolean>) {
        scope.launch {
            session.restoredSignedOut
                .distinctUntilChanged()
                .repeatOnForeground(isForeground)
                .collect { isSignedOut ->
                    withContext(ioDispatcher) {
                        publish(isSignedOut)
                    }
                }
        }
    }

    private fun publish(isSignedOut: Boolean) {
        try {
            if (isSignedOut) {
                ShortcutManagerCompat.removeAllDynamicShortcuts(context)
                return
            }
            val localizedContext = context.localizedForApp()
            val maxCount = ShortcutManagerCompat.getMaxShortcutCountPerActivity(context)
            val shortcuts = SignedInShortcuts.take(maxCount).mapIndexed { rank, spec ->
                ShortcutInfoCompat.Builder(context, spec.id)
                    .setShortLabel(localizedContext.getString(spec.shortLabelRes))
                    .setLongLabel(localizedContext.getString(spec.longLabelRes))
                    .setIcon(IconCompat.createWithResource(context, spec.iconRes))
                    .setIntent(context.openAppIntent(spec.link))
                    .setRank(rank)
                    .build()
            }
            ShortcutManagerCompat.setDynamicShortcuts(context, shortcuts)
        } catch (cause: Exception) {
            log.w(cause) { "Could not update dynamic shortcuts: $cause" }
        }
    }
}
