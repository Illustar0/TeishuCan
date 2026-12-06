package com.illustar0.teishucan.widget

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.illustar0.teishucan.data.CampusZone
import com.illustar0.teishucan.domain.ConflictChoice
import com.illustar0.teishucan.domain.ThemeMode
import com.illustar0.teishucan.domain.ThemeSettings
import com.illustar0.teishucan.domain.TimetableTerm
import com.illustar0.teishucan.domain.labelOf
import com.illustar0.teishucan.domain.scheduledDayOn
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import top.yukonga.miuix.kmp.theme.Colors
import top.yukonga.miuix.kmp.theme.darkColorScheme
import top.yukonga.miuix.kmp.theme.lightColorScheme

internal const val WidgetSnapshotVersion = 1

/** 默认写入从今天起连续 15 天的课表，两周内不打开应用也能照常切换今日与明日课程。 */
internal const val DefaultWidgetHorizonDays = 15

internal val WidgetSnapshotJson = Json {
    encodeDefaults = true
    ignoreUnknownKeys = true
}

/**
 * 写入共享容器、供独立小组件进程直接读取的课表与配色快照。
 *
 * 同一时刻开始的冲突课程、时段分组、节次短名和主题配色均在共享层事先算好，小组件进程只按当前时刻切分时间线并绘制界面。
 */
@Serializable
internal data class ClassWidgetSnapshot(
    val version: Int = WidgetSnapshotVersion,
    val isSignedOut: Boolean,
    val languageTag: String?,
    val colors: WidgetPalette,
    val days: List<WidgetDay>,
)

/** 小组件用到的四组浅色与深色颜色，按无符号 32 位 ARGB 整数存储。 */
@Serializable
internal data class WidgetPalette(
    val surface: WidgetDynamicColor,
    val content: WidgetDynamicColor,
    val primary: WidgetDynamicColor,
    val separator: WidgetDynamicColor,
)

@Serializable
internal data class WidgetDynamicColor(val light: Long, val dark: Long)

/**
 * 某一天已加载的课表，[lessons] 按开始时刻排列，同时开始的冲突课只留一门。
 * 某天所在学期尚未加载时不出现在快照的 [ClassWidgetSnapshot.days] 中，小组件据此显示“未获取”。
 */
@Serializable
internal data class WidgetDay(
    val date: String,
    val weekNumber: Int?,
    val dayParts: List<WidgetPeriodRange>,
    val lessons: List<WidgetLesson>,
)

@Serializable
internal data class WidgetPeriodRange(val start: Int, val end: Int)

@Serializable
internal data class WidgetLesson(
    val title: String,
    val location: String?,
    val startsAtEpochSeconds: Long,
    val endsAtEpochSeconds: Long,
    val startPeriod: Int,
    val endPeriod: Int,
    val startPeriodLabel: String,
    val endPeriodLabel: String,
)

/** 生成从 [today] 起连续 [horizonDays] 天内已加载学期的每日排课列表。 */
internal fun buildWidgetDays(
    terms: List<TimetableTerm>,
    conflictChoices: List<ConflictChoice>,
    today: LocalDate,
    horizonDays: Int = DefaultWidgetHorizonDays,
): List<WidgetDay> = (0 until horizonDays).mapNotNull { offset ->
    val date = today.plus(offset, DateTimeUnit.DAY)
    val day = terms.scheduledDayOn(date, conflictChoices) ?: return@mapNotNull null
    WidgetDay(
        date = date.toString(),
        weekNumber = day.weekNumber,
        dayParts = day.dayParts.map { range -> WidgetPeriodRange(start = range.first, end = range.last) },
        lessons = day.entries.map { entry ->
            WidgetLesson(
                title = entry.title,
                location = entry.location?.takeIf(String::isNotBlank),
                startsAtEpochSeconds = entry.startsAt.toInstant(CampusZone).epochSeconds,
                endsAtEpochSeconds = entry.endsAt.toInstant(CampusZone).epochSeconds,
                startPeriod = entry.startPeriod,
                endPeriod = entry.lastPeriod,
                startPeriodLabel = day.units.labelOf(entry.startPeriod),
                endPeriodLabel = day.units.labelOf(entry.lastPeriod),
            )
        },
    )
}

/** 从浅色、深色两套 Miuix 颜色提取小组件使用的四组颜色。 */
internal fun widgetPaletteOf(light: Colors, dark: Colors): WidgetPalette = WidgetPalette(
    surface = WidgetDynamicColor(light.surfaceContainer.toUnsignedArgb(), dark.surfaceContainer.toUnsignedArgb()),
    content = WidgetDynamicColor(light.onSurface.toUnsignedArgb(), dark.onSurface.toUnsignedArgb()),
    primary = WidgetDynamicColor(light.primary.toUnsignedArgb(), dark.primary.toUnsignedArgb()),
    separator = WidgetDynamicColor(
        light.onSurfaceVariantActions.toUnsignedArgb(),
        dark.onSurfaceVariantActions.toUnsignedArgb(),
    ),
)

/** 未开启莫奈取色时的默认配色；固定浅色或深色时两套颜色相同。 */
internal fun defaultWidgetPalette(mode: ThemeMode): WidgetPalette {
    val light = if (mode.isDark(isSystemDark = false)) darkColorScheme() else lightColorScheme()
    val dark = if (mode.isDark(isSystemDark = true)) darkColorScheme() else lightColorScheme()
    return widgetPaletteOf(light, dark)
}

/**
 * 确定快照要写入的小组件配色：未开启莫奈取色时直接按 [theme] 取默认配色；
 * 开启莫奈取色后优先采用界面算出的 [customPalette]，首帧尚未完成或后台无界面唤醒时保留磁盘上已有的 [cachedPalette]。
 */
internal fun resolveWidgetPalette(
    theme: ThemeSettings,
    customPalette: WidgetPalette?,
    cachedPalette: WidgetPalette?,
): WidgetPalette {
    if (!theme.isMonetEnabled) return defaultWidgetPalette(theme.mode)
    return customPalette ?: cachedPalette ?: defaultWidgetPalette(theme.mode)
}

internal fun decodeWidgetSnapshotOrNull(payload: String): ClassWidgetSnapshot? = try {
    WidgetSnapshotJson.decodeFromString<ClassWidgetSnapshot>(payload)
        .takeIf { it.version == WidgetSnapshotVersion }
} catch (_: SerializationException) {
    null
} catch (_: IllegalArgumentException) {
    null
}

private fun Color.toUnsignedArgb(): Long = toArgb().toUInt().toLong()
