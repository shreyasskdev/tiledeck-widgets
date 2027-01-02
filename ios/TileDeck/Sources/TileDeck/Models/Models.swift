import Foundation
import TileDeckShared

struct Account: Codable, Equatable, Sendable {
    let college: College
    let username: String
    let password: String

    var ownerKey: String { "\(college.id)/\(username)" }
}

// MARK: - Attendance & Advice

struct Cutoffs: Codable, Equatable, Sendable {
    static let safeRange = 50...95
    /// 100% can't be reached again after one missed class, so there would be no advice to give.
    static let highest = 99

    var safe: Int = 75
    var excellent: Int = 85

    /// Within the allowed ranges, and with excellent never below safe.
    var valid: Cutoffs {
        let safe = min(max(safe, Self.safeRange.lowerBound), Self.safeRange.upperBound)
        return Cutoffs(safe: safe, excellent: min(max(excellent, safe), Self.highest))
    }
}

enum Standing: String, Sendable {
    case noClasses
    case critical
    case atLimit
    case safe
    case excellent
}

struct AttendanceAdvice: Sendable {
    let standing: Standing
    let neededForSafe: Int
    let canSkip: Int
    let neededForExcellent: Int
    let canSkipExcellent: Int

    var shortText: String {
        switch standing {
        case .noClasses: "No classes"
        case .critical: "Attend \(neededForSafe)"
        case .atLimit: "Don't skip"
        case .safe, .excellent: "Skip \(canSkip)"
        }
    }

    var longText: String {
        switch standing {
        case .noClasses: "No classes yet"
        case .critical: neededForSafe == 1 ? "Attend the next class" : "Attend the next \(neededForSafe) classes"
        case .atLimit: "Don't skip the next class"
        case .safe, .excellent: canSkip == 1 ? "You can skip 1 class" : "You can skip \(canSkip) classes"
        }
    }
}

func adviseAttendance(present: Int, total: Int, cutoffs: Cutoffs) -> AttendanceAdvice {
    let cutoffs = cutoffs.valid
    guard total > 0 else {
        return AttendanceAdvice(standing: .noClasses, neededForSafe: 0, canSkip: 0, neededForExcellent: 0, canSkipExcellent: 0)
    }
    let needSafe = classesNeeded(present: present, total: total, percent: cutoffs.safe)
    let skipSafe = classesToSpare(present: present, total: total, percent: cutoffs.safe)
    let needExc = classesNeeded(present: present, total: total, percent: cutoffs.excellent)
    let skipExc = classesToSpare(present: present, total: total, percent: cutoffs.excellent)

    let standing: Standing
    if needSafe > 0 {
        standing = .critical
    } else if needExc == 0 {
        standing = .excellent
    } else if skipSafe == 0 {
        standing = .atLimit
    } else {
        standing = .safe
    }

    return AttendanceAdvice(
        standing: standing,
        neededForSafe: needSafe,
        canSkip: skipSafe,
        neededForExcellent: needExc,
        canSkipExcellent: skipExc
    )
}

func classesNeeded(present: Int, total: Int, percent: Int) -> Int {
    let shortfall = percent * total - 100 * present
    guard shortfall > 0 else { return 0 }
    // One missed class puts 100% out of reach. Cutoffs stop at 99 for that reason.
    let gain = max(100 - percent, 1)
    return (shortfall + gain - 1) / gain
}

func classesToSpare(present: Int, total: Int, percent: Int) -> Int {
    guard percent > 0 else { return 0 }
    return max(0, (100 * present - percent * total) / percent)
}

struct SubjectAttendance: Identifiable, Codable, Equatable, Sendable {
    var id: String { code }
    let code: String
    let name: String
    let present: Int
    let total: Int
    let percent: Double
    let dutyPresent: Int?
    let dutyTotal: Int?

    var noClassesYet: Bool { total <= 0 && percent <= 0 }
}

struct AttendanceResult: Codable, Equatable, Sendable {
    let subjects: [SubjectAttendance]
    let totalPresent: Int
    let totalHours: Int
    let overallPercent: Double
    let updatedAt: Date

    var hasDutyLeave: Bool {
        subjects.contains { $0.dutyTotal != nil && $0.dutyPresent != $0.present }
    }

    var noClassesYet: Bool { totalHours <= 0 && overallPercent <= 0 }

