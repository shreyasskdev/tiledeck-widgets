package io.github.shreyasskdev.tiledeck.ui

import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.EventAvailable
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import io.github.shreyasskdev.tiledeck.data.noClassesYet
import io.github.shreyasskdev.tiledeck.data.percentText
import io.github.shreyasskdev.tiledeck.data.AttendanceAdvice
import io.github.shreyasskdev.tiledeck.data.AttendanceResult
import io.github.shreyasskdev.tiledeck.data.Cutoffs
import io.github.shreyasskdev.tiledeck.data.SkipPlan
import io.github.shreyasskdev.tiledeck.data.Standing
import io.github.shreyasskdev.tiledeck.data.SubjectAttendance
import io.github.shreyasskdev.tiledeck.data.TimetableResult
import io.github.shreyasskdev.tiledeck.data.adviseAttendance
import io.github.shreyasskdev.tiledeck.ui.theme.FlexText
import androidx.compose.foundation.background
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
internal fun OverviewTab(
    result: AttendanceResult?,
    semesters: SemesterState,
    updatedText: String,
    loading: Boolean,
    nameOverrides: Map<String, String>,
    useCustomNames: Boolean,
    cutoffs: Cutoffs,
    /** Null when Etlab sent no duty leave numbers, which hides the switch. */
    includeDutyLeave: Boolean?,
    onIncludeDutyLeaveChange: (Boolean) -> Unit,
    onRefresh: () -> Unit,
    /** The sign-in form while nobody is signed in, otherwise null. */
    signInCard: (@Composable () -> Unit)?,
    loginRejected: Boolean,
    onSignInAgain: () -> Unit,
    /** What missing the next day of classes would do, or null when that can't be told. */
    skipPlan: SkipPlan?,
    timetable: TimetableResult?,
) {
    val subjects = result?.subjects.orEmpty()
    var planning by rememberSaveable { mutableStateOf(false) }
    if (planning && skipPlan != null && timetable != null && result != null) {
        LeaveSheet(timetable, result, cutoffs, onDismiss = { planning = false }) { subject -> subjectLabel(subject, nameOverrides, useCustomNames) }
    }
    val hasSubjects = result != null && subjects.isNotEmpty()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = tabPadding(),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        if (signInCard != null) {
            item { signInCard() }
            return@LazyColumn
        }

        item { RefreshBar(updatedText, loading, onRefresh) }

        if (loginRejected) item { LoginRejectedCard(onSignInAgain) }

        val past = semesters.past != null
        if (semesters.shown != null) item { SemesterBar(semesters) }

        if (past) {
            val saved = result
            pageNotice(true, "", semesters.loading, semesters.error, saved?.updatedAt, semesters::retry)
            if (saved == null) return@LazyColumn
        }

        if (result != null) item { TotalCard(result.overallPercent, result.noClassesYet, past, cutoffs) }

        if (includeDutyLeave != null) {
            item {
                GroupedRow(
                    position = GroupPosition.Single,
                    title = "Include duty leave",
                    subtitle = "Count duty leave as attended, here and in widgets",
                    leading = { Icon(Icons.Outlined.EventAvailable, null) },
                    onClick = { onIncludeDutyLeaveChange(!includeDutyLeave) },
                    trailing = { Switch(checked = includeDutyLeave, onCheckedChange = onIncludeDutyLeaveChange) },
                )
            }
        }

        if (hasSubjects) {
            item {
                val started = subjects.filterNot { it.noClassesYet }
                val atRisk = started.count { it.percent < cutoffs.safe }
                StatsRow(
                    Stat(subjects.size, "Subjects"),
                    Stat(started.size - atRisk, "Safe"),
                    Stat(atRisk, if (past) "Low" else "At risk", bad = atRisk > 0),
                )
            }

            if (skipPlan != null) {
                item { SkipCard(skipPlan, cutoffs, onPlanLeave = { planning = true }) { subject -> subjectLabel(subject, nameOverrides, useCustomNames) } }
            }

            item {
                Section("Subjects") {
                    TileColumn(subjects.size) { index, position ->
                        val subject = subjects[index]
                        SubjectCard(subject, subjectLabel(subject, nameOverrides, useCustomNames), past, cutoffs, groupShape(position))
                    }
                }
            }
        } else {
            item { EmptyState() }
        }
    }
}

