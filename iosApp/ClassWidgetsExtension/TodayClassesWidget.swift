import SwiftUI
import WidgetKit

/// “今日课程”小组件：支持小号（2×2）、中号（4×2）和大号（4×4）三种尺寸。
/// - 小号：顶部放日期与剩余节数，下面紧凑列出今天还没上完的课。
/// - 中号：左栏展示星期、日期、周次与剩余节数，右栏按时间列出今天还没上完的课。
/// - 大号：顶部展示日期、周次、剩余节数与全天节次条，下面列出今天全天的课（已下课的变淡保留），底部附上明天第一节课。
/// 今天的课全部结束后，三种尺寸都会切到明天的课表。
struct TodayClassesWidget: Widget {
    static let kind = "TodayClassesWidget"

    var body: some WidgetConfiguration {
        StaticConfiguration(kind: Self.kind, provider: ClassWidgetTimelineProvider()) { entry in
            TodayClassesWidgetView(entry: entry)
        }
        .configurationDisplayName(Text("widget_today_classes"))
        .description(Text("widget_today_classes_description"))
        .supportedFamilies([.systemSmall, .systemMedium, .systemLarge])
    }
}

private struct TodayClassesWidgetView: View {
    let entry: ClassWidgetEntry
    @Environment(\.widgetFamily) private var family

    var body: some View {
        HomeWidgetFrame(entry: entry) { colors, l10n in
            switch entry.state {
            case .signedOut:
                SignedOutWidgetView(colors: colors, l10n: l10n)
            case .notFetched(let date):
                notFetchedContent(date: date, colors: colors, l10n: l10n)
            case .known(let agenda):
                knownContent(schedule: agenda.todaySchedule, colors: colors, l10n: l10n)
            }
        }
    }

    @ViewBuilder
    private func notFetchedContent(
        date: Date,
        colors: ResolvedWidgetColors,
        l10n: WidgetLocalization
    ) -> some View {
        let notice = CenteredNoticeView(
            message: l10n.string("widget_not_fetched"),
            detail: nil,
            colors: colors
        )
        switch family {
        case .systemSmall:
            VStack(alignment: .leading, spacing: 0) {
                TodaySmallHeader(
                    leading: "\(l10n.shortWeekday(date)) \(l10n.monthDay(date))",
                    isLeadingAccented: false,
                    trailing: nil,
                    isTrailingAccented: false,
                    colors: colors
                )
                notice
            }
        case .systemLarge:
            VStack(alignment: .leading, spacing: 0) {
                TodayLargeHeader(
                    date: date,
                    weekNumber: nil,
                    trailing: nil,
                    isTrailingAccented: false,
                    colors: colors,
                    l10n: l10n
                )
                Rectangle()
                    .fill(colors.divider)
                    .frame(height: 0.5)
                    .padding(.top, 10)
                notice
            }
        default:
            TodayCardLayout(date: date, weekNumber: nil, colors: colors, l10n: l10n, summary: { EmptyView() }) {
                notice
            }
        }
    }

    @ViewBuilder
    private func knownContent(
        schedule: TodaySchedule,
        colors: ResolvedWidgetColors,
        l10n: WidgetLocalization
    ) -> some View {
        switch family {
        case .systemSmall:
            TodaySmallContent(schedule: schedule, colors: colors, l10n: l10n)
        case .systemLarge:
            TodayLargeContent(schedule: schedule, colors: colors, l10n: l10n)
        default:
            TodayMediumContent(schedule: schedule, colors: colors, l10n: l10n)
        }
    }
}

private func emptyDayNotice(for today: EvaluatedDay, l10n: WidgetLocalization) -> (message: String, detail: String) {
    let messageKey = today.hasFinishedAllLessons ? "widget_no_classes_tomorrow" : "widget_no_classes_two_days"
    return (l10n.string(messageKey), l10n.string("widget_enjoy_life"))
}

// MARK: - 小号（2×2）：顶栏日期 + 紧凑列表

private struct TodaySmallContent: View {
    let schedule: TodaySchedule
    let colors: ResolvedWidgetColors
    let l10n: WidgetLocalization

