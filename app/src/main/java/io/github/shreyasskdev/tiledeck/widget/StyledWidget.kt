package io.github.shreyasskdev.tiledeck.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.background
import androidx.glance.color.ColorProvider
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ColumnScope
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.glance.unit.ColorProvider
import io.github.shreyasskdev.tiledeck.R
import io.github.shreyasskdev.tiledeck.ui.MainActivity

private val UPDATED_KEY = longPreferencesKey("styled_widget_updated")

private val Ink = ColorProvider(day = Color.Black, night = Color.White)
private val Dim = ColorProvider(day = Color(0xFF75757A), night = Color(0xFF98989F))
private val Track = ColorProvider(day = Color(0xFFE9E9EE), night = Color(0xFF39393D))
private val Green = ColorProvider(day = Color(0xFF34C759), night = Color(0xFF30D158))
private val Red = ColorProvider(day = Color(0xFFFF3B30), night = Color(0xFFFF453A))
private val GreenText = ColorProvider(day = Color(0xFF248A3D), night = Color(0xFF30D158))
private val RedText = ColorProvider(day = Color(0xFFD70015), night = Color(0xFFFF6961))
private val White = ColorProvider(day = Color.White, night = Color.White)
private val SoftWhite = ColorProvider(day = Color(0xE6FFFFFF), night = Color(0xD0FFFFFF))
private val SubjectColors = listOf(
    ColorProvider(day = Color(0xFF007AFF), night = Color(0xFF0A84FF)),
    ColorProvider(day = Color(0xFFFF9500), night = Color(0xFFFF9F0A)),
    ColorProvider(day = Color(0xFF30B0C7), night = Color(0xFF40C8E0)),
    ColorProvider(day = Color(0xFF5856D6), night = Color(0xFF7D7AFF)),
    Green,
    ColorProvider(day = Color(0xFFFF2D55), night = Color(0xFFFF375F)),
    ColorProvider(day = Color(0xFFA2845E), night = Color(0xFFAC8E68)),
    ColorProvider(day = Color(0xFFAF52DE), night = Color(0xFFBF5AF2)),
)

private val Tone.color get() = when (this) { Tone.Good -> Green; Tone.Low -> Red; Tone.None -> Dim }
private val Tone.textColor get() = when (this) { Tone.Good -> GreenText; Tone.Low -> RedText; Tone.None -> Dim }

/**
 * Every iOS-style widget. Which design to draw follows from the receiver the widget was placed with,
 * so one refresh covers them all.
 */
class StyledWidget : GlanceAppWidget() {
    override val stateDefinition = PreferencesGlanceStateDefinition
    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val design = designOf(context, id) ?: return
        provideContent {
            val updated = currentState<Preferences>()[UPDATED_KEY] ?: 0L
            val data = remember(updated) { loadWidgetData(context.applicationContext) }
            val size = LocalSize.current
            val scale = minOf(size.width.value / design.shape.width, size.height.value / design.shape.height).coerceIn(0.6f, 1.5f)
            Frame(scale, size.width.value / scale, size.height.value / scale).Card(design, data)
        }
    }
}

private fun designOf(context: Context, id: GlanceId): WidgetDesign? {
    val widgetId = runCatching { GlanceAppWidgetManager(context).getAppWidgetId(id) }.getOrNull() ?: return null
    val receiver = AppWidgetManager.getInstance(context).getAppWidgetInfo(widgetId)?.provider?.className
    return WidgetDesign.entries.firstOrNull { it.receiver.name == receiver }
}

/** Redraws the iOS-style widgets and returns how many show the timetable. */
internal suspend fun refreshStyledWidgets(context: Context, timetableOnly: Boolean = false): Int {
    val now = System.currentTimeMillis()
    val placed = GlanceAppWidgetManager(context).getGlanceIds(StyledWidget::class.java).map { it to designOf(context, it)?.kind }
    placed.filter { !timetableOnly || it.second == WidgetKind.Timetable }.forEach { (id, _) ->
        runCatching {
            updateAppWidgetState(context, PreferencesGlanceStateDefinition, id) { prefs ->
                prefs.toMutablePreferences().apply { this[UPDATED_KEY] = now }
            }
            StyledWidget().update(context, id)
        }
    }
    return placed.count { it.second == WidgetKind.Timetable }
}

