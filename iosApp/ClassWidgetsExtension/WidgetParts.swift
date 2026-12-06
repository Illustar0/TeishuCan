import SwiftUI
import WidgetKit

struct ClassWidgetEntry: TimelineEntry {
    let date: Date
    let state: ClassWidgetState
    let palette: WidgetPalette?
    let languageTag: String?
    let isPreview: Bool
}

/// 四个课表小组件共用的时间线提供者：读取共享容器快照，按上下课时刻与跨日零点预先排好切换节点。
struct ClassWidgetTimelineProvider: TimelineProvider {
    func placeholder(in context: Context) -> ClassWidgetEntry {
        let snapshot = WidgetSnapshotStore.load()
        return WidgetPreviewData.entry(palette: snapshot?.colors, languageTag: snapshot?.languageTag)
    }

    func getSnapshot(in context: Context, completion: @escaping (ClassWidgetEntry) -> Void) {
        let snapshot = WidgetSnapshotStore.load()
        if context.isPreview {
            completion(WidgetPreviewData.entry(palette: snapshot?.colors, languageTag: snapshot?.languageTag))
            return
        }
        let now = Date()
        completion(
            ClassWidgetEntry(
                date: now,
                state: ClassWidgetTimeline.state(from: snapshot, at: now),
                palette: snapshot?.colors,
                languageTag: snapshot?.languageTag,
                isPreview: false
            )
        )
    }

    func getTimeline(in context: Context, completion: @escaping (Timeline<ClassWidgetEntry>) -> Void) {
        let snapshot = WidgetSnapshotStore.load()
        let now = Date()
        let schedule = ClassWidgetTimeline.transitionSchedule(from: snapshot, startingAt: now)
        let entries = schedule.dates.map { moment in
            ClassWidgetEntry(
                date: moment,
                state: ClassWidgetTimeline.state(from: snapshot, at: moment),
                palette: snapshot?.colors,
                languageTag: snapshot?.languageTag,
                isPreview: false
            )
        }
        completion(Timeline(entries: entries, policy: .after(schedule.nextReload)))
    }
}

