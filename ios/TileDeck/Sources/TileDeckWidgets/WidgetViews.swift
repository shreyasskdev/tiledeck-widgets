import SwiftUI
import TileDeckShared
import WidgetKit

// MARK: - Attendance

struct AttendanceWidgetView: View {
    @Environment(\.widgetFamily) private var family
    let entry: Entry

    var body: some View {
        WidgetFrame(snapshot: entry.snapshot, signedOut: "Sign in to see your attendance") { data in
            switch family {
            case .accessoryCircular:
                Gauge(value: min(max(data.percent, 0), 100), in: 0...100) {
                    Text("%")
                } currentValueLabel: {
                    Text(data.number)
                }
                .gaugeStyle(.accessoryCircular)
                .accessibilityLabel("Attendance \(data.percentage)")
            case .accessoryInline:
                Text("Attendance \(data.percentage)")
            case .accessoryRectangular:
                VStack(alignment: .leading, spacing: 1) {
                    Text("Attendance").font(.headline)
                    Text(data.percentage).font(.title2.weight(.semibold))
                    Text(data.advice).font(.caption).foregroundStyle(.secondary)
                }
                .frame(maxWidth: .infinity, alignment: .leading)
            case .systemMedium:
                rings(data)
            case .systemLarge:
                bars(data)
            default:
                total(data)
            }
        }
    }

    private func total(_ data: WidgetSnapshot) -> some View {
        Ring(percent: data.percent, tone: data.tone, width: 13) {
            VStack(spacing: 1) {
                Text(data.number).font(.system(size: 28, weight: .semibold)).minimumScaleFactor(0.6).lineLimit(1)
                Text(data.tone == .low ? "Low" : data.tone == .none ? "No classes" : "percent")
                    .font(.system(size: 11, weight: data.tone == .low ? .semibold : .regular))
                    .foregroundStyle(data.tone == .low ? Color.red : .secondary)
            }
        }
        .accessibilityElement(children: .ignore)
        .accessibilityLabel("Attendance \(data.percentage). \(data.advice)")
    }

    private func rings(_ data: WidgetSnapshot) -> some View {
        let subjects = data.subjects(atMost: 10)
        let rows = subjects.count > 5 ? subjects.chunked(into: (subjects.count + 1) / 2) : [subjects]
        return VStack(spacing: 8) {
            header(data)
            ForEach(rows.indices, id: \.self) { row in
                HStack(spacing: 4) {
                    ForEach(rows[row].indices, id: \.self) { index in
                        let subject = rows[row][index]
                        VStack(spacing: 3) {
                            Ring(percent: subject.percent, tone: subject.tone, width: rows.count > 1 ? 4 : 6) {
                                Text(subject.number)
                                    .font(.system(size: rows.count > 1 ? 10 : 13, weight: .semibold))
                                    .minimumScaleFactor(0.6)
                                    .lineLimit(1)
                                    .padding(.horizontal, 5)
                            }
                            Text(subject.shortName).font(.system(size: 10, weight: .semibold)).lineLimit(1).minimumScaleFactor(0.7)
                        }
                        .frame(maxWidth: .infinity)
                        .accessibilityElement(children: .ignore)
                        .accessibilityLabel("\(subject.name) \(subject.percentage)")
                    }
                }
            }
        }
    }

    private func header(_ data: WidgetSnapshot) -> some View {
        // Red alone shouldn't be the only sign of a problem.
        let low = data.subjects.filter { $0.tone == .low }.count
        return HStack {
            Text("Attendance").fontWeight(.semibold)
            Spacer()
            Text(low > 0 ? "\(data.percentage) · \(low) low" : data.percentage).foregroundStyle(.secondary)
        }
        .font(.system(size: 13))
    }

    private func bars(_ data: WidgetSnapshot) -> some View {
        let subjects = data.subjects(atMost: 9)
        return VStack(alignment: .leading, spacing: 0) {
            HStack {
                VStack(alignment: .leading, spacing: 2) {
                    Text(data.tone == .low ? "Low attendance" : "Attendance")
                        .font(.system(size: 13, weight: .semibold))
                        .foregroundStyle(data.tone == .low ? Color.red : .secondary)
                    Text(data.percentage).font(.system(size: 38, weight: .light))
                }
                Spacer()
                Ring(percent: data.percent, tone: data.tone, width: 8) { EmptyView() }.frame(width: 54, height: 54)
            }
            ForEach(subjects.indices, id: \.self) { index in
                let subject = subjects[index]
                Spacer(minLength: 2)
                VStack(spacing: subjects.count > 7 ? 2 : 4) {
                    HStack(spacing: 6) {
                        Text(subject.name).fontWeight(.medium).lineLimit(1)
                        Spacer(minLength: 4)
                        Text(subject.advice).font(.system(size: 11)).foregroundStyle(.secondary)
                        Text(subject.percentage).fontWeight(.semibold).frame(minWidth: 46, alignment: .trailing)
                    }
                    .font(.system(size: 13))
                    Bar(percent: subject.percent, tone: subject.tone)
                }
                .accessibilityElement(children: .combine)
            }
        }
    }
}