/** Sizes below are in the design's own units; [scale] turns them into dp. */
private class Frame(val scale: Float, val width: Float, val height: Float) {
    val Number.u: Dp get() = (toFloat() * scale).dp
    val inner get() = width - 2 * PADDING
    val innerHeight get() = height - 2 * PADDING
}

private const val PADDING = 16f

/** Height of the line under a widget whose numbers have stopped updating. */
private const val STOPPED_NOTE = 19f

@Composable
private fun Frame.Card(design: WidgetDesign, data: WidgetData?) {
    val open = actionStartActivity(Intent(LocalContext.current, MainActivity::class.java))
    val background = when {
        design != WidgetDesign.TotalColor || data == null -> R.drawable.styled_card
        data.total.tone == Tone.Low -> R.drawable.styled_gradient_low
        else -> R.drawable.styled_gradient_good
    }
    Box(
        modifier = GlanceModifier.fillMaxSize().background(ImageProvider(background)).padding(PADDING.u).clickable(open),
        contentAlignment = Alignment.Center,
    ) {
        if (data?.stopped != true) {
            Content(design, data)
        } else {
            val room = Frame(scale, width, height - STOPPED_NOTE)
            Column(GlanceModifier.fillMaxSize()) {
                Box(GlanceModifier.fillMaxWidth().defaultWeight(), contentAlignment = Alignment.Center) { room.Content(design, data) }
                Gap(5f)
                Label("Sign in again to update", 11f, if (design == WidgetDesign.TotalColor) White else RedText, 650, maxWidth = inner)
            }
        }
    }
}

@Composable
private fun Frame.Content(design: WidgetDesign, data: WidgetData?) {
    when {
        data == null -> Message("TileDeck", if (design.kind == WidgetKind.Timetable) "Sign in to see your classes" else "Sign in to see your attendance")
        design.kind == WidgetKind.Attendance && data.subjects.isEmpty() -> Message("Attendance", "No subjects yet")
        design.kind == WidgetKind.Timetable && data.day.message != null -> Day(data.day, data.day.message)
        else -> when (design) {
            WidgetDesign.RingsAdvice -> RingsAdvice(data)
            WidgetDesign.Rings -> Rings(data)
            WidgetDesign.SubjectList -> SubjectList(data)
            WidgetDesign.SubjectBars -> SubjectBars(data)
            WidgetDesign.MostUrgent -> MostUrgent(data)
            WidgetDesign.UpNext -> UpNext(data.day)
            WidgetDesign.DayCalendar -> DayCalendar(data.day)
            WidgetDesign.DayGrid -> DayGrid(data.day)
            WidgetDesign.FullDay -> FullDay(data.day)
            WidgetDesign.TotalRing -> TotalRing(data.total)
            WidgetDesign.TotalColor -> TotalColor(data.total)
            WidgetDesign.TotalBar -> TotalBar(data.total)
        }
    }
}

// ───────────────────────────── Attendance ─────────────────────────────

/** One row of rings, or two when there are more than six subjects. */
@Composable
private fun Frame.Rings(data: WidgetData) {
    val subjects = lowestSubjects(data.subjects, 10)
    val rows = if (subjects.size > 6) subjects.chunked((subjects.size + 1) / 2) else listOf(subjects)
    val columns = rows.first().size
    val cell = inner / columns
    val gap = if (rows.size > 1) 3f else 7f
    val ring = minOf(cell - 7f, (innerHeight - 18f) / rows.size - gap - 18f, 62f)
    Column(GlanceModifier.fillMaxSize()) {
        // Red alone shouldn't be the only sign of a problem.
        val low = data.subjects.count { it.tone == Tone.Low }
        TitleRow("Attendance", data.total.percentage + if (low > 0) "  •  $low low" else "")
        rows.forEach { row ->
            Row(GlanceModifier.fillMaxWidth().defaultWeight(), verticalAlignment = Alignment.CenterVertically) {
                row.forEach { subject ->
                    Column(GlanceModifier.defaultWeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                        SubjectRing(subject, ring)
                        Gap(gap)
                        Label(subject.short, 12f, Ink, 650, maxWidth = cell - 4f)
                    }
                }
                repeat(columns - row.size) { Spacer(GlanceModifier.defaultWeight()) }
            }
        }
    }
}

