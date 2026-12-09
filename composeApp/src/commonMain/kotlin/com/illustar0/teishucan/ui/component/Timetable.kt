package com.illustar0.teishucan.ui.component

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle as ComposeTextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import com.illustar0.teishucan.domain.ConflictChoice
import com.illustar0.teishucan.domain.DefaultScheduleUnits
import com.illustar0.teishucan.domain.ScheduleUnit
import com.illustar0.teishucan.domain.TimetableEntry
import com.illustar0.teishucan.domain.TimetableWeek
import com.illustar0.teishucan.domain.frontIn
import com.illustar0.teishucan.domain.labelOf
import com.illustar0.teishucan.resources.Res
import com.illustar0.teishucan.resources.calendar_today
import com.illustar0.teishucan.resources.timetable_entry_conflict_position
import com.illustar0.teishucan.resources.timetable_entry_period_range
import com.illustar0.teishucan.resources.timetable_entry_position
import com.illustar0.teishucan.resources.timetable_entry_schedule
import com.illustar0.teishucan.resources.timetable_period
import com.illustar0.teishucan.ui.component.animation.CalmMotion
import com.illustar0.teishucan.ui.component.animation.FrameTransition
import com.illustar0.teishucan.ui.component.animation.rememberFrameTransition
import kotlin.math.roundToInt
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import org.jetbrains.compose.resources.stringResource
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.PressFeedbackType

private const val PeriodTimeSkeleton = "Hm"
private const val MaxRailFontScale = 1.25f

/**
 * 周课表网格。
 *
 * 起始节次超出网格范围的课程不显示，跨出末尾节次的部分截断显示。同日时段冲突的课程按“右下在前、左上露边”叠放：
 * 起止节次完全一致时以等尺寸卡片向右下错位叠放（背卡层数上限见 [TimetableDefaults.MaxStackBackLayers]），
 * 部分重叠或错位交叉时按节次向右下缩进叠放；[conflictChoices] 中置顶的课程始终置于最上层。
 * 表头展示当周日期，并在 [today] 落在该周时高亮当日。
 */
