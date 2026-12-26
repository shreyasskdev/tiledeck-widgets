package io.github.shreyasskdev.tiledeck.data

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

data class Assignment(
    val id: String,
    val subject: String,
    val title: String,
    val details: String,
    val issued: String,
    val lastDate: String,
    val questionUrl: String,
    val due: Boolean,
    val submitted: Boolean,
) {
    val lastDay: LocalDate? get() = parseEtlabDate(lastDate)
}

data class Mark(
    val subject: String,
    val obtained: String,
    val max: String,
    val exam: String = "",
)

data class Marks(
    /** Sessional exam number to its marks. Exams without marks are left out. */
    val sessionals: Map<Int, List<Mark>>,
    val internals: List<Mark>,
    val moduleTests: List<Mark>,
)

data class Coursework(
    val assignments: List<Assignment>,
    val marks: Marks,
    val updatedAt: Long,
) {
    fun toJson(): String = JSONObject()
        .put("updatedAt", updatedAt)
        .put("assignments", JSONArray().apply {
            assignments.forEach { a ->
                put(
                    JSONObject()
                        .put("id", a.id).put("subject", a.subject).put("title", a.title)
                        .put("details", a.details).put("issued", a.issued).put("lastDate", a.lastDate)
                        .put("questionUrl", a.questionUrl).put("due", a.due).put("submitted", a.submitted)
                )
            }
        })
        .put("sessionals", JSONObject().apply {
            marks.sessionals.forEach { (exam, list) -> put(exam.toString(), list.toJsonArray()) }
        })
        .put("internals", marks.internals.toJsonArray())
        .put("moduleTests", marks.moduleTests.toJsonArray())
        .toString()

    companion object {
        const val CACHE_KEY = "coursework"

        fun fromJson(json: String): Coursework {
            val root = JSONObject(json)
            val sessionals = root.getJSONObject("sessionals")
            return Coursework(
                updatedAt = root.optLong("updatedAt"),
                assignments = root.getJSONArray("assignments").objects().map { a ->
                    Assignment(
                        id = a.text("id"),
                        subject = a.text("subject"),
                        title = a.text("title"),
                        details = a.text("details"),
                        issued = a.text("issued"),
                        lastDate = a.text("lastDate"),
                        questionUrl = a.text("questionUrl"),
                        due = a.optBoolean("due"),
                        submitted = a.optBoolean("submitted"),
                    )
                },
                marks = Marks(
                    sessionals = sessionals.keys().asSequence()
                        .associate { it.toInt() to marksFromJson(sessionals.getJSONArray(it)) }
                        .toSortedMap(),
                    internals = marksFromJson(root.getJSONArray("internals")),
                    moduleTests = marksFromJson(root.getJSONArray("moduleTests")),
                ),
            )
        }

        private fun List<Mark>.toJsonArray() = JSONArray().also { array ->
            forEach {
                array.put(
                    JSONObject().put("subject", it.subject).put("obtained", it.obtained).put("max", it.max).put("exam", it.exam)
                )
            }
        }

        private fun marksFromJson(array: JSONArray): List<Mark> =
            array.objects().map { Mark(it.text("subject"), it.text("obtained"), it.text("max"), it.text("exam")) }

        /** Parses the answer of Etlab's assignments endpoint. */
        fun assignmentsFromEtlab(body: JSONObject): List<Assignment> {
            val list = body.optJSONArray("assignments")
                ?: throw ParsingException("No assignments found in Etlab's response.")
            return list.objects().map { a ->
                // Etlab sends its bare site address when nothing was uploaded.
                val uploadPath = a.text("uploaded_file")
                    .replace(Regex("^https?://[^/]+"), "")
                    .trim('/')
                val submitted = uploadPath.isNotEmpty()
                Assignment(
                    id = a.text("id"),
                    subject = a.text("subject"),
                    title = a.text("title"),
                    details = plainText(a.text("details")),
                    issued = a.text("issue_date"),
                    lastDate = a.text("last_date"),
                    questionUrl = a.text("url").takeIf { it.startsWith("https://") || it.startsWith("http://") }.orEmpty(),
                    due = a.optBoolean("can_submit") && !(a.optBoolean("upload") && submitted),
                    submitted = submitted,
                )
            }
        }

        /** Parses sessional and internal marks, which arrive as a plain list. */
        fun marksFromEtlab(list: JSONArray): List<Mark> = list.objects().map {
            Mark(it.text("subject"), it.text("obtained_mark"), it.text("max_mark"))
        }

        /** Parses module test marks, where obtained and maximum come as one "12/20" string. */
        fun moduleTestsFromEtlab(body: JSONObject): List<Mark> = body.optJSONArray("module_test").objects().map {
            val mark = it.text("mark").split("/")
            Mark(it.text("subject"), mark[0].trim(), mark.getOrNull(1)?.trim().orEmpty(), it.text("name"))
        }
    }
}

/** Splits "PCCST501 - COMPUTER NETWORKS" into code and name; the code is empty if there is none. */
fun splitSubject(raw: String): Pair<String, String> {
    val code = raw.substringBefore(" - ", "").trim()
    val isCode = code.length in 1..14 && code.any { it.isDigit() } && code.all { it.isLetterOrDigit() || it == ' ' }
    val name = (if (isCode) raw.substringAfter(" - ") else raw).substringBefore("[").trim()
    return (if (isCode) code else "") to name
}

/** Etlab writes dates as 31/12/2026, 31-12-2026 or 2026-12-31, sometimes followed by a time. */
fun parseEtlabDate(raw: String): LocalDate? = runCatching {
    Regex("""^(\d{4})-(\d{1,2})-(\d{1,2})""").find(raw)?.destructured?.let { (y, m, d) ->
        return LocalDate.of(y.toInt(), m.toInt(), d.toInt())
    }
    Regex("""^(\d{1,2})[/-](\d{1,2})[/-](\d{4})""").find(raw)?.destructured?.let { (d, m, y) ->
        LocalDate.of(y.toInt(), m.toInt(), d.toInt())
    }
}.getOrNull()

internal fun plainText(html: String): String = html
    .replace(Regex("(?i)<br\\s*/?>|</p>|</li>|</div>"), "\n")
    .replace(Regex("<[^>]+>"), "")
    .replace("&nbsp;", " ").replace("&lt;", "<").replace("&gt;", ">")
    .replace("&quot;", "\"").replace("&#39;", "'").replace("&amp;", "&")
    .replace(Regex("[ \\t]+"), " ")
    .replace(Regex("\\s*\\n\\s*"), "\n")
    .trim()
