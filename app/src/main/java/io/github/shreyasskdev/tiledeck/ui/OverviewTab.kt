package io.github.shreyasskdev.tiledeck.ui

import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.EventAvailable
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.unit.sp
import io.github.shreyasskdev.tiledeck.data.AttendanceAdvice
import io.github.shreyasskdev.tiledeck.data.AttendanceResult
import io.github.shreyasskdev.tiledeck.data.Cutoffs
import io.github.shreyasskdev.tiledeck.data.Standing
import io.github.shreyasskdev.tiledeck.data.SubjectAttendance
import io.github.shreyasskdev.tiledeck.data.adviseAttendance
import io.github.shreyasskdev.tiledeck.ui.theme.AnimatedFlexText
import io.github.shreyasskdev.tiledeck.ui.theme.FlexText
import io.github.shreyasskdev.tiledeck.ui.theme.PulsingFlexText

@Composable
internal fun OverviewTab(
    result: AttendanceResult?,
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
) {
    val subjects = result?.subjects.orEmpty()
    val hasSubjects = result != null && subjects.isNotEmpty()
    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, top = 8.dp, end = 20.dp, bottom = 108.dp + navBarBottom),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        if (signInCard != null) {
            item { signInCard() }
            return@LazyColumn
        }

        item {
            HeroAttendanceCard(
                result = result,
                updatedText = updatedText,
                loading = loading,
                cutoffs = cutoffs,
                onRefresh = onRefresh,
            )
        }

        if (includeDutyLeave != null) {
            item {
                val (badge, onBadge) = expressiveBadgePalette()[1]
                GroupedRow(
                    position = GroupPosition.Single,
                    title = "Include duty leave",
                    subtitle = "Count duty leave as attended, here and in widgets",
                    badgeColor = badge,
                    badgeContent = { Icon(Icons.Outlined.EventAvailable, null, tint = onBadge, modifier = Modifier.size(24.dp)) },
                    onClick = { onIncludeDutyLeaveChange(!includeDutyLeave) },
                    trailing = { Switch(checked = includeDutyLeave, onCheckedChange = onIncludeDutyLeaveChange) },
                )
            }
        }

        if (hasSubjects) {
            item {
                val atRisk = subjects.count { it.percent < cutoffs.safe }
                StatsRow(
                    StatTone.Neutral.stat(subjects.size, "Subjects"),
                    StatTone.Good.stat(subjects.size - atRisk, "Safe"),
                    (if (atRisk > 0) StatTone.Bad else StatTone.Quiet).stat(atRisk, "At risk"),
                )
            }

            item {
                Section("Subject breakdown") {
                    TileColumn(subjects.size) { index, position ->
                        val subject = subjects[index]
                        val override = nameOverrides[subject.code]
                        val label = when {
                            useCustomNames && !override.isNullOrBlank() -> override
                            subject.name.isNotBlank() -> subject.name
                            else -> subject.code
                        }
                        SubjectCard(subject, label, cutoffs, groupShape(position))
                    }
                }
            }
        } else {
            item { EmptyState() }
        }
    }
}