/// 小组件添加面板展示的固定示例课表，随当前保存的主题和语言渲染。
enum WidgetPreviewData {
    static func entry(palette: WidgetPalette?, languageTag: String?) -> ClassWidgetEntry {
        let l10n = WidgetLocalization(languageTag: languageTag)
        let previewDate = CampusClock.date(fromIsoDate: "2026-10-22") ?? Date()
        let nextDate = CampusClock.addingDays(1, to: previewDate)
        let moment = previewDate.addingTimeInterval(13 * 3600 + 42 * 60)

        func makeLesson(
            on baseDate: Date = previewDate,
            startHour: Int,
            startMinute: Int,
            endHour: Int,
            endMinute: Int,
            startPeriod: Int,
            endPeriod: Int,
            titleKey: String,
            roomKey: String
        ) -> WidgetLesson {
            let start = baseDate.addingTimeInterval(TimeInterval(startHour * 3600 + startMinute * 60))
            let end = baseDate.addingTimeInterval(TimeInterval(endHour * 3600 + endMinute * 60))
            return WidgetLesson(
                title: l10n.string(titleKey),
                location: l10n.string(roomKey),
                startsAtEpochSeconds: Int64(start.timeIntervalSince1970),
                endsAtEpochSeconds: Int64(end.timeIntervalSince1970),
                startPeriod: startPeriod,
                endPeriod: endPeriod,
                startPeriodLabel: "\(startPeriod)",
                endPeriodLabel: "\(endPeriod)"
            )
        }

        let standardParts = [
            WidgetPeriodRange(start: 1, end: 4),
            WidgetPeriodRange(start: 5, end: 8),
            WidgetPeriodRange(start: 9, end: 10),
        ]
        let lessons = [
            makeLesson(
                startHour: 8, startMinute: 0, endHour: 9, endMinute: 40,
                startPeriod: 1, endPeriod: 2,
                titleKey: "widget_preview_course_calculus",
                roomKey: "widget_preview_room_calculus"
            ),
            makeLesson(
                startHour: 14, startMinute: 0, endHour: 15, endMinute: 40,
                startPeriod: 5, endPeriod: 6,
                titleKey: "widget_preview_course_data_structures",
                roomKey: "widget_preview_room_data_structures"
            ),
            makeLesson(
                startHour: 16, startMinute: 0, endHour: 17, endMinute: 40,
                startPeriod: 7, endPeriod: 8,
                titleKey: "widget_preview_course_physics",
                roomKey: "widget_preview_room_physics"
            ),
            makeLesson(
                startHour: 19, startMinute: 0, endHour: 20, endMinute: 40,
                startPeriod: 9, endPeriod: 10,
                titleKey: "widget_preview_course_probability",
                roomKey: "widget_preview_room_probability"
            ),
        ]
        let nextLessons = [
            makeLesson(
                on: nextDate,
                startHour: 8, startMinute: 0, endHour: 9, endMinute: 40,
                startPeriod: 1, endPeriod: 2,
                titleKey: "widget_preview_course_calculus",
                roomKey: "widget_preview_room_calculus"
            ),
            makeLesson(
                on: nextDate,
                startHour: 10, startMinute: 10, endHour: 11, endMinute: 50,
                startPeriod: 3, endPeriod: 4,
                titleKey: "widget_preview_course_physics",
                roomKey: "widget_preview_room_physics"
            ),
        ]
        let snapshot = WidgetSnapshot(
            version: WidgetSnapshotStore.supportedVersion,
            isSignedOut: false,
            languageTag: languageTag,
            colors: palette ?? ResolvedWidgetColors.defaultPalette,
            days: [
                WidgetDay(date: "2026-10-22", weekNumber: 8, dayParts: standardParts, lessons: lessons),
                WidgetDay(
                    date: CampusClock.isoDateString(for: nextDate),
                    weekNumber: 8,
                    dayParts: standardParts,
                    lessons: nextLessons
                ),
            ]
        )
        return ClassWidgetEntry(
            date: moment,
            state: ClassWidgetTimeline.state(from: snapshot, at: moment),
            palette: palette,
            languageTag: languageTag,
            isPreview: true
        )
    }
}

/// 主屏幕小组件共用的外框：设置语言、配色、背景与点击打开课表的跳转链接。
struct HomeWidgetFrame<Content: View>: View {
    let entry: ClassWidgetEntry
    @ViewBuilder let content: (ResolvedWidgetColors, WidgetLocalization) -> Content

    @Environment(\.colorScheme) private var colorScheme
    @Environment(\.widgetRenderingMode) private var renderingMode

    var body: some View {
        let colors = ResolvedWidgetColors(
            palette: entry.palette,
            colorScheme: colorScheme,
            renderingMode: renderingMode
        )
        let l10n = WidgetLocalization(languageTag: entry.languageTag)
        content(colors, l10n)
            .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)
            .environment(\.locale, l10n.locale)
            .widgetCardBackground(colors.surface)
            .widgetURL(WidgetLinks.timetable)
    }
}

/// “下一节课”类小组件共用的骨架：处理未登录、未获取和今明无课提示，有课时按 `pick` 挑出目标课程展示。
struct NextClassWidgetContent<LessonContent: View>: View {
    let entry: ClassWidgetEntry
    let pick: (KnownAgenda) -> FocusedLesson?
    @ViewBuilder let content: (FocusedLesson, ResolvedWidgetColors, WidgetLocalization) -> LessonContent

    var body: some View {
        HomeWidgetFrame(entry: entry) { colors, l10n in
            switch entry.state {
            case .signedOut:
                SignedOutWidgetView(colors: colors, l10n: l10n)
            case .notFetched:
                NextClassHeadlineView(
                    headline: l10n.string("widget_not_fetched"),
                    colors: colors,
                    l10n: l10n
                )
            case .known(let agenda):
                if let chosen = pick(agenda) {
                    content(chosen, colors, l10n)
                } else {
                    NoNextClassView(colors: colors, l10n: l10n)
                }
            }
        }
    }
}

