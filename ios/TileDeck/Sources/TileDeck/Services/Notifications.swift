import Foundation
import UserNotifications

/// Which notifications the student asked for. All off until they turn one on.
struct NotificationPrefs: Codable, Equatable, Sendable {
    var absences = false
    var lowAttendance = false
    var assignments = false

    var any: Bool { absences || lowAttendance || assignments }
}

struct Notice: Equatable, Sendable {
    let id: String
    let title: String
    let body: String
    /// Nil for right away.
    var date: Date?
}

/// What is worth telling after a background refresh, by comparing with what was known before.
func attendanceNotices(old: AttendanceResult?, new: AttendanceResult, cutoffs: Cutoffs, prefs: NotificationPrefs) -> [Notice] {
    guard let old else { return [] }
    let before = Dictionary(old.subjects.map { ($0.code, $0) }, uniquingKeysWith: { first, _ in first })
    // A new semester has other subjects, so there is nothing to compare.
    let known = new.subjects.compactMap { subject in before[subject.code].map { (old: $0, new: subject) } }
    var notices: [Notice] = []

    if prefs.absences {
        // Totals that went down were corrected by the college, which isn't an absence.
        let missed = known.filter { $0.new.total > $0.old.total && $0.new.total - $0.new.present > $0.old.total - $0.old.present }
        if let first = missed.first {
            let names = missed.map(\.new.name).formatted(.list(type: .and).locale(Locale(identifier: "en_US")))
            notices.append(Notice(
                id: "absence",
                title: "Marked absent",
                body: missed.count == 1 ? "\(names) is now at \(TextFormat.percent(first.new.percent))%." : "You were marked absent in \(names)."
            ))
        }
    }
    if prefs.lowAttendance {
        let safe = Double(cutoffs.safe)
        for (old, new) in known where !old.noClassesYet && old.percent >= safe && new.percent < safe {
            let advice = adviseAttendance(present: new.present, total: new.total, cutoffs: cutoffs)
            notices.append(Notice(
                id: "low-\(new.code)",
                title: "\(new.name) is below \(cutoffs.safe)%",
                body: "It's at \(TextFormat.percent(new.percent))%. \(advice.longText)."
            ))
        }
    }
    return notices
}

/// A reminder at 6 pm on the day before each assignment that is still due.
func assignmentNotices(_ assignments: [Assignment], now: Date, prefs: NotificationPrefs, calendar: Calendar = .gregorian) -> [Notice] {
    guard prefs.assignments else { return [] }
    return assignments.filter(\.due).compactMap { assignment in
        guard let day = assignment.lastDay,
              let eve = calendar.date(byAdding: .day, value: -1, to: day),
              let date = calendar.date(bySettingHour: 18, minute: 0, second: 0, of: eve),
              date > now else { return nil }
        let subject = TextFormat.readable(TextFormat.splitSubject(assignment.subject).name)
        return Notice(
            id: "assignment-\(assignment.id)-\(assignment.lastDate)",
            title: "Assignment due tomorrow",
            body: subject.isEmpty ? assignment.title : "\(assignment.title), \(subject)",
            date: date
        )
    }
}

/// Hands notices to the phone. A protocol so that tests don't need permission.
protocol NoticeCenter: Sendable {
    func askPermission() async -> Bool
    func send(_ notices: [Notice]) async
    /// Replaces every reminder that is still waiting.
    func schedule(_ reminders: [Notice]) async
    func removeAll() async
}

struct SystemNoticeCenter: NoticeCenter {
    private var center: UNUserNotificationCenter { .current() }

    func askPermission() async -> Bool {
        (try? await center.requestAuthorization(options: [.alert, .sound])) ?? false
    }

    func send(_ notices: [Notice]) async {
        for notice in notices { await add(notice) }
    }

    func schedule(_ reminders: [Notice]) async {
        center.removeAllPendingNotificationRequests()
        // iOS keeps at most 64 waiting notifications.
        for reminder in reminders.sorted(by: { ($0.date ?? .distantPast) < ($1.date ?? .distantPast) }).prefix(60) {
            await add(reminder)
        }
    }

    func removeAll() async {
        center.removeAllPendingNotificationRequests()
        center.removeAllDeliveredNotifications()
    }

    private func add(_ notice: Notice) async {
        let content = UNMutableNotificationContent()
        content.title = notice.title
        content.body = notice.body
        content.sound = .default
        let trigger = notice.date.map {
            UNCalendarNotificationTrigger(
                dateMatching: Calendar.gregorian.dateComponents([.year, .month, .day, .hour, .minute], from: $0), repeats: false)
        }
        try? await center.add(UNNotificationRequest(identifier: notice.id, content: content, trigger: trigger))
    }
}
