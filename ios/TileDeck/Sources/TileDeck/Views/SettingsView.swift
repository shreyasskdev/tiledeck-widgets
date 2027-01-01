import SwiftUI

struct SettingsView: View {
    @Environment(AppStore.self) private var store
    @State private var confirmSignOut = false

    var body: some View {
        @Bindable var store = store
        NavigationStack {
            Form {
                if let account = store.account {
                    Section("Account") {
                        LabeledContent("College", value: account.college.name)
                        LabeledContent("Username", value: account.username)
                        LabeledContent("Server", value: account.college.host)
                        Button("Refresh now") {
                            Task { await store.refreshAttendance() }
                        }
                        .disabled(store.isRefreshing || store.loginRejected)
                    }
                }

                Section("Attendance Cutoffs") {
                    Stepper("Safe cutoff: \(store.cutoffs.safe)%", value: $store.cutoffs.safe, in: 50...95)
                    Stepper("Excellent cutoff: \(store.cutoffs.excellent)%", value: $store.cutoffs.excellent, in: max(store.cutoffs.safe, 60)...100)
                    Toggle("Count duty leave as attended", isOn: $store.includeDutyLeave)
                }

                Section("About") {
                    LabeledContent("App", value: "TileDeck for iOS")
                    LabeledContent("Source", value: "shreyasskdev/tiledeck-widgets")
                    Text("Unofficial Etlab client. Credentials stay in your device Keychain and are sent only to your college's Etlab server.")
                        .font(.caption)
                        .foregroundStyle(.secondary)
                }

                Section {
                    Button("Sign out", role: .destructive) {
                        confirmSignOut = true
                    }
                }
            }
            .navigationTitle("Settings")
            .confirmationDialog("Sign out of Etlab?", isPresented: $confirmSignOut, titleVisibility: .visible) {
                Button("Sign out", role: .destructive) {
                    Task { await store.signOut() }
                }
                Button("Cancel", role: .cancel) {}
            }
        }
    }
}
