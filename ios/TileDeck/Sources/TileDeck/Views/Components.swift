import SwiftUI

extension Standing {
    var color: Color {
        switch self {
        case .noClasses: .secondary
        case .critical: .red
        case .atLimit: .orange
        case .safe, .excellent: .green
        }
    }
}

struct AttendanceRing: View {
    let percent: Double
    let color: Color
    var size: CGFloat = 56
    var lineWidth: CGFloat = 7
    var showLabel: Bool = true

    private var progress: Double {
        min(max(percent / 100.0, 0), 1)
    }

    var body: some View {
        ZStack {
            Circle()
                .stroke(Color.secondary.opacity(0.18), lineWidth: lineWidth)
            Circle()
                .trim(from: 0, to: progress)
                .stroke(color, style: StrokeStyle(lineWidth: lineWidth, lineCap: .round))
                .rotationEffect(.degrees(-90))
                .animation(.easeOut(duration: 0.45), value: progress)
            if showLabel {
                Text(TextFormat.percent(percent))
                    .font(.system(size: size * 0.24, weight: .semibold, design: .rounded))
                    .monospacedDigit()
                    .minimumScaleFactor(0.6)
                    .lineLimit(1)
            }
        }
        .frame(width: size, height: size)
    }
}

/// Shown for as long as Etlab turns the saved login down, because nothing updates until it is replaced.
struct LoginRejectedCard: View {
    @State private var signingIn = false

    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            Label("Your attendance isn't updating", systemImage: "exclamationmark.triangle.fill")
                .font(.subheadline.weight(.semibold))
                .foregroundStyle(.red)
            Text("Etlab didn't accept your saved password. If you changed it, sign in with the new one.")
                .font(.footnote)
            Button("Sign in again") { signingIn = true }
                .buttonStyle(.borderedProminent)
                .controlSize(.small)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(14)
        .background(Color.red.opacity(0.1), in: RoundedRectangle(cornerRadius: 16))
        .sheet(isPresented: $signingIn) { SignInView() }
    }
}

/// Lets the student look at an earlier semester. Nothing to show while only one is known.
struct SemesterPicker: View {
    @Environment(AppStore.self) private var store

    var body: some View {
        if store.semesters.count > 1, let shown = store.shownSemester {
            Menu {
                Picker("Semester", selection: Binding(get: { shown }, set: { store.selectSemester($0) })) {
                    ForEach(store.semesters) { Text(title($0)).tag($0) }
                }
            } label: {
                HStack(spacing: 5) {
                    Text(title(shown))
                    Image(systemName: "chevron.down").font(.caption2.weight(.bold))
                }
                .font(.subheadline.weight(.semibold))
                .padding(.horizontal, 14)
                .padding(.vertical, 8)
                .background(.secondary.opacity(0.12), in: Capsule())
            }
            .frame(maxWidth: .infinity, alignment: .leading)
        }
    }

    private func title(_ semester: Semester) -> String {
        semester.number.map { "Semester \($0)" } ?? semester.name
    }
}

/// A page without content that can still be pulled down to refresh.
struct EmptyPage: View {
    let title: String
    let icon: String
    var text: String?
    var retry: (() -> Void)?

    var body: some View {
        ScrollView {
            ContentUnavailableView {
                Label(title, systemImage: icon)
            } description: {
                if let text { Text(text) }
            } actions: {
                if let retry { Button("Try again", action: retry).buttonStyle(.bordered) }
            }
            .padding(.top, 60)
        }
    }
}

struct ErrorBanner: View {
    let message: String
    var onDismiss: (() -> Void)?

    var body: some View {
        HStack(spacing: 10) {
            Image(systemName: "exclamationmark.triangle.fill")
                .foregroundStyle(.red)
            Text(message)
                .font(.footnote)
                .foregroundStyle(.primary)
                .frame(maxWidth: .infinity, alignment: .leading)
            if let onDismiss {
                Button(action: onDismiss) {
                    Image(systemName: "xmark")
                        .font(.caption.weight(.semibold))
                        .foregroundStyle(.secondary)
                }
                .accessibilityLabel("Dismiss")
            }
        }
        .padding(12)
        .background(Color.red.opacity(0.1), in: RoundedRectangle(cornerRadius: 12))
    }
}

struct AdvicePill: View {
    let advice: AttendanceAdvice

    var body: some View {
        Text(advice.shortText)
            .font(.caption.weight(.semibold))
            .foregroundStyle(advice.standing.color)
            .padding(.horizontal, 8)
            .padding(.vertical, 3)
            .background(advice.standing.color.opacity(0.12), in: Capsule())
    }
}
