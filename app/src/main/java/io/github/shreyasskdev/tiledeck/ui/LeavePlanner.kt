package io.github.shreyasskdev.tiledeck.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.shreyasskdev.tiledeck.data.AttendanceResult
import io.github.shreyasskdev.tiledeck.data.Cutoffs
import io.github.shreyasskdev.tiledeck.data.SubjectAttendance
import io.github.shreyasskdev.tiledeck.data.TimetableResult
import io.github.shreyasskdev.tiledeck.data.classesOn
import io.github.shreyasskdev.tiledeck.data.planLeave
import io.github.shreyasskdev.tiledeck.ui.theme.FlexText
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

/** A semester is about this long, and its timetable says nothing about the next one. */
private const val MONTHS_AHEAD = 5

/** Pick days to be away and see what missing all their classes would do. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LeaveSheet(
    timetable: TimetableResult,
    attendance: AttendanceResult,
    cutoffs: Cutoffs,
    onDismiss: () -> Unit,
    label: (SubjectAttendance) -> String,
) {
    val today = LocalDate.now()
    var days by rememberSaveable { mutableStateOf(listOf<Long>()) }
    val picked = remember(days) { days.map(LocalDate::ofEpochDay).toSet() }
    val plan = remember(timetable, attendance, picked) { planLeave(timetable, attendance, picked) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(start = PagePadding, end = PagePadding, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(Modifier.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                FlexText(text = "Plan your leave", weight = 700, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
                if (picked.isNotEmpty()) {
                    TextButton(onClick = { days = emptyList() }) { Text("Clear", fontWeight = FontWeight.SemiBold) }
                }
            }
            AppCard(modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
                if (plan == null) {
                    Text("Tap the days you want off", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "You'll see where your attendance would end up.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    SkipResult(plan, cutoffs, label)
                }
            }
            AppCard(contentPadding = 16.dp) {
                DayPicker(today, picked, hasClasses = { timetable.classesOn(it).isNotEmpty() }) { date ->
                    val day = date.toEpochDay()
                    days = if (day in days) days - day else days + day
                }
            }
            if (plan != null && plan.subjects.isNotEmpty()) {
                AppCard { Column(verticalArrangement = Arrangement.spacedBy(10.dp)) { SkippedSubjects(plan, cutoffs, label) } }
            }
            Hint("From your timetable, so leave out holidays. Classes you attend before your leave aren't counted and would raise these numbers.")
        }
    }
}

@Composable
private fun DayPicker(today: LocalDate, picked: Set<LocalDate>, hasClasses: (LocalDate) -> Boolean, onToggle: (LocalDate) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val firstMonth = YearMonth.from(today.plusDays(1))
    var ahead by rememberSaveable { mutableIntStateOf(0) }
    val month = firstMonth.plusMonths(ahead.toLong())

    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FlexText(
            text = month.format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ENGLISH)),
            weight = 700,
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.weight(1f).padding(start = 4.dp),
        )
        CircleIconButton(
            onClick = { ahead-- },
            icon = Icons.AutoMirrored.Outlined.KeyboardArrowLeft,
            contentDescription = "Previous month",
            enabled = ahead > 0,
            containerColor = scheme.surfaceContainerHighest,
            modifier = Modifier.alpha(if (ahead > 0) 1f else 0.4f),
        )
        CircleIconButton(
            onClick = { ahead++ },
            icon = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
            contentDescription = "Next month",
            enabled = ahead < MONTHS_AHEAD,
            containerColor = scheme.surfaceContainerHighest,
            modifier = Modifier.alpha(if (ahead < MONTHS_AHEAD) 1f else 0.4f),
        )
    }
    WeekdayLetters()
    val leading = month.atDay(1).dayOfWeek.value % 7 // Sunday first
    val first = month.atDay(1).minusDays(leading.toLong())
    repeat((leading + month.lengthOfMonth() + 6) / 7) { week ->
        Row(Modifier.fillMaxWidth()) {
            repeat(7) { weekday ->
                val date = first.plusDays(week * 7L + weekday)
                Box(Modifier.weight(1f).padding(2.dp)) {
                    if (YearMonth.from(date) == month) LeaveDay(date, date in picked, enabled = date > today && hasClasses(date)) { onToggle(date) }
                }
            }
        }
    }
}

@Composable
private fun LeaveDay(date: LocalDate, picked: Boolean, enabled: Boolean, onToggle: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val name = date.format(DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.ENGLISH))
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .clip(ControlShape)
            .background(
                when {
                    picked -> scheme.primary
                    enabled -> scheme.surfaceContainerHighest
                    else -> Color.Transparent
                }
            )
            .toggleable(picked, enabled = enabled, role = Role.Checkbox) { onToggle() }
            .semantics { contentDescription = name },
        contentAlignment = Alignment.Center,
    ) {
        LimitTextScale {
            FlexText(
                text = date.dayOfMonth.toString(),
                weight = if (picked) 700 else 500,
                style = MaterialTheme.typography.titleSmall,
                color = when {
                    picked -> scheme.onPrimary
                    enabled -> scheme.onSurface
                    else -> scheme.onSurfaceVariant.copy(alpha = 0.5f)
                },
                textAlign = TextAlign.Center,
                modifier = Modifier.clearAndSetSemantics {},
            )
        }
    }
}