    func view(includeDutyLeave: Bool) -> AttendanceResult {
        guard includeDutyLeave, subjects.contains(where: { $0.dutyTotal != nil }) else {
            return self
        }
        let adjusted = subjects.map { s -> SubjectAttendance in
            guard let dp = s.dutyPresent, let dt = s.dutyTotal else { return s }
            let pct = dt > 0 ? (Double(dp) * 100.0 / Double(dt)) : 0.0
            return SubjectAttendance(
                code: s.code,
                name: s.name,
                present: dp,
                total: dt,
                percent: pct,
                dutyPresent: s.dutyPresent,
                dutyTotal: s.dutyTotal
            )
        }
        let present = adjusted.reduce(0) { $0 + $1.present }
        let total = adjusted.reduce(0) { $0 + $1.total }
        let pct = total > 0 ? (Double(present) * 100.0 / Double(total)) : 0.0
        return AttendanceResult(
            subjects: adjusted,
            totalPresent: present,
            totalHours: total,
            overallPercent: pct,
            updatedAt: updatedAt
        )
    }
}

// MARK: - Timetable

struct TimetablePeriod: Identifiable, Codable, Equatable, Sendable {
    var id: String { "\(hour)-\(subject)" }
    let hour: Int
    let subject: String
    let attendanceStatus: String?
}

struct TimetableDay: Identifiable, Codable, Equatable, Sendable {
    var id: String { day }
    let day: String
    let subjects: [TimetablePeriod]

    /// The periods with a class in them, in order, and the subject's readable name.
    func lessons(times: [(start: String, end: String)]?) -> [(period: TimetablePeriod, name: String)] {
        subjects
            .filter { period in
                let name = TextFormat.splitSubject(period.subject).name
                let isFree = name.isEmpty || name.lowercased().hasPrefix("free")
                return !isFree && period.hour > 0 && period.hour <= times?.count ?? .max
            }
            .sorted { $0.hour < $1.hour }
            .map { ($0, TextFormat.readable(TextFormat.splitSubject($0.subject).name)) }
    }
}

struct TimetableResult: Codable, Equatable, Sendable {
    let timetable: [TimetableDay]
    let updatedAt: Date

    func forDay(_ date: Date = Date(), calendar: Calendar = .gregorian) -> TimetableResult {
        if calendar.isDate(updatedAt, inSameDayAs: date) { return self }
        return TimetableResult(
            timetable: timetable.map { day in
                TimetableDay(
                    day: day.day,
                    subjects: day.subjects.map {
                        TimetablePeriod(hour: $0.hour, subject: $0.subject, attendanceStatus: nil)
                    }
                )
            },
            updatedAt: updatedAt
        )
    }
}

struct TodayScheduleItem: Identifiable, Sendable {
    var id: Int { hour }
    let hour: Int
    let name: String
    let timeText: String
    let isNow: Bool
    let isOver: Bool
    let isPresent: Bool
    let isAbsent: Bool
}

// MARK: - Calendar / Monthly Attendance

struct PeriodRecord: Identifiable, Codable, Equatable, Sendable {
    var id: String { "\(hour)-\(subject)" }
    let hour: Int
    let subject: String
    let present: Bool
    let topics: [String]
}

struct DayRecord: Identifiable, Codable, Equatable, Sendable {
    var id: String { date }
    let date: String
    let holiday: Bool
    let periods: [PeriodRecord]
    let scheduled: Int?

    var missed: Int { periods.filter { !$0.present }.count }
    var missedAll: Bool { !holiday && !periods.isEmpty && missed == periods.count }
}

struct MonthAttendance: Codable, Equatable, Sendable {
    let year: Int
    let month: Int
    let days: [DayRecord]
    let updatedAt: Date

    func day(_ dayNumber: Int) -> DayRecord? {
        let key = String(format: "%04d-%02d-%02d", year, month, dayNumber)
        return days.first { $0.date == key }
    }

    var recorded: Int { days.reduce(0) { $0 + $1.periods.count } }
    var missed: Int { days.reduce(0) { $0 + $1.missed } }
    var fullDaysMissed: Int { days.filter(\.missedAll).count }
}

// MARK: - Coursework

