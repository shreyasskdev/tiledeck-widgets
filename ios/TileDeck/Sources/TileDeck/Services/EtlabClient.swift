import Foundation

enum EtlabError: LocalizedError, Sendable {
    case invalidCredentials
    case loginRejected(String)
    case sessionExpired
    case tooManyLogins
    case parsing(String)

    var errorDescription: String? {
        switch self {
        case .invalidCredentials:
            "Invalid username or password."
        case .loginRejected(let message):
            message
        case .sessionExpired:
            "Etlab session expired. Please try again."
        case .tooManyLogins:
            "Etlab is busy and asks to wait. Try again in a few minutes."
        case .parsing(let message):
            message
        }
    }

    var isRejectedLogin: Bool {
        switch self {
        case .invalidCredentials, .loginRejected: true
        default: false
        }
    }
}

/// Where attendance comes from. A protocol so that tests don't need Etlab.
protocol EtlabSource: Sendable {
    func fetchAttendance(account: Account) async throws -> EtlabFetch
    func fetchMonth(account: Account, year: Int, month: Int) async throws -> MonthAttendance
    func fetchCoursework(account: Account) async throws -> Coursework
    func fetchSemesters(account: Account) async throws -> [Semester]
    func fetchSemesterAttendance(account: Account, semesterID: String) async throws -> AttendanceResult
    func fetchSemesterMarks(account: Account, semesterID: String) async throws -> Coursework
    func clearSession() async
}

struct EtlabFetch: Sendable {
    let attendance: AttendanceResult
    let timetable: TimetableResult?
    /// Empty when Etlab doesn't say which semester it is.
    let semesterID: String
}