private fun subjectLabel(subject: SubjectAttendance, overrides: Map<String, String>, useCustomNames: Boolean): String {
    val override = overrides[subject.code]
    return when {
        useCustomNames && !override.isNullOrBlank() -> override
        subject.name.isNotBlank() -> subject.name
        else -> subject.code
    }
}

@Composable
private fun LoginRejectedCard(onSignInAgain: () -> Unit) {
    val content = MaterialTheme.colorScheme.onErrorContainer
    AppCard(containerColor = MaterialTheme.colorScheme.errorContainer) {
        Text("Your attendance isn't updating", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = content)
        Spacer(Modifier.height(4.dp))
        Text(
            "Etlab didn't accept your saved password. If you changed it, enter the new one in Settings.",
            style = MaterialTheme.typography.bodyMedium,
            color = content,
        )
        Spacer(Modifier.height(12.dp))
        Button(
            onClick = onSignInAgain,
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error, contentColor = MaterialTheme.colorScheme.onError),
        ) { Text("Sign in again") }
    }
}

// ───────────────────────────── Skipping a day ─────────────────────────────

@Composable
private fun SkipCard(plan: SkipPlan, cutoffs: Cutoffs, onPlanLeave: () -> Unit, label: (SubjectAttendance) -> String) {
    var open by rememberSaveable { mutableStateOf(false) }
    val tomorrow = plan.date == LocalDate.now().plusDays(1)
    val day = if (tomorrow) "tomorrow" else plan.date.format(DateTimeFormatter.ofPattern("EEEE", Locale.ENGLISH))

    AppCard(
        modifier = Modifier
            .clip(AppCardShape)
            .clickable(enabled = plan.subjects.isNotEmpty(), onClickLabel = if (open) "Hide subjects" else "Show subjects") { open = !open },
    ) {
        Text("What if I skip $day?", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(8.dp))
        SkipResult(plan, cutoffs, label)
        AnimatedVisibility(open) {
            Column(Modifier.padding(top = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SkippedSubjects(plan, cutoffs, label)
                Hint("From your timetable, which doesn't know about holidays.")
            }
        }
        Spacer(Modifier.height(14.dp))
        FilledTonalButton(onClick = onPlanLeave, shape = ControlShape, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
            Text("Plan more days", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        }
    }
}

/** The overall percentage before and after, and what that means for the subjects. */
@Composable
internal fun SkipResult(plan: SkipPlan, cutoffs: Cutoffs, label: (SubjectAttendance) -> String) {
    val scheme = MaterialTheme.colorScheme
    val drops = plan.subjects.filter { it.dropsBelow(cutoffs.safe) }
    val alreadyLow = plan.subjects.filter { it.subject.percent < cutoffs.safe }
    FlexText(
        text = "${plan.overallBefore.percentText()}% → ${plan.overallAfter.percentText()}%",
        weight = 700,
        style = MaterialTheme.typography.headlineMedium,
        color = if (plan.overallAfter < cutoffs.safe) scheme.error else scheme.onSurface,
        modifier = Modifier.semantics {
            contentDescription = "Overall from ${plan.overallBefore.percentText()} to ${plan.overallAfter.percentText()} percent"
        },
    )
    Spacer(Modifier.height(4.dp))
    val missed = "You'd miss ${classes(plan.classes)}" + if (plan.dates.size > 1) " on ${plan.dates.size} days." else "."
    Text(
        when {
            drops.size == 1 -> "$missed ${label(drops[0].subject)} would drop below ${cutoffs.safe}%."
            drops.isNotEmpty() -> "$missed ${drops.size} subjects would drop below ${cutoffs.safe}%."
            alreadyLow.size == 1 -> "$missed ${label(alreadyLow[0].subject)} is already below ${cutoffs.safe}%."
            alreadyLow.isNotEmpty() -> "$missed ${alreadyLow.size} subjects are already below ${cutoffs.safe}%."
            plan.subjects.isEmpty() -> missed
            else -> "$missed These subjects would all stay at ${cutoffs.safe}% or above."
        },
        style = MaterialTheme.typography.bodyMedium,
        color = if (drops.isNotEmpty()) scheme.error else scheme.onSurfaceVariant,
    )
}

@Composable
internal fun SkippedSubjects(plan: SkipPlan, cutoffs: Cutoffs, label: (SubjectAttendance) -> String) {
    val scheme = MaterialTheme.colorScheme
    plan.subjects.forEach { skipped ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                label(skipped.subject) + if (skipped.classes > 1) " (${skipped.classes} classes)" else "",
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f),
            )
            FlexText(
                text = "${skipped.subject.percent.percentText()}% → ${skipped.after.percentText()}%",
                weight = 600,
                style = MaterialTheme.typography.labelLarge,
                color = if (skipped.after < cutoffs.safe) scheme.error else scheme.onSurface,
            )
        }
    }
}