struct Assignment: Identifiable, Codable, Equatable, Sendable {
    let id: String
    let subject: String
    let title: String
    let details: String
    let issued: String
    let lastDate: String
    let questionUrl: String
    let due: Bool
    let submitted: Bool

    var lastDay: Date? { parseEtlabDate(lastDate) }
}

struct MarkItem: Identifiable, Codable, Equatable, Sendable {
    var id: String { "\(exam)-\(subject)-\(obtained)-\(max)" }
    let subject: String
    let obtained: String
    let max: String
    let exam: String
}

struct Marks: Codable, Equatable, Sendable {
    let sessionals: [Int: [MarkItem]]
    let internals: [MarkItem]
    let moduleTests: [MarkItem]
}

struct Coursework: Codable, Equatable, Sendable {
    let assignments: [Assignment]
    let marks: Marks
    let updatedAt: Date
}

// MARK: - Formatting Helpers

enum TextFormat {
    private static let smallWords: Set<String> = ["and", "of", "the", "for", "to", "in", "on", "with", "a", "an"]

    static func percent(_ value: Double) -> String {
        let text = String(format: "%.1f", locale: Locale(identifier: "en_US_POSIX"), value)
        return text == "100.0" ? "100" : text
    }

    static func readable(_ raw: String) -> String {
        let trimmed = raw.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty else { return "" }
        if trimmed.range(of: "[a-z]", options: .regularExpression) != nil {
            return trimmed
        }
        let romanOrDigit = try? NSRegularExpression(pattern: "^[IVX]+$|\\d")
        return trimmed.split(whereSeparator: \.isWhitespace).enumerated().map { index, slice in
            let word = String(slice)
            let lower = word.lowercased()
            if index > 0 && smallWords.contains(lower) {
                return lower
            }
            let range = NSRange(word.startIndex..<word.endIndex, in: word)
            if romanOrDigit?.firstMatch(in: word, range: range) != nil {
                return word
            }
            return lower.prefix(1).uppercased() + lower.dropFirst()
        }.joined(separator: " ")
    }

    static func shortName(name: String, code: String, custom: [String: String] = [:]) -> String {
        let upperCode = code.trimmingCharacters(in: .whitespacesAndNewlines).uppercased()
        if let override = custom[upperCode], !override.trimmingCharacters(in: .whitespaces).isEmpty {
            return override.trimmingCharacters(in: .whitespaces)
        }
        let isLab = name.range(of: "\\blab(oratory)?\\b", options: [.regularExpression, .caseInsensitive]) != nil
        let withoutLab = name.replacingOccurrences(of: "\\blab(oratory)?\\b", with: " ", options: [.regularExpression, .caseInsensitive])
        let words = withoutLab.split(whereSeparator: \.isWhitespace).enumerated().compactMap { index, slice -> String? in
            let w = String(slice)
            if index == 0 || !smallWords.contains(w.lowercased()) { return w }
            return nil
        }
        let base: String
        if words.count == 1 {
            base = String(words[0].prefix(3))
        } else {
            base = words.compactMap(\.first).map(String.init).joined().prefix(5).description
        }
        return (base.uppercased() + (isLab ? " LAB" : "")).trimmingCharacters(in: .whitespaces)
    }

    static func splitSubject(_ raw: String) -> (code: String, name: String) {
        let parts = raw.components(separatedBy: " - ")
        if parts.count >= 2 {
            let candidate = parts[0].trimmingCharacters(in: .whitespaces)
            let isCode = (1...14).contains(candidate.count)
                && candidate.contains(where: \.isNumber)
                && candidate.allSatisfy { $0.isLetter || $0.isNumber || $0 == " " }
            if isCode {
                let rest = parts.dropFirst().joined(separator: " - ")
                let clean = rest.components(separatedBy: "[").first?.trimmingCharacters(in: .whitespaces) ?? rest
                return (candidate.uppercased(), clean)
            }
        }
        let clean = raw.components(separatedBy: "[").first?.trimmingCharacters(in: .whitespaces) ?? raw
        return ("", clean)
    }

    static func twelveHour(_ clock: String) -> String {
        let parts = clock.split(separator: ":")
        guard let h = parts.first.flatMap({ Int($0) }), parts.count == 2 else { return clock }
        let hour12 = h > 12 ? h - 12 : (h == 0 ? 12 : h)
        return "\(hour12):\(parts[1])"
    }

