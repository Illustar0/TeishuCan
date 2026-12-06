import Foundation

/// 宿主应用写入 App Group 的课表与配色快照。
struct WidgetSnapshot: Codable, Equatable, Sendable {
    let version: Int
    let isSignedOut: Bool
    let languageTag: String?
    let colors: WidgetPalette
    let days: [WidgetDay]
}

struct WidgetPalette: Codable, Equatable, Sendable {
    let surface: DynamicArgb
    let content: DynamicArgb
    let primary: DynamicArgb
    let separator: DynamicArgb
}

struct DynamicArgb: Codable, Equatable, Sendable {
    let light: UInt32
    let dark: UInt32
}

struct WidgetDay: Codable, Equatable, Sendable {
    let date: String
    let weekNumber: Int?
    let dayParts: [WidgetPeriodRange]
    let lessons: [WidgetLesson]
}

struct WidgetPeriodRange: Codable, Equatable, Sendable {
    let start: Int
    let end: Int

    var count: Int {
        max(0, end - start + 1)
    }
}

struct WidgetLesson: Codable, Equatable, Sendable {
    let title: String
    let location: String?
    let startsAtEpochSeconds: Int64
    let endsAtEpochSeconds: Int64
    let startPeriod: Int
    let endPeriod: Int
    let startPeriodLabel: String
    let endPeriodLabel: String

    var startsAt: Date {
        Date(timeIntervalSince1970: TimeInterval(startsAtEpochSeconds))
    }

    var endsAt: Date {
        Date(timeIntervalSince1970: TimeInterval(endsAtEpochSeconds))
    }

    var isMultiPeriod: Bool {
        endPeriod > startPeriod
    }

    func contains(period: Int) -> Bool {
        period >= startPeriod && period <= endPeriod
    }
}

/// 从 App Group 共享容器读取最新快照；容器不可用、文件不存在或版本不兼容时返回 nil。
enum WidgetSnapshotStore {
    static let appGroupId = "group.com.illustar0.teishucan"
    static let fileName = "class-widgets-snapshot.json"
    static let supportedVersion = 1

    static func load() -> WidgetSnapshot? {
        guard let containerURL = FileManager.default.containerURL(
            forSecurityApplicationGroupIdentifier: appGroupId
        ) else {
            return nil
        }
        let fileURL = containerURL.appendingPathComponent(fileName)
        guard let data = try? Data(contentsOf: fileURL) else {
            return nil
        }
        return decode(data)
    }

    static func decode(_ data: Data) -> WidgetSnapshot? {
        guard let snapshot = try? JSONDecoder().decode(WidgetSnapshot.self, from: data),
              snapshot.version == supportedVersion
        else {
            return nil
        }
        return snapshot
    }
}

/// 点击课表小组件时打开宿主应用的跳转链接。
enum WidgetLinks {
    static let timetable = URL(string: "teishucan://timetable")!
}