// ───────────────────────────── Hero ─────────────────────────────

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun HeroAttendanceCard(
    result: AttendanceResult?,
    updatedText: String,
    loading: Boolean,
    cutoffs: Cutoffs,
    onRefresh: () -> Unit,
) {
    val overall = result?.overallPercent ?: 0.0
    val isGood = overall >= cutoffs.safe

    val containerBg = when {
        result == null -> MaterialTheme.colorScheme.surfaceContainerHigh
        isGood -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.error
    }
    val contentFg = when {
        result == null -> MaterialTheme.colorScheme.onSurface
        isGood -> MaterialTheme.colorScheme.onPrimary
        else -> MaterialTheme.colorScheme.onError
    }
    val contentSubtle = contentFg.copy(alpha = 0.85f)

    val progress by animateFloatAsState(
        targetValue = (overall / 100.0).toFloat().coerceIn(0f, 1f),
        label = "OverallProgress",
    )

    AppCard(containerColor = containerBg, contentPadding = 24.dp) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(136.dp)
                    .clearAndSetSemantics {
                        contentDescription = if (result == null) "No attendance yet"
                        else "Overall attendance %.1f percent".format(overall)
                    },
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(
                    progress = { progress },
                    modifier = Modifier.fillMaxSize(),
                    color = contentFg,
                    trackColor = contentFg.copy(alpha = 0.22f),
                    strokeWidth = 10.dp,
                )
                LimitTextScale { Row(verticalAlignment = Alignment.Bottom) {
                    FlexText(
                        text = if (result == null) "--" else "%.1f".format(overall),
                        weight = 850,
                        rond = 100f,
                        grad = 80f,
                        wdth = 120f,
                        opsz = 48f,
                        style = MaterialTheme.typography.headlineLarge,
                        color = contentFg,
                    )
                    FlexText(
                        text = "%",
                        weight = 850,
                        rond = 100f,
                        grad = 50f,
                        wdth = 115f,
                        style = MaterialTheme.typography.titleMedium,
                        color = contentFg,
                        modifier = Modifier.padding(bottom = 4.dp, start = 1.dp),
                    )
                } }
            }

            Column(modifier = Modifier.weight(1f)) {
                Surface(shape = CircleShape, color = contentFg.copy(alpha = 0.18f)) {
                    FlexText(
                        text = when {
                            result == null -> "NOT SET UP"
                            isGood -> "ON TRACK"
                            else -> "LOW ATTENDANCE"
                        },
                        weight = 800,
                        rond = 100f,
                        grad = 50f,
                        wdth = 110f,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        style = MaterialTheme.typography.labelMedium,
                        color = contentFg,
                    )
                }
                Spacer(Modifier.height(10.dp))
                // Two fixed lines that shrink to fit, so large text never splits a word.
                Text(
                    text = "Overall\nAttendance",
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontWeight = FontWeight.Bold,
                        lineHeight = 1.25.em,
                    ),
                    color = contentFg,
                    autoSize = TextAutoSize.StepBased(
                        minFontSize = 12.sp,
                        maxFontSize = MaterialTheme.typography.titleLarge.fontSize,
                    ),
                    softWrap = false,
                    maxLines = 2,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = updatedText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = contentSubtle,
                )
            }
        }

        Spacer(Modifier.height(20.dp))

        Button(
            onClick = { if (!loading) onRefresh() },
            shape = CircleShape,
            colors = ButtonDefaults.buttonColors(
                containerColor = contentFg,
                contentColor = containerBg,
                disabledContainerColor = contentFg,
                disabledContentColor = containerBg,
            ),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp),
        ) {
            if (loading) {
                LoadingIndicator(
                    modifier = Modifier.size(20.dp),
                    color = containerBg,
                )
                Spacer(Modifier.size(10.dp))
            }
            FlexText(
                text = if (loading) "Refreshing…" else "Refresh attendance",
                weight = 750,
                rond = 100f,
                grad = 30f,
                wdth = 108f,
                style = MaterialTheme.typography.titleSmall,
                color = containerBg,
            )
        }
    }
}

// ───────────────────────────── Stats ─────────────────────────────

private val STATS_OUTER_CORNER = 40.dp
private val STATS_INNER_CORNER = 8.dp
private val STATS_GAP = 6.dp
private val STATS_OUTER_EDGE_PADDING = 8.dp

internal class Stat(val value: Int, val label: String, val tone: StatTone)

internal enum class StatTone {
    Neutral, Good, Bad, Quiet;

    fun stat(value: Int, label: String) = Stat(value, label, this)

    @Composable
    fun colors(): Pair<Color, Color> {
        val scheme = MaterialTheme.colorScheme
        return when (this) {
            Neutral -> scheme.secondaryContainer to scheme.onSecondaryContainer
            Good -> scheme.tertiaryContainer to scheme.onTertiaryContainer
            Bad -> scheme.errorContainer to scheme.onErrorContainer
            Quiet -> scheme.surfaceContainerHigh to scheme.onSurfaceVariant
        }
    }
}