    var body: some View {
        switch schedule {
        case .remainingToday(let today, _):
            VStack(alignment: .leading, spacing: 0) {
                TodaySmallHeader(
                    leading: "\(l10n.shortWeekday(today.date)) \(l10n.monthDay(today.date))",
                    isLeadingAccented: false,
                    trailing: l10n.classesLeft(today.unfinished.count),
                    isTrailingAccented: true,
                    colors: colors
                )
                .padding(.bottom, 8)

                CompactLessonList(lessons: today.unfinished, colors: colors, l10n: l10n)
            }
        case .switchedToTomorrow(_, let tomorrow):
            VStack(alignment: .leading, spacing: 0) {
                TodaySmallHeader(
                    leading: l10n.formatted("widget_tomorrow_weekday", l10n.shortWeekday(tomorrow.date)),
                    isLeadingAccented: true,
                    trailing: l10n.classesCount(tomorrow.unfinished.count),
                    isTrailingAccented: false,
                    colors: colors
                )
                .padding(.bottom, 8)

                CompactLessonList(lessons: tomorrow.unfinished, colors: colors, l10n: l10n)
            }
        case .allClear(let today):
            let notice = emptyDayNotice(for: today, l10n: l10n)
            let summaryKey = today.hasFinishedAllLessons ? "widget_today_done_single_line" : "widget_no_classes"
            VStack(alignment: .leading, spacing: 0) {
                TodaySmallHeader(
                    leading: "\(l10n.shortWeekday(today.date)) \(l10n.monthDay(today.date))",
                    isLeadingAccented: false,
                    trailing: l10n.string(summaryKey),
                    isTrailingAccented: false,
                    colors: colors
                )
                CenteredNoticeView(message: notice.message, detail: notice.detail, colors: colors)
            }
        }
    }
}

private struct TodaySmallHeader: View {
    let leading: String
    let isLeadingAccented: Bool
    let trailing: String?
    let isTrailingAccented: Bool
    let colors: ResolvedWidgetColors

    var body: some View {
        HStack(alignment: .firstTextBaseline, spacing: 6) {
            leadingLabel
                .font(.system(size: 12, weight: .semibold))
                .monospacedDigit()
                .lineLimit(1)
                .minimumScaleFactor(0.85)
                .layoutPriority(1)

            Spacer(minLength: 0)

            if let trailing {
                trailingLabel(trailing)
                    .font(.system(size: 11, weight: .semibold))
                    .monospacedDigit()
                    .lineLimit(1)
                    .minimumScaleFactor(0.8)
            }
        }
    }

    @ViewBuilder
    private var leadingLabel: some View {
        if isLeadingAccented {
            Text(leading)
                .foregroundStyle(colors.primary)
                .widgetAccentable()
        } else {
            Text(leading)
                .foregroundStyle(colors.content)
        }
    }

    @ViewBuilder
    private func trailingLabel(_ text: String) -> some View {
        if isTrailingAccented {
            Text(text)
                .foregroundStyle(colors.primary)
                .widgetAccentable()
        } else {
            Text(text)
                .foregroundStyle(colors.label)
        }
    }
}

private struct CompactLessonList: View {
    let lessons: [EvaluatedLesson]
    let colors: ResolvedWidgetColors
    let l10n: WidgetLocalization

    private let rowSpacing: CGFloat = 6

    var body: some View {
        let total = lessons.count
        ViewThatFits(in: .vertical) {
            if total >= 3 {
                rows(limit: 3)
            }
            if total >= 2 {
                rows(limit: 2)
            }
            rows(limit: 1)
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)
    }

    private func rows(limit: Int) -> some View {
        let visible = Array(lessons.prefix(limit))
        return VStack(alignment: .leading, spacing: rowSpacing) {
            ForEach(Array(visible.enumerated()), id: \.offset) { index, item in
                CompactLessonRow(item: item, isFocus: index == 0, colors: colors, l10n: l10n)
            }
        }
    }
}

private struct CompactLessonRow: View {
    let item: EvaluatedLesson
    let isFocus: Bool
    let colors: ResolvedWidgetColors
    let l10n: WidgetLocalization

    var body: some View {
        HStack(spacing: 6) {
            RoundedRectangle(cornerRadius: 1.5, style: .continuous)
                .fill(colors.periodColor(for: isFocus ? .focus : .later))
                .widgetAccentable()
                .frame(width: 3, height: 26)

            VStack(alignment: .leading, spacing: 1) {
                Text(item.lesson.title)
                    .font(.system(size: 12.5, weight: .semibold))
                    .foregroundStyle(colors.content)
                    .lineLimit(1)

                subtitle
                    .font(.system(size: 10.5, weight: .medium))
                    .monospacedDigit()
                    .lineLimit(1)
            }
            .frame(maxWidth: .infinity, alignment: .leading)
        }
    }