// ───────────────────────────── Total ─────────────────────────────

/** How old the numbers are, with the button that gets new ones. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun RefreshBar(updatedText: String, loading: Boolean, onRefresh: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Surface(shape = CircleShape, color = scheme.surfaceContainerHigh, modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(start = 18.dp, top = 4.dp, end = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(Icons.Outlined.Schedule, contentDescription = null, modifier = Modifier.size(22.dp))
            Text(
                text = updatedText,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.weight(1f),
            )
            Surface(
                onClick = { if (!loading) onRefresh() },
                shape = CircleShape,
                color = scheme.primary,
                contentColor = scheme.onPrimary,
                modifier = Modifier.semantics { contentDescription = "Refresh attendance" },
            ) {
                Row(
                    modifier = Modifier.heightIn(min = 48.dp).padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (loading) LoadingIndicator(Modifier.size(20.dp), color = scheme.onPrimary)
                    else Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(20.dp))
                    LimitTextScale {
                        FlexText(text = if (loading) "Refreshing…" else "Refresh", weight = 600, style = MaterialTheme.typography.labelLarge, maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
private fun TotalCard(overall: Double, noClassesYet: Boolean, past: Boolean, cutoffs: Cutoffs) {
    val onTrack = overall >= cutoffs.safe
    AppCard(modifier = Modifier.semantics(mergeDescendants = true) {}) {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(4.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Overall attendance", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            when {
                noClassesYet -> Chip(if (past) "No classes" else "No classes yet", ChipTone.Neutral)
                past && onTrack -> Chip("Safe", ChipTone.Good)
                onTrack -> Chip("On track", ChipTone.Good)
                else -> Chip("Low attendance", ChipTone.Bad)
            }
        }
        LimitTextScale {
            FlexText(
                text = if (noClassesYet) "–" else "${overall.percentText()}%",
                weight = 700,
                style = MaterialTheme.typography.displayLarge.copy(letterSpacing = (-0.03).em),
            )
        }
        Spacer(Modifier.height(12.dp))
        AttendanceBar(overall, cutoffs, height = 8.dp)
        Spacer(Modifier.height(10.dp))
        Text(
            "Safe from ${cutoffs.safe}%, excellent from ${cutoffs.excellent}%",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Red below safe, green from excellent, otherwise the text color. */
@Composable
private fun standingColor(percent: Double, cutoffs: Cutoffs): Color = when {
    percent < cutoffs.safe -> MaterialTheme.colorScheme.error
    percent >= cutoffs.excellent -> MaterialTheme.colorScheme.tertiary
    else -> MaterialTheme.colorScheme.onSurface
}

@Composable
private fun AttendanceBar(percent: Double, cutoffs: Cutoffs, height: Dp) {
    val progress by animateFloatAsState((percent / 100.0).toFloat().coerceIn(0f, 1f), label = "Attendance")
    Box(
        Modifier
            .fillMaxWidth()
            .height(height)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
    ) {
        Box(Modifier.fillMaxWidth(progress).fillMaxHeight().background(standingColor(percent, cutoffs), CircleShape))
    }
}

// ───────────────────────────── Stats ─────────────────────────────

internal class Stat(val value: Int, val label: String, val bad: Boolean = false)

