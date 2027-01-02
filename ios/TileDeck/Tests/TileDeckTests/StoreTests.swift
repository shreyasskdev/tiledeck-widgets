import Foundation
import Testing
import TileDeckShared
@testable import TileDeck

@MainActor @Suite struct StoreTests {
    private func fetch(_ present: Int, _ total: Int, semester: String = "30") -> EtlabFetch {
        EtlabFetch(attendance: Demo.attendance([Demo.subject("A", present, total)]), timetable: nil, semesterID: semester)
    }

    @Test func refreshIsSavedAndReachesTheWidgets() async {
        let phone = Phone()
        await phone.start().refreshAttendance()
        #expect(phone.widgets?.number == "80.0")
        #expect(phone.start().attendance?.totalPresent == 8)
    }

    @Test func signingOutDuringARefreshKeepsNothing() async {
        let phone = Phone(), latch = Latch(), answer = fetch(8, 10)
        await phone.etlab.set(attendance: { _ in await latch.wait(); return answer })
        let store = phone.start()
        let refresh = Task { await store.refreshAttendance() }
        while await phone.etlab.attendanceCalls == 0 { await Task.yield() }
        await store.signOut()
        await latch.open()
        await refresh.value
        #expect(store.attendance == nil)
        #expect(!store.isRefreshing)
        #expect(phone.widgets == nil)
        #expect(phone.start().attendance == nil)
    }

    @Test func aLateRejectionDoesNotHitTheNextAccount() async {
        let phone = Phone(), latch = Latch(), answer = fetch(9, 10)
        await phone.etlab.set(attendance: { account in
            if account.username == "next" { return answer }
            await latch.wait()
            throw EtlabError.invalidCredentials
        })
        let store = phone.start()
        let refresh = Task { await store.refreshAttendance() }
        while await phone.etlab.attendanceCalls == 0 { await Task.yield() }
        await store.signOut()
        await store.signIn(college: .lbscek, username: "next", password: "demo")
        await latch.open()
        await refresh.value
        #expect(!store.loginRejected)
        #expect(store.attendance?.totalPresent == 9)
    }

    @Test func rejectedLoginStopsUntilSigningInAgain() async {
        let phone = Phone(), answer = fetch(9, 10)
        await phone.start().refreshAttendance()
        await phone.etlab.set(attendance: { _ in throw EtlabError.invalidCredentials })
        let store = phone.start()
        await store.refreshAttendance()
        await store.refreshAttendance()
        #expect(store.loginRejected)
        #expect(await phone.etlab.attendanceCalls == 2)
        #expect(phone.widgets?.stopped == true)
        #expect(phone.start().loginRejected)

        await phone.etlab.set(attendance: { _ in answer })
        await store.signIn(college: .lbscek, username: "demo", password: "new")
        #expect(!store.loginRejected)
        #expect(phone.widgets?.stopped == false)
        #expect(phone.saved?.password == "new")
    }

    @Test func aWrongNewPasswordKeepsTheOldData() async {
        let phone = Phone()
        let store = phone.start()
        await store.refreshAttendance()
        await phone.etlab.set(attendance: { _ in throw EtlabError.invalidCredentials })
        await store.signIn(college: .lbscek, username: "demo", password: "typo")
        #expect(store.errorMessage != nil)
        #expect(store.attendance != nil)
        #expect(phone.saved?.password == "demo")
    }

    @Test func cancelledRequestsAreNotErrors() async {
        let phone = Phone()
        await phone.etlab.set(month: { _, _ in throw URLError(.cancelled) })
        await phone.etlab.set(attendance: { _ in throw CancellationError() })
        let store = phone.start()
        await store.loadMonth(year: 2027, month: 1)
        await store.refreshAttendance()
        #expect(store.monthErrors.isEmpty)
        #expect(store.errorMessage == nil)
    }

    @Test func leavingATabDoesNotStopItsRequest() async {
        let phone = Phone(), latch = Latch()
        await phone.etlab.set(month: { year, month in
            await latch.wait()
            try Task.checkCancellation()
            return Demo.month(year, month)
        })
        let store = phone.start()
        let tab = Task { await store.loadMonth(year: 2027, month: 1) }
        while !store.isLoadingMonth(year: 2027, month: 1) { await Task.yield() }
        tab.cancel()
        await latch.open()
        await tab.value
        #expect(store.monthCache["2027-1"] != nil)
    }

    @Test func monthsLoadIndependently() async {
        let phone = Phone(), latch = Latch()
        await phone.etlab.set(month: { year, month in
            if month == 1 { await latch.wait(); throw EtlabError.tooManyLogins }
            return Demo.month(year, month)
        })
        let store = phone.start()
        let january = Task { await store.loadMonth(year: 2027, month: 1) }
        while !store.isLoadingMonth(year: 2027, month: 1) { await Task.yield() }
        await store.loadMonth(year: 2027, month: 2)
        #expect(store.isLoadingMonth(year: 2027, month: 1))
        #expect(!store.isLoadingMonth(year: 2027, month: 2))
        await latch.open()
        await january.value
        #expect(store.monthErrors["2027-1"] != nil)
        #expect(store.monthErrors["2027-2"] == nil)
    }

