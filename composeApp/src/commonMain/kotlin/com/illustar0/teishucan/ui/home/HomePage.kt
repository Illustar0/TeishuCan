package com.illustar0.teishucan.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.illustar0.teishucan.domain.AgendaDay
import com.illustar0.teishucan.domain.AgendaLesson
import com.illustar0.teishucan.domain.ClassAgenda
import com.illustar0.teishucan.domain.LessonProgress
import com.illustar0.teishucan.domain.PeriodMark
import com.illustar0.teishucan.domain.StudentProfile
import com.illustar0.teishucan.domain.ThemeSettings
import com.illustar0.teishucan.domain.TimetableEntry
import com.illustar0.teishucan.platform.PlatformCapabilities
import com.illustar0.teishucan.resources.Res
import com.illustar0.teishucan.resources.destination_home
import com.illustar0.teishucan.resources.home_agenda_remaining_today
import com.illustar0.teishucan.resources.home_agenda_tomorrow_total
import com.illustar0.teishucan.resources.home_campus_card_balance
import com.illustar0.teishucan.resources.home_electricity_empty
import com.illustar0.teishucan.resources.home_kilowatt_hour_unit
import com.illustar0.teishucan.resources.home_learn_summary
import com.illustar0.teishucan.resources.home_learn_title
import com.illustar0.teishucan.resources.home_learn_url
import com.illustar0.teishucan.resources.home_login_summary
import com.illustar0.teishucan.resources.home_login_title
import com.illustar0.teishucan.resources.home_next_class
import com.illustar0.teishucan.resources.home_next_class_none
import com.illustar0.teishucan.resources.home_next_class_time
import com.illustar0.teishucan.resources.home_next_class_tomorrow
import com.illustar0.teishucan.resources.home_not_fetched
import com.illustar0.teishucan.resources.home_open_campus_card_recharge
import com.illustar0.teishucan.resources.home_open_electricity_settings
import com.illustar0.teishucan.resources.home_profile_faculty
import com.illustar0.teishucan.resources.home_profile_identity
import com.illustar0.teishucan.resources.home_profile_name
import com.illustar0.teishucan.resources.home_remaining_electricity
import com.illustar0.teishucan.resources.home_support_summary
import com.illustar0.teishucan.resources.home_support_title
import com.illustar0.teishucan.resources.home_support_url
import com.illustar0.teishucan.resources.ic_lucide_calendar_days
import com.illustar0.teishucan.ui.component.PageTopAppBar
import com.illustar0.teishucan.ui.component.PeriodStrip
import com.illustar0.teishucan.ui.component.PeriodStripDefaults
import com.illustar0.teishucan.ui.component.RefreshContainer
import com.illustar0.teishucan.ui.component.TopBarRefreshButton
import com.illustar0.teishucan.ui.component.formatKilowattHours
import com.illustar0.teishucan.ui.component.formatYuan
import com.illustar0.teishucan.ui.component.rememberClassTimeFormatter
import com.illustar0.teishucan.ui.theme.CardSpacing
import com.illustar0.teishucan.ui.theme.TeishuCanTheme
import com.illustar0.teishucan.ui.theme.blurSource
import com.illustar0.teishucan.ui.theme.rememberBlurBackdrop
import com.illustar0.zzu.Decimal
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Community
import top.yukonga.miuix.kmp.icon.symbol.Contacts
import top.yukonga.miuix.kmp.icon.symbol.ContactsBook
import top.yukonga.miuix.kmp.icon.symbol.ContactsCircle
import top.yukonga.miuix.kmp.icon.symbol.Favorites
import top.yukonga.miuix.kmp.icon.symbol.Info
import top.yukonga.miuix.kmp.icon.symbol.Next
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.symbol.SymbolWeights
import top.yukonga.miuix.kmp.symbol.VariableSymbol
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.PressFeedbackType
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.utils.scrollEndHaptic