    private var subtitle: Text {
        let location = item.lesson.location?.isEmpty == false ? item.lesson.location : nil
        if isFocus && item.progress == .ongoing {
            let statusColor = colors.isFullColor ? colors.primary : colors.content
            let status = Text(l10n.string("widget_in_class")).foregroundColor(statusColor)
            guard let location else { return status }
            let locationSuffix = " · \(location)"
            return status + Text(locationSuffix).foregroundColor(colors.label)
        }
        let start = l10n.clockTime(item.lesson.startsAt)
        let text = location.map { "\(start) · \($0)" } ?? start
        return Text(text).foregroundColor(colors.label)
    }
}

// MARK: - 中号（4×2）：左栏日期 + 右栏未完列表

private struct TodayMediumContent: View {
    let schedule: TodaySchedule
    let colors: ResolvedWidgetColors
    let l10n: WidgetLocalization

    var body: some View {
        switch schedule {
        case .remainingToday(let today, _):
            let caption = today.finishedCount > 0 ? l10n.classesDone(today.finishedCount) : nil
            TodayCardLayout(
                date: today.date,
                weekNumber: today.weekNumber,
                colors: colors,
                l10n: l10n,
                summary: {
                    Text(l10n.classesLeft(today.unfinished.count))
                        .font(.system(size: 12, weight: .medium))
                        .foregroundStyle(colors.primary)
                        .widgetAccentable()
                        .lineLimit(2)
                },
                list: {
                    TodayLessonList(lessons: today.unfinished, caption: caption, colors: colors, l10n: l10n)
                }
            )
        case .switchedToTomorrow(let today, let tomorrow):
            let summaryKey = today.hasFinishedAllLessons ? "widget_today_done" : "widget_no_classes_today"
            let caption = l10n.formatted("widget_tomorrow_weekday", l10n.shortWeekday(tomorrow.date))
            TodayCardLayout(
                date: today.date,
                weekNumber: today.weekNumber,
                colors: colors,
                l10n: l10n,
                summary: {
                    Text(l10n.string(summaryKey))
                        .font(.system(size: 12, weight: .medium))
                        .foregroundStyle(colors.label)
                        .lineLimit(2)
                },
                list: {
                    TodayLessonList(
                        lessons: tomorrow.unfinished,
                        caption: caption,
                        isCaptionAccented: true,
                        trailingCaption: l10n.classesCount(tomorrow.unfinished.count),
                        colors: colors,
                        l10n: l10n
                    )
                }
            )
        case .allClear(let today):
            let summaryKey = today.hasFinishedAllLessons ? "widget_today_done" : "widget_no_classes"
            let notice = emptyDayNotice(for: today, l10n: l10n)
            TodayCardLayout(
                date: today.date,
                weekNumber: today.weekNumber,
                colors: colors,
                l10n: l10n,
                summary: {
                    Text(l10n.string(summaryKey))
                        .font(.system(size: 12, weight: .medium))
                        .foregroundStyle(colors.label)
                        .lineLimit(2)
                },
                list: {
                    CenteredNoticeView(message: notice.message, detail: notice.detail, colors: colors)
                }
            )
        }
    }
}

private struct TodayCardLayout<Summary: View, ListContent: View>: View {
    let date: Date
    let weekNumber: Int?
    let colors: ResolvedWidgetColors
    let l10n: WidgetLocalization
    @ViewBuilder let summary: () -> Summary
    @ViewBuilder let list: () -> ListContent

    private let dateColumnWidth: CGFloat = 72

    var body: some View {
        HStack(spacing: 12) {
            VStack(alignment: .leading, spacing: 0) {
                Text(l10n.shortWeekday(date))
                    .font(.system(size: 12, weight: .medium))
                    .foregroundStyle(colors.label)
                    .lineLimit(1)

                Text(l10n.monthDay(date))
                    .font(.system(size: 25, weight: .semibold, design: .rounded))
                    .monospacedDigit()
                    .foregroundStyle(colors.content)
                    .lineLimit(1)
                    .minimumScaleFactor(0.75)
                    .padding(.top, 2)

                if let weekNumber {
                    Text(l10n.formatted("widget_week_number", Int64(weekNumber)))
                        .font(.system(size: 12, weight: .medium))
                        .foregroundStyle(colors.label)
                        .lineLimit(1)
                        .padding(.top, 2)
                }

                Spacer(minLength: 4)
                summary()
            }
            .frame(width: dateColumnWidth, alignment: .leading)
            .frame(maxHeight: .infinity, alignment: .topLeading)

            Rectangle()
                .fill(colors.divider)
                .frame(width: 0.5)
                .frame(maxHeight: .infinity)

            list()
                .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)
        }
    }
}

