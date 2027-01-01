import Foundation

struct College: Identifiable, Hashable, Codable, Sendable {
    let id: String
    let name: String
    let domain: String

    var host: String { "\(id).etlab.\(domain)" }
    var baseURL: String { "https://\(host)" }
}

extension College {
    static let lbscek = all.first { $0.id == "lbscek" }!

    static let all: [College] = [
        College(id: "asiet", name: "Adi Shankara Institute of Engineering and Technology, Kalady", domain: "app"),
        College(id: "awh", name: "AWH Engineering College, Kozhikode", domain: "app"),
        College(id: "baselius", name: "Baselius College, Kottayam", domain: "in"),
        College(id: "carmelcet", name: "Carmel College of Engineering and Technology", domain: "app"),
        College(id: "christ", name: "Christ College of Engineering, Irinjalakuda", domain: "app"),
        College(id: "cempunnapra", name: "College of Engineering and Management, Punnapra", domain: "app"),
        College(id: "cetp", name: "College of Engineering and Technology, Payyanur", domain: "in"),
        College(id: "cek", name: "College of Engineering Kidangoor, Kottayam", domain: "in"),
        College(id: "cep", name: "College of Engineering Perumon, Kollam", domain: "in"),
        College(id: "coet", name: "College of Engineering Thalassery", domain: "in"),
        College(id: "cetkr", name: "College of Engineering Trikaripur", domain: "in"),
        College(id: "cet", name: "College of Engineering Trivandrum", domain: "in"),
        College(id: "cev", name: "College of Engineering Vadakara", domain: "in"),
        College(id: "con", name: "College of Nursing", domain: "in"),
        College(id: "cop", name: "College of Pharmacy, Anjarakandy", domain: "in"),
        College(id: "gcek", name: "Government College of Engineering, Kannur", domain: "in"),
        College(id: "gecb", name: "Government Engineering College Barton Hill, Thiruvananthapuram", domain: "in"),
        College(id: "geci", name: "Government Engineering College Idukki", domain: "in"),
        College(id: "geckkd", name: "Government Engineering College, Kozhikode", domain: "in"),
        College(id: "gecskp", name: "Government Engineering College, Sreekrishnapuram", domain: "in"),
        College(id: "gectcr", name: "Government Engineering College, Thrissur", domain: "in"),
        College(id: "gecwyd", name: "Government Engineering College, Wayanad", domain: "in"),
        College(id: "git", name: "Gregorian Institute of Technology", domain: "app"),
        College(id: "iccs", name: "ICCS College of Engineering and Management", domain: "in"),
        College(id: "iesca", name: "IES College of Architecture", domain: "app"),
        College(id: "iesce", name: "IES College of Engineering, Chittilappilly", domain: "app"),
        College(id: "icet", name: "Ilahia College of Engineering and Technology", domain: "in"),
        College(id: "iipe", name: "Indira Gandhi Institute of Polytechnic and Engineering", domain: "in"),
        College(id: "ipms", name: "Institute of Paramedical Sciences", domain: "in"),
        College(id: "jcmcsiit", name: "John Cox Memorial CSI Institute of Technology, Trivandrum", domain: "in"),
        College(id: "jecc", name: "Jyothi Engineering College, Cheruthuruthy", domain: "in"),
        College(id: "kdc", name: "Kannur Dental College", domain: "in"),
        College(id: "kmctce", name: "KMCT Engineering College, Kozhikode", domain: "app"),
        College(id: "kmctcew", name: "KMCT Women's Engineering College, Kozhikode", domain: "in"),
        College(id: "kmeacoa", name: "KMEA College of Architecture, Aluva", domain: "in"),
        College(id: "kmeaarts", name: "KMEA College of Arts and Science", domain: "in"),
        College(id: "kmea", name: "KMEA Engineering College, Aluva", domain: "in"),
        College(id: "lbscek", name: "LBS College of Engineering, Kasaragod", domain: "app"),
        College(id: "lbsitw", name: "LBS Institute of Technology for Women, Thiruvananthapuram", domain: "app"),
        College(id: "lead", name: "LEAD College of Management, Dhoni", domain: "app"),
        College(id: "mdit", name: "M. Dasan Institute of Technology, Kozhikode", domain: "in"),
        College(id: "mgc", name: "Mahatma Gandhi College", domain: "in"),
        College(id: "mitkannur", name: "Malabar Institute of Technology, Anjarakandy", domain: "in"),
        College(id: "mace", name: "Mar Athanasius College of Engineering, Kothamangalam", domain: "in"),
        College(id: "mbits", name: "Mar Baselios Institute of Technology and Science, Kothamangalam", domain: "app"),
        College(id: "marian", name: "Marian Engineering College, Thiruvananthapuram", domain: "in"),
        College(id: "mea", name: "MEA Engineering College, Perinthalmanna", domain: "app"),
        College(id: "mesitam", name: "MES Institute of Technology and Management, Kollam", domain: "in"),
        College(id: "metscas", name: "MET'S Arts and Science College", domain: "app"),
        College(id: "metsengg", name: "MET'S School of Engineering", domain: "app"),
        College(id: "mcet", name: "Mohandas College of Engineering and Technology, Thiruvananthapuram", domain: "in"),
        College(id: "mbs", name: "Muthoot Business School", domain: "app"),
        College(id: "mits", name: "Muthoot Institute of Technology and Science, Kochin", domain: "app"),
        College(id: "naher", name: "Naher Arts and Science College", domain: "in"),
        College(id: "nssce", name: "NSS College of Engineering, Palakkad", domain: "in"),
        College(id: "rit", name: "Rajiv Gandhi Institute of Technology, Kottayam", domain: "in"),
        College(id: "sahrdaya", name: "Sahrdaya College of Engineering and Technology, Kodakara", domain: "in"),
        College(id: "sbce", name: "Sree Buddha College of Engineering, Pattoor", domain: "app"),
        College(id: "sctce", name: "Sree Chitra Thirunal College of Engineering, Thiruvananthapuram", domain: "in"),
        College(id: "snckannur", name: "Sree Narayana College, Kannur", domain: "in"),
        College(id: "sngcas", name: "Sree Narayana Guru College of Advanced Studies", domain: "in"),
        College(id: "sngcet", name: "Sree Narayana Guru College of Engineering and Technology, Payyanur", domain: "app"),
        College(id: "sngce", name: "Sree Narayana Gurukulam College of Engineering, Ernakulam", domain: "in"),
        College(id: "sjcetpalai", name: "St. Joseph's College of Engineering and Technology, Palai", domain: "in"),
        College(id: "stpius", name: "St. Pius X College", domain: "in"),
        College(id: "thejus", name: "Thejus Engineering College", domain: "app"),
        College(id: "tkmce", name: "TKM College of Engineering, Kollam", domain: "in"),
        College(id: "tkmim", name: "TKM Institute of Management, Kollam", domain: "in"),
        College(id: "tkmit", name: "TKM Institute of Technology, Kollam", domain: "in"),
        College(id: "tkmsa", name: "TKM School of Architecture, Kollam", domain: "in"),
        College(id: "ukfcet", name: "UKF College of Engineering and Technology", domain: "app"),
        College(id: "vjec", name: "Vimal Jyothi Engineering College, Chemperi", domain: "app"),
        College(id: "vjim", name: "Vimal Jyothi Institute of Management and Research", domain: "app"),
        College(id: "vjcet", name: "Viswajyothi College of Engineering and Technology, Vazhakulam", domain: "in"),
    ]

