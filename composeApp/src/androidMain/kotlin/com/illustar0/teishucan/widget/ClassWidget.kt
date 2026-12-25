package com.illustar0.teishucan.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.action.Action
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Box
import androidx.glance.layout.fillMaxSize
import androidx.glance.state.GlanceStateDefinition
import androidx.glance.unit.ColorProvider
import com.illustar0.teishucan.di.AndroidAppGraphOwner
import com.illustar0.teishucan.domain.StartDestination
import com.illustar0.teishucan.domain.ThemeSettings
import com.illustar0.teishucan.platform.localizedForApp
import com.illustar0.teishucan.platform.openAppIntent
import com.illustar0.teishucan.shared.R
import kotlinx.coroutines.launch

/**
 * 课程小组件的共同骨架：从 [ClassWidgets] 取内容并随它重组，按应用的语言和配色绘制，点按时打开课表。
 * 子类只画 [Content]，四周留白由它自己决定。
 */
internal abstract class ClassWidget : GlanceAppWidget() {
    // 内容全由应用统一提供，不用为每个小组件单独建一份状态文件。
    override val stateDefinition: GlanceStateDefinition<*>? = null

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val classWidgets = (context.applicationContext as AndroidAppGraphOwner).appGraph.classWidgets
        val initial = classWidgets.currentContent()
        // 没登录时应用会停在首页，那里有登录入口。
        val openTimetable = actionStartActivity(context.openAppIntent(StartDestination.Timetable))
        provideContent {
            val content by classWidgets.updates.collectAsState(initial)
            // 会话存活期间改了语言或 12/24 小时制时换一个新的 Context，读它的文字和时刻格式都会跟着重算。
            val localizedContext = remember(context, content.locale, content.is24Hour) {
                context.localizedForApp()
            }
            WidgetFrame(
                localizedContext = localizedContext,
                theme = content.theme,
                onClick = openTimetable,
            ) {
                Content(content)
            }
        }
    }

    override suspend fun providePreview(context: Context, widgetCategory: Int) {
        val localizedContext = context.localizedForApp()
        val content = (context.applicationContext as AndroidAppGraphOwner)
            .appGraph
            .classWidgets
            .previewContent(localizedContext)
        provideContent {
            WidgetFrame(localizedContext = localizedContext, theme = content.theme) {
                Content(content)
            }
        }
    }

    @Composable
    protected abstract fun Content(content: ClassWidgetContent)
}

@Composable
internal fun WidgetFrame(
    localizedContext: Context,
    theme: ThemeSettings,
    onClick: Action? = null,
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(LocalContext provides localizedContext) {
        WidgetTheme(theme) {
            val baseModifier = GlanceModifier
                .fillMaxSize()
                .appWidgetBackground()
                .widgetBackground(LocalWidgetColors.current.surface.provider)
            Box(
                modifier = if (onClick == null) baseModifier else baseModifier.clickable(onClick),
                content = content,
            )
        }
    }
}

/** Android 12 起用系统统一的小组件圆角，更早的系统没有这个值，用自带的圆角图形垫底。 */
private fun GlanceModifier.widgetBackground(color: ColorProvider): GlanceModifier =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        background(color).cornerRadius(android.R.dimen.system_app_widget_background_radius)
    } else {
        background(ImageProvider(R.drawable.widget_background), colorFilter = ColorFilter.tint(color))
    }

/**
 * 课程小组件的接收器。系统要求更新时（放上小组件、开机后）顺带排上刷新的闹钟；
 * 某种小组件全部移走时检查桌面，一个都不剩就取消闹钟。
 */
abstract class ClassWidgetReceiver : GlanceAppWidgetReceiver() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        super.onUpdate(context, appWidgetManager, appWidgetIds)
        launch(context) { it.currentContent() }
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        launch(context) { it.stopIfEmpty() }
    }

    // 父类已经用 goAsync 接管了这次广播，不能再调用一次，所以交给应用级作用域。
    private fun launch(context: Context, block: suspend (ClassWidgets) -> Unit) {
        val appGraph = (context.applicationContext as AndroidAppGraphOwner).appGraph
        appGraph.applicationScope.launch { block(appGraph.classWidgets) }
    }
}
