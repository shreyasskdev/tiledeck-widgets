import Foundation
import TileDeckShared

extension WidgetSnapshot {
    /// What the widgets show for `attendance`, which already has duty leave counted the way the student wants.
    init(
        attendance: AttendanceResult, timetable: TimetableResult?, college: College,
        cutoffs: Cutoffs, shortNames: [String: String], stopped: Bool
    ) {
        let total = adviseAttendance(present: attendance.totalPresent, total: attendance.totalHours, cutoffs: cutoffs)
        let times = College.periodTimes[college.id]
        var week: [Int: [Lesson]] = [:]
        for day in timetable?.timetable ?? [] {
            guard let weekday = etlabWeekday(day.day) else { continue }
            week[weekday] = day.lessons(times: times).map { period, name in
                let slot = times?[period.hour - 1]
                let code = TextFormat.splitSubject(period.subject).code
                let mark = (period.attendanceStatus ?? "").lowercased()
                return Lesson(
                    hour: period.hour,
                    name: name,
                    shortName: TextFormat.shortName(name: name, code: code, custom: shortNames),
                    start: slot.flatMap { TextFormat.minutesFromMidnight($0.start) },
                    end: slot.flatMap { TextFormat.minutesFromMidnight($0.end) },
                    present: mark == "present" ? true : mark.contains("absent") ? false : nil
                )
            }
        }
        self.init(
            percent: attendance.overallPercent,
            number: attendance.noClassesYet ? "–" : TextFormat.percent(attendance.overallPercent),
            tone: Tone(total.standing),
            advice: total.longText,
            subjects: attendance.subjects.map { subject in
                let advice = adviseAttendance(present: subject.present, total: subject.total, cutoffs: cutoffs)
                return Subject(
                    name: subject.name,
                    shortName: TextFormat.shortName(name: subject.name, code: subject.code, custom: shortNames),
                    percent: subject.percent,
                    number: subject.noClassesYet ? "–" : TextFormat.percent(subject.percent),
                    tone: Tone(advice.standing),
                    advice: advice.shortText
                )
            },
            week: week,
            updatedAt: attendance.updatedAt,
            marksFrom: timetable?.updatedAt ?? .distantPast,
            stopped: stopped
        )
    }
}

private extension WidgetSnapshot.Tone {
    init(_ standing: Standing) {
        switch standing {
        case .noClasses: self = .none
        case .critical: self = .low
        case .atLimit, .safe, .excellent: self = .good
        }
    }
}
