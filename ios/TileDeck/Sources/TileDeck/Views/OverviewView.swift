import SwiftUI

struct OverviewView: View {
    @Environment(AppStore.self) private var store
    @State private var selectedSubject: SubjectAttendance?
    @State private var sortLowestFirst = false

    private var isPast: Bool { store.pastSemester != nil }

    private var sortedSubjects: [SubjectAttendance] {
        guard let list = store.displayedAttendance?.subjects else { return [] }
        if !sortLowestFirst { return list }
        return list.sorted { lhs, rhs in
            let lRank = lhs.noClassesYet ? 1000.0 : lhs.percent
            let rRank = rhs.noClassesYet ? 1000.0 : rhs.percent
            return lRank < rRank
        }
    }

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(spacing: 16) {
                    if store.loginRejected {
                        LoginRejectedCard()
                    } else if let error = isPast ? store.pastError : store.errorMessage {
                        ErrorBanner(message: error) {
                            store.errorMessage = nil
                            store.pastError = nil
                        }
                    }

                    SemesterPicker()

                    if let data = store.displayedAttendance {
                        overallCard(data)
                        if !isPast {
                            TimelineView(.everyMinute) { todayCard(now: $0.date) }
                        }
                        subjectsSection
                    } else if isPast ? store.isLoadingPast : store.isRefreshing {
                        ProgressView("Loading attendance...")
                            .padding(.top, 80)
                    } else {
                        ContentUnavailableView(
                            "No Attendance Data",
                            systemImage: "chart.pie",
                            description: Text("Pull down to fetch your latest attendance from Etlab.")
                        )
                        .padding(.top, 40)
                    }
                }
                .padding(.horizontal, 16)
                .padding(.vertical, 12)
            }
            .navigationTitle("Overview")
            .refreshable {
                await store.refreshShown()
            }
            .task(id: store.pastSemester) {
                await store.loadPastAttendance()
            }
            .toolbar {
                ToolbarItem(placement: .topBarTrailing) {
                    Menu {
                        Button {
                            sortLowestFirst = false
                        } label: {
                            Label("Etlab order", systemImage: sortLowestFirst ? "" : "checkmark")
                        }
                        Button {
                            sortLowestFirst = true
                        } label: {
                            Label("Lowest first", systemImage: sortLowestFirst ? "checkmark" : "")
                        }
                        if store.attendance?.hasDutyLeave == true {
                            Divider()
                            Toggle("Count duty leave", isOn: Bindable(store).includeDutyLeave)
                        }
                    } label: {
                        Image(systemName: "arrow.up.arrow.down.circle")
                    }
                }
            }
            .sheet(item: $selectedSubject) { subject in
                SubjectDetailSheet(subject: subject, isPast: isPast)
            }
        }
    }

    private func overallCard(_ data: AttendanceResult) -> some View {
        let advice = adviseAttendance(present: data.totalPresent, total: data.totalHours, cutoffs: store.cutoffs)
        return HStack(spacing: 18) {
            AttendanceRing(
                percent: data.overallPercent,
                color: advice.standing.color,
                size: 96,
                lineWidth: 11
            )
            VStack(alignment: .leading, spacing: 6) {
                Text(advice.standing == .critical ? "Low attendance" : "Overall attendance")
                    .font(.subheadline.weight(.semibold))
                    .foregroundStyle(advice.standing == .critical ? .red : .secondary)
                Text("\(data.totalPresent) / \(data.totalHours) hours")
                    .font(.title3.weight(.semibold))
                    .monospacedDigit()
                Text(isPast ? "This semester is over" : advice.longText)
                    .font(.footnote)
                    .foregroundStyle(.secondary)
                TimelineView(.everyMinute) { _ in
                    Text(updatedText(data.updatedAt))
                        .font(.caption2)
                        .foregroundStyle(.secondary)
                }
            }
            Spacer()
        }
        .padding(18)
        .background(.secondary.opacity(0.08), in: RoundedRectangle(cornerRadius: 20))
    }

    private func todayCard(now: Date) -> some View {
        let schedule = store.todaySchedule(now: now)
        return VStack(alignment: .leading, spacing: 10) {
            HStack {
                Text("Today")
                    .font(.headline)
                Spacer()
                Text(now.formatted(.dateTime.weekday(.abbreviated).day().month(.abbreviated)))
                    .font(.caption)
                    .foregroundStyle(.secondary)
            }

            if schedule.items.isEmpty {
                Text(schedule.message ?? "No classes today")
                    .font(.subheadline)
                    .foregroundStyle(.secondary)
                    .padding(.vertical, 4)
            } else {
                VStack(spacing: 8) {
                    ForEach(schedule.items) { item in
                        HStack(spacing: 10) {
                            RoundedRectangle(cornerRadius: 2)
                                .fill(item.isNow ? Color.accentColor : Color.secondary.opacity(0.35))
                                .frame(width: 4, height: 32)
                            VStack(alignment: .leading, spacing: 1) {
                                Text(item.name)
                                    .font(.subheadline.weight(.semibold))
                                    .lineLimit(1)
                                Text(item.timeText)
                                    .font(.caption)
                                    .foregroundStyle(item.isNow ? Color.accentColor : Color.secondary)
                            }
                            Spacer()
                            if item.isPresent {
                                Image(systemName: "checkmark.circle.fill")
                                    .foregroundStyle(.green)
                            } else if item.isAbsent {
                                Image(systemName: "xmark.circle.fill")
                                    .foregroundStyle(.red)
                            } else {
                                Image(systemName: "circle")
                                    .foregroundStyle(.tertiary)
                            }
                        }
                        .opacity(item.isOver && !item.isNow ? 0.65 : 1.0)
                    }
                }
            }
        }
        .padding(16)
        .background(.secondary.opacity(0.08), in: RoundedRectangle(cornerRadius: 18))
    }

    private var subjectsSection: some View {
        VStack(alignment: .leading, spacing: 10) {
            HStack {
                Text("Subjects")
                    .font(.headline)
                Spacer()
                Text("Cutoff \(store.cutoffs.safe)%")
                    .font(.caption)
                    .foregroundStyle(.secondary)
            }
            .padding(.horizontal, 4)

            ForEach(sortedSubjects) { subject in
                let advice = adviseAttendance(present: subject.present, total: subject.total, cutoffs: store.cutoffs)
                Button {
                    selectedSubject = subject
                } label: {
                    HStack(spacing: 14) {
                        AttendanceRing(
                            percent: subject.percent,
                            color: advice.standing.color,
                            size: 50,
                            lineWidth: 6
                        )
                        VStack(alignment: .leading, spacing: 3) {
                            Text(subject.name)
                                .font(.subheadline.weight(.semibold))
                                .foregroundStyle(.primary)
                                .lineLimit(2)
                                .multilineTextAlignment(.leading)
                            HStack(spacing: 8) {
                                Text("\(subject.present)/\(subject.total)")
                                    .font(.caption)
                                    .monospacedDigit()
                                    .foregroundStyle(.secondary)
                                if !isPast { AdvicePill(advice: advice) }
                            }
                        }
                        Spacer()
                        Image(systemName: "chevron.right")
                            .font(.caption)
                            .foregroundStyle(.tertiary)
                    }
                    .padding(12)
                    .background(.secondary.opacity(0.08), in: RoundedRectangle(cornerRadius: 16))
                }
                .buttonStyle(.plain)
            }
        }
    }
}

