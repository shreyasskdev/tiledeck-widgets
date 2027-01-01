import Foundation
import Observation
import Security

enum KeychainHelper {
    private static let service = "io.github.shreyasskdev.tiledeck"
    private static let accountKey = "etlab.account"

    static func saveAccount(_ account: Account) {
        guard let data = try? JSONEncoder().encode(account) else { return }
        let query: [String: Any] = [
            kSecClass as String: kSecClassGenericPassword,
            kSecAttrService as String: service,
            kSecAttrAccount as String: accountKey,
        ]
        SecItemDelete(query as CFDictionary)
        var addQuery = query
        addQuery[kSecValueData as String] = data
        addQuery[kSecAttrAccessible as String] = kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly
        SecItemAdd(addQuery as CFDictionary, nil)
    }

    static func loadAccount() -> Account? {
        let query: [String: Any] = [
            kSecClass as String: kSecClassGenericPassword,
            kSecAttrService as String: service,
            kSecAttrAccount as String: accountKey,
            kSecReturnData as String: true,
            kSecMatchLimit as String: kSecMatchLimitOne,
        ]
        var result: AnyObject?
        let status = SecItemCopyMatching(query as CFDictionary, &result)
        guard status == errSecSuccess, let data = result as? Data else { return nil }
        return try? JSONDecoder().decode(Account.self, from: data)
    }

    static func deleteAccount() {
        let query: [String: Any] = [
            kSecClass as String: kSecClassGenericPassword,
            kSecAttrService as String: service,
            kSecAttrAccount as String: accountKey,
        ]
        SecItemDelete(query as CFDictionary)
    }
}

@MainActor
@Observable
final class AppStore {
    var account: Account?
    var attendance: AttendanceResult?
    var timetable: TimetableResult?
    var coursework: Coursework?
    var monthCache: [String: MonthAttendance] = [:]

    var isSigningIn = false
    var isRefreshing = false
    var isLoadingMonth = false
    var isLoadingCoursework = false
    var loginRejected = false

    var errorMessage: String?
    var calendarError: String?
    var courseworkError: String?

    var cutoffs: Cutoffs {
        didSet { savePrefs() }
    }
    var includeDutyLeave: Bool {
        didSet { savePrefs() }
    }
    var shortNames: [String: String] {
        didSet { savePrefs() }
    }

    private static let attendanceForegroundMaxAge: TimeInterval = 5 * 60
    private static let courseworkMaxAge: TimeInterval = 30 * 60

    private let client = EtlabClient()
    private let defaults = UserDefaults.standard
    private var skipNextLaunchRefresh = false

    private enum Keys {
        static let attendance = "tiledeck.cache.attendance"
        static let timetable = "tiledeck.cache.timetable"
        static let coursework = "tiledeck.cache.coursework"
        static let loginRejected = "tiledeck.auth.loginRejected"
        static let cutoffs = "tiledeck.prefs.cutoffs"
        static let dutyLeave = "tiledeck.prefs.dutyLeave"
        static let shortNames = "tiledeck.prefs.shortNames"
    }

    init() {
        if let data = defaults.data(forKey: Keys.cutoffs),
           let saved = try? JSONDecoder().decode(Cutoffs.self, from: data) {
            self.cutoffs = saved
        } else {
            self.cutoffs = Cutoffs()
        }
        self.includeDutyLeave = defaults.object(forKey: Keys.dutyLeave) as? Bool ?? true
        if let data = defaults.data(forKey: Keys.shortNames),
           let saved = try? JSONDecoder().decode([String: String].self, from: data) {
            self.shortNames = saved
        } else {
            self.shortNames = [:]
        }

        self.account = KeychainHelper.loadAccount()
        self.loginRejected = self.account != nil && defaults.bool(forKey: Keys.loginRejected)
        if self.loginRejected {
            self.errorMessage = "Etlab rejected your saved password. Sign out and sign in again to resume refreshing."
        }
        if let data = defaults.data(forKey: Keys.attendance) {
            self.attendance = try? JSONDecoder().decode(AttendanceResult.self, from: data)
        }
        if let data = defaults.data(forKey: Keys.timetable) {
            self.timetable = try? JSONDecoder().decode(TimetableResult.self, from: data)
        }
        if let data = defaults.data(forKey: Keys.coursework) {
            self.coursework = try? JSONDecoder().decode(Coursework.self, from: data)
        }
    }

