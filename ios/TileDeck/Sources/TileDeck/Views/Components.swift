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
