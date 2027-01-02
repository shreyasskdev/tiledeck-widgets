import Foundation

/// Keeps one Etlab session and makes sure that requests which need it at the same moment share one login.
/// Etlab turns logins down for a while when there are too many.
actor LoginGate<Key: Equatable & Sendable, Session: Equatable & Sendable> {
    private var current: (key: Key, session: Session)?
    private var running: (key: Key, task: Task<Session, Error>)?

    /// The saved session, or a new one from `logIn`. `reused` tells them apart.
    func session(
        for key: Key, logIn: @escaping @Sendable () async throws -> Session
    ) async throws -> (session: Session, reused: Bool) {
        if let current, current.key == key { return (current.session, true) }
        if let running, running.key == key { return (try await running.task.value, false) }

        let task = Task { try await logIn() }
        running = (key, task)
        defer { if running?.task == task { running = nil } }
        let session = try await task.value
        // Signing out in the meantime must not leave a session behind.
        if running?.task == task { current = (key, session) }
        return (session, false)
    }

    func replace(_ old: Session, with new: Session) {
        guard let current, current.session == old else { return }
        self.current = (current.key, new)
    }

    /// Only drops `expired` itself. Another request may have logged in again already.
    func drop(_ expired: Session) {
        if current?.session == expired { current = nil }
    }

    func clear() {
        current = nil
        running = nil
    }
}
