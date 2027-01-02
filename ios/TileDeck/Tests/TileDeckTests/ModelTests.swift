import Foundation
import Testing
import TileDeckShared
@testable import TileDeck

@Suite struct AdviceTests {
    @Test func classesToAttendAndSkip() {
        #expect(classesNeeded(present: 10, total: 20, percent: 75) == 20)
        #expect(classesNeeded(present: 15, total: 20, percent: 75) == 0)
        #expect(classesToSpare(present: 20, total: 20, percent: 75) == 6)
        #expect(classesToSpare(present: 15, total: 20, percent: 75) == 0)
    }

    @Test func adviceReallyReachesTheCutoff() {
        for total in 1...60 {
            for present in 0...total {
                for cutoff in [50, 75, 85, 99] {
                    let need = classesNeeded(present: present, total: total, percent: cutoff)
                    #expect((present + need) * 100 >= cutoff * (total + need))
                    if need > 0 { #expect((present + need - 1) * 100 < cutoff * (total + need - 1)) }
                    let spare = classesToSpare(present: present, total: total, percent: cutoff)
                    if need == 0 {
                        #expect(present * 100 >= cutoff * (total + spare))
                        #expect(present * 100 < cutoff * (total + spare + 1))
                    }
                }
            }
        }
    }

    @Test func aHundredPercentCutoffDoesNotMakeEveryoneExcellent() {
        let advice = adviseAttendance(present: 80, total: 100, cutoffs: Cutoffs(safe: 75, excellent: 100))
        #expect(advice.standing == .safe)
        #expect(advice.neededForExcellent > 0)
    }

    @Test func cutoffsStayInOrder() {
        #expect(Cutoffs(safe: 95, excellent: 85).valid == Cutoffs(safe: 95, excellent: 95))
        #expect(Cutoffs(safe: 75, excellent: 100).valid == Cutoffs(safe: 75, excellent: 99))
        #expect(Cutoffs(safe: 10, excellent: 20).valid == Cutoffs(safe: 50, excellent: 50))
    }
}

@Suite struct DateTests {
    @Test func ageOfTheNumbers() {
        let now = Demo.date("2027-01-04 16:30")
        #expect(updatedText(now.addingTimeInterval(-20), now: now) == "Updated just now")
        #expect(updatedText(now.addingTimeInterval(-12 * 60), now: now) == "Updated 12 min ago")
        #expect(updatedText(Demo.date("2027-01-04 09:00"), now: now).hasPrefix("Updated at "))
        #expect(updatedText(Demo.date("2027-01-03 16:30"), now: now).hasPrefix("Updated yesterday at "))
        #expect(updatedText(Demo.date("2026-12-30 16:30"), now: now).contains("30"))
    }

    @Test func etlabGetsGregorianDates() {
        #expect(isoDateString(Demo.date("2027-01-04 10:00")) == "2027-01-04")
        #expect(etlabDayKey(Demo.date("2027-01-04 10:00")) == "M")
        #expect(etlabDayKey(Demo.date("2027-01-03 10:00")) == nil)
        #expect(etlabWeekday("Th") == 5)
        #expect(parseEtlabDate("04-01-2027") == parseEtlabDate("2027-01-04"))
    }
}

@Suite struct SemesterTests {
    private let list = [("28", "Semester 4"), ("30", "Semester 5"), ("31", "Semester 6"), ("12", "Semester 1")].map { Semester(id: $0.0, name: $0.1) }

    @Test func newestFirstWithoutTheOnesAhead() {
        #expect(list.upTo("30").map(\.id) == ["30", "28", "12"])
    }

    @Test func unknownCurrentSemester() {
        #expect(list.upTo("99").isEmpty)
    }

    @Test func namesWithoutNumbers() {
        let named = [Semester(id: "1", name: "First"), Semester(id: "2", name: "Second")]
        #expect(named.upTo("2").map(\.id) == ["2", "1"])
    }
}

@Suite struct NotificationTests {
    private let all = NotificationPrefs(absences: true, lowAttendance: true, assignments: true)
    private let cutoffs = Cutoffs()

    private func notices(_ old: [SubjectAttendance]?, _ new: [SubjectAttendance], prefs: NotificationPrefs? = nil) -> [Notice] {
        attendanceNotices(old: old.map { Demo.attendance($0) }, new: Demo.attendance(new), cutoffs: cutoffs, prefs: prefs ?? all)
    }

    @Test func absence() {
        let found = notices([Demo.subject("A", 9, 10)], [Demo.subject("A", 9, 11)])
        #expect(found.map(\.title) == ["Marked absent"])
        #expect(found.first?.body == "Subject A is now at 81.8%.")
    }