private const val LeadCardTintAlpha = 0.16f
private const val LeadIconAlpha = 0.8f
private const val LeadDescriptionAlpha = 0.8f
private val LeadIconSize = 170.dp
private val LeadIconEndOverhang = 50.dp
private val LeadIconBottomOverhang = 38.dp
private val LeadIconTextGap = 8.dp

/** Miuix 符号图标在 24 dp 画布左右各留 3 dp 空白，图形不会画进这一段。 */
private const val MiuixSymbolGlyphInset = 3f / 24f

/** lucide calendar-days 的方框连同描边在 24 dp 画布左右各留 2 dp 空白。 */
private const val CalendarDaysGlyphInset = 2f / 24f

/**
 * 让文字和节次条避开图标图形留在卡片内的部分，再留出 [LeadIconTextGap]。
 * [glyphInset] 是图形左边离画布左边的距离占画布宽度的比例。
 */
private fun leadIconClearance(glyphInset: Float): Dp =
    LeadIconSize - LeadIconEndOverhang - LeadIconSize * glyphInset + LeadIconTextGap

/** 足够高，让图标上沿留在卡片内。 */
private val LeadCardMinHeight = LeadIconSize - LeadIconBottomOverhang

private const val UpcomingClassAlpha = 0.42f
private const val FinishedClassAlpha = 0.32f

private val NextClassPlaceGap = 36.dp

private const val StatColumnCount = 2
private val StatArrowSize = DpSize(width = 10.dp, height = 16.dp)

/** Next 符号的箭头只占符号框的一部分；与 ArrowPreference 一样，占位保持 [StatArrowSize]，按这个更大的框绘制。 */
private val StatArrowSymbolSize = DpSize(width = 12.dp, height = 32.dp)

data class HomeState(
    val agenda: ClassAgenda,
    val campusCardBalanceYuan: Decimal? = null,
    val electricityKilowattHours: Double? = null,
    val hasMeters: Boolean = false,
    val profile: StudentProfile? = null,
)

private data class HomeStat(
    val title: String,
    val value: AnnotatedString,
    val actionLabel: String,
    val isPlaceholder: Boolean = false,
    val onClick: () -> Unit,
    val hasArrow: Boolean = true,
    val isHeldDown: Boolean = false,
)

private class HomeStatActions(
    val onOpenElectricitySettings: () -> Unit,
    val onOpenRecharge: () -> Unit,
)

@Composable
fun HomePage(
    state: HomeState,
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    isRechargeVisible: Boolean,
    onOpenRecharge: () -> Unit,
    onOpenElectricitySettings: () -> Unit,
    bottomPadding: Dp,
    rechargeSheet: @Composable () -> Unit = {},
) {
    val statActions = HomeStatActions(
        onOpenElectricitySettings = onOpenElectricitySettings,
        onOpenRecharge = onOpenRecharge,
    )

    HomeScaffold(
        bottomPadding = bottomPadding,
        isRefreshing = isRefreshing,
        onRefresh = onRefresh,
        overlay = rechargeSheet,
    ) {
        item(key = "next_class") {
            NextClassCard(agenda = state.agenda)
        }
        item(key = "stats") {
            StatGrid(stats = homeStats(state, statActions, isRechargeVisible))
        }
        item(key = "profile") {
            ProfileCard(profile = state.profile)
        }
        item(key = "links") {
            LinksCard()
        }
    }
}

@Composable
fun SignedOutHomePage(onLoginClick: () -> Unit, bottomPadding: Dp) {
    HomeScaffold(bottomPadding = bottomPadding, onRefresh = null) {
        item(key = "login") {
            LoginPromptCard(onClick = onLoginClick)
        }
        item(key = "links") {
            LinksCard()
        }
    }
}