@Composable
private fun Frame.RingsAdvice(data: WidgetData) {
    val rows = lowestSubjects(data.subjects, 3 * fitting(innerHeight, 44f)).chunked(3)
    val columns = rows.first().size
    val ring = minOf(46f, innerHeight / rows.size - 6f)
    val text = inner / columns - ring - 7f - 2f
    Column(GlanceModifier.fillMaxSize()) {
        rows.forEach { row ->
            Row(GlanceModifier.fillMaxWidth().defaultWeight(), verticalAlignment = Alignment.CenterVertically) {
                row.forEach { subject ->
                    Row(GlanceModifier.defaultWeight(), verticalAlignment = Alignment.CenterVertically) {
                        SubjectRing(subject, ring)
                        Spacer(GlanceModifier.width(7.u))
                        Column {
                            Label(subject.short, if (ring < 46f) 13f else 14f, Ink, 650, maxWidth = text)
                            Gap(if (ring < 46f) 1f else 3f)
                            Label(subject.advice, 11f, Dim, maxWidth = text)
                        }
                    }
                }
                repeat(columns - row.size) { Spacer(GlanceModifier.defaultWeight()) }
            }
        }
    }
}

@Composable
private fun Frame.SubjectList(data: WidgetData) {
    val subjects = lowestSubjects(data.subjects, fitting(innerHeight, 17f))
    val size = if (innerHeight / subjects.size < 18f) 12f else 13f
    Column(GlanceModifier.fillMaxSize()) {
        subjects.forEachIndexed { index, subject ->
            ListItem(index) {
                Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Label(subject.name, size, Ink, 500, maxWidth = inner - 118f)
                    Spacer(GlanceModifier.defaultWeight())
                    Label(subject.advice, 11f, Dim, maxWidth = 66f)
                    Box(GlanceModifier.width(50.u), contentAlignment = Alignment.CenterEnd) {
                        Label(subject.percentage, size, subject.tone.textColor, 650)
                    }
                }
            }
        }
    }
}

@Composable
private fun Frame.SubjectBars(data: WidgetData) {
    val listHeight = innerHeight - 82f
    val subjects = lowestSubjects(data.subjects, fitting(listHeight, 26f))
    // With many subjects the advice moves up, next to the percentage.
    val compact = listHeight / subjects.size < 42f
    Column(GlanceModifier.fillMaxSize()) {
        Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column {
                Label("Attendance", 13f, Dim, 650)
                Gap(6f)
                Label(data.total.percentage, 44f, Ink, 300)
            }
            Spacer(GlanceModifier.defaultWeight())
            Ring(58f, 8f, data.total.percent, data.total.tone.color)
        }
        Gap(10f)
        Column(GlanceModifier.fillMaxWidth().defaultWeight()) {
            subjects.forEachIndexed { index, subject ->
                ListItem(index) {
                    Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Label(subject.name, 13.5f, Ink, 500, maxWidth = inner - if (compact) 118f else 56f)
                        Spacer(GlanceModifier.defaultWeight())
                        if (compact) Label(subject.advice, 11f, Dim, maxWidth = 62f)
                        Box(GlanceModifier.width(50.u), contentAlignment = Alignment.CenterEnd) {
                            Label(subject.percentage, 13.5f, Ink, 650)
                        }
                    }
                    Gap(if (compact) 3f else 5f)
                    Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Bar(if (compact) inner else inner - 68f, if (compact) 5f else 6f, subject.percent, subject.tone.color)
                        if (!compact) {
                            Spacer(GlanceModifier.defaultWeight())
                            Label(subject.advice, 11f, Dim, maxWidth = 62f)
                        }
                    }
                }
            }
        }
    }
}

/** How many rows of [rowHeight] fit in [space]. Glance draws at most 10 children. */
private fun fitting(space: Float, rowHeight: Float) = (space / rowHeight).toInt().coerceIn(1, 10)

