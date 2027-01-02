import Foundation
import Observation
import TileDeckShared
import WidgetKit

@MainActor
@Observable
final class AppStore {
    private(set) var account: Account?
    private(set) var attendance: AttendanceResult?
    private(set) var timetable: TimetableResult?
    private(set) var coursework: Coursework?
    private(set) var monthCache: [String: MonthAttendance] = [:]

    private(set) var isSigningIn = false
    private(set) var isRefreshing = false
    private(set) var isLoadingCoursework = false
    private(set) var loadingMonths: Set<String> = []
    private(set) var loginRejected = false

    var errorMessage: String?
    var courseworkError: String?
    /// By month, because an answer can arrive after the student moved on to another month.
    var monthErrors: [String: String] = [:]

    /// Every semester up to the current one, newest first. Empty until Etlab's list has been read.
    private(set) var semesters: [Semester] = []
    /// An earlier semester the student is looking at, or nil for the current one.
    private(set) var pastSemester: Semester?
    private(set) var pastAttendance: [String: AttendanceResult] = [:]
    private(set) var pastMarks: [String: Coursework] = [:]
    private(set) var isLoadingPast = false
    var pastError: String?

    var cutoffs: Cutoffs {
        didSet {
            if cutoffs != cutoffs.valid { cutoffs = cutoffs.valid }
            savePrefs()
        }
    }
    var includeDutyLeave: Bool {
        didSet { savePrefs() }
    }
    private(set) var shortNames: [String: String] {
        didSet { savePrefs() }
    }
    private(set) var notificationPrefs: NotificationPrefs {
        didSet { savePrefs() }
    }
    /// The phone's own settings don't let TileDeck send notifications.
    var notificationsBlocked = false

    private static let attendanceForegroundMaxAge: TimeInterval = 5 * 60
    private static let courseworkMaxAge: TimeInterval = 30 * 60
    private static let monthMaxAge: TimeInterval = 30 * 60

    private let client: any EtlabSource
    private let defaults: UserDefaults
    private let vault: AccountVault
    private let notices: any NoticeCenter
    private let publish: (WidgetSnapshot?) -> Void

    private var skipNextLaunchRefresh = false
    /// Changes with every sign-in and sign-out, so that a late answer isn't saved for the wrong student.
    private var signInID = 0
    private var currentSemesterID = ""
    private var semestersAskedFor: String?
    private var published: WidgetSnapshot?

    private enum Keys {
        static let attendance = "tiledeck.cache.attendance"
        static let timetable = "tiledeck.cache.timetable"
        static let coursework = "tiledeck.cache.coursework"
        static let semesters = "tiledeck.cache.semesters"
        static let currentSemester = "tiledeck.cache.currentSemester"
        static let loginRejected = "tiledeck.auth.loginRejected"
        static let cutoffs = "tiledeck.prefs.cutoffs"
        static let dutyLeave = "tiledeck.prefs.dutyLeave"
        static let shortNames = "tiledeck.prefs.shortNames"
        static let notifications = "tiledeck.prefs.notifications"
    }

    init(
        client: any EtlabSource = EtlabClient(),
        defaults: UserDefaults = .standard,
        vault: AccountVault = .keychain,
        notices: any NoticeCenter = SystemNoticeCenter(),
        publish: @escaping (WidgetSnapshot?) -> Void = AppStore.publishToWidgets
    ) {
        self.client = client
        self.defaults = defaults
        self.vault = vault
        self.notices = notices
        self.publish = publish

        func saved<T: Decodable>(_ type: T.Type, _ key: String) -> T? {
            defaults.data(forKey: key).flatMap { try? JSONDecoder().decode(type, from: $0) }
        }
        cutoffs = (saved(Cutoffs.self, Keys.cutoffs) ?? Cutoffs()).valid
        includeDutyLeave = defaults.object(forKey: Keys.dutyLeave) as? Bool ?? true
        shortNames = saved([String: String].self, Keys.shortNames) ?? [:]
        notificationPrefs = saved(NotificationPrefs.self, Keys.notifications) ?? NotificationPrefs()

        account = vault.load()
        loginRejected = account != nil && defaults.bool(forKey: Keys.loginRejected)
        attendance = saved(AttendanceResult.self, Keys.attendance)
        timetable = saved(TimetableResult.self, Keys.timetable)
        coursework = saved(Coursework.self, Keys.coursework)
        semesters = saved([Semester].self, Keys.semesters) ?? []
        currentSemesterID = defaults.string(forKey: Keys.currentSemester) ?? ""
        updateWidgets()
    }

