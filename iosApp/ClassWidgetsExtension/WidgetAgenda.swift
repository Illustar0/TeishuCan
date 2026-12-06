import Foundation

/// 固定在郑州大学校历所在时区（`Asia/Shanghai`，UTC+8）的日历工具。
enum CampusClock {
    static let timeZone = TimeZone(identifier: "Asia/Shanghai") ?? TimeZone(secondsFromGMT: 8 * 3600)!

    static var calendar: Calendar {
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = timeZone
        return calendar
    }

    static func isoDateString(for date: Date) -> String {
        let parts = calendar.dateComponents([.year, .month, .day], from: date)
        return String(format: "%04d-%02d-%02d", parts.year ?? 0, parts.month ?? 0, parts.day ?? 0)
    }

    static func startOfDay(for date: Date) -> Date {
        calendar.startOfDay(for: date)
    }

    static func addingDays(_ days: Int, to date: Date) -> Date {
        calendar.date(byAdding: .day, value: days, to: date) ?? date
    }

    static func date(fromIsoDate iso: String) -> Date? {
        let segments = iso.split(separator: "-").compactMap { Int($0) }
        guard segments.count == 3 else { return nil }
        var components = DateComponents()
        components.timeZone = timeZone
        components.year = segments[0]
        components.month = segments[1]
        components.day = segments[2]
        return calendar.date(from: components)
    }
}

enum LessonProgress: Equatable, Sendable {
    case finished
    case ongoing
    case upcoming
}

enum PeriodMark: Equatable, Sendable {
    case free
    case finished
    case focus
    case later
}

struct EvaluatedLesson: Equatable, Sendable {
    let lesson: WidgetLesson
    let progress: LessonProgress
}

struct EvaluatedDay: Equatable, Sendable {
    let date: Date
    let weekNumber: Int?
    let dayParts: [WidgetPeriodRange]
    let lessons: [EvaluatedLesson]

    /// 还没上完的课，包含正在上的课。
    var unfinished: [EvaluatedLesson] {
        lessons.filter { $0.progress != .finished }
    }

    /// 已经下课的节数。
    var finishedCount: Int {
        lessons.count - unfinished.count
    }

    /// 今天本来有课，而且已经全部上完。
    var hasFinishedAllLessons: Bool {
        !lessons.isEmpty && unfinished.isEmpty
    }

    /// 正在上或接下来要上的第一节课。
    var focus: EvaluatedLesson? {
        unfinished.first
    }

    /// 接下来还没开始的第一节课。
    var next: EvaluatedLesson? {
        lessons.first { $0.progress == .upcoming }
    }

    /// 课程太多、小组件放不下整天时，先留住还没上完的课，还有空行再补上刚下课的几节。
    func lessonsFittingAllDay(limit: Int) -> [EvaluatedLesson] {
        guard limit > 0 else { return [] }
        guard lessons.count > limit else { return lessons }
        let pending = unfinished
        if pending.count >= limit {
            return Array(pending.prefix(limit))
        }
        let finished = lessons.filter { $0.progress == .finished }
        return Array(finished.suffix(limit - pending.count)) + pending
    }

    /// 第 `period` 节在节次条上的状态，突出显示 `target`。几门课占同一节时优先看 `target` 和未结束的课。
    func mark(of period: Int, target: EvaluatedLesson?) -> PeriodMark {
        if let target, target.lesson.contains(period: period) {
            return .focus
        }
        let includesOngoing = target?.progress == .ongoing
        let isLater = lessons.contains { item in
            item.lesson.contains(period: period) && (
                item.progress == .upcoming || (includesOngoing && item.progress == .ongoing)
            )
        }
        if isLater {
            return .later
        }
        if lessons.contains(where: { $0.lesson.contains(period: period) }) {
            return .finished
        }
        return .free
    }
}

/// 今明两天里被选作当前展示目标的那节课，以及它所在的那一天。
struct FocusedLesson: Equatable, Sendable {
    let day: EvaluatedDay
    let lesson: EvaluatedLesson
    let isTomorrow: Bool
}

/// “今日课程”小组件当前要展示的内容：先看今天还没上完的课，上完后切到明天，今明都没课则显示空闲提示。
enum TodaySchedule: Equatable, Sendable {
    /// 今天还有课没上完；同时附上明天的课，供大号在底部展示明天第一节课。
    case remainingToday(today: EvaluatedDay, tomorrow: EvaluatedDay)
    /// 今天的课已经上完（或今天本来没课），列表改列明天的课。
    case switchedToTomorrow(today: EvaluatedDay, tomorrow: EvaluatedDay)
    /// 今明两天都没有还没上完的课。
    case allClear(today: EvaluatedDay)
}

struct KnownAgenda: Equatable, Sendable {
    let today: EvaluatedDay
    let tomorrow: EvaluatedDay