// MARK: - 大号（4×4）：全天课表 + 节次条 + 明天第一节课

private struct TodayLargeContent: View {
    let schedule: TodaySchedule
    let colors: ResolvedWidgetColors
    let l10n: WidgetLocalization

    var body: some View {
        switch schedule {
        case .remainingToday(let today, let tomorrow):
            TodayLargeScaffold(
                day: today,
                stripTarget: today.focus,
                trailing: l10n.classesLeft(today.unfinished.count),
                isTrailingAccented: true,
                colors: colors,
                l10n: l10n
            ) {
                TodayLargeRemainingBody(today: today, tomorrow: tomorrow, colors: colors, l10n: l10n)
            }
        case .switchedToTomorrow(let today, let tomorrow):
            let summaryKey = today.hasFinishedAllLessons
                ? "widget_today_done_single_line"
                : "widget_no_classes_today_single_line"
            TodayLargeScaffold(
                day: today,
                stripTarget: nil,
                trailing: l10n.string(summaryKey),
                isTrailingAccented: false,
                colors: colors,
                l10n: l10n
            ) {
                VStack(alignment: .leading, spacing: 0) {
                    HStack(alignment: .firstTextBaseline, spacing: 8) {
                        Text(
                            l10n.formatted(
                                "widget_tomorrow_weekday_date",
                                l10n.shortWeekday(tomorrow.date),
                                l10n.monthDay(tomorrow.date)
                            )
                        )
                        .font(.system(size: 11.5, weight: .semibold))
                        .monospacedDigit()
                        .foregroundStyle(colors.primary)
                        .widgetAccentable()
                        .lineLimit(1)

                        Spacer(minLength: 4)

                        Text(l10n.classesCount(tomorrow.unfinished.count))
                            .font(.system(size: 10.5, weight: .medium))
                            .monospacedDigit()
                            .foregroundStyle(colors.caption)
                            .lineLimit(1)
                    }
                    .padding(.bottom, 8)

                    TodayLessonList(
                        lessons: tomorrow.unfinished,
                        caption: nil,
                        maxRows: 6,
                        rowSpacing: 8,
                        colors: colors,
                        l10n: l10n
                    )
                }
            }
        case .allClear(let today):
            let summaryKey = today.hasFinishedAllLessons ? "widget_today_done_single_line" : "widget_no_classes"
            let notice = emptyDayNotice(for: today, l10n: l10n)
            TodayLargeScaffold(
                day: today,
                stripTarget: nil,
                trailing: l10n.string(summaryKey),
                isTrailingAccented: false,
                colors: colors,
                l10n: l10n
            ) {
                CenteredNoticeView(message: notice.message, detail: notice.detail, colors: colors)
            }
        }
    }
}

private struct TodayLargeScaffold<Body: View>: View {
    let day: EvaluatedDay
    let stripTarget: EvaluatedLesson?
    let trailing: String
    let isTrailingAccented: Bool
    let colors: ResolvedWidgetColors
    let l10n: WidgetLocalization
    @ViewBuilder let content: () -> Body

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            TodayLargeHeader(
                date: day.date,
                weekNumber: day.weekNumber,
                trailing: trailing,
                isTrailingAccented: isTrailingAccented,
                colors: colors,
                l10n: l10n
            )

            PeriodStripView(day: day, target: stripTarget, colors: colors)
                .padding(.top, 9)
                .padding(.bottom, 10)

            Rectangle()
                .fill(colors.divider)
                .frame(height: 0.5)

            content()
                .padding(.top, 10)
                .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)
        }
    }
}

private struct TodayLargeHeader: View {
    let date: Date
    let weekNumber: Int?
    let trailing: String?
    let isTrailingAccented: Bool
    let colors: ResolvedWidgetColors
    let l10n: WidgetLocalization