    static func minutesFromMidnight(_ clock: String) -> Int? {
        let parts = clock.split(separator: ":")
        guard parts.count == 2, let h = Int(parts[0]), let m = Int(parts[1]) else { return nil }
        return h * 60 + m
    }

    static func plainText(fromHTML html: String) -> String {
        var text = html
            .replacingOccurrences(of: "(?i)<br\\s*/?>|</p>|</li>|</div>", with: "\n", options: .regularExpression)
            .replacingOccurrences(of: "<[^>]+>", with: "", options: .regularExpression)
        for (entity, value) in [("&nbsp;", " "), ("&lt;", "<"), ("&gt;", ">"), ("&quot;", "\""), ("&#39;", "'"), ("&amp;", "&")] {
            text = text.replacingOccurrences(of: entity, with: value)
        }
        text = text.replacingOccurrences(of: "[ \\t]+", with: " ", options: .regularExpression)
        text = text.replacingOccurrences(of: "\\s*\\n\\s*", with: "\n", options: .regularExpression)
        return text.trimmingCharacters(in: .whitespacesAndNewlines)
    }
}

func parseEtlabDate(_ raw: String) -> Date? {
    let trimmed = raw.trimmingCharacters(in: .whitespacesAndNewlines)
    let calendar = Calendar.gregorian

    if let regex = try? NSRegularExpression(pattern: "^(\\d{4})-(\\d{1,2})-(\\d{1,2})"),
       let match = regex.firstMatch(in: trimmed, range: NSRange(trimmed.startIndex..<trimmed.endIndex, in: trimmed)),
       let yr = Range(match.range(at: 1), in: trimmed),
       let mr = Range(match.range(at: 2), in: trimmed),
       let dr = Range(match.range(at: 3), in: trimmed),
       let y = Int(trimmed[yr]), let m = Int(trimmed[mr]), let d = Int(trimmed[dr]) {
        return calendar.date(from: DateComponents(year: y, month: m, day: d))
    }

    if let regex = try? NSRegularExpression(pattern: "^(\\d{1,2})[/-](\\d{1,2})[/-](\\d{4})"),
       let match = regex.firstMatch(in: trimmed, range: NSRange(trimmed.startIndex..<trimmed.endIndex, in: trimmed)),
       let dr = Range(match.range(at: 1), in: trimmed),
       let mr = Range(match.range(at: 2), in: trimmed),
       let yr = Range(match.range(at: 3), in: trimmed),
       let d = Int(trimmed[dr]), let m = Int(trimmed[mr]), let y = Int(trimmed[yr]) {
        return calendar.date(from: DateComponents(year: y, month: m, day: d))
    }
    return nil
}

func isoDateString(_ date: Date, calendar: Calendar = .gregorian) -> String {
    let c = calendar.dateComponents([.year, .month, .day], from: date)
    return String(format: "%04d-%02d-%02d", c.year ?? 0, c.month ?? 0, c.day ?? 0)
}

/// Etlab's names for the weekdays, by their number in `Calendar`.
private let etlabDayKeys = [2: "M", 3: "T", 4: "W", 5: "Th", 6: "F"]

func etlabDayKey(_ date: Date, calendar: Calendar = .gregorian) -> String? {
    etlabDayKeys[calendar.component(.weekday, from: date)]
}

func etlabWeekday(_ key: String) -> Int? {
    etlabDayKeys.first { $0.value == key }?.key
}

/// "Updated just now", "Updated 12 min ago", and the day once it wasn't today.
func updatedText(_ date: Date, now: Date = Date(), calendar: Calendar = .gregorian) -> String {
    let minutes = Int(now.timeIntervalSince(date) / 60)
    if minutes < 1 { return "Updated just now" }
    if minutes < 60 { return "Updated \(minutes) min ago" }
    let time = date.formatted(date: .omitted, time: .shortened)
    if calendar.isDate(date, inSameDayAs: now) { return "Updated at \(time)" }
    if let yesterday = calendar.date(byAdding: .day, value: -1, to: now), calendar.isDate(date, inSameDayAs: yesterday) {
        return "Updated yesterday at \(time)"
    }
    return "Updated \(date.formatted(.dateTime.day().month(.abbreviated))) at \(time)"
}