@Composable
private fun Frame.MostUrgent(data: WidgetData) {
    val subject = data.lowest ?: return Message("Attendance", "No classes yet")
    Column(GlanceModifier.fillMaxSize()) {
        Label(if (subject.tone == Tone.Low) "Needs classes" else "Lowest subject", 13f, subject.tone.textColor, 650)
        Spacer(GlanceModifier.defaultWeight())
        Label(subject.name, 16f, Ink, 650, maxWidth = inner, lines = 2)
        Gap(5f)
        Label(subject.percentage, 40f, Ink, 300)
        Gap(7f)
        Label(subject.longAdvice, 12f, Dim, maxWidth = inner)
    }
}

// ───────────────────────────── Total percentage ─────────────────────────────

@Composable
private fun Frame.TotalRing(total: TotalRow) {
    Ring(minOf(inner, height - 2 * PADDING), 15f, total.percent, total.tone.color) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Label(total.number, 30f, Ink, 650)
            Gap(3f)
            Label(if (total.tone == Tone.Low) "Low" else if (total.number == "–") "No classes" else "percent", 11f, if (total.tone == Tone.Low) RedText else Dim, if (total.tone == Tone.Low) 650 else 400)
        }
    }
}

@Composable
private fun Frame.TotalColor(total: TotalRow) {
    Column(GlanceModifier.fillMaxSize()) {
        Label("Attendance", 15f, White, 650)
        Gap(7f)
        Label(total.percentage, 44f, White, 300, maxWidth = inner)
        Spacer(GlanceModifier.defaultWeight())
        if (total.tone != Tone.None) {
            Label(if (total.tone == Tone.Low) "Low" else "On track", 13f, White, 650)
            Gap(4f)
        }
        Label(total.longAdvice, 13f, SoftWhite, maxWidth = inner)
    }
}

@Composable
private fun Frame.TotalBar(total: TotalRow) {
    Column(GlanceModifier.fillMaxSize()) {
        Label(if (total.tone == Tone.Low) "Low attendance" else "Attendance", 13f, total.tone.textColor, 650)
        Spacer(GlanceModifier.defaultWeight())
        Label(total.percentage, 40f, Ink, 600, maxWidth = inner)
        Gap(6f)
        Label(if (total.tone == Tone.None) total.longAdvice else "${total.present} of ${total.hours} hours", 12f, Dim, maxWidth = inner)
        Gap(9f)
        Bar(inner, 6f, total.percent, total.tone.color)
    }
}

// ───────────────────────────── Timetable ─────────────────────────────

@Composable
private fun Frame.DateHeader(day: DayView) {
    Column {
        Label(day.weekday, 11f, RedText, 650)
        Gap(5f)
        Label(day.date, 34f, Ink, 400)
    }
}

/** The date with one line of text, for days without classes. */
@Composable
private fun Frame.Day(day: DayView, message: String) {
    Column(GlanceModifier.fillMaxSize()) {
        DateHeader(day)
        Spacer(GlanceModifier.defaultWeight())
        Label(message, 13f, Dim, maxWidth = inner, lines = 2)
    }
}

@Composable
private fun Frame.UpNext(day: DayView) {
    if (day.left.isEmpty()) return Day(day, "No more classes today")
    Column(GlanceModifier.fillMaxSize()) {
        DateHeader(day)
        Spacer(GlanceModifier.defaultWeight())
        day.left.take(2).forEachIndexed { index, row ->
            if (index > 0) Gap(7f)
            Event(row, inner)
        }
    }
}

@Composable
private fun Frame.DayCalendar(day: DayView) {
    if (day.left.isEmpty()) return Day(day, "No more classes today")
    Row(GlanceModifier.fillMaxSize()) {
        Column(GlanceModifier.width(124.u).fillMaxHeight()) {
            DateHeader(day)
            Spacer(GlanceModifier.defaultWeight())
            Label(if (day.left.size == 1) "1 class left" else "${day.left.size} classes left", 12f, Dim)
            day.endsAt?.let { Gap(3f); Label("Done at $it", 12f, Dim) }
        }
        Column(GlanceModifier.defaultWeight().fillMaxHeight()) {
            val shown = day.left.take(3)
            shown.forEachIndexed { index, row ->
                if (index > 0) if (shown.size == 3) Spacer(GlanceModifier.defaultWeight()) else Gap(14f)
                Event(row, inner - 124f)
            }
        }
    }
}