    @Test func severalAbsences() {
        let found = notices([Demo.subject("A", 9, 10), Demo.subject("B", 9, 10)], [Demo.subject("A", 9, 11), Demo.subject("B", 9, 11)])
        #expect(found.map(\.body) == ["You were marked absent in Subject A and Subject B."])
    }

    @Test func attendingIsNoNews() {
        #expect(notices([Demo.subject("A", 9, 10)], [Demo.subject("A", 10, 11)]).isEmpty)
    }

    @Test func goingBelowTheCutoffIsToldOnce() {
        let below = notices([Demo.subject("A", 15, 20)], [Demo.subject("A", 15, 21)])
        #expect(below.map(\.title) == ["Marked absent", "Subject A is below 75%"])
        #expect(below.last?.body == "It's at 71.4%. Attend the next 3 classes.")
        #expect(!notices([Demo.subject("A", 15, 21)], [Demo.subject("A", 15, 22)]).contains { $0.id.hasPrefix("low") })
    }

    @Test func nothingToCompare() {
        #expect(notices(nil, [Demo.subject("A", 1, 10)]).isEmpty)
        #expect(notices([Demo.subject("OLD", 9, 10)], [Demo.subject("A", 1, 10)]).isEmpty)
        #expect(notices([Demo.subject("A", 9, 10)], [Demo.subject("A", 1, 20)], prefs: NotificationPrefs()).isEmpty)
    }

    @Test func assignmentTheEveningBefore() {
        let now = Demo.date("2027-01-04 10:00")
        let list = [Demo.assignment("1", last: "2027-01-06"), Demo.assignment("2", last: "2027-01-04"), Demo.assignment("3", last: "2027-01-08", due: false), Demo.assignment("4", last: "soon")]
        let found = assignmentNotices(list, now: now, prefs: all)
        #expect(found.map(\.date) == [Demo.date("2027-01-05 18:00")])
        #expect(found.first?.body == "Assignment 1, Formal Languages")
        #expect(assignmentNotices(list, now: now, prefs: NotificationPrefs()).isEmpty)
    }
}

@Suite struct WidgetTests {
    private let monday = TimetableResult(
        timetable: [TimetableDay(day: "M", subjects: [
            TimetablePeriod(hour: 2, subject: "CST303 - COMPUTER NETWORKS[3]", attendanceStatus: nil),
            TimetablePeriod(hour: 1, subject: "CST301 - FORMAL LANGUAGES[3]", attendanceStatus: "Present"),
            TimetablePeriod(hour: 3, subject: "Free", attendanceStatus: nil),
        ])],
        updatedAt: Demo.date("2027-01-04 09:55"))

    private func snapshot(_ subjects: [SubjectAttendance]) -> WidgetSnapshot {
        WidgetSnapshot(attendance: Demo.attendance(subjects), timetable: monday, college: .lbscek, cutoffs: Cutoffs(), shortNames: ["A": "ALPHA"], stopped: false)
    }

    @Test func subjects() {
        let data = snapshot([Demo.subject("A", 9, 10), Demo.subject("B", 1, 10), Demo.subject("C", 0, 0)])
        #expect(data.subjects.map(\.tone) == [.good, .low, .none])
        #expect(data.subjects.map(\.number) == ["90.0", "10.0", "–"])
        #expect(data.subjects[0].shortName == "ALPHA")
        #expect(data.lowest?.name == "Subject B")
        #expect(data.subjects(atMost: 2).map(\.name) == ["Subject A", "Subject B"])
    }

    @Test func lessonsThroughTheDay() {
        let data = snapshot([])
        let morning = Demo.date("2027-01-04 10:00")
        #expect(data.lessons(on: morning).map(\.name) == ["Formal Languages", "Computer Networks"])
        #expect(data.lessons(on: morning).first?.present == true)
        #expect(data.lessons(on: morning).first?.isNow(morning) == true)
        #expect(data.lessonsLeft(at: Demo.date("2027-01-04 10:20")).map(\.name) == ["Computer Networks"])
        #expect(data.lessonsLeft(at: Demo.date("2027-01-04 11:20")).isEmpty)
        #expect(data.changes(after: morning) == ["2027-01-04 10:20", "2027-01-04 10:30", "2027-01-04 11:20", "2027-01-05 00:00"].map(Demo.date))
    }

    @Test func marksOnlyCountOnTheirOwnDay() {
        #expect(snapshot([]).lessons(on: Demo.date("2027-01-11 10:00")).allSatisfy { $0.present == nil })
    }

    @Test func survivesSaving() throws {
        let data = snapshot([Demo.subject("A", 9, 10)])
        #expect(try JSONDecoder().decode(WidgetSnapshot.self, from: JSONEncoder().encode(data)) == data)
    }
}