    var date: Date { today.date }
    var weekNumber: Int? { today.weekNumber }

    /// 按今天和明天还有没有课，决定“今日课程”当前展示哪一天。
    var todaySchedule: TodaySchedule {
        if !today.unfinished.isEmpty {
            return .remainingToday(today: today, tomorrow: tomorrow)
        }
        if !tomorrow.unfinished.isEmpty {
            return .switchedToTomorrow(today: today, tomorrow: tomorrow)
        }
        return .allClear(today: today)
    }

    /// 供“下一节课 · 时间”、“今日课程”和锁屏小组件使用：保留正在上的课，今天全上完才切到明天。
    var focus: FocusedLesson? {
        if let item = today.focus {
            return FocusedLesson(day: today, lesson: item, isTomorrow: false)
        }
        if let item = tomorrow.focus {
            return FocusedLesson(day: tomorrow, lesson: item, isTomorrow: true)
        }
        return nil
    }

    /// 供“下一节课”卡片使用：课程一开始就退场，直接切到下一节还没开始的课。
    var next: FocusedLesson? {
        if let item = today.next {
            return FocusedLesson(day: today, lesson: item, isTomorrow: false)
        }
        if let item = tomorrow.next {
            return FocusedLesson(day: tomorrow, lesson: item, isTomorrow: true)
        }
        return nil
    }
}

enum ClassWidgetState: Equatable, Sendable {
    case signedOut
    case notFetched(date: Date)
    case known(KnownAgenda)
}

/// 按快照算出某一刻的课程状态，以及接下来小组件需要切换画面的时刻。
enum ClassWidgetTimeline {
    /// 一次向 WidgetKit 交付今明两天的全部切换时刻，到后天零点时由系统重新读取快照。
    private static let timelineDays = 2

    static func state(from snapshot: WidgetSnapshot?, at moment: Date) -> ClassWidgetState {
        let todayStart = CampusClock.startOfDay(for: moment)
        guard let snapshot else {
            return .notFetched(date: todayStart)
        }
        if snapshot.isSignedOut {
            return .signedOut
        }
        let tomorrowStart = CampusClock.addingDays(1, to: todayStart)
        let byDate = daysByDate(snapshot.days)
        let todayIso = CampusClock.isoDateString(for: todayStart)
        let tomorrowIso = CampusClock.isoDateString(for: tomorrowStart)
        guard let todayRaw = byDate[todayIso], let tomorrowRaw = byDate[tomorrowIso] else {
            return .notFetched(date: todayStart)
        }
        return .known(
            KnownAgenda(
                today: evaluate(day: todayRaw, date: todayStart, at: moment),
                tomorrow: evaluate(day: tomorrowRaw, date: tomorrowStart, at: moment)
            )
        )
    }

    /// 计算从 `now` 起今明两天内所有会改变小组件内容的时刻（每节课上下课及跨日零点）。
    static func transitionSchedule(
        from snapshot: WidgetSnapshot?,
        startingAt now: Date
    ) -> (dates: [Date], nextReload: Date) {
        let todayStart = CampusClock.startOfDay(for: now)
        let nextReload = CampusClock.addingDays(timelineDays, to: todayStart)
        guard let snapshot, !snapshot.isSignedOut else {
            return ([now], CampusClock.addingDays(1, to: todayStart))
        }

        let byDate = daysByDate(snapshot.days)
        var points: Set<Date> = [now]

        for offset in 0..<timelineDays {
            let dayStart = CampusClock.addingDays(offset, to: todayStart)
            if dayStart > now {
                points.insert(dayStart)
            }
            let iso = CampusClock.isoDateString(for: dayStart)
            guard let day = byDate[iso] else { continue }
            for lesson in day.lessons {
                if lesson.startsAt > now && lesson.startsAt < nextReload {
                    points.insert(lesson.startsAt)
                }
                if lesson.endsAt > now && lesson.endsAt < nextReload {
                    points.insert(lesson.endsAt)
                }
            }
        }
        return (points.sorted(), nextReload)
    }

    private static func daysByDate(_ days: [WidgetDay]) -> [String: WidgetDay] {
        Dictionary(days.map { ($0.date, $0) }, uniquingKeysWith: { _, latest in latest })
    }

    private static func evaluate(day: WidgetDay, date: Date, at moment: Date) -> EvaluatedDay {
        let lessons = day.lessons.map { lesson in
            let progress: LessonProgress
            if moment >= lesson.endsAt {
                progress = .finished
            } else if moment >= lesson.startsAt {
                progress = .ongoing
            } else {
                progress = .upcoming
            }
            return EvaluatedLesson(lesson: lesson, progress: progress)
        }
        return EvaluatedDay(
            date: date,
            weekNumber: day.weekNumber,
            dayParts: day.dayParts,
            lessons: lessons
        )
    }
}
