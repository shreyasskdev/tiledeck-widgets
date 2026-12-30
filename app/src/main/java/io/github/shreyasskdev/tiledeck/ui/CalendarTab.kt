package io.github.shreyasskdev.tiledeck.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.shreyasskdev.tiledeck.data.DayRecord
import io.github.shreyasskdev.tiledeck.data.MonthAttendance
import io.github.shreyasskdev.tiledeck.data.PeriodRecord
import io.github.shreyasskdev.tiledeck.data.splitSubject
import io.github.shreyasskdev.tiledeck.ui.theme.FlexText
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
internal fun CalendarTab(state: CalendarState) {
    LaunchedEffect(state.month) { state.load() }

    val today = LocalDate.now()
    val month = state.month
    val data = state.data
    var openDay by remember { mutableStateOf<Pair<LocalDate, DayRecord?>?>(null) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = tabPadding(),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        pageNotice(
            signedIn = state.signedIn,
            signedOutText = "Open the Settings tab and save your Etlab credentials to fill the calendar.",
            loading = state.loading,
            error = state.error,
            savedAt = data?.updatedAt,
            onRetry = state::retry,
        )

        item {
            AppCard(contentPadding = 16.dp) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FlexText(
                        text = month.format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ENGLISH)),
                        weight = 750,
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.weight(1f).padding(start = 6.dp),
                    )
                    CircleIconButton(
                        onClick = { state.show(month.minusMonths(1)) },
                        icon = Icons.AutoMirrored.Outlined.KeyboardArrowLeft,
                        contentDescription = "Previous month",
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    )
                    val hasNext = month < YearMonth.from(today)
                    CircleIconButton(
                        onClick = { state.show(month.plusMonths(1)) },
                        icon = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                        contentDescription = "Next month",
                        enabled = hasNext,
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        modifier = Modifier.alpha(if (hasNext) 1f else 0.4f),
                    )
                }
                MonthGrid(month, data, today) { date, record -> openDay = date to record }
                Legend()
            }
        }

        if (data != null) {
            item {
                StatsRow(
                    StatTone.Neutral.stat(data.recorded - data.missed, "Attended"),
                    (if (data.missed > 0) StatTone.Bad else StatTone.Quiet).stat(data.missed, "Missed"),
                    (if (data.fullDaysMissed > 0) StatTone.Bad else StatTone.Quiet).stat(data.fullDaysMissed, "Days lost"),
                )
            }
        }

        item { Hint("Tap a day to see its periods and the topics covered.") }
    }

    openDay?.let { (date, record) -> DaySheet(date, record) { openDay = null } }
}

// ───────────────────────────── Grid ─────────────────────────────

@Composable
private fun MonthGrid(month: YearMonth, data: MonthAttendance?, today: LocalDate, onOpen: (LocalDate, DayRecord?) -> Unit) {
    val leading = month.atDay(1).dayOfWeek.value % 7 // Sunday first
    val first = month.atDay(1).minusDays(leading.toLong())
    val weeks = (leading + month.lengthOfMonth() + 6) / 7

    Row(Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 4.dp).clearAndSetSemantics {}) {
        listOf("S", "M", "T", "W", "T", "F", "S").forEach {
            FlexText(
                text = it,
                weight = 700,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f),
            )
        }
    }
    repeat(weeks) { week ->
        Row(Modifier.fillMaxWidth()) {
            repeat(7) { weekday ->
                val date = first.plusDays(week * 7L + weekday)
                Box(Modifier.weight(1f).padding(2.dp)) {
                    if (YearMonth.from(date) == month) {
                        DayCell(date, data?.day(date.dayOfMonth), date == today, onOpen)
                    }
                }
            }
        }
    }
}