@Composable
internal fun StatsRow(vararg stats: Stat) {
    Row(
        modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        stats.forEach { stat ->
            AppCard(
                modifier = Modifier.weight(1f).fillMaxHeight().semantics(mergeDescendants = true) {},
                contentPadding = 14.dp,
            ) {
                LimitTextScale {
                    Column {
                        FlexText(
                            text = stat.value.toString(),
                            weight = 700,
                            style = MaterialTheme.typography.headlineMedium,
                            color = if (stat.bad) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = stat.label,
                            style = MaterialTheme.typography.bodyMedium,
                            autoSize = TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = MaterialTheme.typography.bodyMedium.fontSize),
                            softWrap = false,
                            maxLines = 1,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

// ───────────────────────────── Subjects ─────────────────────────────

@Composable
private fun SubjectCard(subject: SubjectAttendance, displayLabel: String, past: Boolean, cutoffs: Cutoffs, shape: Shape) {
    var open by rememberSaveable(subject.code) { mutableStateOf(false) }
    val advice = adviseAttendance(subject.present, subject.total, cutoffs)
    val low = subject.percent < cutoffs.safe && !subject.noClassesYet

    AppCard(
        shape = shape,
        contentPadding = 16.dp,
        modifier = Modifier
            .clip(shape)
            .clickable(enabled = !past, onClickLabel = if (open) "Hide advice" else "Show advice") { open = !open },
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                FlexText(
                    text = displayLabel,
                    weight = 600,
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    text = subject.code,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.size(12.dp))
            FlexText(
                text = if (subject.noClassesYet) "–" else "${subject.percent.percentText()}%",
                weight = 700,
                style = MaterialTheme.typography.titleLarge.copy(fontSize = 22.sp, lineHeight = 28.sp),
                color = if (subject.noClassesYet) MaterialTheme.colorScheme.onSurfaceVariant else standingColor(subject.percent, cutoffs),
            )
        }

        Spacer(Modifier.height(14.dp))
        AttendanceBar(subject.percent, cutoffs, height = 4.dp)
        Spacer(Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                modifier = Modifier.weight(1f),
                text = if (subject.noClassesYet) (if (past) "No classes" else "No classes yet") else "${subject.present} of ${subject.total} hours attended",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            // How many classes to attend or skip means nothing once the semester is over.
            if (!past) FlexText(
                text = shortAdvice(advice),
                weight = 600,
                style = MaterialTheme.typography.labelLarge,
                color = if (low) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
            )
        }

        AnimatedVisibility(open && !past) {
            Surface(
                shape = ControlShape,
                color = if (low) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.surfaceContainerHighest,
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
            ) {
                Text(
                    text = longAdvice(advice, cutoffs),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                )
            }
        }
    }
}

private fun classes(n: Int) = if (n == 1) "1 class" else "$n classes"

private fun shortAdvice(advice: AttendanceAdvice): String = when (advice.standing) {
    Standing.NoClasses -> ""
    Standing.Critical -> "Attend ${advice.neededForSafe}"
    Standing.AtLimit -> "Can't skip"
    Standing.Safe, Standing.Excellent -> "Can skip ${advice.canSkip}"
}

private fun longAdvice(advice: AttendanceAdvice, cutoffs: Cutoffs): String = when (advice.standing) {
    Standing.NoClasses -> "No classes have been recorded yet."
    Standing.Critical -> "Attend the next ${classes(advice.neededForSafe)} in a row to get back to ${cutoffs.safe}%."
    Standing.AtLimit -> "Skipping the next class would take you below ${cutoffs.safe}%."
    Standing.Safe ->
        "You can skip ${classes(advice.canSkip)} and stay at ${cutoffs.safe}% or above. " +
                "Attend ${classes(advice.neededForExcellent)} in a row to reach ${cutoffs.excellent}%."
    Standing.Excellent ->
        if (advice.canSkipExcellent == 0) "Excellent, but skipping one class would take you below ${cutoffs.excellent}%."
        else "Excellent. You can skip ${classes(advice.canSkipExcellent)} and still stay at ${cutoffs.excellent}% or above."
}

// ───────────────────────────── Empty ─────────────────────────────

@Composable
private fun EmptyState() {
    AppCard(
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentPadding = 28.dp,
    ) {
        Text(
            text = "No attendance data yet",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = "Etlab hasn't listed any subjects for you. Refresh to check again.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}