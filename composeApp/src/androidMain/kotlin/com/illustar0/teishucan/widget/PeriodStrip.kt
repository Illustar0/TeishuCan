package com.illustar0.teishucan.widget

import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceModifier
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Row
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import com.illustar0.teishucan.domain.AgendaDay
import com.illustar0.teishucan.domain.AgendaLesson
import com.illustar0.teishucan.domain.PeriodMark
import com.illustar0.teishucan.shared.R

private const val MaxGlanceRowChildren = 10

private const val FreePeriodAlpha = 0.08f
private const val FinishedPeriodAlpha = 0.32f
private const val LaterPeriodAlpha = 0.42f

/** 节次条各处的尺寸：单节高 [segmentHeight]、同组相邻两节的间隔 [segmentGap]、圆点直径 [dotSize] 与圆点两侧留白 [separatorGap]。 */
internal data class PeriodStripSpec(
    val segmentHeight: Dp,
    val segmentGap: Dp,
    val dotSize: Dp,
    val separatorGap: Dp,
)

internal val RegularPeriodStripSpec = PeriodStripSpec(
    segmentHeight = 6.dp,
    segmentGap = 3.dp,
    dotSize = 4.dp,
    separatorGap = 6.dp,
)

internal val CompactPeriodStripSpec = PeriodStripSpec(
    segmentHeight = 5.dp,
    segmentGap = 2.dp,
    dotSize = 3.dp,
    separatorGap = 5.dp,
)

/**
 * 在 [availableWidth] 内排出 [groupSizes] 各段节次时，每一节的宽度。
 * 先扣掉全部组间圆点与组内间隔，再按总节数均分；不管一天有 10 节、11 节还是中午有加课，每一节都一样宽。
 */
internal fun periodSegmentWidth(
    availableWidth: Dp,
    groupSizes: List<Int>,
    spec: PeriodStripSpec = RegularPeriodStripSpec,
): Dp {
    val activeGroups = groupSizes.filter { it > 0 }
    val periodCount = activeGroups.sum()
    if (periodCount <= 0) return 0.dp
    val separatorWidth = (spec.dotSize + spec.separatorGap * 2) * (activeGroups.size - 1)
    val internalGaps = spec.segmentGap * (periodCount - activeGroups.size)
    return ((availableWidth - separatorWidth - internalGaps) / periodCount).coerceAtLeast(0.dp)
}

/**
 * 找出能把 [groupSizes] 各段切成等长小块、且外层元素数不超过 Glance 单行上限的最小块长；
 * 各段节数凑不成整块且总元素超限时返回 null，改按已知宽度排布。
 */
internal fun periodChunkSize(groupSizes: List<Int>, maxRowChildren: Int = MaxGlanceRowChildren): Int? {
    if (groupSizes.isEmpty() || groupSizes.any { it <= 0 }) return null
    val separatorCount = groupSizes.size - 1
    return (1..maxRowChildren).firstOrNull { chunkSize ->
        groupSizes.all { it % chunkSize == 0 } &&
            groupSizes.sumOf { it / chunkSize } + separatorCount <= maxRowChildren
    }
}

/**
 * 节次条：[day] 的每一节画一小段，突出显示 [target] 这节课；按时段分组，组间用圆点隔开。
 * 各段能切成等长小块时，每节两侧各留一半间距，交由桌面随卡片的实际宽度自然撑满；
 * 节数凑不成整块且超过 Glance 单行上限时，按当前档位的宽度 [width] 等宽排布。
 */
@Composable
internal fun PeriodStrip(
    day: AgendaDay,
    target: AgendaLesson?,
    width: Dp,
    modifier: GlanceModifier = GlanceModifier,
    spec: PeriodStripSpec = RegularPeriodStripSpec,
) {
    val colors = LocalWidgetColors.current
    val groups = day.dayParts.filter { !it.isEmpty() }
    val groupSizes = groups.map(IntRange::count)
    val chunkSize = periodChunkSize(groupSizes)
    if (chunkSize != null) {
        val halfGap = spec.segmentGap / 2
        val dotHorizontalGap = (spec.separatorGap - halfGap).coerceAtLeast(0.dp)
        Row(modifier = modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            groups.forEachIndexed { index, periods ->
                if (index > 0) {
                    Box(GlanceModifier.padding(horizontal = dotHorizontalGap)) {
                        TintedShape(R.drawable.widget_dot, colors.separator, GlanceModifier.size(spec.dotSize))
                    }
                }
                for (chunk in periods.chunked(chunkSize)) {
                    Row(modifier = GlanceModifier.defaultWeight()) {
                        for (period in chunk) {
                            Box(GlanceModifier.defaultWeight().padding(horizontal = halfGap)) {
                                TintedShape(
                                    shape = R.drawable.widget_pill,
                                    color = colors.periodColor(day.markOf(period, target)),
                                    modifier = GlanceModifier.fillMaxWidth().height(spec.segmentHeight),
                                )
                            }
                        }
                    }
                }
            }
        }
        return
    }

    val periodWidth = periodSegmentWidth(width, groupSizes, spec)
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        groups.forEachIndexed { index, periods ->
            if (index > 0) {
                Box(GlanceModifier.padding(horizontal = spec.separatorGap)) {
                    TintedShape(R.drawable.widget_dot, colors.separator, GlanceModifier.size(spec.dotSize))
                }
            }
            // 每组单独成行，Glance 的单行最多只能放 10 个子元素。
            Row {
                for (period in periods) {
                    // 间隔放在外层留白里：背景会连留白一起涂满，不能直接加在色块上。
                    val gap = if (period == periods.first) 0.dp else spec.segmentGap
                    Box(GlanceModifier.padding(start = gap)) {
                        TintedShape(
                            shape = R.drawable.widget_pill,
                            color = colors.periodColor(day.markOf(period, target)),
                            modifier = GlanceModifier.width(periodWidth).height(spec.segmentHeight),
                        )
                    }
                }
            }
        }
    }
}

/** 节次条上 [mark] 这种节次的颜色。 */
internal fun WidgetColors.periodColor(mark: PeriodMark): DayNightColor = when (mark) {
    PeriodMark.Free -> content.withAlpha(FreePeriodAlpha)
    PeriodMark.Finished -> content.withAlpha(FinishedPeriodAlpha)
    PeriodMark.Focus -> primary
    PeriodMark.Later -> primary.withAlpha(LaterPeriodAlpha)
}
