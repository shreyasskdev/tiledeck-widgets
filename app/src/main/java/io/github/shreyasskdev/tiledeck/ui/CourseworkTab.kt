package io.github.shreyasskdev.tiledeck.ui

import androidx.compose.foundation.layout.heightIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.shreyasskdev.tiledeck.data.Assignment
import io.github.shreyasskdev.tiledeck.data.Coursework
import io.github.shreyasskdev.tiledeck.data.Mark
import io.github.shreyasskdev.tiledeck.data.splitSubject
import io.github.shreyasskdev.tiledeck.ui.theme.FlexText
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

@Composable
internal fun CourseworkTab(state: CourseworkState, semesters: SemesterState) {
    val past = semesters.past
    LaunchedEffect(past) { state.load(past) }
    val data = state.data

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = tabPadding(),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        if (state.signedIn && semesters.shown != null) item { SemesterBar(semesters) }
        pageNotice(
            signedIn = state.signedIn,
            signedOutText = "Open the Settings tab and save your Etlab credentials to see your assignments and marks.",
            loading = state.loading,
            error = state.error,
            savedAt = data?.updatedAt,
            onRetry = state::retry,
        )
        if (data != null) {
            if (past == null) item { AssignmentsSection(data.assignments) }
            item { SessionalSection(data) }
            item { Section("Internals") { MarkList(data.marks.internals, "No internal marks this semester") } }
            item { Section("Module tests") { MarkList(data.marks.moduleTests, "No module test marks this semester") } }
        }
    }
}

// ───────────────────────────── Assignments ─────────────────────────────

@Composable
private fun AssignmentsSection(assignments: List<Assignment>) {
    var showAll by rememberSaveable { mutableStateOf(false) }
    val due = assignments.filter { it.due }.sortedBy { it.lastDay ?: LocalDate.MAX }
    val rest = assignments.filter { !it.due }.sortedByDescending { it.lastDay ?: LocalDate.MIN }
    val shown = if (showAll) due + rest else due

    Section(if (showAll) "All assignments" else "Assignments due") {
        if (shown.isEmpty()) {
            EmptyTile("You have no assignments due")
        } else {
            TileColumn(shown.size) { index, position -> AssignmentTile(shown[index], position) }
        }
        if (rest.isNotEmpty()) {
            FilledTonalButton(
                onClick = { showAll = !showAll },
                shape = ControlShape,
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
            ) {
                Text(
                    if (showAll) "Show only what's due" else "Show all assignments",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

@Composable
private fun AssignmentTile(assignment: Assignment, position: GroupPosition) {
    var open by rememberSaveable(assignment.id) { mutableStateOf(false) }
    val uriHandler = LocalUriHandler.current
    val (code, name) = splitSubject(assignment.subject)

    Surface(
        onClick = { open = !open },
        shape = groupShape(position),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f)) {
                    FlexText(text = assignment.title, weight = 600, style = MaterialTheme.typography.titleMedium)
                    Text(
                        listOf(code, titleCase(name)).filter { it.isNotEmpty() }.joinToString(" • "),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                when {
                    assignment.due -> Chip(daysLeft(assignment), ChipTone.Bad)
                    assignment.submitted -> Chip("Submitted", ChipTone.Good)
                    else -> Chip("Closed", ChipTone.Neutral)
                }
            }
            AnimatedVisibility(open) {
                Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    val dates = listOf("Issued" to assignment.issued, "Last date" to assignment.lastDate)
                        .filter { it.second.isNotEmpty() }
                        .joinToString("   ") { "${it.first} ${it.second}" }
                    if (dates.isNotEmpty()) Text(dates, style = MaterialTheme.typography.bodyMedium)
                    if (assignment.details.isNotEmpty()) {
                        Text(
                            assignment.details,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (assignment.questionUrl.isNotEmpty()) {
                        FilledTonalButton(
                            onClick = { runCatching { uriHandler.openUri(assignment.questionUrl) } },
                            shape = ControlShape,
                        ) {
                            Text("Open question", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

private fun daysLeft(assignment: Assignment): String {
    val day = assignment.lastDay ?: return "Due"
    return when (val left = ChronoUnit.DAYS.between(LocalDate.now(), day)) {
        0L -> "Today"
        1L -> "Tomorrow"
        in 2L..14L -> "$left days"
        else -> day.format(DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH))
    }
}

/** Etlab writes subject names in capitals. */
internal fun titleCase(name: String): String =
    if (name != name.uppercase()) name
    else name.lowercase().split(" ").joinToString(" ") { word ->
        if (word in setOf("and", "of", "in", "for", "to", "the")) word else word.replaceFirstChar { it.uppercase() }
    }

// ───────────────────────────── Marks ─────────────────────────────

@Composable
private fun SessionalSection(data: Coursework) {
    val exams = data.marks.sessionals.keys.sorted()
    var picked by rememberSaveable { mutableIntStateOf(0) }
    val selected = if (picked in exams) picked else exams.lastOrNull()

    Section("Sessional marks") {
        if (selected == null) {
            EmptyTile("No sessional marks this semester")
        } else {
            if (exams.size > 1) {
                ChoicePills(exams.map { it to if (exams.size > 3) "$it" else "Exam $it" }, selected) { picked = it }
            }
            MarkList(data.marks.sessionals.getValue(selected), "")
        }
    }
}

@Composable
private fun MarkList(marks: List<Mark>, empty: String) {
    if (marks.isEmpty()) {
        EmptyTile(empty)
        return
    }
    TileColumn(marks.size) { index, position ->
        val mark = marks[index]
        val (code, name) = splitSubject(mark.subject)
        AppCard(shape = groupShape(position), contentPadding = 16.dp) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f)) {
                    FlexText(text = titleCase(name), weight = 600, style = MaterialTheme.typography.titleMedium)
                    val under = listOf(code, if (mark.exam.isEmpty()) "" else "Exam ${mark.exam}").filter { it.isNotEmpty() }
                    if (under.isNotEmpty()) {
                        Text(
                            under.joinToString(" • "),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                // Etlab also uses this field for words such as "Absent".
                if (mark.obtained.toDoubleOrNull() == null) {
                    Chip(mark.obtained.ifEmpty { "--" }, ChipTone.Neutral)
                } else {
                    Row(verticalAlignment = Alignment.Bottom) {
                        FlexText(text = mark.obtained, weight = 700, style = MaterialTheme.typography.headlineSmall.copy(fontSize = 24.sp, lineHeight = 32.sp))
                        if (mark.max.isNotEmpty()) {
                            Text(
                                " / ${mark.max}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(bottom = 2.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}