@Composable
private fun Frame.DayGrid(day: DayView) {
    val rows = day.classes.chunked(3)
    // Colleges with 7 or 8 periods need a third row.
    val small = if (rows.size > 2) 0.8f else 1f
    val gap = 8f * small
    val text = (inner - 2 * gap) / 3 - 20f
    Column(GlanceModifier.fillMaxSize()) {
        TitleRow("Today", "${day.attended} of ${day.classes.size} attended")
        Gap(11f * small)
        rows.forEachIndexed { index, row ->
            if (index > 0) Gap(gap)
            Row(GlanceModifier.fillMaxWidth().defaultWeight()) {
                repeat(3) { column ->
                    if (column > 0) Spacer(GlanceModifier.width(gap.u))
                    val item = row.getOrNull(column)
                    if (item == null) Spacer(GlanceModifier.defaultWeight()) else {
                        val highlight = item.state == PeriodState.Current || item.state == PeriodState.Next
                        val tag = when (item.state) { PeriodState.Current -> "NOW"; PeriodState.Next -> "NEXT"; else -> null }
                        Column(
                            GlanceModifier.defaultWeight().fillMaxHeight()
                                .background(ImageProvider(if (highlight) R.drawable.styled_cell_now else R.drawable.styled_cell))
                                .padding(horizontal = 10.u),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Label(item.short, 14f * small, if (highlight) White else Ink, 650, maxWidth = text - if (tag == "NEXT") 36f else if (tag != null) 31f else 18f)
                                Spacer(GlanceModifier.defaultWeight())
                                if (tag != null) Label(tag, 11f, White, 650) else Mark(item.state, 15f * small, showPending = false)
                            }
                            Gap(5f * small)
                            Label(item.start, 12f * small, if (highlight) SoftWhite else Dim)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Frame.FullDay(day: DayView) {
    val small = minOf(1f, 6.4f / day.classes.size)
    Column(GlanceModifier.fillMaxSize()) {
        Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            DateHeader(day)
            Spacer(GlanceModifier.defaultWeight())
            Column(horizontalAlignment = Alignment.End) {
                Label("${day.attended} of ${day.classes.size} attended", 12f, Dim)
                day.endsAt?.let { Gap(3f); Label("Done at $it", 12f, Dim) }
            }
        }
        Gap(6f)
        day.classes.forEachIndexed { index, row ->
            ListItem(index) {
                Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Event(row, inner - 30f, small)
                    Spacer(GlanceModifier.defaultWeight())
                    Mark(row.state, 16f, showPending = true)
                }
            }
        }
    }
}

@Composable
private fun Frame.Event(row: ClassRow, width: Float, small: Float = 1f) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Pill(4f, 32f * small, SubjectColors[row.color % SubjectColors.size])
        Spacer(GlanceModifier.width(8.u))
        Column {
            Label(row.name, 13f * small, Ink, 600, maxWidth = width - 12f)
            Gap(4f * small)
            Label(row.time, 12f * small, Dim, maxWidth = width - 12f)
        }
    }
}

// ───────────────────────────── Parts ─────────────────────────────

@Composable
private fun Frame.Message(title: String, text: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Label(title, 15f, Ink, 650)
        Gap(5f)
        Label(text, 13f, Dim, maxWidth = inner, lines = 2)
    }
}

@Composable
private fun Frame.TitleRow(title: String, end: String) {
    Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Label(title, 13f, Ink, 650)
        Spacer(GlanceModifier.defaultWeight())
        Label(end, 13f, Dim, 500)
    }
}

/** Always Inter, the font these designs were drawn with. It grows with the widget, not with the system text size. */
@Composable
private fun Frame.Label(text: String, size: Float, color: ColorProvider, weight: Int = 400, maxWidth: Float? = null, lines: Int = 1) {
    val density = LocalContext.current.resources.displayMetrics.density
    InterText(text, size.u.value * density, color, weight, maxLines = lines, maxWidth = maxWidth?.let { it.coerceAtLeast(12f).u }, shrinkLine = lines == 1)
}

@Composable
private fun Frame.Gap(size: Float) = Spacer(GlanceModifier.height(size.u))

@Composable
private fun Line() = Spacer(GlanceModifier.fillMaxWidth().height(1.dp).background(Track))