@Composable
private fun HomeScaffold(
    bottomPadding: Dp,
    onRefresh: (() -> Unit)?,
    isRefreshing: Boolean = false,
    overlay: @Composable () -> Unit = {},
    content: LazyListScope.() -> Unit,
) {
    val scrollBehavior = MiuixScrollBehavior()
    val backdrop = rememberBlurBackdrop()

    Scaffold(
        topBar = {
            PageTopAppBar(
                title = stringResource(Res.string.destination_home),
                backdrop = backdrop,
                scrollBehavior = scrollBehavior,
                navigationIcon = {
                    if (onRefresh != null && !PlatformCapabilities.isPullToRefreshSupported) {
                        TopBarRefreshButton(isRefreshing = isRefreshing, onRefresh = onRefresh)
                    }
                },
            )
        },
    ) { innerPadding ->
        val contentPadding = PaddingValues(
            top = innerPadding.calculateTopPadding(),
            bottom = bottomPadding + CardSpacing,
        )
        val list = @Composable {
            LazyColumn(
                modifier = Modifier
                    .fillMaxHeight()
                    .scrollEndHaptic()
                    .overScrollVertical(onOffsetChanged = { scrollBehavior.state.overscrollOffset = it })
                    .nestedScroll(scrollBehavior.nestedScrollConnection),
                contentPadding = contentPadding,
                overscrollEffect = null,
                content = content,
            )
        }
        Box(modifier = Modifier.fillMaxSize().blurSource(backdrop)) {
            if (onRefresh == null) {
                list()
            } else {
                RefreshContainer(
                    isRefreshing = isRefreshing,
                    onRefresh = onRefresh,
                    scrollBehavior = scrollBehavior,
                    contentPadding = contentPadding,
                    content = list,
                )
            }
        }
        overlay()
    }
}

@Composable
private fun LeadCard(
    icon: Painter,
    iconGlyphInset: Float,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = CardSpacing, end = CardSpacing, top = CardSpacing)
            .semantics(mergeDescendants = true) {},
        colors = CardDefaults.defaultColors(
            color = MiuixTheme.colorScheme.primary.copy(alpha = LeadCardTintAlpha),
        ),
        pressFeedbackType = if (onClick == null) PressFeedbackType.None else PressFeedbackType.Sink,
        showIndication = onClick != null,
        onClick = onClick,
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .offset(x = LeadIconEndOverhang, y = LeadIconBottomOverhang),
                contentAlignment = Alignment.BottomEnd,
            ) {
                Icon(
                    painter = icon,
                    contentDescription = null,
                    modifier = Modifier.size(LeadIconSize),
                    tint = MiuixTheme.colorScheme.primary.copy(alpha = LeadIconAlpha),
                )
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = LeadCardMinHeight)
                    .padding(start = 16.dp, end = leadIconClearance(iconGlyphInset), top = 16.dp, bottom = 16.dp),
                content = content,
            )
        }
    }
}

@Composable
private fun LoginPromptCard(onClick: () -> Unit) {
    LeadCard(
        icon = rememberSymbolPainter(MiuixIcons.Symbol.ContactsCircle),
        iconGlyphInset = MiuixSymbolGlyphInset,
        onClick = onClick,
    ) {
        LeadTitle(stringResource(Res.string.home_login_title))
        Spacer(modifier = Modifier.height(2.dp))
        LeadDescription(
            text = stringResource(Res.string.home_login_summary),
            maxLines = Int.MAX_VALUE,
        )
    }
}

@Composable
private fun NextClassCard(agenda: ClassAgenda) {
    LeadCard(icon = painterResource(Res.drawable.ic_lucide_calendar_days), iconGlyphInset = CalendarDaysGlyphInset) {
        when (agenda) {
            is ClassAgenda.NotFetched -> NoNextClass(stringResource(Res.string.home_not_fetched))
            is ClassAgenda.Known -> {
                val day = agenda.nextDay
                val lesson = day?.next
                if (day == null || lesson == null) {
                    NoNextClass(stringResource(Res.string.home_next_class_none))
                } else {
                    val entry = lesson.entry
                    LeadTitle(nextClassTitle(entry.title, isTomorrow = day == agenda.tomorrow))
                    Spacer(modifier = Modifier.height(2.dp))
                    LeadDescription(
                        stringResource(
                            Res.string.home_next_class_time,
                            rememberClassTimeFormatter().format(entry.startTime),
                        ),
                    )
                    Spacer(modifier = Modifier.height(NextClassPlaceGap))
                    LeadDescription(entry.location.orEmpty())
                    val isTomorrow = day == agenda.tomorrow
                    val progressSummary = if (isTomorrow) {
                        stringResource(Res.string.home_agenda_tomorrow_total, day.lessons.size)
                    } else {
                        stringResource(Res.string.home_agenda_remaining_today, day.unfinished.size)
                    }
                    DayPeriodStrip(
                        day = day,
                        target = lesson,
                        modifier = Modifier
                            .padding(top = 10.dp)
                            .semantics { stateDescription = progressSummary },
                    )
                }
            }
        }
    }
}