    // MARK: - What the screens show

    /// The current semester, or the earlier one the student picked.
    var displayedAttendance: AttendanceResult? {
        let shown = pastSemester.map { pastAttendance[$0.id] } ?? attendance
        return shown?.view(includeDutyLeave: includeDutyLeave)
    }

    var displayedMarks: Marks? {
        (pastSemester.map { pastMarks[$0.id] } ?? coursework)?.marks
    }

    var shownSemester: Semester? {
        pastSemester ?? semesters.first { $0.id == currentSemesterID }
    }

    func isLoadingMonth(year: Int, month: Int) -> Bool {
        loadingMonths.contains(Self.monthKey(year, month))
    }

    static func monthKey(_ year: Int, _ month: Int) -> String { "\(year)-\(month)" }

    func setShortName(_ value: String, for code: String) {
        let key = code.trimmingCharacters(in: .whitespaces).uppercased()
        let cleaned = value.trimmingCharacters(in: .whitespaces)
        if cleaned.isEmpty {
            shortNames.removeValue(forKey: key)
        } else {
            shortNames[key] = cleaned
        }
    }

    // MARK: - Signing in and out

    func signIn(college: College, username: String, password: String) async {
        let trimmedUser = username.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmedUser.isEmpty, !password.isEmpty else {
            errorMessage = "Enter your username and password."
            return
        }
        guard !isSigningIn else { return }
        isSigningIn = true
        errorMessage = nil
        defer { isSigningIn = false }

        let candidate = Account(college: college, username: trimmedUser, password: password)
        do {
            let result = try await client.fetchAttendance(account: candidate)
            // Nothing of the student who was signed in before may stay.
            forgetStudent()
            vault.save(candidate)
            account = candidate
            skipNextLaunchRefresh = true
            show(result)
            await loadSemesters()
        } catch {
            errorMessage = message(for: error)
        }
    }

    func signOut() async {
        vault.delete()
        account = nil
        forgetStudent()
        updateWidgets()
        await client.clearSession()
        await notices.removeAll()
    }

    private func forgetStudent() {
        signInID += 1
        attendance = nil
        timetable = nil
        coursework = nil
        monthCache = [:]
        semesters = []
        currentSemesterID = ""
        semestersAskedFor = nil
        pastSemester = nil
        pastAttendance = [:]
        pastMarks = [:]
        loginRejected = false
        skipNextLaunchRefresh = false
        // Requests that are still running no longer report back.
        isRefreshing = false
        isLoadingCoursework = false
        isLoadingPast = false
        loadingMonths = []
        errorMessage = nil
        courseworkError = nil
        pastError = nil
        monthErrors = [:]
        for key in [Keys.loginRejected, Keys.attendance, Keys.timetable, Keys.coursework, Keys.semesters, Keys.currentSemester] {
            defaults.removeObject(forKey: key)
        }
    }

    // MARK: - Loading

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

    /// Refreshes whichever semester is on screen.
    func refreshShown() async {
        if pastSemester == nil {
            await refreshAttendance()
        } else {
            await loadPastAttendance(force: true)
        }
    }

    func refreshAttendance() async {
        await refreshAttendance(inBackground: false)
    }

    private func refreshAttendance(inBackground: Bool) async {
        guard let account, !loginRejected, !isRefreshing else { return }
        isRefreshing = true
        errorMessage = nil
        guard let result = await run(cancellable: inBackground, { [client] in try await client.fetchAttendance(account: account) }) else { return }
        isRefreshing = false
        switch result {
        case .success(let fetch):
            show(fetch)
            if !inBackground { await loadSemesters() }
        case .failure(let error):
            errorMessage = message(for: error)
        }
    }

    func loadMonth(year: Int, month: Int, force: Bool = false) async {
        let key = Self.monthKey(year, month)
        guard let account, !loginRejected, !loadingMonths.contains(key) else { return }
        if !force, let saved = monthCache[key], Date().timeIntervalSince(saved.updatedAt) < Self.monthMaxAge { return }
        loadingMonths.insert(key)
        monthErrors[key] = nil
        guard let result = await run({ [client] in try await client.fetchMonth(account: account, year: year, month: month) }) else { return }
        loadingMonths.remove(key)
        switch result {
        case .success(let fresh): monthCache[key] = fresh
        case .failure(let error): monthErrors[key] = message(for: error)
        }
    }