/// 未登录时的提示，措辞与应用首页一致。
struct SignedOutWidgetView: View {
    let colors: ResolvedWidgetColors
    let l10n: WidgetLocalization

    var body: some View {
        VStack(alignment: .leading, spacing: 2) {
            Text(l10n.string("widget_signed_out_title"))
                .font(.system(size: 16, weight: .semibold))
                .foregroundStyle(colors.content)
                .lineLimit(2)
            Text(l10n.string("widget_signed_out_summary"))
                .font(.system(size: 12.5, weight: .medium))
                .foregroundStyle(colors.meta)
                .lineLimit(3)
            Spacer(minLength: 0)
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)
    }
}

/// 没有课可展示时的版式：“下一节课”小标签下面一行大字标题，底部可再放说明文字。
struct NextClassHeadlineView<Footer: View>: View {
    let headline: String
    let colors: ResolvedWidgetColors
    let l10n: WidgetLocalization
    @ViewBuilder let footer: () -> Footer

    init(
        headline: String,
        colors: ResolvedWidgetColors,
        l10n: WidgetLocalization,
        @ViewBuilder footer: @escaping () -> Footer = { EmptyView() }
    ) {
        self.headline = headline
        self.colors = colors
        self.l10n = l10n
        self.footer = footer
    }

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            Text(l10n.string("widget_next_class"))
                .font(.system(size: 12, weight: .medium))
                .foregroundStyle(colors.label)
                .lineLimit(1)
            Text(headline)
                .font(.system(size: 26, weight: .semibold))
                .foregroundStyle(colors.content)
                .lineLimit(1)
                .minimumScaleFactor(0.75)
                .padding(.top, 2)
            Spacer(minLength: 0)
            footer()
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)
    }
}

struct NoNextClassView: View {
    let colors: ResolvedWidgetColors
    let l10n: WidgetLocalization

    var body: some View {
        NextClassHeadlineView(headline: l10n.string("widget_no_classes"), colors: colors, l10n: l10n) {
            VStack(alignment: .leading, spacing: 2) {
                Text(l10n.string("widget_no_classes_two_days"))
                    .font(.system(size: 13, weight: .medium))
                    .foregroundStyle(colors.meta)
                    .lineLimit(1)
                    .minimumScaleFactor(0.8)
                Text(l10n.string("widget_enjoy_life"))
                    .font(.system(size: 12, weight: .medium))
                    .foregroundStyle(colors.label)
                    .lineLimit(1)
            }
        }
    }
}

/// 节次条：按上午、下午、晚上分段并用圆点隔开，每段宽度按节数比例分配。
struct PeriodStripView: View {
    let day: EvaluatedDay
    let target: EvaluatedLesson?
    let colors: ResolvedWidgetColors

    private let barHeight: CGFloat = 6
    private let segmentGap: CGFloat = 2.5
    private let dotSize: CGFloat = 4
    private let dotHorizontalPadding: CGFloat = 5

    var body: some View {
        GeometryReader { proxy in
            let groups = day.dayParts.filter { $0.count > 0 }
            let separatorWidth = dotSize + dotHorizontalPadding * 2
            let totalPeriods = max(1, groups.reduce(0) { $0 + $1.count })
            let groupsWidth = max(0, proxy.size.width - separatorWidth * CGFloat(max(0, groups.count - 1)))

            HStack(spacing: 0) {
                ForEach(Array(groups.enumerated()), id: \.offset) { index, range in
                    if index > 0 {
                        Circle()
                            .fill(colors.separator)
                            .frame(width: dotSize, height: dotSize)
                            .padding(.horizontal, dotHorizontalPadding)
                    }
                    let groupWidth = groupsWidth * CGFloat(range.count) / CGFloat(totalPeriods)
                    HStack(spacing: segmentGap) {
                        ForEach(range.start...range.end, id: \.self) { period in
                            let mark = day.mark(of: period, target: target)
                            periodBar(for: mark)
                        }
                    }
                    .frame(width: groupWidth, height: barHeight)
                }
            }
            .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .center)
        }
        .frame(height: barHeight)
    }

    @ViewBuilder
    private func periodBar(for mark: PeriodMark) -> some View {
        let shape = RoundedRectangle(cornerRadius: barHeight / 2, style: .continuous)
            .fill(colors.periodColor(for: mark))
        if mark == .focus || mark == .later {
            shape.widgetAccentable()
        } else {
            shape
        }
    }
}