@Composable
private fun NoNextClass(description: String) {
    Column {
        LeadTitle(stringResource(Res.string.home_next_class))
        Spacer(modifier = Modifier.height(2.dp))
        LeadDescription(description)
    }
}

/** 明天的课在课程名前用主色标出，以免误以为是今天的课。 */
@Composable
private fun nextClassTitle(name: String, isTomorrow: Boolean): AnnotatedString {
    if (!isTomorrow) return AnnotatedString(name)
    val tomorrow = stringResource(Res.string.home_next_class_tomorrow)
    val tomorrowStyle = SpanStyle(color = MiuixTheme.colorScheme.primary)
    return buildAnnotatedString {
        withStyle(tomorrowStyle) { append(tomorrow) }
        append(" $name")
    }
}

@Composable
private fun LeadTitle(text: String) {
    LeadTitle(AnnotatedString(text))
}

@Composable
private fun LeadTitle(text: AnnotatedString) {
    Text(
        text = text,
        style = MiuixTheme.textStyles.title3,
        fontWeight = FontWeight.SemiBold,
        color = MiuixTheme.colorScheme.onSurface,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
private fun LeadDescription(
    text: String,
    maxLines: Int = 1,
) {
    Text(
        text = text,
        style = MiuixTheme.textStyles.body2,
        fontWeight = FontWeight.Medium,
        color = MiuixTheme.colorScheme.onSurface.copy(alpha = LeadDescriptionAlpha),
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
private fun DayPeriodStrip(
    day: AgendaDay,
    target: AgendaLesson,
    modifier: Modifier = Modifier,
) {
    val colors = MiuixTheme.colorScheme
    val emptyColor = PeriodStripDefaults.emptyColor()
    val finishedColor = colors.onSurface.copy(alpha = FinishedClassAlpha)
    val upcomingColor = colors.primary.copy(alpha = UpcomingClassAlpha)
    PeriodStrip(
        groups = day.dayParts,
        periodColor = { period ->
            when (day.markOf(period, target)) {
                PeriodMark.Free -> emptyColor
                PeriodMark.Finished -> finishedColor
                PeriodMark.Focus -> colors.primary
                PeriodMark.Later -> upcomingColor
            }
        },
        modifier = modifier,
    )
}

@Composable
private fun homeStats(
    state: HomeState,
    actions: HomeStatActions,
    isRechargeVisible: Boolean,
): List<HomeStat> {
    val notFetched = AnnotatedString(stringResource(Res.string.home_not_fetched))
    val addMeterPrompt = AnnotatedString(stringResource(Res.string.home_electricity_empty))
    val balance = state.campusCardBalanceYuan?.let { AnnotatedString(formatYuan(it)) }
    val electricity = state.electricityKilowattHours?.let {
        valueWithUnit(formatKilowattHours(it), stringResource(Res.string.home_kilowatt_hour_unit))
    }
    return listOf(
        HomeStat(
            title = stringResource(Res.string.home_campus_card_balance),
            value = balance ?: notFetched,
            actionLabel = stringResource(Res.string.home_open_campus_card_recharge),
            isPlaceholder = balance == null,
            onClick = actions.onOpenRecharge,
            hasArrow = false,
            isHeldDown = isRechargeVisible,
        ),
        HomeStat(
            title = stringResource(Res.string.home_remaining_electricity),
            value = electricity ?: if (state.hasMeters) notFetched else addMeterPrompt,
            actionLabel = stringResource(Res.string.home_open_electricity_settings),
            isPlaceholder = electricity == null,
            onClick = actions.onOpenElectricitySettings,
        ),
    )
}

/** 单位字号小于数字，让较长的数值也放得下半宽卡片。 */
@Composable
private fun valueWithUnit(value: String, unit: String): AnnotatedString {
    val unitStyle = SpanStyle(
        fontSize = MiuixTheme.textStyles.body2.fontSize,
        fontWeight = FontWeight.Medium,
        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
    )
    return buildAnnotatedString {
        append(value)
        withStyle(unitStyle) { append(" $unit") }
    }
}

@Composable
private fun StatGrid(stats: List<HomeStat>) {
    Column(
        modifier = Modifier.padding(start = CardSpacing, end = CardSpacing, top = CardSpacing),
        verticalArrangement = Arrangement.spacedBy(CardSpacing),
    ) {
        stats.chunked(StatColumnCount).forEach { rowStats ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(CardSpacing),
            ) {
                rowStats.forEach { stat ->
                    StatCard(
                        stat = stat,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                    )
                }
            }
        }
    }
}

@Composable
private fun StatCard(
    stat: HomeStat,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier.semantics(mergeDescendants = true) {
            role = Role.Button
            onClick(label = stat.actionLabel, action = null)
        },
        insideMargin = PaddingValues(16.dp),
        pressFeedbackType = PressFeedbackType.Sink,
        showIndication = true,
        holdDownState = stat.isHeldDown,
        onClick = stat.onClick,
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stat.title,
                    modifier = Modifier.weight(1f),
                    style = MiuixTheme.textStyles.body2,
                    fontWeight = FontWeight.Medium,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (stat.hasArrow) {
                    Icon(
                        painter = rememberSymbolPainter(MiuixIcons.Symbol.Next, weight = SymbolWeights.Light),
                        contentDescription = null,
                        modifier = Modifier
                            .padding(start = 4.dp)
                            .size(StatArrowSize)
                            .wrapContentSize(unbounded = true)
                            .size(StatArrowSymbolSize),
                        tint = MiuixTheme.colorScheme.onSurfaceVariantActions,
                    )
                }
            }
            if (stat.isPlaceholder) {
                Text(
                    text = stat.value,
                    modifier = Modifier.padding(top = 4.dp),
                    style = MiuixTheme.textStyles.body2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            } else {
                Text(
                    text = stat.value,
                    style = MiuixTheme.textStyles.title2,
                    fontWeight = FontWeight.SemiBold,
                    color = MiuixTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun ProfileCard(profile: StudentProfile?) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = CardSpacing, end = CardSpacing, top = CardSpacing),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            ProfileRow(
                icon = MiuixIcons.Symbol.Contacts,
                title = stringResource(Res.string.home_profile_name),
                content = profile?.name,
            )
            ProfileRow(
                icon = MiuixIcons.Symbol.Community,
                title = stringResource(Res.string.home_profile_faculty),
                content = profile?.faculty,
            )
            ProfileRow(
                icon = MiuixIcons.Symbol.ContactsBook,
                title = stringResource(Res.string.home_profile_identity),
                content = profile?.identityType,
                bottomPadding = 0.dp,
            )
        }
    }
}

@Composable
private fun ProfileRow(
    icon: VariableSymbol,
    title: String,
    content: String?,
    bottomPadding: Dp = 24.dp,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = bottomPadding)
            .semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = rememberSymbolPainter(icon),
            contentDescription = null,
            modifier = Modifier
                .padding(end = 12.dp)
                .size(24.dp),
            tint = MiuixTheme.colorScheme.onSurface,
        )
        Column {
            Text(
                text = title,
                fontSize = MiuixTheme.textStyles.headline1.fontSize,
                fontWeight = FontWeight.Medium,
                color = MiuixTheme.colorScheme.onSurface,
            )
            Text(
                text = content ?: stringResource(Res.string.home_not_fetched),
                modifier = Modifier.padding(top = 2.dp),
                fontSize = MiuixTheme.textStyles.body2.fontSize,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
        }
    }
}