    func loadCoursework(force: Bool = false) async {
        await loadCoursework(force: force, inBackground: false)
    }

    private func loadCoursework(force: Bool, inBackground: Bool) async {
        guard let account, !loginRejected, !isLoadingCoursework else { return }
        if !force, let coursework, Date().timeIntervalSince(coursework.updatedAt) < Self.courseworkMaxAge { return }
        isLoadingCoursework = true
        courseworkError = nil
        guard let result = await run(cancellable: inBackground, { [client] in try await client.fetchCoursework(account: account) }) else { return }
        isLoadingCoursework = false
        switch result {
        case .success(let fresh):
            coursework = fresh
            save(fresh, Keys.coursework)
            await scheduleReminders()
        case .failure(let error):
            courseworkError = message(for: error)
        }
    }

    /// Runs `work` to its end even when the screen that asked for it goes away: SwiftUI cancels the
    /// tasks of a tab that is left. Nil when the student signed out or in again meanwhile.
    private func run<T: Sendable>(
        cancellable: Bool = false, _ work: @escaping @Sendable () async throws -> T
    ) async -> Result<T, Error>? {
        let id = signInID
        let task = Task { try await work() }
        let result = await withTaskCancellationHandler {
            await task.result
        } onCancel: {
            if cancellable { task.cancel() }
        }
        return id == signInID ? result : nil
    }

    private func show(_ fetch: EtlabFetch) {
        attendance = fetch.attendance
        save(fetch.attendance, Keys.attendance)
        if let fresh = fetch.timetable {
            timetable = fresh
            save(fresh, Keys.timetable)
        }
        if !fetch.semesterID.isEmpty, fetch.semesterID != currentSemesterID {
            currentSemesterID = fetch.semesterID
            defaults.set(currentSemesterID, forKey: Keys.currentSemester)
            semesters = []
        }
        updateWidgets()
    }

    /// Nil for a request that was only cancelled, which isn't worth telling.
    private func message(for error: Error) -> String? {
        if error is CancellationError || (error as? URLError)?.code == .cancelled { return nil }
        if account != nil, !isSigningIn, let etlabError = error as? EtlabError, etlabError.isRejectedLogin {
            loginRejected = true
            defaults.set(true, forKey: Keys.loginRejected)
            updateWidgets()
            Task { await client.clearSession() }
            // The screens say so themselves for as long as it lasts.
            return nil
        }
        return error.localizedDescription
    }

    // MARK: - Semesters

    /// Reads Etlab's list when the current semester isn't in the saved one. Without it there is no picker.
    private func loadSemesters() async {
        guard let account, !currentSemesterID.isEmpty, semesters.isEmpty, semestersAskedFor != currentSemesterID else { return }
        let current = currentSemesterID
        semestersAskedFor = current
        guard case .success(let list) = await run({ [client] in try await client.fetchSemesters(account: account) }) else { return }
        semesters = list.upTo(current)
        save(semesters, Keys.semesters)
    }

    func selectSemester(_ semester: Semester) {
        pastSemester = semester.id == currentSemesterID ? nil : semester
        pastError = nil
    }

    func loadPastAttendance(force: Bool = false) async {
        await loadPast(into: \.pastAttendance, force: force) { client, account, id in
            try await client.fetchSemesterAttendance(account: account, semesterID: id)
        }
    }

    func loadPastMarks(force: Bool = false) async {
        await loadPast(into: \.pastMarks, force: force) { client, account, id in
            try await client.fetchSemesterMarks(account: account, semesterID: id)
        }
    }

    private func loadPast<T: Sendable>(
        into cache: ReferenceWritableKeyPath<AppStore, [String: T]>, force: Bool,
        fetch: @escaping @Sendable (any EtlabSource, Account, String) async throws -> T
    ) async {
        guard let account, let semester = pastSemester, !loginRejected else { return }
        if !force, self[keyPath: cache][semester.id] != nil { return }
        isLoadingPast = true
        pastError = nil
        guard let result = await run({ [client] in try await fetch(client, account, semester.id) }) else { return }
        if case .success(let fresh) = result { self[keyPath: cache][semester.id] = fresh }
        // The student may have picked another semester, which then has its own request running.
        guard pastSemester == semester else {
            if pastSemester == nil { isLoadingPast = false }
            return
        }
        isLoadingPast = false
        if case .failure(let error) = result { pastError = message(for: error) }
    }

