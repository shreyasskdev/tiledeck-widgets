import SwiftUI

struct SignInView: View {
    @Environment(AppStore.self) private var store
    @Environment(\.dismiss) private var dismiss

    @State private var selectedCollege: College?
    @State private var showCollegePicker = false
    @State private var username = ""
    @State private var password = ""

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 24) {
                    VStack(alignment: .leading, spacing: 8) {
                        HStack(spacing: 10) {
                            Image(systemName: "square.grid.2x2.fill")
                                .font(.title)
                                .foregroundStyle(Color.accentColor)
                            Text("TileDeck")
                                .font(.largeTitle.weight(.bold))
                        }
                        Text("Know before you skip. Attendance, timetable, assignments, and marks for Etlab.")
                            .font(.subheadline)
                            .foregroundStyle(.secondary)
                    }
                    .padding(.top, 16)

                    VStack(spacing: 14) {
                        Button {
                            showCollegePicker = true
                        } label: {
                            HStack {
                                VStack(alignment: .leading, spacing: 3) {
                                    Text("College")
                                        .font(.caption)
                                        .foregroundStyle(.secondary)
                                    if let selectedCollege {
                                        Text(selectedCollege.name)
                                            .font(.body.weight(.medium))
                                            .foregroundStyle(.primary)
                                            .multilineTextAlignment(.leading)
                                        Text(selectedCollege.host)
                                            .font(.caption2)
                                            .foregroundStyle(.secondary)
                                    } else {
                                        Text("Choose your college")
                                            .font(.body.weight(.medium))
                                            .foregroundStyle(.secondary)
                                            .multilineTextAlignment(.leading)
                                    }
                                }
                                Spacer()
                                Image(systemName: "chevron.right")
                                    .font(.caption.weight(.semibold))
                                    .foregroundStyle(.tertiary)
                            }
                            .padding(14)
                            .background(.secondary.opacity(0.08), in: RoundedRectangle(cornerRadius: 14))
                        }

                        VStack(spacing: 12) {
                            TextField("Etlab username", text: $username)
                                .textInputAutocapitalization(.never)
                                .autocorrectionDisabled()
                                .padding(14)
                                .background(.secondary.opacity(0.08), in: RoundedRectangle(cornerRadius: 14))

                            SecureField("Password", text: $password)
                                .padding(14)
                                .background(.secondary.opacity(0.08), in: RoundedRectangle(cornerRadius: 14))
                        }

                        if let error = store.errorMessage {
                            ErrorBanner(message: error) {
                                store.errorMessage = nil
                            }
                        }

                        Button {
                            guard let selectedCollege else { return }
                            Task {
                                await store.signIn(
                                    college: selectedCollege,
                                    username: username,
                                    password: password
                                )
                                // Only matters for the sheet that replaces a login Etlab turned down.
                                if store.errorMessage == nil { dismiss() }
                            }
                        } label: {
                            HStack {
                                if store.isSigningIn {
                                    ProgressView()
                                        .tint(.white)
                                } else {
                                    Text("Sign in to Etlab")
                                        .font(.headline)
                                }
                            }
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 14)
                        }
                        .buttonStyle(.borderedProminent)
                        .disabled(store.isSigningIn || selectedCollege == nil || username.trimmingCharacters(in: .whitespaces).isEmpty || password.isEmpty)
                    }

                    Text(
                        selectedCollege.map {
                            "Your login is stored in this device's Keychain and sent only to \($0.host)."
                        } ?? "Your login is stored in this device's Keychain and sent only to your college's Etlab server."
                    )
                        .font(.caption)
                        .foregroundStyle(.secondary)
                        .frame(maxWidth: .infinity, alignment: .center)
                        .multilineTextAlignment(.center)
                }
                .padding(.horizontal, 20)
                .padding(.bottom, 32)
            }
            .navigationBarTitleDisplayMode(.inline)
            .onAppear {
                guard let account = store.account, selectedCollege == nil else { return }
                selectedCollege = account.college
                username = account.username
            }
            .sheet(isPresented: $showCollegePicker) {
                CollegePickerView(selected: $selectedCollege)
            }
        }
    }
}

struct CollegePickerView: View {
    @Environment(\.dismiss) private var dismiss
    @Binding var selected: College?
    @State private var query = ""

    private var filtered: [College] {
        College.search(query)
    }

    var body: some View {
        NavigationStack {
            List(filtered) { college in
                Button {
                    selected = college
                    dismiss()
                } label: {
                    HStack {
                        VStack(alignment: .leading, spacing: 2) {
                            Text(college.name)
                                .font(.body)
                                .foregroundStyle(.primary)
                            Text(college.host)
                                .font(.caption)
                                .foregroundStyle(.secondary)
                        }
                        Spacer()
                        if college.id == selected?.id {
                            Image(systemName: "checkmark")
                                .foregroundStyle(Color.accentColor)
                                .fontWeight(.semibold)
                        }
                    }
                }
            }
            .searchable(text: $query, prompt: "Search college or city (e.g. lbscek, gec)")
            .navigationTitle("Choose College")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Cancel") { dismiss() }
                }
            }
        }
    }
}
