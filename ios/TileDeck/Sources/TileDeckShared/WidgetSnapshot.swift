import Foundation

/// Everything the widgets show. The app writes it after every refresh, so a widget never needs the
/// student's login or a connection to Etlab.
public struct WidgetSnapshot: Codable, Equatable, Sendable {
    public enum Tone: String, Codable, Sendable {
        case good, low, none
    }

    public struct Subject: Codable, Equatable, Sendable {
        public let name: String
        public let shortName: String
        public let percent: Double
        /// "92.9", or a dash before the first class.
        public let number: String
        public let tone: Tone
        /// "Skip 3" or "Attend 2".
        public let advice: String

        public init(name: String, shortName: String, percent: Double, number: String, tone: Tone, advice: String) {
            self.name = name
            self.shortName = shortName
            self.percent = percent
            self.number = number
            self.tone = tone
            self.advice = advice
        }
    }

    public struct Lesson: Codable, Equatable, Sendable {
        public let hour: Int
        public let name: String
        public let shortName: String
        /// Minutes after midnight. Nil when the college's class times aren't known.
        public let start: Int?
        public let end: Int?
        /// Nil until Etlab has a mark for it.
        public let present: Bool?

        public init(hour: Int, name: String, shortName: String, start: Int?, end: Int?, present: Bool?) {
            self.hour = hour
            self.name = name
            self.shortName = shortName
            self.start = start
            self.end = end
            self.present = present
        }
    }

    public let percent: Double
    public let number: String
    public let tone: Tone
    /// "You can skip 3 classes".
    public let advice: String
    public let subjects: [Subject]
    /// Lessons by weekday, with 1 for Sunday as in `Calendar`.
    public let week: [Int: [Lesson]]
    public let updatedAt: Date
    /// When the timetable's attendance marks were fetched. They only belong to that day.
    public let marksFrom: Date
    /// Etlab turned down the saved login, so the numbers are getting old.
    public let stopped: Bool

    public init(
        percent: Double, number: String, tone: Tone, advice: String, subjects: [Subject],
        week: [Int: [Lesson]], updatedAt: Date, marksFrom: Date, stopped: Bool
    ) {
        self.percent = percent
        self.number = number
        self.tone = tone
        self.advice = advice
        self.subjects = subjects
        self.week = week
        self.updatedAt = updatedAt
        self.marksFrom = marksFrom
        self.stopped = stopped
    }

    /// The subject with the lowest attendance, leaving out those without classes yet.
    public var lowest: Subject? {
        subjects.filter { $0.tone != .none }.min { $0.percent < $1.percent }
    }

    /// Etlab's order. When more than `count` don't fit, the ones with the best attendance are left out.
    public func subjects(atMost count: Int) -> [Subject] {
        guard subjects.count > count else { return subjects }
        let worst = subjects.enumerated()
            .sorted { rank($0.element) < rank($1.element) }
            .prefix(count).map(\.offset)
        return worst.sorted().map { subjects[$0] }
    }

    private func rank(_ subject: Subject) -> Double {
        subject.tone == .none ? .infinity : subject.percent
    }

    public func lessons(on date: Date, calendar: Calendar = .gregorian) -> [Lesson] {
        let lessons = week[calendar.component(.weekday, from: date)] ?? []
        if calendar.isDate(marksFrom, inSameDayAs: date) { return lessons }
        return lessons.map {
            Lesson(hour: $0.hour, name: $0.name, shortName: $0.shortName, start: $0.start, end: $0.end, present: nil)
        }
    }

    /// The lessons that aren't over at `date`. Without class times, a marked lesson counts as over.
    public func lessonsLeft(at date: Date, calendar: Calendar = .gregorian) -> [Lesson] {
        let now = calendar.minutes(of: date)
        return lessons(on: date, calendar: calendar).filter { lesson in
            guard let end = lesson.end else { return lesson.present == nil }
            return now < end
        }
    }

    /// Every later moment today at which the widgets look different, and the start of tomorrow.
    public func changes(after date: Date, calendar: Calendar = .gregorian) -> [Date] {
        let midnight = calendar.startOfDay(for: date)
        let minutes = Set(lessons(on: date, calendar: calendar).flatMap { [$0.start, $0.end].compactMap { $0 } })
        let today = minutes.sorted().compactMap { calendar.date(bySettingHour: $0 / 60, minute: $0 % 60, second: 0, of: midnight) }
        return today.filter { $0 > date } + [calendar.date(byAdding: .day, value: 1, to: midnight)].compactMap { $0 }
    }
}

extension WidgetSnapshot.Lesson {
    public func isNow(_ date: Date, calendar: Calendar = .gregorian) -> Bool {
        guard let start, let end else { return false }
        return (start..<end).contains(calendar.minutes(of: date))
    }

    /// "9:30", or "P1" when the class times aren't known.
    public var startText: String {
        start.map(Self.clock) ?? "P\(hour)"
    }

    public var timeText: String {
        guard let start, let end else { return "Period \(hour)" }
        return "\(Self.clock(start)) – \(Self.clock(end))"
    }

    private static func clock(_ minutes: Int) -> String {
        let hour = minutes / 60
        return String(format: "%d:%02d", hour > 12 ? hour - 12 : hour, minutes % 60)
    }
}

extension Calendar {
    /// Etlab's dates are Gregorian, also on a phone that is set to another calendar.
    public static var gregorian: Calendar {
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = .current
        return calendar
    }

    func minutes(of date: Date) -> Int {
        component(.hour, from: date) * 60 + component(.minute, from: date)
    }
}