@Composable
fun Timetable(
    week: TimetableWeek,
    today: LocalDate,
    periodCount: Int,
    conflictChoices: List<ConflictChoice>,
    onEntriesClick: (EntryStack) -> Unit,
    modifier: Modifier = Modifier,
    units: List<ScheduleUnit> = DefaultScheduleUnits,
    periodHeight: Dp = TimetableDefaults.PeriodHeight,
    colors: TimetableColors = TimetableDefaults.timetableColors(),
) {
    val effectiveUnits = units.ifEmpty { DefaultScheduleUnits }
    val railWidth = TimetableDefaults.PeriodLabelWidth *
        LocalDensity.current.fontScale.coerceIn(1f, MaxRailFontScale)

    Column(modifier = modifier) {
        DayHeaderRow(week = week, today = today, railWidth = railWidth, colors = colors)
        Row {
            PeriodLabelColumn(
                periodCount = periodCount,
                units = effectiveUnits,
                railWidth = railWidth,
                periodHeight = periodHeight,
                colors = colors,
            )
            EntryGrid(
                entries = week.entries,
                conflictChoices = conflictChoices,
                onEntriesClick = onEntriesClick,
                periodCount = periodCount,
                units = effectiveUnits,
                periodHeight = periodHeight,
                colors = colors,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun DayHeaderRow(
    week: TimetableWeek,
    today: LocalDate,
    railWidth: Dp,
    colors: TimetableColors,
) {
    Row(modifier = Modifier.fillMaxWidth()) {
        Spacer(modifier = Modifier.width(railWidth))
        DayOfWeek.entries.forEach { day ->
            val date = week.dates.find { it.dayOfWeek == day }
            val isToday = date == today
            val color = if (isToday) colors.highlightedDayColor else colors.dayColor
            val fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal
            val todayLabel = if (isToday) stringResource(Res.string.calendar_today) else null
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(vertical = 8.dp)
                    .semantics(mergeDescendants = true) {
                        if (isToday) {
                            selected = true
                            todayLabel?.let { stateDescription = it }
                        }
                    },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = localizedDayName(day, DayNameStyle.Short),
                    color = color,
                    fontWeight = fontWeight,
                    maxLines = 1,
                    style = MiuixTheme.textStyles.footnote1,
                )
                if (date != null) {
                    Text(
                        text = date.day.toString(),
                        color = color,
                        fontWeight = fontWeight,
                        style = MiuixTheme.textStyles.footnote2,
                    )
                }
            }
        }
    }
}

@Composable
private fun PeriodLabelColumn(
    periodCount: Int,
    units: List<ScheduleUnit>,
    railWidth: Dp,
    periodHeight: Dp,
    colors: TimetableColors,
) {
    val unitByIndex = remember(units) { units.associateBy(ScheduleUnit::index) }
    val timeFormatter = rememberLocalizedFormatter(PeriodTimeSkeleton)

    Column(modifier = Modifier.width(railWidth)) {
        repeat(periodCount) { index ->
            val periodNumber = index + 1
            val unit = unitByIndex[periodNumber]
            val periodLabel = unit?.label ?: periodNumber.toString()
            val periodTitle = stringResource(Res.string.timetable_period, periodLabel)
            val periodDescription = if (unit != null) {
                stringResource(
                    Res.string.timetable_entry_schedule,
                    periodTitle,
                    timeFormatter.format(unit.startTime),
                    timeFormatter.format(unit.endTime),
                )
            } else {
                periodTitle
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(periodHeight)
                    .semantics(mergeDescendants = true) { contentDescription = periodDescription },
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = unit?.label ?: periodNumber.toString(),
                        color = if (unit?.isExtra == true) colors.highlightedDayColor else colors.periodNumberColor,
                        maxLines = 1,
                        softWrap = false,
                        style = TimetableDefaults.PeriodNumberTextStyle,
                    )
                    if (unit != null) {
                        Text(
                            text = timeFormatter.format(unit.startTime),
                            color = colors.periodColor,
                            maxLines = 1,
                            softWrap = false,
                            style = TimetableDefaults.PeriodTimeTextStyle,
                        )
                        Text(
                            text = timeFormatter.format(unit.endTime),
                            color = colors.periodColor,
                            maxLines = 1,
                            softWrap = false,
                            style = TimetableDefaults.PeriodTimeTextStyle,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EntryGrid(
    entries: List<TimetableEntry>,
    conflictChoices: List<ConflictChoice>,
    onEntriesClick: (EntryStack) -> Unit,
    periodCount: Int,
    units: List<ScheduleUnit>,
    periodHeight: Dp,
    colors: TimetableColors,
    modifier: Modifier = Modifier,
) {
    val cards = remember(entries, periodCount, conflictChoices) {
        buildTimetableCards(entries = entries, periodCount = periodCount, conflictChoices = conflictChoices)
    }
    // 叠放一变（例如换了置顶），每张卡就从此刻画着的样子走到新位置，见 restackFrame；底色的过渡在 EntryCell 里。
    val restack = rememberFrameTransition<TimetableEntry, CardFrame>(trigger = cards, interpolate = ::restackFrame)
    Layout(
        content = {
            cards.forEach { card ->
                // 每门课一张卡、始终是同一个节点，换层时才能从原来的位置过渡过去。
                key(card.entry) {
                    EntryCell(
                        card = card,
                        startPeriodLabel = units.labelOf(card.entry.startPeriod),
                        endPeriodLabel = units.labelOf(card.entry.lastPeriod),
                        contentAlpha = { restack.contentAlphaOf(card) },
                        colors = colors,
                        onClick = { onEntriesClick(card.stack) },
                    )
                }
            }
        },
        modifier = modifier
            .height(periodHeight * periodCount)
            .drawBehind {
                val dayWidth = size.width / DayOfWeek.entries.size
                val rowHeight = size.height / periodCount
                for (period in 0..periodCount) {
                    val y = period * rowHeight
                    drawLine(colors.gridLineColor, Offset(0f, y), Offset(size.width, y))
                }
                for (day in 0..DayOfWeek.entries.size) {
                    val x = day * dayWidth
                    drawLine(colors.gridLineColor, Offset(x, 0f), Offset(x, size.height))
                }
            },
    ) { measurables, constraints ->
        val dayWidth = constraints.maxWidth.toFloat() / DayOfWeek.entries.size
        val rowHeight = constraints.maxHeight.toFloat() / periodCount
        val gap = TimetableDefaults.EntryGap.roundToPx()
        val stackStep = TimetableDefaults.StackStep.roundToPx()
        val cascadeIndent = TimetableDefaults.CascadeIndent.roundToPx()
        val targets = layoutTimetableCards(
            cards = cards,
            dayWidthPx = dayWidth,
            rowHeightPx = rowHeight,
            gapPx = gap,
            stackStepPx = stackStep,
            cascadeIndentPx = cascadeIndent,
        )
        val frames = restack.nextFrames(
            cards.indices.associate { drawIndex ->
                val card = cards[drawIndex]
                card.entry to CardFrame(targets[drawIndex], zIndex = drawIndex.toFloat(), card.targetContentAlpha)
            },
        )
        val placeables = measurables.mapIndexed { index, measurable ->
            val rect = frames.getValue(cards[index].entry).rect
            measurable.measure(Constraints.fixed(width = rect.width, height = rect.height))
        }
        layout(constraints.maxWidth, constraints.maxHeight) {
            placeables.forEachIndexed { index, placeable ->
                val frame = frames.getValue(cards[index].entry)
                placeable.placeRelative(x = frame.rect.x, y = frame.rect.y, zIndex = frame.zIndex)
            }
        }
    }
}

/**
 * 课表上的一张卡。只露边的背卡（[TimetableCardSpec.showsContent] 为假）不能点，读屏也跳过它。
 * 它的文字照常排版，只是由 [contentAlpha] 隐去，换层时才能淡入淡出。
 */
@Composable
private fun EntryCell(
    card: TimetableCardSpec,
    startPeriodLabel: String,
    endPeriodLabel: String,
    contentAlpha: () -> Float,
    colors: TimetableColors,
    onClick: () -> Unit,
) {
    val entry = card.entry
    val timeFormatter = rememberLocalizedFormatter(PeriodTimeSkeleton)
    // 底色随叠放深度变化，与卡片移动用同一条弹簧。
    val surfaceColor by animateColorAsState(
        targetValue = colors.stackSurfaceColor(card.depthFromFront),
        animationSpec = CalmMotion.spring(),
    )
    val semantics = if (card.showsContent) {
        val dayName = localizedDayName(entry.day, DayNameStyle.Full)
        val conflictCount = card.stack.entries.size
        val slotPosition = when {
            conflictCount > 1 -> stringResource(
                Res.string.timetable_entry_conflict_position,
                dayName,
                startPeriodLabel,
                conflictCount,
            )

            endPeriodLabel != startPeriodLabel -> stringResource(
                Res.string.timetable_entry_period_range,
                dayName,
                startPeriodLabel,
                endPeriodLabel,
            )

            else -> stringResource(Res.string.timetable_entry_position, dayName, startPeriodLabel)
        }
        val scheduleSummary = stringResource(
            Res.string.timetable_entry_schedule,
            slotPosition,
            timeFormatter.format(entry.startTime),
            timeFormatter.format(entry.endTime),
        )
        Modifier.semantics(mergeDescendants = true) { stateDescription = scheduleSummary }
    } else {
        Modifier.clearAndSetSemantics {}
    }
    val textAlpha = Modifier.graphicsLayer { alpha = contentAlpha() }
    Card(
        modifier = semantics,
        cornerRadius = TimetableDefaults.EntryCornerRadius,
        insideMargin = PaddingValues(TimetableDefaults.EntryPadding),
        colors = CardDefaults.defaultColors(color = surfaceColor, contentColor = colors.entryContentColor),
        pressFeedbackType = if (card.showsContent) PressFeedbackType.Sink else PressFeedbackType.None,
        showIndication = card.showsContent,
        onClick = onClick.takeIf { card.showsContent },
    ) {
        // 标题占满剩余高度，把地点压到卡片底部；空间不足时先截断标题，保住门牌号。
        Text(
            text = entry.title,
            modifier = Modifier
                .weight(1f)
                .then(textAlpha),
            color = colors.entryContentColor,
            fontWeight = FontWeight.Medium,
            overflow = TextOverflow.Ellipsis,
            style = MiuixTheme.textStyles.footnote2,
        )
        if (entry.location != null) {
            Text(
                text = entry.location,
                modifier = textAlpha,
                color = colors.entryLocationColor,
                overflow = TextOverflow.Ellipsis,
                maxLines = TimetableDefaults.LocationMaxLines,
                style = MiuixTheme.textStyles.footnote2,
            )
        }
    }
}

private val TimetableCardSpec.targetContentAlpha: Float
    get() = if (showsContent) 1f else 0f

/** 换层途中 [card] 上文字此刻的不透明度，与 [restackFrame] 算出的一致。 */
private fun FrameTransition<TimetableEntry, CardFrame>.contentAlphaOf(card: TimetableCardSpec): Float {
    val start = startOf(card.entry) ?: return card.targetContentAlpha
    return restackAlpha(start.contentAlpha, card.targetContentAlpha, progress)
}

internal data class CardFrame(val rect: TimetableCardRect, val zIndex: Float, val contentAlpha: Float)

private const val RestackHalfway = 0.5f

/**
 * 换层走到 [progress] 时一张卡的样子：从 [start] 线性插值到 [target]，过半之前保持原来的层次。
 * 走到一半时完全重叠的叠卡正好重合，在这时换层，就不会有哪一张突然盖到别的卡上。文字的不透明度见 [restackAlpha]。
 */
internal fun restackFrame(start: CardFrame, target: CardFrame, progress: Float): CardFrame = CardFrame(
    rect = TimetableCardRect(
        x = lerp(start.rect.x, target.rect.x, progress),
        y = lerp(start.rect.y, target.rect.y, progress),
        width = lerp(start.rect.width, target.rect.width, progress),
        height = lerp(start.rect.height, target.rect.height, progress),
    ),
    zIndex = if (progress < RestackHalfway) start.zIndex else target.zIndex,
    contentAlpha = restackAlpha(start.contentAlpha, target.contentAlpha, progress),
)

/** 换层走到 [progress] 时卡上文字的不透明度：[target] 比 [start] 淡时在前半程淡出，比它浓时在后半程淡入。 */
internal fun restackAlpha(start: Float, target: Float, progress: Float): Float {
    val phase = if (target < start) progress / RestackHalfway else progress / RestackHalfway - 1f
    return lerp(start, target, phase.coerceIn(0f, 1f))
}

/**
 * 课表上点开的一格：[entries] 是这一格所在冲突里的全部课程，点中的那门排在最前；
 * [defaultFront] 是没有置顶时叠在最上层的那门，没有冲突时就是这门课本身。
 */
@Immutable
data class EntryStack(val entries: List<TimetableEntry>, val defaultFront: TimetableEntry) {
    val isConflict: Boolean
        get() = entries.size > 1
}

internal data class TimetableCardSpec(
    val entry: TimetableEntry,
    val clampedSpan: Int,
    val stack: EntryStack,
    val kind: CardLayerKind,
    val stepIndex: Int,
    val totalSteps: Int,
    val depthFromFront: Int,
    val showsContent: Boolean,
)

internal enum class CardLayerKind {
    Single,
    ExactStack,
    PartialCascade,
}

internal data class TimetableCardRect(
    val x: Int,
    val y: Int,
    val width: Int,
    val height: Int,
)

private data class VisibleEntry(
    val entry: TimetableEntry,
    val clampedSpan: Int,
    val originalIndex: Int,
) {
    val endExclusive: Int get() = entry.startPeriod + clampedSpan
}

/**
 * 将一周课程按天聚类并展开为待绘制的卡片列表，顺序即为从底到顶的绘制层级。
 * 冲突里有课程在 [conflictChoices] 中置顶时，把它放在这组课的最上层。
 */
internal fun buildTimetableCards(
    entries: List<TimetableEntry>,
    periodCount: Int,
    conflictChoices: List<ConflictChoice> = emptyList(),
    maxStackBackLayers: Int = TimetableDefaults.MaxStackBackLayers,
): List<TimetableCardSpec> {
    val visibleByDay = entries
        .mapIndexedNotNull { index, entry ->
            if (entry.startPeriod !in 1..periodCount || entry.periodSpan < 1) {
                null
            } else {
                val clampedSpan = entry.periodSpan.coerceAtMost(periodCount - entry.startPeriod + 1)
                VisibleEntry(entry = entry, clampedSpan = clampedSpan, originalIndex = index)
            }
        }
        .groupBy { it.entry.day }

    val cards = mutableListOf<TimetableCardSpec>()
    DayOfWeek.entries.forEach { day ->
        val dayEntries = visibleByDay[day].orEmpty()
        if (dayEntries.isEmpty()) return@forEach
        clusterOverlappingEntries(dayEntries).forEach { cluster ->
            cards += expandClusterCards(cluster, conflictChoices, maxStackBackLayers)
        }
    }
    return cards
}

private fun clusterOverlappingEntries(dayEntries: List<VisibleEntry>): List<List<VisibleEntry>> {
    val sorted = dayEntries.sortedWith(
        compareBy<VisibleEntry> { it.entry.startPeriod }
            .thenByDescending { it.clampedSpan }
            .thenBy { it.originalIndex },
    )
    val clusters = mutableListOf<List<VisibleEntry>>()
    var current = mutableListOf<VisibleEntry>()
    var maxEndExclusive = -1
    for (item in sorted) {
        if (current.isEmpty()) {
            current.add(item)
            maxEndExclusive = item.endExclusive
        } else if (item.entry.startPeriod < maxEndExclusive) {
            current.add(item)
            maxEndExclusive = maxOf(maxEndExclusive, item.endExclusive)
        } else {
            clusters.add(current)
            current = mutableListOf(item)
            maxEndExclusive = item.endExclusive
        }
    }
    if (current.isNotEmpty()) clusters.add(current)
    return clusters
}

private fun expandClusterCards(
    cluster: List<VisibleEntry>,
    conflictChoices: List<ConflictChoice>,
    maxStackBackLayers: Int,
): List<TimetableCardSpec> {
    if (cluster.size == 1) {
        val single = cluster.single()
        return listOf(
            TimetableCardSpec(
                entry = single.entry,
                clampedSpan = single.clampedSpan,
                stack = EntryStack(entries = listOf(single.entry), defaultFront = single.entry),
                kind = CardLayerKind.Single,
                stepIndex = 0,
                totalSteps = 0,
                depthFromFront = 0,
                showsContent = true,
            ),
        )
    }

    val first = cluster.first()
    val allSameRange = cluster.all {
        it.entry.startPeriod == first.entry.startPeriod && it.clampedSpan == first.clampedSpan
    }
    if (allSameRange) {
        return expandExactStack(cluster, conflictChoices, maxStackBackLayers)
    }
    return expandPartialCascade(cluster, conflictChoices, maxStackBackLayers)
}

/**
 * 完全重叠采用“右下在前、左上露边”：所有层共享同一缩减尺寸，从左上 (0, 0) 向右下步进，
 * 前卡之下最多露出 [maxStackBackLayers] 张，每张都留出可见的边，互不遮死。
 * 前卡是置顶的课程，没有置顶时是排在最前的那门；其余的课按原顺序越排越靠后，超出层数的不画。
 * 背后的层只露边、不显示内容，但各自对应一门课，换了置顶时每张卡才能从原来的层次过渡过去。
 */
private fun expandExactStack(
    cluster: List<VisibleEntry>,
    conflictChoices: List<ConflictChoice>,
    maxStackBackLayers: Int,
): List<TimetableCardSpec> {
    val allEntries = cluster.map(VisibleEntry::entry)
    val defaultFront = allEntries.first()
    val front = conflictChoices.frontIn(allEntries) ?: defaultFront
    // 只有前卡能点，详情从这门课列起。
    val stack = EntryStack(entries = withFirst(front, allEntries), defaultFront = defaultFront)
    val backEntries = stack.entries.drop(1).take(maxStackBackLayers)
    val clampedSpan = cluster.first().clampedSpan

    // 从最底层画起；紧挨前卡的一层，是排在前卡之后的第一门课。
    return (backEntries.reversed() + front).mapIndexed { stepIndex, entry ->
        TimetableCardSpec(
            entry = entry,
            clampedSpan = clampedSpan,
            stack = stack,
            kind = CardLayerKind.ExactStack,
            stepIndex = stepIndex,
            totalSteps = backEntries.size,
            depthFromFront = backEntries.size - stepIndex,
            showsContent = entry === front,
        )
    }
}

/**
 * 部分重叠或错位交叉按区间贪心分层：早/长的课贴左铺底，晚/短的课向右缩进叠在前方，
 * 保持每门课真实的起止节次边界，并与完全重叠保持“左上在后、右下在前”的统一景深。
 *
 * 有课程置顶时，其余课程照常分层；置顶的那门排在它们之上的一层，最后绘制，它盖住的课从左边露出。
 */
private fun expandPartialCascade(
    cluster: List<VisibleEntry>,
    conflictChoices: List<ConflictChoice>,
    maxStackBackLayers: Int,
): List<TimetableCardSpec> {
    val allEntries = cluster.map(VisibleEntry::entry)
    val defaultLayers = assignCascadeLanes(cluster, maxStackBackLayers)
    val front = conflictChoices.frontIn(allEntries)
    val layers = if (front == null) {
        defaultLayers
    } else {
        val (pinned, others) = cluster.partition { it.entry === front }
        val otherLayers = assignCascadeLanes(others, maxStackBackLayers)
        val frontLane = (otherLayers.maxOf { it.second } + 1).coerceAtMost(maxStackBackLayers)
        otherLayers + (pinned.single() to frontLane)
    }
    val maxLane = layers.maxOf { it.second }
    val defaultFront = defaultLayers.last().first.entry

    return layers.map { (item, lane) ->
        TimetableCardSpec(
            entry = item.entry,
            clampedSpan = item.clampedSpan,
            // 点哪张卡就把哪门课放在详情首位，同时保留同冲突组的其余课程。
            stack = EntryStack(entries = withFirst(item.entry, allEntries), defaultFront = defaultFront),
            kind = CardLayerKind.PartialCascade,
            stepIndex = lane,
            totalSteps = maxLane,
            depthFromFront = maxLane - lane,
            showsContent = true,
        )
    }
}

/** 按起始节次贪心地为 [items] 分配缩进层次（不超过 [maxStackBackLayers]），按绘制顺序返回：层次低的先画，同层按起始节次。 */
private fun assignCascadeLanes(
    items: List<VisibleEntry>,
    maxStackBackLayers: Int,
): List<Pair<VisibleEntry, Int>> {
    val laneEnds = mutableListOf<Int>()
    return items
        .map { item ->
            val lane = laneEnds.indexOfFirst { it <= item.entry.startPeriod }
            val resolvedLane = if (lane >= 0) {
                laneEnds[lane] = item.endExclusive
                lane
            } else {
                laneEnds.add(item.endExclusive)
                laneEnds.lastIndex
            }
            item to resolvedLane.coerceAtMost(maxStackBackLayers)
        }
        .sortedWith(compareBy<Pair<VisibleEntry, Int>> { it.second }.thenBy { it.first.entry.startPeriod })
}

private fun withFirst(first: TimetableEntry, entries: List<TimetableEntry>): List<TimetableEntry> =
    listOf(first) + entries.filter { it !== first }

internal fun layoutTimetableCards(
    cards: List<TimetableCardSpec>,
    dayWidthPx: Float,
    rowHeightPx: Float,
    gapPx: Int,
    stackStepPx: Int,
    cascadeIndentPx: Int,
): List<TimetableCardRect> {
    val baseWidth = (dayWidthPx.roundToInt() - gapPx).coerceAtLeast(0)
    val maxCascadeInset = (baseWidth * TimetableDefaults.MaxCascadeInsetFraction).roundToInt()

    return cards.map { card ->
        val baseX = (card.entry.day.ordinal * dayWidthPx).roundToInt() + gapPx / 2
        val baseY = ((card.entry.startPeriod - 1) * rowHeightPx).roundToInt() + gapPx / 2
        val baseHeight = ((rowHeightPx * card.clampedSpan).roundToInt() - gapPx).coerceAtLeast(0)

        when (card.kind) {
            CardLayerKind.Single -> TimetableCardRect(
                x = baseX,
                y = baseY,
                width = baseWidth,
                height = baseHeight,
            )

            CardLayerKind.ExactStack -> {
                val totalOffset = (card.totalSteps * stackStepPx).coerceAtMost(maxCascadeInset)
                val step = if (card.totalSteps > 0) totalOffset / card.totalSteps else 0
                val offset = step * card.stepIndex
                val cardWidth = (baseWidth - totalOffset).coerceAtLeast(0)
                val cardHeight = (baseHeight - totalOffset).coerceAtLeast(0)
                TimetableCardRect(
                    x = baseX + offset,
                    y = baseY + offset,
                    width = cardWidth,
                    height = cardHeight,
                )
            }

            CardLayerKind.PartialCascade -> {
                val rawStep = if (card.totalSteps > 0) {
                    minOf(cascadeIndentPx, maxCascadeInset / card.totalSteps)
                } else {
                    0
                }
                val indent = rawStep * card.stepIndex
                TimetableCardRect(
                    x = baseX + indent,
                    y = baseY,
                    width = (baseWidth - indent).coerceAtLeast(0),
                    height = baseHeight,
                )
            }
        }
    }
}

private fun TimetableColors.stackSurfaceColor(depthFromFront: Int): Color = when (depthFromFront) {
    0 -> entryColor
    1 -> entryStackColor
    else -> entryDeepStackColor
}

private val PeriodNumberFontSize = 12.sp
private val PeriodNumberLineHeight = 14.sp
private val PeriodTimeFontSize = 10.sp
private val PeriodTimeLineHeight = 12.sp
private const val TabularNumsFeature = "tnum"

object TimetableDefaults {
    val PeriodHeight = 64.dp
    val PeriodLabelWidth = 32.dp
    val EntryGap = 2.dp
    val EntryCornerRadius = 6.dp
    val EntryPadding = 4.dp
    val StackStep = 4.dp
    val CascadeIndent = 5.dp

    internal val PeriodNumberTextStyle = ComposeTextStyle(
        fontSize = PeriodNumberFontSize,
        lineHeight = PeriodNumberLineHeight,
        fontWeight = FontWeight.SemiBold,
        fontFeatureSettings = TabularNumsFeature,
    )

    internal val PeriodTimeTextStyle = ComposeTextStyle(
        fontSize = PeriodTimeFontSize,
        lineHeight = PeriodTimeLineHeight,
        fontFeatureSettings = TabularNumsFeature,
    )

    /** 冲突叠卡在前卡之下最多露出的张数，避免前卡在窄列被过度挤压。 */
    const val MaxStackBackLayers = 2

    /** 叠层缩进上限占单列宽度的比例，确保极窄屏幕下前卡仍保留足够可读宽度。 */
    internal const val MaxCascadeInsetFraction = 0.25f

    /** 两行足以放下“楼名_门牌号”而不截掉门牌号。 */
    const val LocationMaxLines = 2

    /**
     * Miuix 没有与 tertiaryContainer 配对的次要文字 token，这里沿用浅色主题下
     * onSurfaceVariantSummary 相对正文的 60% 不透明度。
     */
    private const val LocationAlpha = 0.6f
    private const val LightSurfaceLuminanceThreshold = 0.5f
    private const val LightMiddleStackTintFraction = 0.13f
    private const val LightDeepStackTintFraction = 0.26f
    private const val DarkMiddleStackShadeFraction = 0.22f
    private const val DarkDeepStackShadeFraction = 0.40f

    @Composable
    fun timetableColors(
        dayColor: Color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        highlightedDayColor: Color = MiuixTheme.colorScheme.primary,
        periodNumberColor: Color = MiuixTheme.colorScheme.onSurfaceContainer,
        periodColor: Color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        entryColor: Color = MiuixTheme.colorScheme.tertiaryContainer,
        entryContentColor: Color = MiuixTheme.colorScheme.onTertiaryContainer,
        entryLocationColor: Color = entryContentColor.copy(alpha = LocationAlpha),
        entryStackColor: Color = defaultStackLayerColor(
            entryColor = entryColor,
            entryContentColor = entryContentColor,
            isDeep = false,
        ),
        entryDeepStackColor: Color = defaultStackLayerColor(
            entryColor = entryColor,
            entryContentColor = entryContentColor,
            isDeep = true,
        ),
        gridLineColor: Color = MiuixTheme.colorScheme.dividerLine,
    ): TimetableColors = remember(
        dayColor,
        highlightedDayColor,
        periodNumberColor,
        periodColor,
        entryColor,
        entryContentColor,
        entryLocationColor,
        entryStackColor,
        entryDeepStackColor,
        gridLineColor,
    ) {
        TimetableColors(
            dayColor = dayColor,
            highlightedDayColor = highlightedDayColor,
            periodNumberColor = periodNumberColor,
            periodColor = periodColor,
            entryColor = entryColor,
            entryContentColor = entryContentColor,
            entryLocationColor = entryLocationColor,
            entryStackColor = entryStackColor,
            entryDeepStackColor = entryDeepStackColor,
            gridLineColor = gridLineColor,
        )
    }

    private fun defaultStackLayerColor(
        entryColor: Color,
        entryContentColor: Color,
        isDeep: Boolean,
    ): Color = if (entryColor.luminance() >= LightSurfaceLuminanceThreshold) {
        val fraction = if (isDeep) LightDeepStackTintFraction else LightMiddleStackTintFraction
        lerp(entryColor, entryContentColor, fraction)
    } else {
        val fraction = if (isDeep) DarkDeepStackShadeFraction else DarkMiddleStackShadeFraction
        lerp(entryColor, Color.Black, fraction)
    }
}

@Immutable
data class TimetableColors(
    val dayColor: Color,
    val highlightedDayColor: Color,
    val periodNumberColor: Color,
    val periodColor: Color,
    val entryColor: Color,
    val entryContentColor: Color,
    val entryLocationColor: Color,
    val entryStackColor: Color,
    val entryDeepStackColor: Color,
    val gridLineColor: Color,
)