/// Lucide `calendar-days` 描边图标（ISC License）。
/// 视口取 18 × 24，仅留左边四分之三，贴紧小组件右边缘即可自然露出一大半。
struct CalendarDaysIcon: View {
    var body: some View {
        GeometryReader { proxy in
            let scale = min(proxy.size.width / 18, proxy.size.height / 24)
            let stroke = StrokeStyle(lineWidth: 2 * scale, lineCap: .round, lineJoin: .round)

            Path { path in
                // 顶部两个挂环
                path.move(to: CGPoint(x: 8 * scale, y: 2 * scale))
                path.addLine(to: CGPoint(x: 8 * scale, y: 5 * scale))
                path.move(to: CGPoint(x: 16 * scale, y: 2 * scale))
                path.addLine(to: CGPoint(x: 16 * scale, y: 5 * scale))

                // 外框（完整宽 21，右半边超出 18 视口由容器裁切）
                path.addRoundedRect(
                    in: CGRect(x: 3 * scale, y: 3 * scale, width: 18 * scale, height: 18 * scale),
                    cornerSize: CGSize(width: 2 * scale, height: 2 * scale)
                )

                // 表头分隔线
                path.move(to: CGPoint(x: 3 * scale, y: 9 * scale))
                path.addLine(to: CGPoint(x: 21 * scale, y: 9 * scale))

                // 日期圆点（两行三列）
                for y in [13.0, 17.0] {
                    for x in [8.0, 12.0, 16.0] {
                        path.move(to: CGPoint(x: x * scale, y: y * scale))
                        path.addLine(to: CGPoint(x: (x + 0.01) * scale, y: y * scale))
                    }
                }
            }
            .stroke(style: stroke)
        }
        .clipped()
    }
}

/// Lucide `map-pin` 描边图标（24 × 24 视口，ISC License），用于“下一节课 · 时间”底部的地点行。
struct MapPinIcon: View {
    var body: some View {
        GeometryReader { proxy in
            let scale = min(proxy.size.width, proxy.size.height) / 24
            let stroke = StrokeStyle(lineWidth: 2 * scale, lineCap: .round, lineJoin: .round)

            Path { path in
                // 水滴轮廓：顶部圆弧（圆心 (12, 10)，半径 8）向下收敛到底部尖端 (12, 22)
                path.move(to: CGPoint(x: 20 * scale, y: 10 * scale))
                path.addCurve(
                    to: CGPoint(x: 12 * scale, y: 22 * scale),
                    control1: CGPoint(x: 20 * scale, y: 15 * scale),
                    control2: CGPoint(x: 14.5 * scale, y: 19.5 * scale)
                )
                path.addCurve(
                    to: CGPoint(x: 4 * scale, y: 10 * scale),
                    control1: CGPoint(x: 9.5 * scale, y: 19.5 * scale),
                    control2: CGPoint(x: 4 * scale, y: 15 * scale)
                )
                path.addArc(
                    center: CGPoint(x: 12 * scale, y: 10 * scale),
                    radius: 8 * scale,
                    startAngle: .degrees(180),
                    endAngle: .degrees(0),
                    clockwise: false
                )

                // 中心小圆
                path.addEllipse(in: CGRect(x: 9 * scale, y: 7 * scale, width: 6 * scale, height: 6 * scale))
            }
            .stroke(style: stroke)
        }
    }
}