actor EtlabClient: EtlabSource {
    private static let userAgent = "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0 Mobile Safari/537.36"
    private static let maxSessionals = 8

    private struct Session: Equatable, Sendable {
        let accessToken: String
        var semesterID: String
    }

    private let gate = LoginGate<Account, Session>()
    private let urlSession: URLSession

    init() {
        let config = URLSessionConfiguration.default
        config.timeoutIntervalForRequest = 20
        config.timeoutIntervalForResource = 30
        self.urlSession = URLSession(configuration: config)
    }

    func clearSession() async {
        await gate.clear()
    }

    func fetchAttendance(account: Account) async throws -> EtlabFetch {
        try await withSession(account: account, requireSemester: false) { s in
            let today = Date()
            async let timetableTask: TimetableResult? = try? await fetchTimetable(college: account.college, token: s.accessToken)
            async let marksTask: [Int: String] = s.semesterID.isEmpty
                ? [:]
                : ((try? await fetchDailyAttendance(college: account.college, token: s.accessToken, date: today, semesterID: s.semesterID)) ?? [:])
            let attendance = try await fetchAttendanceBySubject(college: account.college, token: s.accessToken, semesterID: s.semesterID)

            let rawTimetable = await timetableTask
            let marks = await marksTask
            let mergedTimetable = rawTimetable.map { mergeMarks(into: $0, for: today, marks: marks) }
            return EtlabFetch(attendance: attendance, timetable: mergedTimetable, semesterID: s.semesterID)
        }
    }

    func fetchMonth(account: Account, year: Int, month: Int) async throws -> MonthAttendance {
        try await withSession(account: account) { s in
            let body = try await post(
                college: account.college,
                endpoint: "attendancebydayperiod",
                token: s.accessToken,
                payload: ["month": String(month), "semester": s.semesterID, "year": String(year)]
            )
            let json = try parseObject(body, endpoint: "attendancebydayperiod")
            try ensureLoggedIn(json)
            guard let attends = json["attends"] as? [[String: Any]] else {
                throw EtlabError.parsing("No calendar found in Etlab's response.")
            }
            let days = attends.compactMap { d -> DayRecord? in
                let date = String(stringValue(d["date"]).prefix(10))
                let holiday = boolValue(d["holiday"])
                let scheduled = intValue(d["totalperiod"])
                let rawPeriods = (d["periods"] as? [[String: Any]]) ?? []
                let periods = rawPeriods.compactMap { p -> PeriodRecord? in
                    let subject = stringValue(p["subject"])
                    let att = stringValue(p["attendance"]).lowercased()
                    guard !subject.isEmpty, att == "present" || att == "absent" else { return nil }
                    let topics = ((p["topic_cov"] as? [Any]) ?? [])
                        .map { "\($0)".trimmingCharacters(in: .whitespacesAndNewlines) }
                        .filter { !$0.isEmpty && $0.lowercased() != "null" }
                    return PeriodRecord(
                        hour: intValue(p["hour"]) ?? 0,
                        subject: subject,
                        present: att == "present",
                        topics: topics
                    )
                }.sorted { $0.hour < $1.hour }
                guard holiday || !periods.isEmpty else { return nil }
                return DayRecord(
                    date: date,
                    holiday: holiday,
                    periods: periods,
                    scheduled: (scheduled ?? 0) > 0 ? scheduled : nil
                )
            }
            return MonthAttendance(year: year, month: month, days: days, updatedAt: Date())
        }
    }

    func fetchCoursework(account: Account) async throws -> Coursework {
        try await withSession(account: account) { s in
            async let assignmentsTask = fetchAssignments(college: account.college, token: s.accessToken)
            let marks = try await fetchMarks(college: account.college, token: s.accessToken, semesterID: s.semesterID)
            return Coursework(assignments: try await assignmentsTask, marks: marks, updatedAt: Date())
        }
    }

    func fetchSemesters(account: Account) async throws -> [Semester] {
        try await withSession(account: account, requireSemester: false) { s in
            let body = try await send("GET", college: account.college, endpoint: "semesterlist", token: s.accessToken)
            guard let list = (try? JSONSerialization.jsonObject(with: body)) as? [[String: Any]] else {
                // An expired session answers with an object instead of a list.
                try ensureLoggedIn(try parseObject(body, endpoint: "semesterlist"))
                throw EtlabError.parsing("Etlab returned an unexpected response (semesterlist).")
            }
            return list.map { Semester(id: stringValue($0["id"]), name: stringValue($0["name"])) }
                .filter { !$0.id.isEmpty && !$0.name.isEmpty }
        }
    }

    /// Attendance of any semester, also a finished one.
    func fetchSemesterAttendance(account: Account, semesterID: String) async throws -> AttendanceResult {
        try await withSession(account: account, requireSemester: false) { s in
            try await fetchAttendanceBySubject(college: account.college, token: s.accessToken, semesterID: semesterID)
        }
    }

    /// Marks of any semester. Etlab's assignments aren't split by semester, so they are left out.
    func fetchSemesterMarks(account: Account, semesterID: String) async throws -> Coursework {
        try await withSession(account: account, requireSemester: false) { s in
            let marks = try await fetchMarks(college: account.college, token: s.accessToken, semesterID: semesterID)
            return Coursework(assignments: [], marks: marks, updatedAt: Date())
        }
    }

    private func fetchMarks(college: College, token: String, semesterID: String) async throws -> Marks {
        async let internals = fetchMarksList(college: college, endpoint: "resultinternal", token: token, payload: ["sem_id": semesterID])
        async let moduleTests = fetchModuleTests(college: college, token: token, semesterID: semesterID)
        let sessionals = try await fetchSessionals(college: college, token: token, semesterID: semesterID)
        return Marks(sessionals: sessionals, internals: try await internals, moduleTests: try await moduleTests)
    }

    // MARK: - Session Helper

    private func withSession<T: Sendable>(
        account: Account,
        requireSemester: Bool = true,
        _ operation: (Session) async throws -> T
    ) async throws -> T {
        var (session, reused) = try await gate.session(for: account) { try await self.logIn(account: account) }
        if requireSemester && session.semesterID.isEmpty {
            session = try await addSemester(to: session, account: account)
        }
        do {
            return try await operation(session)
        } catch EtlabError.sessionExpired {
            await gate.drop(session)
            guard reused else { throw EtlabError.sessionExpired }
        }
        session = try await gate.session(for: account) { try await self.logIn(account: account) }.session
        if requireSemester && session.semesterID.isEmpty {
            session = try await addSemester(to: session, account: account)
        }
        return try await operation(session)
    }

    private func logIn(account: Account) async throws -> Session {
        let login = try await performLogin(account: account)
        guard login.semesterID.isEmpty else { return Session(accessToken: login.accessToken, semesterID: login.semesterID) }
        let semesterID = try? await fetchProfileSemesterID(college: account.college, token: login.accessToken)
        return Session(accessToken: login.accessToken, semesterID: semesterID ?? "")
    }

    private func addSemester(to session: Session, account: Account) async throws -> Session {
        var complete = session
        complete.semesterID = try await fetchProfileSemesterID(college: account.college, token: session.accessToken)
        await gate.replace(session, with: complete)
        return complete
    }

    // MARK: - Endpoints

    private func performLogin(account: Account) async throws -> (accessToken: String, semesterID: String) {
        let (data, httpCode) = try await rawSend(
            "POST",
            college: account.college,
            endpoint: "login",
            token: nil,
            payload: ["username": account.username, "password": account.password]
        )
        guard let json = (try? JSONSerialization.jsonObject(with: data)) as? [String: Any] else {
            if httpCode == 429 { throw EtlabError.tooManyLogins }
            throw EtlabError.parsing("Etlab isn't working properly right now (HTTP \(httpCode)). Try again later.")
        }
        let loggedIn = boolValue(json["login"])
        let token = stringValue(json["access_token"])
        guard loggedIn, !token.isEmpty else {
            throw classifyLoginFailure(httpCode: httpCode, json: json, reason: stringValue(json["error"]))
        }
        return (token, stringValue(json["sem_id"]))
    }

    private func fetchProfileSemesterID(college: College, token: String) async throws -> String {
        let body = try await post(college: college, endpoint: "profile", token: token, payload: [:])
        let json = try parseObject(body, endpoint: "profile")
        try ensureLoggedIn(json)
        let sem = stringValue(json["sem_id"])
        guard !sem.isEmpty else {
            throw EtlabError.parsing("No current semester found in profile.")
        }
        return sem
    }

    private func fetchAttendanceBySubject(college: College, token: String, semesterID: String) async throws -> AttendanceResult {
        let body = try await post(college: college, endpoint: "attendancebysubject", token: token, payload: ["sem_id": semesterID])
        let json = try parseObject(body, endpoint: "attendancebysubject")
        try ensureLoggedIn(json)
        guard let rawSubjects = json["subjects"] as? [[String: Any]] else {
            throw EtlabError.parsing("No subjects found in Etlab's response.")
        }

        var subjects: [SubjectAttendance] = []
        var sumPresent = 0
        var sumTotal = 0

        for s in rawSubjects {
            let code = stringValue(s["code"]).uppercased()
            guard !code.isEmpty else { continue }
            let name = TextFormat.readable(stringValue(s["subject"]))
            let parts = stringValue(s["total_subject"]).split(separator: "/").map { Int($0.trimmingCharacters(in: .whitespaces)) }
            let present = parts.count >= 1 ? (parts[0] ?? 0) : 0
            let total = parts.count >= 2 ? (parts[1] ?? 0) : 0
            let percent = parsePercent(stringValue(s["percentage_subject"])) ?? (total > 0 ? Double(present) * 100.0 / Double(total) : 0.0)

            let dutyParts = stringValue(s["total_dutyleave"]).split(separator: "/").map { Int($0.trimmingCharacters(in: .whitespaces)) }
            let dutyPresent: Int? = (dutyParts.count == 2 && dutyParts[1] != nil) ? dutyParts[0] : nil
            let dutyTotal: Int? = (dutyParts.count == 2 && dutyParts[0] != nil) ? dutyParts[1] : nil

            subjects.append(
                SubjectAttendance(
                    code: code,
                    name: name.isEmpty ? code : name,
                    present: present,
                    total: total,
                    percent: percent,
                    dutyPresent: dutyPresent,
                    dutyTotal: dutyTotal
                )
            )
            sumPresent += present
            sumTotal += total
        }

        let overall = parsePercent(stringValue(json["total_percent"])) ?? (sumTotal > 0 ? Double(sumPresent) * 100.0 / Double(sumTotal) : 0.0)
        return AttendanceResult(
            subjects: subjects,
            totalPresent: sumPresent,
            totalHours: sumTotal,
            overallPercent: overall,
            updatedAt: Date()
        )
    }

    private func fetchTimetable(college: College, token: String) async throws -> TimetableResult {
        let body = try await post(college: college, endpoint: "timetable", token: token, payload: [:])
        let json = try parseObject(body, endpoint: "timetable")
        try ensureLoggedIn(json)
        guard let rawDays = json["timetable"] as? [[String: Any]] else {
            throw EtlabError.parsing("No timetable found in Etlab's response.")
        }
        let days = rawDays.map { d in
            let day = stringValue(d["day"])
            let rawSubs = (d["sub"] as? [[String: Any]]) ?? []
            let subs = rawSubs.map { s in
                TimetablePeriod(hour: intValue(s["hour"]) ?? 0, subject: stringValue(s["subject"]), attendanceStatus: nil)
            }
            return TimetableDay(day: day, subjects: subs)
        }
        return TimetableResult(timetable: days, updatedAt: Date())
    }

    private func fetchDailyAttendance(college: College, token: String, date: Date, semesterID: String) async throws -> [Int: String] {
        let body = try await post(
            college: college,
            endpoint: "attendancebydaydate",
            token: token,
            payload: ["date": isoDateString(date), "semester": semesterID]
        )
        let json = try parseObject(body, endpoint: "attendancebydaydate")
        guard let attends = json["attends"] as? [[String: Any]] else { return [:] }
        var map: [Int: String] = [:]
        for entry in attends {
            let hour = intValue(entry["hour"]) ?? 0
            let status = stringValue(entry["attendance"])
            if hour > 0 && !status.isEmpty { map[hour] = status }
        }
        return map
    }

    private func fetchAssignments(college: College, token: String) async throws -> [Assignment] {
        let body = try await post(
            college: college,
            endpoint: "assignments",
            token: token,
            payload: ["filter": "", "sem_id": "", "sort": ""]
        )
        let json = try parseObject(body, endpoint: "assignments")
        try ensureLoggedIn(json)
        guard let list = json["assignments"] as? [[String: Any]] else {
            throw EtlabError.parsing("No assignments found in Etlab's response.")
        }
        return list.map { a in
            let uploadedRaw = stringValue(a["uploaded_file"])
            let stripped = uploadedRaw.replacingOccurrences(of: "^https?://[^/]+", with: "", options: .regularExpression)
                .trimmingCharacters(in: CharacterSet(charactersIn: "/"))
            let submitted = !stripped.isEmpty
            let url = stringValue(a["url"])
            let questionUrl = (url.hasPrefix("https://") || url.hasPrefix("http://")) ? url : ""
            return Assignment(
                id: stringValue(a["id"]),
                subject: stringValue(a["subject"]),
                title: stringValue(a["title"]),
                details: TextFormat.plainText(fromHTML: stringValue(a["details"])),
                issued: stringValue(a["issue_date"]),
                lastDate: stringValue(a["last_date"]),
                questionUrl: questionUrl,
                due: boolValue(a["can_submit"]) && !(boolValue(a["upload"]) && submitted),
                submitted: submitted
            )
        }
    }

    private func fetchMarksList(college: College, endpoint: String, token: String, payload: [String: String]) async throws -> [MarkItem] {
        let body = try await post(college: college, endpoint: endpoint, token: token, payload: payload)
        if let list = (try? JSONSerialization.jsonObject(with: body)) as? [[String: Any]] {
            return list.map {
                MarkItem(
                    subject: stringValue($0["subject"]),
                    obtained: stringValue($0["obtained_mark"]),
                    max: stringValue($0["max_mark"]),
                    exam: ""
                )
            }
        }
        if let json = (try? JSONSerialization.jsonObject(with: body)) as? [String: Any] {
            try ensureLoggedIn(json)
        }
        throw EtlabError.parsing("Etlab returned an unexpected response (\(endpoint)).")
    }

    private func fetchModuleTests(college: College, token: String, semesterID: String) async throws -> [MarkItem] {
        let body = try await post(college: college, endpoint: "resultmoduletest", token: token, payload: ["sem_id": semesterID])
        let json = try parseObject(body, endpoint: "resultmoduletest")
        try ensureLoggedIn(json)
        let list = (json["module_test"] as? [[String: Any]]) ?? []
        return list.map { item in
            let parts = stringValue(item["mark"]).split(separator: "/")
            return MarkItem(
                subject: stringValue(item["subject"]),
                obtained: parts.first.map { $0.trimmingCharacters(in: .whitespaces) } ?? "",
                max: parts.count >= 2 ? parts[1].trimmingCharacters(in: .whitespaces) : "",
                exam: stringValue(item["name"])
            )
        }
    }

    private func fetchSessionals(college: College, token: String, semesterID: String) async throws -> [Int: [MarkItem]] {
        var result: [Int: [MarkItem]] = [:]
        for exam in 1...Self.maxSessionals {
            let marks = try await fetchMarksList(
                college: college,
                endpoint: "resultsessional",
                token: token,
                payload: ["sem_id": semesterID, "session": String(exam)]
            )
            if marks.isEmpty { break }
            result[exam] = marks
        }
        return result
    }

    // MARK: - Networking & Parsing

    private func post(college: College, endpoint: String, token: String, payload: [String: String]) async throws -> Data {
        try await send("POST", college: college, endpoint: endpoint, token: token, payload: payload)
    }

    private func send(_ method: String, college: College, endpoint: String, token: String, payload: [String: String]? = nil) async throws -> Data {
        let (data, status) = try await rawSend(method, college: college, endpoint: endpoint, token: token, payload: payload)
        if status == 401 { throw EtlabError.sessionExpired }
        guard (200...299).contains(status) else {
            throw EtlabError.parsing("Etlab answered with an error (\(endpoint), HTTP \(status)).")
        }
        return data
    }

    private func rawSend(_ method: String, college: College, endpoint: String, token: String?, payload: [String: String]?) async throws -> (Data, Int) {
        guard let url = URL(string: "\(college.baseURL)/androidapp/app/\(endpoint)") else {
            throw EtlabError.parsing("Invalid server URL for \(college.name).")
        }
        var request = URLRequest(url: url)
        request.httpMethod = method
        request.setValue(Self.userAgent, forHTTPHeaderField: "User-Agent")
        request.setValue("application/json", forHTTPHeaderField: "Content-Type")
        if let token {
            request.setValue("Bearer \(token)", forHTTPHeaderField: "Authorization")
        }
        request.httpBody = try payload.map { try JSONSerialization.data(withJSONObject: $0) }
        let (data, response) = try await urlSession.data(for: request)
        let code = (response as? HTTPURLResponse)?.statusCode ?? 0
        return (data, code)
    }

    private func parseObject(_ data: Data, endpoint: String) throws -> [String: Any] {
        guard let json = (try? JSONSerialization.jsonObject(with: data)) as? [String: Any] else {
            throw EtlabError.parsing("Etlab returned an unexpected response (\(endpoint)).")
        }
        return json
    }

    private func ensureLoggedIn(_ json: [String: Any]) throws {
        if let login = json["login"], !boolValue(login) {
            throw EtlabError.sessionExpired
        }
    }

    private func classifyLoginFailure(httpCode: Int, json: [String: Any], reason: String) -> EtlabError {
        let message = stringValue(json["message"])
        let tooMany = reason.range(of: "too many|rate limit", options: [.regularExpression, .caseInsensitive]) != nil
            || message.range(of: "too many|rate limit", options: [.regularExpression, .caseInsensitive]) != nil
        if httpCode == 429 || tooMany { return .tooManyLogins }
        if httpCode >= 500 || httpCode == 404 || httpCode == 408 {
            return .parsing("Etlab isn't working properly right now (HTTP \(httpCode)). Try again later.")
        }
        if reason.range(of: "update|upgrade|discontinu|maintenance|version|busy|unavailable|temporar|server|timed? ?out", options: [.regularExpression, .caseInsensitive]) != nil {
            return .parsing(reason)
        }
        if !reason.isEmpty { return .loginRejected(reason) }
        if json["login"] != nil || httpCode == 401 { return .invalidCredentials }
        return .parsing("Etlab returned an unexpected login response.")
    }

    private func mergeMarks(into timetable: TimetableResult, for date: Date, marks: [Int: String]) -> TimetableResult {
        guard let key = etlabDayKey(date) else { return timetable }
        return TimetableResult(
            timetable: timetable.timetable.map { day in
                guard day.day == key else { return day }
                return TimetableDay(
                    day: day.day,
                    subjects: day.subjects.map {
                        TimetablePeriod(hour: $0.hour, subject: $0.subject, attendanceStatus: marks[$0.hour])
                    }
                )
            },
            updatedAt: timetable.updatedAt
        )
    }

    private func stringValue(_ raw: Any?) -> String {
        guard let raw, !(raw is NSNull) else { return "" }
        return "\(raw)".trimmingCharacters(in: .whitespacesAndNewlines)
    }

    private func boolValue(_ raw: Any?) -> Bool {
        if let b = raw as? Bool { return b }
        if let n = raw as? NSNumber { return n.boolValue }
        if let s = raw as? String { return ["true", "1", "yes"].contains(s.lowercased()) }
        return false
    }

    private func intValue(_ raw: Any?) -> Int? {
        if let i = raw as? Int { return i }
        if let n = raw as? NSNumber { return n.intValue }
        if let s = raw as? String { return Int(s.trimmingCharacters(in: .whitespaces)) }
        return nil
    }

    private func parsePercent(_ raw: String) -> Double? {
        let cleaned = raw.replacingOccurrences(of: "%", with: "").trimmingCharacters(in: .whitespaces)
        guard let value = Double(cleaned), value.isFinite else { return nil }
        return value
    }
}
