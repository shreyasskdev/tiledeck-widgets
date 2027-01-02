package io.github.shreyasskdev.tiledeck.data

import org.json.JSONArray
import org.json.JSONObject

/** One semester as Etlab lists it. [id] is Etlab's own number for it, not the semester number. */
data class Semester(val id: String, val name: String) {
    val number: Int? get() = Regex("\\d+").find(name)?.value?.toIntOrNull()
}

/**
 * The semesters a student can look at, newest first. Etlab may also list ones that haven't started.
 * Empty when the current semester isn't in the list, because then nothing says which is which.
 */
fun List<Semester>.upTo(currentId: String): List<Semester> {
    val current = find { it.id == currentId } ?: return emptyList()
    val now = current.number
    if (now == null || any { it.number == null }) return listOf(current) + filter { it.id != currentId }
    return filter { it.id == currentId || it.number!! < now }.sortedByDescending { it.number }
}

fun semestersFromJson(list: JSONArray): List<Semester> =
    list.objects().map { Semester(it.text("id"), it.text("name")) }.filter { it.id.isNotEmpty() && it.name.isNotEmpty() }

fun List<Semester>.toJson(): String =
    JSONArray().also { array -> forEach { array.put(JSONObject().put("id", it.id).put("name", it.name)) } }.toString()