    var displayedAttendance: AttendanceResult? {
        attendance?.view(includeDutyLeave: includeDutyLeave)
    }

    func shortName(for subject: SubjectAttendance) -> String {
        TextFormat.shortName(name: subject.name, code: subject.code, custom: shortNames)
    }

    func setShortName(_ value: String, for code: String) {
        let key = code.trimmingCharacters(in: .whitespaces).uppercased()
        let cleaned = value.trimmingCharacters(in: .whitespaces)
        if cleaned.isEmpty {
            shortNames.removeValue(forKey: key)
        } else {
            shortNames[key] = cleaned
        }
    }

    func signIn(college: College, username: String, password: String) async {
        let trimmedUser = username.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmedUser.isEmpty, !password.isEmpty else {
            errorMessage = "Enter your username and password."
            return
        }
        isSigningIn = true
        errorMessage = nil
        defer { isSigningIn = false }

        let candidate = Account(college: college, username: trimmedUser, password: password)
        do {
            let result = try await client.fetchAttendance(account: candidate)
            KeychainHelper.saveAccount(candidate)
            account = candidate
            loginRejected = false
            defaults.removeObject(forKey: Keys.loginRejected)
            skipNextLaunchRefresh = true
            attendance = result.attendance
            timetable = result.timetable
            saveCache()
        } catch {
            errorMessage = error.localizedDescription
        }
    }

    func signOut() async {
        await client.clearSession()
        KeychainHelper.deleteAccount()
        account = nil
        attendance = nil
        timetable = nil
        coursework = nil
        monthCache = [:]
        loginRejected = false
        skipNextLaunchRefresh = false
        errorMessage = nil
        calendarError = nil
        courseworkError = nil
        defaults.removeObject(forKey: Keys.loginRejected)
        defaults.removeObject(forKey: Keys.attendance)
        defaults.removeObject(forKey: Keys.timetable)
        defaults.removeObject(forKey: Keys.coursework)
    }

    func refreshOnOpen() async {
        if skipNextLaunchRefresh {
            skipNextLaunchRefresh = false
            return
        }
        await refreshAttendance()
    }

    func refreshOnForeground() async {
        guard account != nil, !loginRejected else { return }
        if let attendance, Date().timeIntervalSince(attendance.updatedAt) < Self.attendanceForegroundMaxAge {
            return
        }
        await refreshAttendance()
    }

    func refreshAttendance() async {
        guard let account, !loginRejected, !isRefreshing else { return }
        isRefreshing = true
        errorMessage = nil
        defer { isRefreshing = false }

        do {
            let result = try await client.fetchAttendance(account: account)
            attendance = result.attendance
            if let tt = result.timetable { timetable = tt }
            saveCache()
        } catch {
            errorMessage = handleError(error)
        }
    }

    func loadMonth(year: Int, month: Int, force: Bool = false) async {
        guard let account, !loginRejected else { return }
        let key = "\(year)-\(month)"
        if !force, monthCache[key] != nil { return }
        isLoadingMonth = true
        calendarError = nil
        defer { isLoadingMonth = false }

        do {
            let result = try await client.fetchMonth(account: account, year: year, month: month)
            monthCache[key] = result
        } catch {
            calendarError = handleError(error)
        }
    }