@Composable
private fun LinksCard() {
    val uriHandler = LocalUriHandler.current
    val supportUrl = stringResource(Res.string.home_support_url)
    val learnUrl = stringResource(Res.string.home_learn_url)

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = CardSpacing, end = CardSpacing, top = CardSpacing),
    ) {
        LinkRow(
            icon = MiuixIcons.Symbol.Favorites,
            title = stringResource(Res.string.home_support_title),
            summary = stringResource(Res.string.home_support_summary),
            onClick = { uriHandler.openUri(supportUrl) },
        )
        LinkRow(
            icon = MiuixIcons.Symbol.Info,
            title = stringResource(Res.string.home_learn_title),
            summary = stringResource(Res.string.home_learn_summary),
            onClick = { uriHandler.openUri(learnUrl) },
        )
    }
}

@Composable
private fun LinkRow(
    icon: VariableSymbol,
    title: String,
    summary: String,
    onClick: () -> Unit,
) {
    ArrowPreference(
        title = title,
        summary = summary,
        startAction = {
            Icon(
                painter = rememberSymbolPainter(icon),
                contentDescription = null,
                modifier = Modifier.padding(end = 6.dp),
                tint = MiuixTheme.colorScheme.onBackground,
            )
        },
        onClick = onClick,
    )
}

