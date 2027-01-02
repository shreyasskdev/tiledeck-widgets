import SwiftUI
import TileDeckShared

struct CalendarView: View {
    @Environment(AppStore.self) private var store

    @Environment(\.scenePhase) private var scenePhase

    @State private var displayedDate: Date = Date()
    @State private var selectedDay: DayRecord?

    private let calendar = Calendar.gregorian
    private let weekdays = ["M", "T", "W", "T", "F", "S", "S"]

    private var year: Int { calendar.component(.year, from: displayedDate) }
    private var month: Int { calendar.component(.month, from: displayedDate) }
    private var cacheKey: String { AppStore.monthKey(year, month) }
    private var monthData: MonthAttendance? { store.monthCache[cacheKey] }

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(spacing: 16) {
                    monthHeader

                    if store.loginRejected {
                        LoginRejectedCard()
                    } else if let error = store.monthErrors[cacheKey] {
                        ErrorBanner(message: error) { store.monthErrors[cacheKey] = nil }
                    }

                    if let data = monthData {
                        HStack(spacing: 12) {
                            statPill(title: "Recorded", value: "\(data.recorded)")
                            statPill(title: "Missed", value: "\(data.missed)", tint: data.missed > 0 ? .red : .green)
                            statPill(title: "Full days off", value: "\(data.fullDaysMissed)")
                        }
                    }

                    calendarGrid

                    if store.isLoadingMonth(year: year, month: month) {
                        ProgressView("Loading month...")
                            .padding(.top, 8)
                    }

                    legend
                }
                .padding(.horizontal, 16)
                .padding(.vertical, 12)
            }
            .navigationTitle("Calendar")
            .refreshable {
                await store.loadMonth(year: year, month: month, force: true)
            }
            // Also when the app comes back, in case the month has gone stale by then.
            .task(id: "\(cacheKey) \(scenePhase == .active)") {
                if scenePhase == .active { await store.loadMonth(year: year, month: month) }
            }
            .sheet(item: $selectedDay) { record in
                DayDetailSheet(record: record)
            }
        }
    }

    private var monthHeader: some View {
        HStack {
            Button {
                changeMonth(by: -1)
            } label: {
                Image(systemName: "chevron.left.circle.fill")
                    .font(.title2)
                    .foregroundStyle(.secondary)
            }
            Spacer()
            Text(displayedDate.formatted(.dateTime.month(.wide).year()))
                .font(.title3.weight(.semibold))
            Spacer()
            Button {
                changeMonth(by: 1)
            } label: {
                Image(systemName: "chevron.right.circle.fill")
                    .font(.title2)
                    .foregroundStyle(.secondary)
            }
        }
        .padding(.horizontal, 4)
    }

    private var calendarGrid: some View {
        let cells = makeDayCells()
        let columns = Array(repeating: GridItem(.flexible(), spacing: 6), count: 7)

        return VStack(spacing: 8) {
            LazyVGrid(columns: columns, spacing: 6) {
                ForEach(Array(weekdays.enumerated()), id: \.offset) { _, label in
                    Text(label)
                        .font(.caption.weight(.semibold))
                        .foregroundStyle(.secondary)
                        .frame(maxWidth: .infinity)
                }
            }

            LazyVGrid(columns: columns, spacing: 8) {
                ForEach(Array(cells.enumerated()), id: \.offset) { _, dayNum in
                    if let dayNum {
                        dayCell(dayNum)
                    } else {
                        Color.clear.frame(height: 52)
                    }
                }
            }
        }
        .padding(12)
        .background(.secondary.opacity(0.08), in: RoundedRectangle(cornerRadius: 18))
    }

    private func dayCell(_ dayNum: Int) -> some View {
        let record = monthData?.day(dayNum)
        let isToday = isCurrentMonth && calendar.component(.day, from: Date()) == dayNum

        return Button {
            if let record, !record.periods.isEmpty {
                selectedDay = record
            }
        } label: {
            VStack(spacing: 5) {
                Text("\(dayNum)")
                    .font(.subheadline.weight(isToday ? .bold : .medium))
                    .foregroundStyle(isToday ? Color.accentColor : (record?.holiday == true ? .secondary : .primary))

                if let record {
                    if record.holiday && record.periods.isEmpty {
                        Text("H")
                            .font(.system(size: 9, weight: .semibold))
                            .foregroundStyle(.secondary)
                    } else {
                        HStack(spacing: 2.5) {
                            ForEach(record.periods.prefix(6)) { p in
                                Circle()
                                    .fill(p.present ? Color.green : Color.clear)
                                    .overlay(
                                        Circle().stroke(p.present ? Color.green : Color.red, lineWidth: 1.2)
                                    )
                                    .frame(width: 5.5, height: 5.5)
                            }
                        }
                    }
                } else {
                    Color.clear.frame(height: 6)
                }
            }
            .frame(maxWidth: .infinity)
            .frame(height: 52)
            .background(
                RoundedRectangle(cornerRadius: 10)
                    .fill(isToday ? Color.accentColor.opacity(0.12) : (record?.missedAll == true ? Color.red.opacity(0.08) : Color.clear))
            )
        }
        .buttonStyle(.plain)
        .disabled(record?.periods.isEmpty ?? true)
    }

    private var legend: some View {
        HStack(spacing: 16) {
            HStack(spacing: 5) {
                Circle().fill(.green).frame(width: 7, height: 7)
                Text("Present")
            }
            HStack(spacing: 5) {
                Circle().stroke(.red, lineWidth: 1.3).frame(width: 7, height: 7)
                Text("Absent")
            }
            HStack(spacing: 5) {
                Text("H").fontWeight(.semibold)
                Text("Holiday")
            }
        }
        .font(.caption)
        .foregroundStyle(.secondary)
    }

    private func statPill(title: String, value: String, tint: Color = .primary) -> some View {
        VStack(spacing: 2) {
            Text(value)
                .font(.headline.monospacedDigit())
                .foregroundStyle(tint)
            Text(title)
                .font(.caption2)
                .foregroundStyle(.secondary)
        }
        .frame(maxWidth: .infinity)
        .padding(.vertical, 10)
        .background(.secondary.opacity(0.08), in: RoundedRectangle(cornerRadius: 14))
    }

    private var isCurrentMonth: Bool {
        let now = Date()
        return calendar.component(.year, from: now) == year && calendar.component(.month, from: now) == month
    }

    private func changeMonth(by delta: Int) {
        if let next = calendar.date(byAdding: .month, value: delta, to: displayedDate) {
            displayedDate = next
        }
    }

    private func makeDayCells() -> [Int?] {
        guard let first = calendar.date(from: DateComponents(year: year, month: month, day: 1)),
              let range = calendar.range(of: .day, in: .month, for: first) else {
            return []
        }
        // Convert Gregorian weekday (Sun=1..Sat=7) to Monday-first offset (0..6)
        let weekday = calendar.component(.weekday, from: first)
        let leadingEmpty = (weekday + 5) % 7
        return Array(repeating: nil, count: leadingEmpty) + range.map { Optional($0) }
    }
}

struct DayDetailSheet: View {
    @Environment(\.dismiss) private var dismiss
    let record: DayRecord

    var body: some View {
        NavigationStack {
            List(record.periods) { period in
                let (_, name) = TextFormat.splitSubject(period.subject)
                VStack(alignment: .leading, spacing: 6) {
                    HStack {
                        Text("P\(period.hour)")
                            .font(.caption.monospaced().weight(.semibold))
                            .padding(.horizontal, 6)
                            .padding(.vertical, 2)
                            .background(.secondary.opacity(0.15), in: RoundedRectangle(cornerRadius: 6))
                        Text(TextFormat.readable(name))
                            .font(.subheadline.weight(.semibold))
                        Spacer()
                        Image(systemName: period.present ? "checkmark.circle.fill" : "xmark.circle.fill")
                            .foregroundStyle(period.present ? .green : .red)
                    }
                    if !period.topics.isEmpty {
                        ForEach(period.topics, id: \.self) { topic in
                            Text("• \(topic)")
                                .font(.caption)
                                .foregroundStyle(.secondary)
                        }
                    }
                }
                .padding(.vertical, 4)
            }
            .navigationTitle(record.date)
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .confirmationAction) {
                    Button("Done") { dismiss() }
                }
            }
        }
    }
}