    func loadCoursework(force: Bool = false) async {
        guard let account, !loginRejected, !isLoadingCoursework else { return }
        if !force, let cw = coursework, Date().timeIntervalSince(cw.updatedAt) < Self.courseworkMaxAge { return }
        isLoadingCoursework = true
        courseworkError = nil
        defer { isLoadingCoursework = false }

        do {
            let result = try await client.fetchCoursework(account: account)
            coursework = result
            if let data = try? JSONEncoder().encode(result) {
                defaults.set(data, forKey: Keys.coursework)
            }
        } catch {
            courseworkError = handleError(error)
        }
    }

    private func handleError(_ error: Error) -> String {
        if let etlabError = error as? EtlabError, etlabError.isRejectedLogin {
            loginRejected = true
            defaults.set(true, forKey: Keys.loginRejected)
            Task { await client.clearSession() }
            return "\(etlabError.localizedDescription) Sign out and sign in again to resume refreshing."
        }
        return error.localizedDescription
    }

    func todaySchedule(now: Date = Date()) -> (items: [TodayScheduleItem], message: String?) {
        guard let account, let raw = timetable else {
            return ([], "Timetable unavailable")
        }
        guard let dayKey = etlabDayKey(now) else {
            return ([], "No classes today")
        }
        let fresh = raw.forDay(now)
        guard let row = fresh.timetable.first(where: { $0.day == dayKey }) else {
            return ([], "No classes today")
        }
        let times = College.periodTimes[account.college.id]
        let cal = Calendar.current
        let nowMinutes = cal.component(.hour, from: now) * 60 + cal.component(.minute, from: now)

        let items = row.subjects
            .filter { period in
                let (_, name) = TextFormat.splitSubject(period.subject)
                let isFree = name.isEmpty || name.lowercased().hasPrefix("free")
                let inRange = times.map { period.hour >= 1 && period.hour <= $0.count } ?? (period.hour > 0)
                return !isFree && inRange
            }
            .sorted { $0.hour < $1.hour }
            .map { period -> TodayScheduleItem in
                let (code, rawName) = TextFormat.splitSubject(period.subject)
                let name = TextFormat.readable(rawName)
                let timeSlot = times.flatMap { $0.indices.contains(period.hour - 1) ? $0[period.hour - 1] : nil }
                let timeText: String
                let isNow: Bool
                let isOver: Bool
                let mark = (period.attendanceStatus ?? "").lowercased()

                if let slot = timeSlot,
                   let startMin = TextFormat.minutesFromMidnight(slot.start),
                   let endMin = TextFormat.minutesFromMidnight(slot.end) {
                    let s12 = TextFormat.twelveHour(slot.start)
                    let e12 = TextFormat.twelveHour(slot.end)
                    isNow = nowMinutes >= startMin && nowMinutes <= endMin
                    isOver = nowMinutes > endMin
                    timeText = isNow ? "Now · until \(e12)" : "\(s12) – \(e12)"
                } else {
                    isNow = false
                    isOver = !mark.isEmpty
                    timeText = "Period \(period.hour)"
                }

                return TodayScheduleItem(
                    hour: period.hour,
                    code: code,
                    name: name,
                    timeText: timeText,
                    isNow: isNow,
                    isOver: isOver,
                    isPresent: mark == "present",
                    isAbsent: mark.contains("absent")
                )
            }

        if items.isEmpty { return ([], "No classes today") }
        let left = items.filter { !$0.isOver }
        return (items, left.isEmpty ? "No more classes today" : nil)
    }

    private func saveCache() {
        if let attendance, let data = try? JSONEncoder().encode(attendance) {
            defaults.set(data, forKey: Keys.attendance)
        }
        if let timetable, let data = try? JSONEncoder().encode(timetable) {
            defaults.set(data, forKey: Keys.timetable)
        }
    }

    private func savePrefs() {
        if let data = try? JSONEncoder().encode(cutoffs) {
            defaults.set(data, forKey: Keys.cutoffs)
        }
        defaults.set(includeDutyLeave, forKey: Keys.dutyLeave)
        if let data = try? JSONEncoder().encode(shortNames) {
            defaults.set(data, forKey: Keys.shortNames)
        }
    }
}