struct LowestSubjectView: View {
    let entry: Entry

    var body: some View {
        WidgetFrame(snapshot: entry.snapshot, signedOut: "Sign in to see your attendance") { data in
            if let subject = data.lowest {
                VStack(alignment: .leading, spacing: 3) {
                    Text(subject.tone == .low ? "Needs classes" : "Lowest subject")
                        .font(.system(size: 13, weight: .semibold))
                        .foregroundStyle(subject.tone.color)
                    Spacer(minLength: 0)
                    Text(subject.name).font(.system(size: 15, weight: .semibold)).lineLimit(2)
                    Text(subject.percentage).font(.system(size: 34, weight: .light)).minimumScaleFactor(0.7).lineLimit(1)
                    Text(subject.advice).font(.system(size: 12)).foregroundStyle(.secondary)
                }
                .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .leading)
                .accessibilityElement(children: .combine)
            } else {
                Notice(title: "Attendance", text: "No classes yet")
            }
        }
    }
}

// MARK: - Today

struct TodayWidgetView: View {
    @Environment(\.widgetFamily) private var family
    let entry: Entry

    var body: some View {
        WidgetFrame(snapshot: entry.snapshot, signedOut: "Sign in to see your classes") { data in
            let all = data.lessons(on: entry.date), left = data.lessonsLeft(at: entry.date)
            let message = all.isEmpty ? "No classes today" : left.isEmpty ? "No more classes today" : nil
            switch family {
            case .accessoryRectangular:
                VStack(alignment: .leading, spacing: 1) {
                    if let next = left.first {
                        Text(next.isNow(entry.date) ? "Now" : "Next").font(.caption).foregroundStyle(.secondary)
                        Text(next.name).font(.headline).lineLimit(1)
                        Text(next.timeText).font(.caption)
                    } else {
                        Text("TileDeck").font(.headline)
                        Text(message ?? "").font(.caption)
                    }
                }
                .frame(maxWidth: .infinity, alignment: .leading)
            case .systemLarge:
                VStack(alignment: .leading, spacing: 0) {
                    HStack(alignment: .top) {
                        DateHeader(date: entry.date)
                        Spacer()
                        if !all.isEmpty {
                            Text("\(all.filter { $0.present == true }.count) of \(all.count) attended")
                                .font(.system(size: 12)).foregroundStyle(.secondary)
                        }
                    }
                    if all.isEmpty {
                        Spacer()
                        Text("No classes today").font(.system(size: 13)).foregroundStyle(.secondary)
                    }
                    ForEach(all.prefix(8).indices, id: \.self) { index in
                        Spacer(minLength: 3)
                        LessonRow(lesson: all[index], now: entry.date, over: !left.contains(all[index]))
                    }
                    Spacer(minLength: 0)
                }
                .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)
            case .systemMedium:
                HStack(alignment: .top, spacing: 14) {
                    VStack(alignment: .leading) {
                        DateHeader(date: entry.date)
                        Spacer()
                        Text(message ?? (left.count == 1 ? "1 class left" : "\(left.count) classes left"))
                            .font(.system(size: 12)).foregroundStyle(.secondary)
                    }
                    .frame(width: 96, alignment: .leading)
                    VStack(alignment: .leading, spacing: 8) {
                        ForEach(left.prefix(3).indices, id: \.self) { index in
                            LessonRow(lesson: left[index], now: entry.date, over: false)
                        }
                    }
                    .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .leading)
                }
            default:
                VStack(alignment: .leading, spacing: 2) {
                    DateHeader(date: entry.date)
                    Spacer(minLength: 2)
                    if let next = left.first {
                        LessonRow(lesson: next, now: entry.date, over: false)
                        if left.count > 1 {
                            Text("Then \(left[1].shortName) at \(left[1].startText)").font(.system(size: 11)).foregroundStyle(.secondary).lineLimit(1)
                        }
                    } else {
                        Text(message ?? "").font(.system(size: 12)).foregroundStyle(.secondary)
                    }
                }
                .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .leading)
            }
        }
    }
}

private struct DateHeader: View {
    let date: Date

