package io.github.shreyasskdev.tiledeck.data

/** A college that uses Etlab. [id] is what Etlab calls it, and also the start of its web address. */
data class College(val id: String, val name: String, private val domain: String) {
    val host: String get() = "$id.etlab.$domain"
    val baseUrl: String get() = "https://$host"
}

/** Who is signed in, and where. */
data class Account(val college: College, val username: String, val password: String) {
    fun isSameStudentAs(other: Account?) =
        other != null && college.id == other.college.id && username == other.username
}

/**
 * The colleges on the login screen of Etlab's own student site, which reads them from
 * api2.students.etlab.app/api/v1/institutes. Its demo entries are left out.
 */
val COLLEGES: List<College> = listOf(
    College("asiet", "Adi Shankara Institute of Engineering and Technology, Kalady", "app"),
    College("awh", "AWH Engineering College, Kozhikode", "app"),
    College("baselius", "Baselius College, Kottayam", "in"),
    College("carmelcet", "Carmel College of Engineering and Technology", "app"),
    College("christ", "Christ College of Engineering, Irinjalakuda", "app"),
    College("cempunnapra", "College of Engineering and Management, Punnapra", "app"),
    College("cetp", "College of Engineering and Technology, Payyanur", "in"),
    College("cek", "College of Engineering Kidangoor, Kottayam", "in"),
    College("cep", "College of Engineering Perumon, Kollam", "in"),
    College("coet", "College of Engineering Thalassery", "in"),
    College("cetkr", "College of Engineering Trikaripur", "in"),
    College("cet", "College of Engineering Trivandrum", "in"),
    College("cev", "College of Engineering Vadakara", "in"),
    College("con", "College of Nursing", "in"),
    College("cop", "College of Pharmacy, Anjarakandy", "in"),
    College("gcek", "Government College of Engineering, Kannur", "in"),
    College("gecb", "Government Engineering College Barton Hill, Thiruvananthapuram", "in"),
    College("geci", "Government Engineering College Idukki", "in"),
    College("geckkd", "Government Engineering College, Kozhikode", "in"),
    College("gecskp", "Government Engineering College, Sreekrishnapuram", "in"),
    College("gectcr", "Government Engineering College, Thrissur", "in"),
    College("gecwyd", "Government Engineering College, Wayanad", "in"),
    College("git", "Gregorian Institute of Technology", "app"),
    College("iccs", "ICCS College of Engineering and Management", "in"),
    College("iesca", "IES College of Architecture", "app"),
    College("iesce", "IES College of Engineering, Chittilappilly", "app"),
    College("icet", "Ilahia College of Engineering and Technology", "in"),
    College("iipe", "Indira Gandhi Institute of Polytechnic and Engineering", "in"),
    College("ipms", "Institute of Paramedical Sciences", "in"),
    College("jcmcsiit", "John Cox Memorial CSI Institute of Technology, Trivandrum", "in"),
    College("jecc", "Jyothi Engineering College, Cheruthuruthy", "in"),
    College("kdc", "Kannur Dental College", "in"),
    College("kmctce", "KMCT Engineering College, Kozhikode", "app"),
    College("kmctcew", "KMCT Women's Engineering College, Kozhikode", "in"),
    College("kmeacoa", "KMEA College of Architecture, Aluva", "in"),
    College("kmeaarts", "KMEA College of Arts and Science", "in"),
    College("kmea", "KMEA Engineering College, Aluva", "in"),
    College("lbscek", "LBS College of Engineering, Kasaragod", "app"),
    College("lbsitw", "LBS Institute of Technology for Women, Thiruvananthapuram", "app"),
    College("lead", "LEAD College of Management, Dhoni", "app"),
    College("mdit", "M. Dasan Institute of Technology, Kozhikode", "in"),
    College("mgc", "Mahatma Gandhi College", "in"),
    College("mitkannur", "Malabar Institute of Technology, Anjarakandy", "in"),
    College("mace", "Mar Athanasius College of Engineering, Kothamangalam", "in"),
    College("mbits", "Mar Baselios Institute of Technology and Science, Kothamangalam", "app"),
    College("marian", "Marian Engineering College, Thiruvananthapuram", "in"),
    College("mea", "MEA Engineering College, Perinthalmanna", "app"),
    College("mesitam", "MES Institute of Technology and Management, Kollam", "in"),
    College("metscas", "MET'S Arts and Science College", "app"),
    College("metsengg", "MET'S School of Engineering", "app"),
    College("mcet", "Mohandas College of Engineering and Technology, Thiruvananthapuram", "in"),
    College("mbs", "Muthoot Business School", "app"),
    College("mits", "Muthoot Institute of Technology and Science, Kochin", "app"),
    College("naher", "Naher Arts and Science College", "in"),
    College("nssce", "NSS College of Engineering, Palakkad", "in"),
    College("rit", "Rajiv Gandhi Institute of Technology, Kottayam", "in"),
    College("sahrdaya", "Sahrdaya College of Engineering and Technology, Kodakara", "in"),
    College("sbce", "Sree Buddha College of Engineering, Pattoor", "app"),
    College("sctce", "Sree Chitra Thirunal College of Engineering, Thiruvananthapuram", "in"),
    College("snckannur", "Sree Narayana College, Kannur", "in"),
    College("sngcas", "Sree Narayana Guru College of Advanced Studies", "in"),
    College("sngcet", "Sree Narayana Guru College of Engineering and Technology, Payyanur", "app"),
    College("sngce", "Sree Narayana Gurukulam College of Engineering, Ernakulam", "in"),
    College("sjcetpalai", "St. Joseph's College of Engineering and Technology, Palai", "in"),
    College("stpius", "St. Pius X College", "in"),
    College("thejus", "Thejus Engineering College", "app"),
    College("tkmce", "TKM College of Engineering, Kollam", "in"),
    College("tkmim", "TKM Institute of Management, Kollam", "in"),
    College("tkmit", "TKM Institute of Technology, Kollam", "in"),
    College("tkmsa", "TKM School of Architecture, Kollam", "in"),
    College("ukfcet", "UKF College of Engineering and Technology", "app"),
    College("vjec", "Vimal Jyothi Engineering College, Chemperi", "app"),
    College("vjim", "Vimal Jyothi Institute of Management and Research", "app"),
    College("vjcet", "Viswajyothi College of Engineering and Technology, Vazhakulam", "in"),
)