    // MARK: - Notifications

    func setNotifications(_ prefs: NotificationPrefs) async {
        let turnedOn = prefs.any && !notificationPrefs.any
        notificationPrefs = prefs
        notificationsBlocked = false
        if turnedOn, await !notices.askPermission() {
            notificationPrefs = NotificationPrefs()
            notificationsBlocked = true
        }
        if notificationPrefs.assignments { await loadCoursework() }
        await scheduleReminders()
    }

    private func scheduleReminders() async {
        await notices.schedule(assignmentNotices(coursework?.assignments ?? [], now: Date(), prefs: notificationPrefs))
    }

    /// Called by iOS now and then while the app isn't open. Keeps the widgets current as well.
    func refreshInBackground() async {
        let old = attendance?.view(includeDutyLeave: includeDutyLeave), before = attendance?.updatedAt, id = signInID
        await refreshAttendance(inBackground: true)
        if id == signInID, let attendance, attendance.updatedAt != before {
            await notices.send(attendanceNotices(
                old: old, new: attendance.view(includeDutyLeave: includeDutyLeave), cutoffs: cutoffs, prefs: notificationPrefs))
        }
        if notificationPrefs.assignments { await loadCoursework(force: false, inBackground: true) }
    }

    // MARK: - Widgets

    private func updateWidgets() {
        var snapshot: WidgetSnapshot?
        if let account, let attendance {
            snapshot = WidgetSnapshot(
                attendance: attendance.view(includeDutyLeave: includeDutyLeave), timetable: timetable,
                college: account.college, cutoffs: cutoffs, shortNames: shortNames, stopped: loginRejected)
        }
        if snapshot != nil && snapshot == published { return }
        published = snapshot
        publish(snapshot)
    }

    nonisolated static func publishToWidgets(_ snapshot: WidgetSnapshot?) {
        SnapshotFile.save(snapshot)
        WidgetCenter.shared.reloadAllTimelines()
    }

    // MARK: - Today

    func todaySchedule(now: Date = Date()) -> (items: [TodayScheduleItem], message: String?) {
        guard let account, let raw = timetable else {
            return ([], "Timetable unavailable")
        }
        guard let dayKey = etlabDayKey(now),
              let row = raw.forDay(now).timetable.first(where: { $0.day == dayKey }) else {
            return ([], "No classes today")
        }
        let times = College.periodTimes[account.college.id]
        let clock = Calendar.gregorian.dateComponents([.hour, .minute], from: now)
        let nowMinutes = (clock.hour ?? 0) * 60 + (clock.minute ?? 0)

        let items = row.lessons(times: times).map { period, name -> TodayScheduleItem in
            let timeText: String
            let isNow: Bool
            let isOver: Bool
            let mark = (period.attendanceStatus ?? "").lowercased()

            if let slot = times?[period.hour - 1],
               let startMin = TextFormat.minutesFromMidnight(slot.start),
               let endMin = TextFormat.minutesFromMidnight(slot.end) {
                let s12 = TextFormat.twelveHour(slot.start)
                let e12 = TextFormat.twelveHour(slot.end)
                isNow = nowMinutes >= startMin && nowMinutes < endMin
                isOver = nowMinutes >= endMin
                timeText = isNow ? "Now · until \(e12)" : "\(s12) – \(e12)"
            } else {
                isNow = false
                isOver = !mark.isEmpty
                timeText = "Period \(period.hour)"
            }

            return TodayScheduleItem(
                hour: period.hour,
                name: name,
                timeText: timeText,
                isNow: isNow,
                isOver: isOver,
                isPresent: mark == "present",
                isAbsent: mark.contains("absent")
            )
        }

        if items.isEmpty { return ([], "No classes today") }
        return (items, items.allSatisfy(\.isOver) ? "No more classes today" : nil)
    }

    // MARK: - Saving

    private func save(_ value: some Encodable, _ key: String) {
        if let data = try? JSONEncoder().encode(value) { defaults.set(data, forKey: key) }
    }

    private func savePrefs() {
        save(cutoffs, Keys.cutoffs)
        defaults.set(includeDutyLeave, forKey: Keys.dutyLeave)
        save(shortNames, Keys.shortNames)
        save(notificationPrefs, Keys.notifications)
        updateWidgets()
    }
}
