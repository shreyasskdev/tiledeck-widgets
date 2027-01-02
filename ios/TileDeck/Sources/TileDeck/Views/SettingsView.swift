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
                    Stepper("Safe cutoff: \(store.cutoffs.safe)%", value: $store.cutoffs.safe, in: Cutoffs.safeRange)
                    Stepper("Excellent cutoff: \(store.cutoffs.excellent)%", value: $store.cutoffs.excellent, in: store.cutoffs.safe...Cutoffs.highest)
                    Toggle("Count duty leave as attended", isOn: $store.includeDutyLeave)
                }

                Section {
                    Toggle("New absences", isOn: notification(\.absences))
                    Toggle("Attendance below \(store.cutoffs.safe)%", isOn: notification(\.lowAttendance))
                    Toggle("Assignments due tomorrow", isOn: notification(\.assignments))
                    if store.notificationsBlocked, let url = URL(string: UIApplication.openSettingsURLString) {
                        Link("Allow notifications in iPhone Settings", destination: url)
                    }
                } header: {
                    Text("Notifications")
                } footer: {
                    Text("TileDeck checks when iOS lets it, usually a few times a day, so a notification can come late. Closing the app from the app switcher stops the checks until you open it again.")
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

    private func notification(_ key: WritableKeyPath<NotificationPrefs, Bool>) -> Binding<Bool> {
        Binding {
            store.notificationPrefs[keyPath: key]
        } set: { on in
            var prefs = store.notificationPrefs
            prefs[keyPath: key] = on
            Task { await store.setNotifications(prefs) }
        }
    }
}