@Preview(showBackground = true)
@Composable
private fun HomePagePreview() {
    val today = LocalDate(2026, 9, 7)
    val tomorrow = LocalDate(2026, 9, 8)
    val lessons = listOf(
        AgendaLesson(
            entry = TimetableEntry(
                classId = 1,
                day = DayOfWeek.MONDAY,
                date = today,
                startPeriod = 1,
                startTime = LocalTime(8, 0),
                endTime = LocalTime(9, 40),
                title = "Morning Course",
                teacher = "",
                periodSpan = 2,
            ),
            progress = LessonProgress.Finished,
        ),
        AgendaLesson(
            entry = TimetableEntry(
                classId = 2,
                day = DayOfWeek.MONDAY,
                date = today,
                startPeriod = 5,
                startTime = LocalTime(14, 30),
                endTime = LocalTime(16, 10),
                title = "Sample Course",
                teacher = "",
                location = "Sample Room",
                periodSpan = 2,
            ),
            progress = LessonProgress.Upcoming,
        ),
        AgendaLesson(
            entry = TimetableEntry(
                classId = 3,
                day = DayOfWeek.MONDAY,
                date = today,
                startPeriod = 8,
                startTime = LocalTime(16, 55),
                endTime = LocalTime(17, 40),
                title = "Late Course",
                teacher = "",
                periodSpan = 1,
            ),
            progress = LessonProgress.Upcoming,
        ),
    )
    TeishuCanTheme(settings = ThemeSettings(isBlurEnabled = false), isDark = false) {
        HomePage(
            state = HomeState(
                agenda = ClassAgenda.Known(
                    today = AgendaDay(date = today, lessons = lessons, units = emptyList()),
                    tomorrow = AgendaDay(date = tomorrow, lessons = emptyList(), units = emptyList()),
                    weekNumber = 1,
                ),
                campusCardBalanceYuan = Decimal.parse("56.78"),
                electricityKilowattHours = 165.95,
                profile = StudentProfile(
                    name = "Sample Name",
                    faculty = "Sample Faculty",
                    identityType = "Sample Type",
                ),
            ),
            isRefreshing = false,
            onRefresh = {},
            isRechargeVisible = false,
            onOpenRecharge = {},
            onOpenElectricitySettings = {},
            bottomPadding = 0.dp,
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun SignedOutHomePagePreview() {
    TeishuCanTheme(settings = ThemeSettings(isBlurEnabled = false), isDark = false) {
        SignedOutHomePage(onLoginClick = {}, bottomPadding = 0.dp)
    }
}
