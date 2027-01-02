import Foundation

/// One semester as Etlab lists it. `id` is Etlab's own number for it, not the semester number.
struct Semester: Identifiable, Codable, Hashable, Sendable {
    let id: String
    let name: String

    var number: Int? {
        name.firstMatch(of: /\d+/).flatMap { Int($0.output) }
    }
}

extension [Semester] {
    /// The semesters a student can look at, newest first. Etlab may also list ones that haven't started.
    /// Empty when the current semester isn't in the list, because then nothing says which is which.
    func upTo(_ currentID: String) -> [Semester] {
        guard let current = first(where: { $0.id == currentID }) else { return [] }
        guard let now = current.number, allSatisfy({ $0.number != nil }) else {
            return [current] + filter { $0.id != currentID }
        }
        return filter { $0.id == currentID || $0.number! < now }.sorted { $0.number! > $1.number! }
    }
}