    var body: some View {
        HStack(alignment: .firstTextBaseline, spacing: 8) {
            HStack(alignment: .firstTextBaseline, spacing: 7) {
                Text(l10n.monthDay(date))
                    .font(.system(size: 22, weight: .semibold, design: .rounded))
                    .monospacedDigit()
                    .foregroundStyle(colors.content)
                    .lineLimit(1)

                Text(l10n.weekdayAndWeek(date: date, weekNumber: weekNumber))
                    .font(.system(size: 12, weight: .medium))
                    .monospacedDigit()
                    .foregroundStyle(colors.label)
                    .lineLimit(1)
            }

            Spacer(minLength: 4)

            if let trailing {
                if isTrailingAccented {
                    Text(trailing)
                        .font(.system(size: 12, weight: .semibold))
                        .monospacedDigit()
                        .foregroundStyle(colors.primary)
                        .widgetAccentable()
                        .lineLimit(1)
                } else {
                    Text(trailing)
                        .font(.system(size: 12, weight: .semibold))
                        .foregroundStyle(colors.label)
                        .lineLimit(1)
                }
            }
        }
    }
}

private struct TodayLargeRemainingBody: View {
    let today: EvaluatedDay
    let tomorrow: EvaluatedDay
    let colors: ResolvedWidgetColors
    let l10n: WidgetLocalization

    private let rowSpacing: CGFloat = 8

    var body: some View {
        let focus = today.focus
        ViewThatFits(in: .vertical) {
            if let firstTomorrow = tomorrow.unfinished.first, today.lessons.count <= 5 {
                VStack(alignment: .leading, spacing: 0) {
                    allDayRows(today.lessons, focus: focus)
                    Spacer(minLength: 8)
                    TomorrowFirstLessonFooter(
                        tomorrow: tomorrow,
                        firstLesson: firstTomorrow.lesson,
                        colors: colors,
                        l10n: l10n
                    )
                }
            }

            allDayRows(today.lessons, focus: focus)

            if today.lessons.count > 5 {
                allDayRows(today.lessonsFittingAllDay(limit: 5), focus: focus)
            }
            if today.lessons.count > 4 {
                allDayRows(today.lessonsFittingAllDay(limit: 4), focus: focus)
            }
            if today.lessons.count > 3 {
                allDayRows(today.lessonsFittingAllDay(limit: 3), focus: focus)
            }
            if today.lessons.count > 2 {
                allDayRows(today.lessonsFittingAllDay(limit: 2), focus: focus)
            }
            allDayRows(today.lessonsFittingAllDay(limit: 1), focus: focus)
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)
    }

    private func allDayRows(_ items: [EvaluatedLesson], focus: EvaluatedLesson?) -> some View {
        VStack(alignment: .leading, spacing: rowSpacing) {
            ForEach(Array(items.enumerated()), id: \.offset) { _, item in
                TodayLessonRow(
                    item: item,
                    isFocus: item == focus,
                    colors: colors,
                    l10n: l10n
                )
            }
        }
    }
}

private struct TomorrowFirstLessonFooter: View {
    let tomorrow: EvaluatedDay
    let firstLesson: WidgetLesson
    let colors: ResolvedWidgetColors
    let l10n: WidgetLocalization

    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            Rectangle()
                .fill(colors.divider)
                .frame(height: 0.5)

            HStack(alignment: .firstTextBaseline, spacing: 8) {
                Text(l10n.formatted("widget_tomorrow_weekday", l10n.shortWeekday(tomorrow.date)))
                    .font(.system(size: 11, weight: .semibold))
                    .foregroundStyle(colors.label)
                    .lineLimit(1)
                    .fixedSize()

                Spacer(minLength: 4)

                Text(
                    l10n.tomorrowFirstLessonSummary(
                        count: tomorrow.unfinished.count,
                        lesson: firstLesson
                    )
                )
                .font(.system(size: 11.5, weight: .medium))
                .monospacedDigit()
                .foregroundStyle(colors.meta)
                .lineLimit(1)
            }
        }
    }
}

// MARK: - 中号与大号共用的课程行与自适应列表

/// 按小组件实际可用高度自动挑选能完整放下的最多行数，避免末行被裁成半截。
private struct TodayLessonList: View {
    let lessons: [EvaluatedLesson]
    let caption: String?
    var isCaptionAccented: Bool = false
    var trailingCaption: String? = nil
    var maxRows: Int = 4
    var rowSpacing: CGFloat = 7
    let colors: ResolvedWidgetColors
    let l10n: WidgetLocalization

    var body: some View {
        let upper = min(maxRows, lessons.count)
        ViewThatFits(in: .vertical) {
            if upper >= 6 { listContent(limit: 6) }
            if upper >= 5 { listContent(limit: 5) }
            if upper >= 4 { listContent(limit: 4) }
            if upper >= 3 { listContent(limit: 3) }
            if upper >= 2 { listContent(limit: 2) }
            listContent(limit: 1)
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)
    }