@Composable
internal fun StatsRow(vararg stats: Stat) {
    Row(
        modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(STATS_GAP),
    ) {
        stats.forEachIndexed { index, stat ->
            val (container, content) = stat.tone.colors()
            val start = if (index == 0) STATS_OUTER_CORNER else STATS_INNER_CORNER
            val end = if (index == stats.lastIndex) STATS_OUTER_CORNER else STATS_INNER_CORNER
            StatCard(
                value = stat.value.toString(),
                label = stat.label,
                container = container,
                content = content,
                shape = RoundedCornerShape(topStart = start, bottomStart = start, topEnd = end, bottomEnd = end),
                extraStartPadding = if (index == 0) STATS_OUTER_EDGE_PADDING else 0.dp,
                extraEndPadding = if (index == stats.lastIndex) STATS_OUTER_EDGE_PADDING else 0.dp,
                modifier = Modifier.weight(1f).fillMaxHeight(),
            )
        }
    }
}

@Composable
private fun StatCard(
    value: String,
    label: String,
    container: Color,
    content: Color,
    shape: Shape,
    modifier: Modifier = Modifier,
    extraStartPadding: Dp = 0.dp,
    extraEndPadding: Dp = 0.dp,
) {
    val largeText = LocalDensity.current.fontScale > 1.15f
    AppCard(
        modifier = modifier.semantics(mergeDescendants = true) {},
        containerColor = container,
        contentPadding = if (largeText) 8.dp else 16.dp,
        shape = shape,
    ) {
        LimitTextScale { Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = extraStartPadding, end = extraEndPadding),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            FlexText(
                text = value,
                weight = 850,
                rond = 100f,
                grad = 60f,
                wdth = 118f,
                opsz = 32f,
                style = MaterialTheme.typography.headlineMedium,
                color = content,
                textAlign = TextAlign.Center,
            )
            FlexText(
                text = label,
                weight = 750,
                rond = 100f,
                grad = 30f,
                wdth = 108f,
                style = MaterialTheme.typography.labelLarge,
                color = content.copy(alpha = 0.85f),
                textAlign = TextAlign.Center,
            )
        } }
    }
}

// ───────────────────────────── Subjects ─────────────────────────────

@Composable
private fun SubjectCard(subject: SubjectAttendance, displayLabel: String, cutoffs: Cutoffs, shape: Shape) {
    var open by rememberSaveable(subject.code) { mutableStateOf(false) }
    val advice = adviseAttendance(subject.present, subject.total, cutoffs)
    val isGood = subject.percent >= cutoffs.excellent
    val isFair = subject.percent >= cutoffs.safe

    val chipBg = when {
        isGood -> MaterialTheme.colorScheme.tertiaryContainer
        isFair -> MaterialTheme.colorScheme.secondaryContainer
        else -> MaterialTheme.colorScheme.errorContainer
    }
    val chipFg = when {
        isGood -> MaterialTheme.colorScheme.onTertiaryContainer
        isFair -> MaterialTheme.colorScheme.onSecondaryContainer
        else -> MaterialTheme.colorScheme.onErrorContainer
    }

    AppCard(
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = shape,
        modifier = Modifier
            .clip(shape)
            .clickable(onClickLabel = if (open) "Hide advice" else "Show advice") { open = !open },
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                FlexText(
                    text = displayLabel,
                    weight = 750,
                    rond = 100f,
                    grad = 30f,
                    wdth = 108f,
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    text = subject.code,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.size(12.dp))
            Surface(shape = CircleShape, color = chipBg) {
                FlexText(
                    text = "%.0f%%".format(subject.percent),
                    weight = 800,
                    rond = 100f,
                    grad = 50f,
                    wdth = 112f,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                    style = MaterialTheme.typography.titleSmall,
                    color = chipFg,
                )
            }
        }

        Spacer(Modifier.height(16.dp))

        LinearProgressIndicator(
            progress = { (subject.percent / 100.0).toFloat().coerceIn(0f, 1f) },
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(CircleShape)
                .semantics { contentDescription = "${subject.percent.toInt()} percent attendance" },
            color = if (isFair) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
        )

        Spacer(Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                modifier = Modifier.weight(1f),
                text = "${subject.present} of ${subject.total} hours attended",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FlexText(
                text = shortAdvice(advice),
                weight = 750,
                style = MaterialTheme.typography.labelLarge,
                color = if (isFair) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
            )
        }

        AnimatedVisibility(open) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = chipBg,
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
            ) {
                Text(
                    text = longAdvice(advice, cutoffs),
                    style = MaterialTheme.typography.bodyMedium,
                    color = chipFg,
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