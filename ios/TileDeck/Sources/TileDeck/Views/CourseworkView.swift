import SwiftUI

struct CourseworkView: View {
    @Environment(AppStore.self) private var store

    enum SectionMode: String, CaseIterable {
        case assignments = "Assignments"
        case marks = "Marks"
    }

    @State private var mode: SectionMode = .assignments
    @State private var selectedAssignment: Assignment?

    var body: some View {
        NavigationStack {
            VStack(spacing: 0) {
                Picker("View", selection: $mode) {
                    ForEach(SectionMode.allCases, id: \.self) { item in
                        Text(item.rawValue).tag(item)
                    }
                }
                .pickerStyle(.segmented)
                .padding(.horizontal, 16)
                .padding(.vertical, 8)

                if let error = store.courseworkError {
                    ErrorBanner(message: error) { store.courseworkError = nil }
                        .padding(.horizontal, 16)
                        .padding(.bottom, 8)
                }

                if let coursework = store.coursework {
                    switch mode {
                    case .assignments:
                        assignmentsList(coursework.assignments)
                    case .marks:
                        marksList(coursework.marks)
                    }
                } else if store.isLoadingCoursework {
                    Spacer()
                    ProgressView("Loading coursework...")
                    Spacer()
                } else {
                    ContentUnavailableView(
                        "No Coursework Loaded",
                        systemImage: "doc.text",
                        description: Text("Pull to refresh or tap retry.")
                    )
                    Spacer()
                }
            }
            .navigationTitle("Work")
            .refreshable {
                await store.loadCoursework(force: true)
            }
            .task {
                await store.loadCoursework()
            }
            .sheet(item: $selectedAssignment) { assignment in
                AssignmentDetailSheet(assignment: assignment)
            }
        }
    }

    private func assignmentsList(_ assignments: [Assignment]) -> some View {
        Group {
            if assignments.isEmpty {
                ContentUnavailableView("No Assignments", systemImage: "checkmark.circle")
            } else {
                List(assignments) { item in
                    Button {
                        selectedAssignment = item
                    } label: {
                        VStack(alignment: .leading, spacing: 5) {
                            HStack {
                                Text(item.title)
                                    .font(.subheadline.weight(.semibold))
                                    .foregroundStyle(.primary)
                                    .lineLimit(2)
                                Spacer()
                                statusBadge(for: item)
                            }
                            Text(TextFormat.readable(TextFormat.splitSubject(item.subject).name))
                                .font(.caption)
                                .foregroundStyle(.secondary)
                            if !item.lastDate.isEmpty {
                                Text("Due \(item.lastDate)")
                                    .font(.caption2)
                                    .foregroundStyle(item.due ? .orange : .secondary)
                            }
                        }
                        .padding(.vertical, 3)
                    }
                    .buttonStyle(.plain)
                }
                .listStyle(.insetGrouped)
            }
        }
    }

    @ViewBuilder
    private func statusBadge(for item: Assignment) -> some View {
        if item.submitted {
            Text("Done")
                .font(.caption2.weight(.semibold))
                .foregroundStyle(.green)
                .padding(.horizontal, 7)
                .padding(.vertical, 2)
                .background(Color.green.opacity(0.14), in: Capsule())
        } else if item.due {
            Text("Due")
                .font(.caption2.weight(.semibold))
                .foregroundStyle(.orange)
                .padding(.horizontal, 7)
                .padding(.vertical, 2)
                .background(Color.orange.opacity(0.14), in: Capsule())
        }
    }

    private func marksList(_ marks: Marks) -> some View {
        let sessionalKeys = marks.sessionals.keys.sorted()
        let isEmpty = sessionalKeys.isEmpty && marks.internals.isEmpty && marks.moduleTests.isEmpty

        return Group {
            if isEmpty {
                ContentUnavailableView("No Marks Yet", systemImage: "chart.bar")
            } else {
                List {
                    ForEach(sessionalKeys, id: \.self) { exam in
                        Section("Sessional \(exam)") {
                            ForEach(marks.sessionals[exam] ?? []) { m in
                                markRow(m)
                            }
                        }
                    }

                    if !marks.internals.isEmpty {
                        Section("Internal Marks") {
                            ForEach(marks.internals) { m in
                                markRow(m)
                            }
                        }
                    }

                    if !marks.moduleTests.isEmpty {
                        Section("Module Tests") {
                            ForEach(marks.moduleTests) { m in
                                markRow(m)
                            }
                        }
                    }
                }
                .listStyle(.insetGrouped)
            }
        }
    }

    private func markRow(_ mark: MarkItem) -> some View {
        let (_, cleanName) = TextFormat.splitSubject(mark.subject)
        return HStack {
            VStack(alignment: .leading, spacing: 2) {
                Text(TextFormat.readable(cleanName))
                    .font(.subheadline)
                if !mark.exam.isEmpty {
                    Text(mark.exam)
                        .font(.caption2)
                        .foregroundStyle(.secondary)
                }
            }
            Spacer()
            Text(mark.max.isEmpty ? mark.obtained : "\(mark.obtained) / \(mark.max)")
                .font(.subheadline.weight(.semibold).monospacedDigit())
        }
    }
}

struct AssignmentDetailSheet: View {
    @Environment(\.dismiss) private var dismiss
    let assignment: Assignment

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 14) {
                    Text(assignment.title)
                        .font(.title3.weight(.bold))

                    Text(TextFormat.readable(TextFormat.splitSubject(assignment.subject).name))
                        .font(.subheadline)
                        .foregroundStyle(.secondary)

                    HStack(spacing: 16) {
                        if !assignment.issued.isEmpty {
                            Label("Issued \(assignment.issued)", systemImage: "calendar")
                        }
                        if !assignment.lastDate.isEmpty {
                            Label("Due \(assignment.lastDate)", systemImage: "clock")
                        }
                    }
                    .font(.caption)
                    .foregroundStyle(.secondary)

                    if !assignment.details.isEmpty {
                        Divider()
                        Text(assignment.details)
                            .font(.body)
                    }

                    if let url = URL(string: assignment.questionUrl), !assignment.questionUrl.isEmpty {
                        Link(destination: url) {
                            Label("Open question paper", systemImage: "arrow.up.right.square")
                                .frame(maxWidth: .infinity)
                        }
                        .buttonStyle(.borderedProminent)
                        .padding(.top, 8)
                    }
                }
                .padding(20)
            }
            .navigationTitle("Assignment")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .confirmationAction) {
                    Button("Done") { dismiss() }
                }
            }
        }
    }
}
