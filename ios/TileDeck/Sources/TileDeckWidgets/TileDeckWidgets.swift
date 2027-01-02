import SwiftUI
import TileDeckShared
import WidgetKit

@main
struct TileDeckWidgets: WidgetBundle {
    var body: some Widget {
        AttendanceWidget()
        LowestSubjectWidget()
        TodayWidget()
    }
}

struct AttendanceWidget: Widget {
    var body: some WidgetConfiguration {
        StaticConfiguration(kind: "Attendance", provider: Provider()) { entry in
            AttendanceWidgetView(entry: entry)
        }
        .configurationDisplayName("Attendance")
        .description("Your overall attendance, and every subject in the larger sizes.")
        .supportedFamilies([.systemSmall, .systemMedium, .systemLarge, .accessoryCircular, .accessoryRectangular, .accessoryInline])
    }
}

struct LowestSubjectWidget: Widget {
    var body: some WidgetConfiguration {
        StaticConfiguration(kind: "LowestSubject", provider: Provider()) { entry in
            LowestSubjectView(entry: entry)
        }
        .configurationDisplayName("Lowest subject")
        .description("The subject that needs you most.")
        .supportedFamilies([.systemSmall])
    }
}

struct TodayWidget: Widget {
    var body: some WidgetConfiguration {
        StaticConfiguration(kind: "Today", provider: Provider()) { entry in
            TodayWidgetView(entry: entry)
        }
        .configurationDisplayName("Today's classes")
        .description("What is on now and what comes next.")
        .supportedFamilies([.systemSmall, .systemMedium, .systemLarge, .accessoryRectangular])
    }
}

struct Entry: TimelineEntry {
    let date: Date
    /// Nil until the first sign-in.
    let snapshot: WidgetSnapshot?
}

struct Provider: TimelineProvider {
    func placeholder(in context: Context) -> Entry {
        Entry(date: .now, snapshot: .sample)
    }

    func getSnapshot(in context: Context, completion: @escaping (Entry) -> Void) {
        let saved = SnapshotFile.load()
        completion(Entry(date: .now, snapshot: context.isPreview ? saved ?? .sample : saved))
    }

    func getTimeline(in context: Context, completion: @escaping (Timeline<Entry>) -> Void) {
        let snapshot = SnapshotFile.load(), now = Date.now
        // The app asks for a new timeline after every refresh. In between only the clock changes.
        let dates = [now] + (snapshot?.changes(after: now) ?? [])
        completion(Timeline(entries: dates.map { Entry(date: $0, snapshot: snapshot) }, policy: .atEnd))
    }
}

extension WidgetSnapshot {
    /// Made-up numbers for the widget gallery.
    static var sample: WidgetSnapshot {
        let subjects = [
            Subject(name: "Computer Networks", shortName: "CN", percent: 90.5, number: "90.5", tone: .good, advice: "Skip 8"),
            Subject(name: "Machine Learning", shortName: "ML", percent: 84.6, number: "84.6", tone: .good, advice: "Skip 5"),
            Subject(name: "Microcontrollers", shortName: "MIC", percent: 71.1, number: "71.1", tone: .low, advice: "Attend 6"),
            Subject(name: "Networks Lab", shortName: "N LAB", percent: 100, number: "100", tone: .good, advice: "Skip 6"),
        ]
        let lessons = subjects.enumerated().map { index, subject in
            Lesson(hour: index + 1, name: subject.name, shortName: subject.shortName, start: 570 + index * 60, end: 620 + index * 60, present: nil)
        }
        return WidgetSnapshot(
            percent: 84.7, number: "84.7", tone: .good, advice: "You can skip 17 classes", subjects: subjects,
            week: Dictionary(uniqueKeysWithValues: (1...7).map { ($0, lessons) }),
            updatedAt: .now, marksFrom: .distantPast, stopped: false
        )
    }
}