    static func find(id: String?) -> College? {
        guard let id else { return nil }
        return all.first { $0.id == id }
    }

    static func search(_ query: String) -> [College] {
        let wanted = tokenize(query)
        guard !wanted.isEmpty else { return all }
        let joined = wanted.joined()

        return all
            .filter { college in
                let inName = tokenize(college.name)
                let initials = inName.filter { !smallWords.contains($0) }.compactMap(\.first).map(String.init).joined()
                let expanded = inName + inName.compactMap { otherPlaceNames[$0] }
                return college.id.contains(joined) || wanted.allSatisfy { word in
                    college.id.contains(word) || initials.hasPrefix(word) || expanded.contains { $0.hasPrefix(word) }
                }
            }
            .sorted { lhs, rhs in
                let lRank = lhs.id == joined ? 0 : (lhs.id.hasPrefix(joined) ? 1 : 2)
                let rRank = rhs.id == joined ? 0 : (rhs.id.hasPrefix(joined) ? 1 : 2)
                if lRank != rRank { return lRank < rRank }
                return lhs.name.localizedCaseInsensitiveCompare(rhs.name) == .orderedAscending
            }
    }

    static let periodTimes: [String: [(start: String, end: String)]] = [
        "lbscek": [
            ("9:30", "10:20"),
            ("10:30", "11:20"),
            ("11:30", "12:20"),
            ("13:30", "14:20"),
            ("14:30", "15:20"),
            ("15:30", "16:20"),
        ]
    ]

    private static let smallWords: Set<String> = ["of", "and", "for", "the"]
    private static let otherPlaceNames: [String: String] = [
        "thiruvananthapuram": "trivandrum",
        "trivandrum": "thiruvananthapuram",
        "kozhikode": "calicut",
        "calicut": "kozhikode",
        "thrissur": "trichur",
        "trichur": "thrissur",
        "kollam": "quilon",
        "quilon": "kollam",
    ]

    private static func tokenize(_ text: String) -> [String] {
        text.lowercased()
            .replacingOccurrences(of: "'", with: "")
            .replacingOccurrences(of: ".", with: "")
            .components(separatedBy: CharacterSet.alphanumerics.inverted)
            .filter { !$0.isEmpty }
    }
}
