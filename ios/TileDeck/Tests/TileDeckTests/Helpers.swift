import Foundation
import TileDeckShared
@testable import TileDeck

/// Made-up data and stand-ins. No test goes near Etlab, the keychain or the phone's notifications.
enum Demo {
    static let college = College.lbscek

    static func account(_ name: String = "demo") -> Account {
        Account(college: college, username: name, password: "demo")
    }

    static func subject(_ code: String, _ present: Int, _ total: Int, duty: Int? = nil) -> SubjectAttendance {
        SubjectAttendance(
            code: code, name: "Subject \(code)", present: present, total: total,
            percent: total > 0 ? Double(present) * 100 / Double(total) : 0,
            dutyPresent: duty, dutyTotal: duty == nil ? nil : total)
    }

    static func attendance(_ subjects: [SubjectAttendance], at date: Date = Date()) -> AttendanceResult {
        let present = subjects.reduce(0) { $0 + $1.present }, total = subjects.reduce(0) { $0 + $1.total }
        return AttendanceResult(
            subjects: subjects, totalPresent: present, totalHours: total,
            overallPercent: total > 0 ? Double(present) * 100 / Double(total) : 0, updatedAt: date)
    }

    static func date(_ text: String) -> Date {
        let format = DateFormatter()
        format.locale = Locale(identifier: "en_US_POSIX")
        format.calendar = Calendar(identifier: .gregorian)
        format.dateFormat = "yyyy-MM-dd HH:mm"
        return format.date(from: text)!
    }

    static func assignment(_ id: String, last: String, due: Bool = true) -> Assignment {
        Assignment(id: id, subject: "CST301 - FORMAL LANGUAGES", title: "Assignment \(id)", details: "", issued: "", lastDate: last, questionUrl: "", due: due, submitted: !due)
    }

    static func month(_ year: Int, _ month: Int) -> MonthAttendance {
        MonthAttendance(year: year, month: month, days: [], updatedAt: Date())
    }
}

/// Answers from closures, so a test can hold an answer back or make it fail.
actor FakeEtlab: EtlabSource {
    var attendance: @Sendable (Account) async throws -> EtlabFetch = { _ in
        EtlabFetch(attendance: Demo.attendance([Demo.subject("A", 8, 10)]), timetable: nil, semesterID: "30")
    }
    var month: @Sendable (Int, Int) async throws -> MonthAttendance = { Demo.month($0, $1) }
    var semesters: [Semester] = []
    var coursework: @Sendable () async throws -> Coursework = {
        Coursework(assignments: [], marks: Marks(sessionals: [:], internals: [], moduleTests: []), updatedAt: Date())
    }
    private(set) var attendanceCalls = 0

    func set(attendance: @escaping @Sendable (Account) async throws -> EtlabFetch) { self.attendance = attendance }
    func set(month: @escaping @Sendable (Int, Int) async throws -> MonthAttendance) { self.month = month }
    func set(semesters: [Semester]) { self.semesters = semesters }
    func set(coursework: @escaping @Sendable () async throws -> Coursework) { self.coursework = coursework }

    func fetchAttendance(account: Account) async throws -> EtlabFetch {
        attendanceCalls += 1
        return try await attendance(account)
    }
    func fetchMonth(account: Account, year: Int, month: Int) async throws -> MonthAttendance { try await self.month(year, month) }
    func fetchCoursework(account: Account) async throws -> Coursework { try await coursework() }
    func fetchSemesters(account: Account) async throws -> [Semester] { semesters }
    func fetchSemesterAttendance(account: Account, semesterID: String) async throws -> AttendanceResult {
        Demo.attendance([Demo.subject("OLD\(semesterID)", 5, 10)])
    }
    func fetchSemesterMarks(account: Account, semesterID: String) async throws -> Coursework {
        let mark = MarkItem(subject: "Old", obtained: "10", max: "20", exam: "")
        return Coursework(assignments: [], marks: Marks(sessionals: [:], internals: [mark], moduleTests: []), updatedAt: Date())
    }
    func clearSession() async {}
}

actor FakeNotices: NoticeCenter {
    var allowed = true
    private(set) var sent: [Notice] = []
    private(set) var reminders: [Notice] = []

    func refuse() { allowed = false }
    func askPermission() async -> Bool { allowed }
    func send(_ notices: [Notice]) async { sent += notices }
    func schedule(_ reminders: [Notice]) async { self.reminders = reminders }
    func removeAll() async { reminders = [] }
}

/// Lets a test decide when a request is answered.
actor Latch {
    private var isOpen = false
    private var waiting: [CheckedContinuation<Void, Never>] = []

    func wait() async {
        if !isOpen { await withCheckedContinuation { waiting.append($0) } }
    }

    func open() {
        isOpen = true
        waiting.forEach { $0.resume() }
        waiting = []
    }
}

@MainActor
final class Phone {
    let etlab = FakeEtlab()
    let notices = FakeNotices()
    let defaults: UserDefaults
    var saved: Account?
    var widgets: WidgetSnapshot?

    init(signedIn: Bool = true) {
        let name = "tests-\(UUID().uuidString)"
        defaults = UserDefaults(suiteName: name)!
        saved = signedIn ? Demo.account() : nil
    }

    func start() -> AppStore {
        AppStore(
            client: etlab, defaults: defaults,
            vault: AccountVault(load: { self.saved }, save: { self.saved = $0 }, delete: { self.saved = nil }),
            notices: notices, publish: { self.widgets = $0 })
    }
}