    private func listContent(limit: Int) -> some View {
        let visibleLessons = Array(lessons.prefix(limit))
        return VStack(alignment: .leading, spacing: 0) {
            if caption != nil || trailingCaption != nil {
                HStack(alignment: .firstTextBaseline, spacing: 6) {
                    if let caption {
                        captionLabel(caption)
                            .lineLimit(1)
                    }
                    Spacer(minLength: 4)
                    if let trailingCaption {
                        Text(trailingCaption)
                            .font(.system(size: 10.5, weight: .medium))
                            .monospacedDigit()
                            .foregroundStyle(colors.caption)
                            .lineLimit(1)
                    }
                }
                .padding(.bottom, 5)
            }

            VStack(alignment: .leading, spacing: rowSpacing) {
                ForEach(Array(visibleLessons.enumerated()), id: \.offset) { index, item in
                    TodayLessonRow(
                        item: item,
                        isFocus: index == 0,
                        colors: colors,
                        l10n: l10n
                    )
                }
            }
        }
    }

    @ViewBuilder
    private func captionLabel(_ text: String) -> some View {
        if isCaptionAccented {
            Text(text)
                .font(.system(size: 10.5, weight: .semibold))
                .foregroundStyle(colors.primary)
                .widgetAccentable()
        } else {
            Text(text)
                .font(.system(size: 10.5, weight: .medium))
                .foregroundStyle(colors.caption)
        }
    }
}

private struct TodayLessonRow: View {
    let item: EvaluatedLesson
    let isFocus: Bool
    let colors: ResolvedWidgetColors
    let l10n: WidgetLocalization

    private var isFinished: Bool {
        item.progress == .finished
    }

    var body: some View {
        HStack(spacing: 8) {
            barView
                .frame(width: 3, height: 32)

            VStack(alignment: .leading, spacing: 1) {
                Text(l10n.clockTime(item.lesson.startsAt))
                    .font(.system(size: 12.5, weight: .semibold))
                    .monospacedDigit()
                    .foregroundStyle(colors.content)
                    .lineLimit(1)
                    .minimumScaleFactor(0.75)
                Text(l10n.clockTime(item.lesson.endsAt))
                    .font(.system(size: 10.5, weight: .medium))
                    .monospacedDigit()
                    .foregroundStyle(colors.content.opacity(0.5))
                    .lineLimit(1)
                    .minimumScaleFactor(0.75)
            }
            .frame(width: l10n.is24Hour ? 40 : 58, alignment: .leading)

            VStack(alignment: .leading, spacing: 1) {
                HStack(spacing: 5) {
                    Text(item.lesson.title)
                        .font(.system(size: 13.5, weight: .semibold))
                        .foregroundStyle(colors.content)
                        .lineLimit(1)

                    if isFocus && item.progress == .ongoing {
                        Text(l10n.string("widget_in_class"))
                            .font(.system(size: 10, weight: .semibold))
                            .foregroundStyle(colors.primary)
                            .padding(.horizontal, 5)
                            .padding(.vertical, 1)
                            .background(
                                RoundedRectangle(cornerRadius: 5, style: .continuous)
                                    .fill(colors.primary.opacity(0.14))
                            )
                            .widgetAccentable()
                            .fixedSize()
                    }
                }

                if let location = item.lesson.location, !location.isEmpty {
                    Text(location)
                        .font(.system(size: 11.5, weight: .medium))
                        .foregroundStyle(colors.label)
                        .lineLimit(1)
                }
            }
            .frame(maxWidth: .infinity, alignment: .leading)
        }
        .opacity(isFinished ? 0.45 : 1)
    }

    @ViewBuilder
    private var barView: some View {
        let mark: PeriodMark = isFinished ? .finished : (isFocus ? .focus : .later)
        let shape = RoundedRectangle(cornerRadius: 1.5, style: .continuous)
            .fill(colors.periodColor(for: mark))
        if isFinished {
            shape
        } else {
            shape.widgetAccentable()
        }
    }
}

private struct CenteredNoticeView: View {
    let message: String
    let detail: String?
    let colors: ResolvedWidgetColors

    var body: some View {
        VStack(spacing: 4) {
            Text(message)
                .font(.system(size: 13, weight: .medium))
                .foregroundStyle(colors.meta)
                .lineLimit(1)
                .minimumScaleFactor(0.85)
            if let detail {
                Text(detail)
                    .font(.system(size: 12, weight: .medium))
                    .foregroundStyle(colors.label)
                    .lineLimit(1)
            }
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .center)
    }
}