struct SubjectDetailSheet: View {
    @Environment(AppStore.self) private var store
    @Environment(\.dismiss) private var dismiss
    let subject: SubjectAttendance
    /// A finished semester has no classes left to attend or skip.
    let isPast: Bool
    @State private var customShortName = ""

    var body: some View {
        let advice = adviseAttendance(present: subject.present, total: subject.total, cutoffs: store.cutoffs)
        NavigationStack {
            List {
                Section {
                    HStack(spacing: 20) {
                        AttendanceRing(
                            percent: subject.percent,
                            color: advice.standing.color,
                            size: 84,
                            lineWidth: 10
                        )
                        VStack(alignment: .leading, spacing: 6) {
                            Text(subject.code)
                                .font(.caption.monospaced())
                                .foregroundStyle(.secondary)
                            Text("\(subject.present) attended of \(subject.total)")
                                .font(.headline)
                            if !isPast {
                                Text(advice.longText)
                                    .font(.subheadline)
                                    .foregroundStyle(advice.standing.color)
                            }
                        }
                    }
                    .padding(.vertical, 6)
                }

                Section("Cutoffs") {
                    LabeledContent("Safe (\(store.cutoffs.safe)%)") {
                        Text(cutoffText(needed: advice.neededForSafe, spare: advice.canSkip))
                            .foregroundStyle(advice.neededForSafe > 0 ? .red : .green)
                    }
                    LabeledContent("Excellent (\(store.cutoffs.excellent)%)") {
                        Text(cutoffText(needed: advice.neededForExcellent, spare: advice.canSkipExcellent))
                            .foregroundStyle(advice.neededForExcellent > 0 ? .orange : .green)
                    }
                    if let dp = subject.dutyPresent, let dt = subject.dutyTotal, dp != subject.present {
                        LabeledContent("With duty leave") {
                            let pct = dt > 0 ? Double(dp) * 100.0 / Double(dt) : 0
                            Text("\(dp)/\(dt) (\(TextFormat.percent(pct))%)")
                        }
                    }
                }

                Section("Custom short name") {
                    TextField(TextFormat.shortName(name: subject.name, code: subject.code), text: $customShortName)
                        .textInputAutocapitalization(.characters)
                    Button("Save short name") {
                        store.setShortName(customShortName, for: subject.code)
                        dismiss()
                    }
                }
            }
            .navigationTitle(subject.name)
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .confirmationAction) {
                    Button("Done") { dismiss() }
                }
            }
            .onAppear {
                customShortName = store.shortNames[subject.code.uppercased()] ?? ""
            }
        }
    }

    private func cutoffText(needed: Int, spare: Int) -> String {
        if isPast { return needed > 0 ? "Not reached" : "Reached" }
        return needed > 0 ? "Attend \(needed)" : "Skip \(spare)"
    }
}