/** One of several equally tall items. Glance drops everything after 10 children, so the line above it is inside. */
@Composable
private fun ColumnScope.ListItem(index: Int, content: @Composable () -> Unit) {
    Column(GlanceModifier.fillMaxWidth().defaultWeight()) {
        if (index > 0) Line()
        Column(GlanceModifier.fillMaxWidth().defaultWeight(), verticalAlignment = Alignment.CenterVertically) { content() }
    }
}

@Composable
private fun Frame.SubjectRing(subject: SubjectRow, size: Float) = Ring(size, size * 0.12f, subject.percent, subject.tone.color) {
    Label(subject.number, size * 0.27f, Ink, 650)
}

@Composable
private fun Frame.Ring(size: Float, stroke: Float, percent: Double, color: ColorProvider, content: @Composable () -> Unit = {}) {
    Box(contentAlignment = Alignment.Center) {
        Drawing(size, size, Track) { arc(stroke, 1f) }
        if (percent > 0) Drawing(size, size, color, percent) { arc(stroke, (percent / 100).toFloat().coerceAtMost(1f)) }
        content()
    }
}

@Composable
private fun Frame.Bar(width: Float, height: Float, percent: Double, color: ColorProvider) {
    Box(contentAlignment = Alignment.CenterStart) {
        Pill(width, height, Track)
        if (percent > 0) Pill((width * (percent / 100).toFloat().coerceAtMost(1f)).coerceAtLeast(height), height, color)
    }
}

@Composable
private fun Frame.Pill(width: Float, height: Float, color: ColorProvider) = Drawing(width, height, color) {
    val radius = minOf(this.width, this.height) / 2f
    drawRoundRect(0f, 0f, this.width.toFloat(), this.height.toFloat(), radius, radius, whitePaint())
}

@Composable
private fun Frame.Mark(state: PeriodState, size: Float, showPending: Boolean) {
    when (state) {
        PeriodState.Present -> Drawing(size, size, Green, state, "Present") { mark(listOf(.29f, .52f, .44f, .67f, .72f, .36f)) }
        PeriodState.Absent -> Drawing(size, size, Red, state, "Absent") { mark(listOf(.34f, .34f, .66f, .66f), listOf(.66f, .34f, .34f, .66f)) }
        else -> if (showPending) Drawing(size, size, Track, state) { arc(1.5f, 1f) }
    }
}

/** A white bitmap tinted with [color], so it follows light and dark mode without a refresh. */
@Composable
private fun Frame.Drawing(width: Float, height: Float, color: ColorProvider, key: Any? = null, description: String? = null, draw: DrawArea.() -> Unit) {
    val density = LocalContext.current.resources.displayMetrics.density
    val pixels = density * scale
    val bitmap = remember(width, height, pixels, key) {
        Bitmap.createBitmap((width * pixels).toInt().coerceAtLeast(1), (height * pixels).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
            .also { DrawArea(it, pixels).draw() }
    }
    Image(ImageProvider(bitmap), description, GlanceModifier.size(width.u, height.u), colorFilter = ColorFilter.tint(color))
}

private class DrawArea(bitmap: Bitmap, val pixels: Float) : Canvas(bitmap) {
    fun whitePaint() = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.WHITE }

    /** A ring from the top, clockwise. [stroke] is in design units. */
    fun arc(stroke: Float, part: Float) {
        val paint = whitePaint().apply {
            style = Paint.Style.STROKE
            strokeWidth = stroke * pixels
            strokeCap = Paint.Cap.ROUND
        }
        val edge = paint.strokeWidth / 2
        drawArc(edge, edge, width - edge, height - edge, -90f, 360f * part, false, paint)
    }

    /** A filled circle with lines cut out of it. */
    fun mark(vararg lines: List<Float>) {
        val size = width.toFloat()
        drawCircle(size / 2, size / 2, size / 2, whitePaint())
        val cut = whitePaint().apply {
            style = Paint.Style.STROKE
            strokeWidth = size * 0.12f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
        }
        lines.forEach { points ->
            val path = android.graphics.Path()
            points.chunked(2).forEachIndexed { i, (x, y) -> if (i == 0) path.moveTo(x * size, y * size) else path.lineTo(x * size, y * size) }
            drawPath(path, cut)
        }
    }
}