    @Test func cutoffsAreCorrectedAndRemembered() {
        let phone = Phone()
        let store = phone.start()
        for _ in 0..<20 { store.cutoffs.safe += 1 }
        #expect(store.cutoffs == Cutoffs(safe: 95, excellent: 95))
        #expect(phone.start().cutoffs == store.cutoffs)
    }

    @Test func earlierSemesters() async {
        let phone = Phone()
        await phone.etlab.set(semesters: [Semester(id: "28", name: "Semester 4"), Semester(id: "30", name: "Semester 5")])
        let store = phone.start()
        await store.refreshAttendance()
        #expect(store.semesters.map(\.id) == ["30", "28"])
        #expect(store.shownSemester?.id == "30")

        store.selectSemester(store.semesters[1])
        #expect(store.displayedAttendance == nil)
        await store.loadPastAttendance()
        await store.loadPastMarks()
        #expect(store.displayedAttendance?.subjects.first?.code == "OLD28")
        #expect(store.displayedMarks?.internals.count == 1)
        // Widgets stay with the current semester.
        #expect(phone.widgets?.number == "80.0")

        store.selectSemester(store.semesters[0])
        #expect(store.displayedAttendance?.totalPresent == 8)
        #expect(phone.start().semesters.count == 2)
    }

    @Test func backgroundRefreshTellsAboutAbsences() async {
        let phone = Phone(), absent = fetch(8, 11)
        let store = phone.start()
        await store.refreshAttendance()
        await store.setNotifications(NotificationPrefs(absences: true))
        await phone.etlab.set(attendance: { _ in absent })
        await store.refreshInBackground()
        await store.refreshInBackground()
        #expect(await phone.notices.sent.map(\.id) == ["absence"])
    }

    @Test func refusedPermissionTurnsNotificationsOff() async {
        let phone = Phone()
        await phone.notices.refuse()
        let store = phone.start()
        await store.setNotifications(NotificationPrefs(absences: true))
        #expect(!store.notificationPrefs.any)
        #expect(store.notificationsBlocked)
    }

    @Test func remindersFollowTheAssignments() async {
        let phone = Phone()
        let last = isoDateString(Date().addingTimeInterval(5 * 86400))
        await phone.etlab.set(coursework: {
            Coursework(assignments: [Demo.assignment("1", last: last)], marks: Marks(sessionals: [:], internals: [], moduleTests: []), updatedAt: Date())
        })
        let store = phone.start()
        await store.setNotifications(NotificationPrefs(assignments: true))
        #expect(await phone.notices.reminders.count == 1)
        await store.signOut()
        #expect(await phone.notices.reminders.isEmpty)
    }
}

@Suite struct LoginGateTests {
    private actor Counter {
        private(set) var count = 0
        func next() -> Int { count += 1; return count }
    }

    @Test func requestsAtTheSameMomentShareOneLogin() async throws {
        let gate = LoginGate<String, Int>(), logins = Counter(), latch = Latch()
        let sessions = try await withThrowingTaskGroup(of: Int.self) { group in
            for _ in 0..<5 {
                group.addTask { try await gate.session(for: "a") { await latch.wait(); return await logins.next() }.session }
            }
            try await Task.sleep(for: .milliseconds(50))
            await latch.open()
            return try await group.reduce(into: []) { $0.append($1) }
        }
        #expect(sessions == [1, 1, 1, 1, 1])
        #expect(try await gate.session(for: "a") { await logins.next() }.reused)
    }

    @Test func anExpiredSessionIsReplacedOnce() async throws {
        let gate = LoginGate<String, Int>(), logins = Counter()
        let old = try await gate.session(for: "a") { await logins.next() }.session
        await gate.drop(old)
        let new = try await gate.session(for: "a") { await logins.next() }.session
        await gate.drop(old)
        #expect(try await gate.session(for: "a") { await logins.next() }.session == new)
        #expect(await logins.count == 2)
    }

    @Test func aFailedLoginIsTriedAgain() async throws {
        let gate = LoginGate<String, Int>()
        await #expect(throws: EtlabError.self) { try await gate.session(for: "a") { throw EtlabError.tooManyLogins } }
        #expect(try await gate.session(for: "a") { 7 }.session == 7)
    }

    @Test func signingOutDuringALoginLeavesNoSession() async throws {
        let gate = LoginGate<String, Int>(), latch = Latch(), started = Latch()
        let login = Task { try await gate.session(for: "a") { await started.open(); await latch.wait(); return 1 } }
        await started.wait()
        await gate.clear()
        await latch.open()
        _ = try await login.value
        #expect(try await gate.session(for: "a") { 2 }.session == 2)
    }
}