    var body: some View {
        VStack(alignment: .leading, spacing: -2) {
            Text(date.formatted(.dateTime.weekday(.wide))).font(.system(size: 12, weight: .semibold)).foregroundStyle(.red).textCase(.uppercase)
            Text(date.formatted(.dateTime.day())).font(.system(size: 30, weight: .light))
        }
        .accessibilityElement(children: .combine)
    }
}

private struct LessonRow: View {
    let lesson: WidgetSnapshot.Lesson
    let now: Date
    let over: Bool

    var body: some View {
        let current = lesson.isNow(now)
        HStack(spacing: 7) {
            Capsule().fill(current ? Color.accentColor : Color.secondary.opacity(0.4)).frame(width: 3.5, height: 30)
            VStack(alignment: .leading, spacing: 1) {
                Text(lesson.name).font(.system(size: 13, weight: .semibold)).lineLimit(1).minimumScaleFactor(0.8)
                Text(current ? "Now · \(lesson.timeText)" : lesson.timeText)
                    .font(.system(size: 11)).foregroundStyle(current ? Color.accentColor : .secondary).lineLimit(1)
            }
            Spacer(minLength: 0)
            if let present = lesson.present {
                Image(systemName: present ? "checkmark.circle.fill" : "xmark.circle.fill")
                    .foregroundStyle(present ? .green : .red)
                    .accessibilityLabel(present ? "Present" : "Absent")
            }
        }
        .opacity(over ? 0.6 : 1)
        .accessibilityElement(children: .combine)
    }
}

// MARK: - Shared pieces

/// The card itself, with what to show instead while signed out or when updates have stopped.
private struct WidgetFrame<Content: View>: View {
    @Environment(\.widgetFamily) private var family
    let snapshot: WidgetSnapshot?
    let signedOut: String
    @ViewBuilder let content: (WidgetSnapshot) -> Content

    private var onLockScreen: Bool {
        [.accessoryCircular, .accessoryInline, .accessoryRectangular].contains(family)
    }

    var body: some View {
        Group {
            if let snapshot {
                if snapshot.stopped && !onLockScreen {
                    VStack(alignment: .leading, spacing: 4) {
                        content(snapshot).frame(maxWidth: .infinity, maxHeight: .infinity)
                        Text("Sign in again to update").font(.system(size: 11, weight: .semibold)).foregroundStyle(.red)
                    }
                } else {
                    content(snapshot)
                }
            } else if family == .accessoryCircular {
                Image(systemName: "square.grid.2x2.fill")
            } else if onLockScreen {
                Text("Open TileDeck")
            } else {
                Notice(title: "TileDeck", text: signedOut)
            }
        }
        .containerBackground(.background, for: .widget)
    }
}

private struct Notice: View {
    let title: String
    let text: String

    var body: some View {
        VStack(spacing: 4) {
            Text(title).font(.system(size: 15, weight: .semibold))
            Text(text).font(.system(size: 12)).foregroundStyle(.secondary).multilineTextAlignment(.center)
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity)
    }
}

private struct Ring<Label: View>: View {
    let percent: Double
    let tone: WidgetSnapshot.Tone
    let width: CGFloat
    @ViewBuilder let label: Label

    var body: some View {
        ZStack {
            Circle().stroke(.secondary.opacity(0.2), lineWidth: width)
            Circle()
                .trim(from: 0, to: min(max(percent / 100, 0), 1))
                .stroke(tone.color, style: StrokeStyle(lineWidth: width, lineCap: .round))
                .rotationEffect(.degrees(-90))
                .widgetAccentable()
            label
        }
        .padding(width / 2)
        .aspectRatio(1, contentMode: .fit)
    }
}

private struct Bar: View {
    let percent: Double
    let tone: WidgetSnapshot.Tone

    var body: some View {
        GeometryReader { space in
            ZStack(alignment: .leading) {
                Capsule().fill(.secondary.opacity(0.2))
                Capsule().fill(tone.color).frame(width: space.size.width * min(max(percent / 100, 0), 1)).widgetAccentable()
            }
        }
        .frame(height: 5)
    }
}

extension WidgetSnapshot.Tone {
    var color: Color {
        switch self {
        case .good: .green
        case .low: .red
        case .none: .secondary
        }
    }
}

extension WidgetSnapshot {
    var percentage: String { number == "–" ? number : "\(number)%" }
}

extension WidgetSnapshot.Subject {
    var percentage: String { number == "–" ? number : "\(number)%" }
}

private extension Array {
    func chunked(into size: Int) -> [[Element]] {
        stride(from: 0, to: count, by: size).map { Array(self[$0..<Swift.min($0 + size, count)]) }
    }
}