@Composable
private fun DayCell(date: LocalDate, record: DayRecord?, isToday: Boolean, onOpen: (LocalDate, DayRecord?) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val periods = record?.periods.orEmpty()
    val missedAll = periods.isNotEmpty() && periods.none { it.present }
    val holiday = record?.holiday == true && periods.isEmpty()
    val container = when {
        missedAll -> scheme.errorContainer
        holiday -> scheme.tertiaryContainer.copy(alpha = 0.75f)
        periods.isNotEmpty() -> scheme.surfaceContainerHighest
        else -> Color.Transparent
    }
    val content = when {
        missedAll -> scheme.onErrorContainer
        holiday -> scheme.onTertiaryContainer
        periods.isNotEmpty() || isToday -> scheme.onSurface
        else -> scheme.onSurfaceVariant
    }
    val description = date.format(DateTimeFormatter.ofPattern("d MMMM", Locale.ENGLISH)) + when {
        holiday -> ", holiday"
        periods.isEmpty() -> ", nothing recorded"
        else -> ", missed ${record?.missed ?: 0} of ${countPeriods(periods.size)}"
    }
    val shape = RoundedCornerShape(14.dp)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(50.dp)
            .clip(shape)
            .background(container)
            .then(if (isToday) Modifier.border(2.dp, scheme.primary, shape) else Modifier)
            .clickable { onOpen(date, record) }
            .semantics { contentDescription = description },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically),
    ) {
        FlexText(
            text = date.dayOfMonth.toString(),
            weight = if (isToday) 850 else 650,
            style = MaterialTheme.typography.titleSmall,
            color = content,
            modifier = Modifier.clearAndSetSemantics {},
        )
        periods.take(9).chunked(3).takeIf { it.isNotEmpty() }?.let { rows ->
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                rows.forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) { row.forEach { PeriodDot(it.present, 5) } }
                }
            }
        }
    }
}

/** Missed periods are hollow, so the two can be told apart without seeing the colour. */
@Composable
private fun PeriodDot(present: Boolean, sizeDp: Int) {
    val scheme = MaterialTheme.colorScheme
    Box(
        Modifier
            .size(sizeDp.dp)
            .then(
                if (present) Modifier.background(scheme.primary, CircleShape)
                else Modifier.border((sizeDp * 0.28f).dp, scheme.error, CircleShape),
            ),
    )
}

@Composable
private fun Legend() {
    val style = MaterialTheme.typography.bodySmall
    val color = MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        modifier = Modifier.padding(start = 6.dp, top = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PeriodDot(true, 8)
        Text("Attended", style = style, color = color, modifier = Modifier.padding(end = 10.dp))
        PeriodDot(false, 8)
        Text("Missed", style = style, color = color, modifier = Modifier.padding(end = 10.dp))
        Box(
            Modifier
                .size(12.dp)
                .background(MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.75f), RoundedCornerShape(4.dp))
                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(4.dp)),
        )
        Text("Holiday", style = style, color = color)
    }
}

// ───────────────────────────── Day details ─────────────────────────────

private fun countPeriods(n: Int) = if (n == 1) "1 period" else "$n periods"

/** Neighbouring periods of the same class, with the same attendance and topics, read as one. */
internal fun groupPeriods(periods: List<PeriodRecord>): List<List<PeriodRecord>> {
    val groups = mutableListOf<MutableList<PeriodRecord>>()
    periods.forEach { period ->
        val last = groups.lastOrNull()?.last()
        val continues = last != null && last.hour + 1 == period.hour && last.copy(hour = period.hour) == period
        if (continues) groups.last().add(period) else groups.add(mutableListOf(period))
    }
    return groups
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DaySheet(date: LocalDate, record: DayRecord?, onDismiss: () -> Unit) {
    val groups = groupPeriods(record?.periods.orEmpty())
    val summary = when {
        record == null -> "Nothing was recorded on this day"
        record.periods.isEmpty() -> if (record.holiday) "Holiday" else "Nothing was recorded on this day"
        record.missed == 0 -> "You attended all ${countPeriods(record.periods.size)}"
        record.missed == record.periods.size -> "You missed all ${countPeriods(record.periods.size)}"
        else -> "You missed ${record.missed} of ${countPeriods(record.periods.size)}"
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(Modifier.padding(horizontal = 24.dp, vertical = 4.dp)) {
            FlexText(
                text = date.format(DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.ENGLISH)),
                weight = 850,
                style = MaterialTheme.typography.headlineSmall,
            )
            Text(summary, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        LazyColumn(
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(TileGap),
        ) {
            itemsIndexed(groups) { index, group ->
                val period = group.first()
                val (code, name) = splitSubject(period.subject)
                val hours = if (group.size == 1) "${period.hour}" else "${period.hour}-${group.last().hour}"
                GroupedRow(
                    position = groupPosition(index, groups.size),
                    title = titleCase(name),
                    subtitle = (listOf(code).filter { it.isNotEmpty() } + period.topics.map { "• $it" }).joinToString("\n").ifEmpty { null },
                    badgeColor = MaterialTheme.colorScheme.secondaryContainer,
                    badgeContent = {
                        FlexText(
                            text = hours,
                            weight = 800,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                    },
                    trailing = {
                        if (period.present) Chip("Present", ChipTone.Good) else Chip("Absent", ChipTone.Bad)
                    },
                )
            }
        }
    }
}