/** The only college there was before one could be chosen, so older sign-ins belong to it. */
val LBSCEK: College = COLLEGES.first { it.id == "lbscek" }

fun findCollege(id: String?): College? = COLLEGES.find { it.id == id }

/**
 * Colleges matching every word of [query] by name, short name or initials, so "gec thrissur",
 * "nssce" and "trivandrum" all work. Exact short names come first.
 */
fun searchColleges(query: String): List<College> {
    val wanted = words(query)
    if (wanted.isEmpty()) return COLLEGES
    val joined = wanted.joinToString("")
    return COLLEGES
        .filter { college ->
            val inName = words(college.name)
            val initials = inName.filter { it !in SMALL_WORDS }.joinToString("") { it.take(1) }
            val name = inName + inName.mapNotNull { OTHER_PLACE_NAMES[it] }
            college.id.contains(joined) || wanted.all { word ->
                college.id.contains(word) || initials.startsWith(word) || name.any { it.startsWith(word) }
            }
        }
        .sortedBy { if (it.id == joined) 0 else if (it.id.startsWith(joined)) 1 else 2 }
}

private val OTHER_PLACE_NAMES = listOf(
    "thiruvananthapuram" to "trivandrum",
    "kozhikode" to "calicut",
    "thrissur" to "trichur",
    "kollam" to "quilon",
).flatMap { (now, before) -> listOf(now to before, before to now) }.toMap()

private val SMALL_WORDS = setOf("of", "and", "for", "the")

private fun words(text: String) =
    text.lowercase().replace("'", "").replace(".", "").split(Regex("[^a-z0-9]+")).filter { it.isNotEmpty() }
