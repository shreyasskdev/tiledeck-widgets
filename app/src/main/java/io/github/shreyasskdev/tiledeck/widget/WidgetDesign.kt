package io.github.shreyasskdev.tiledeck.widget

import android.content.Context
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import io.github.shreyasskdev.tiledeck.R

internal enum class WidgetKind(val title: String) { Attendance("Attendance"), Timetable("Timetable"), Total("Total percentage") }

/** Design size in dp. A widget is drawn at this size, then scaled to the space it gets. */
internal enum class WidgetShape(val width: Float, val height: Float) {
    Small(170f, 170f), Medium(364f, 170f), Large(364f, 382f)
}

/** The iOS-style designs. Each has its own receiver, because that is what the widget picker lists. */
internal enum class WidgetDesign(
    val kind: WidgetKind,
    val shape: WidgetShape,
    val receiver: Class<out GlanceAppWidgetReceiver>,
    @param:StringRes val label: Int,
    @param:DrawableRes val preview: Int,
) {
    RingsAdvice(WidgetKind.Attendance, WidgetShape.Medium, RingsAdviceReceiver::class.java, R.string.widget_rings_advice, R.drawable.preview_rings_advice),
    Rings(WidgetKind.Attendance, WidgetShape.Medium, RingsReceiver::class.java, R.string.widget_rings, R.drawable.preview_rings),
    SubjectList(WidgetKind.Attendance, WidgetShape.Medium, SubjectListReceiver::class.java, R.string.widget_subject_list, R.drawable.preview_subject_list),
    SubjectBars(WidgetKind.Attendance, WidgetShape.Large, SubjectBarsReceiver::class.java, R.string.widget_subject_bars, R.drawable.preview_subject_bars),
    MostUrgent(WidgetKind.Attendance, WidgetShape.Small, MostUrgentReceiver::class.java, R.string.widget_most_urgent, R.drawable.preview_most_urgent),
    UpNext(WidgetKind.Timetable, WidgetShape.Small, UpNextReceiver::class.java, R.string.widget_up_next, R.drawable.preview_up_next),
    DayCalendar(WidgetKind.Timetable, WidgetShape.Medium, DayCalendarReceiver::class.java, R.string.widget_day_calendar, R.drawable.preview_day_calendar),
    DayGrid(WidgetKind.Timetable, WidgetShape.Medium, DayGridReceiver::class.java, R.string.widget_day_grid, R.drawable.preview_day_grid),
    FullDay(WidgetKind.Timetable, WidgetShape.Large, FullDayReceiver::class.java, R.string.widget_full_day, R.drawable.preview_full_day),
    TotalRing(WidgetKind.Total, WidgetShape.Small, TotalRingReceiver::class.java, R.string.widget_total_ring, R.drawable.preview_total_ring),
    TotalColor(WidgetKind.Total, WidgetShape.Small, TotalColorReceiver::class.java, R.string.widget_total_color, R.drawable.preview_total_color),
    TotalBar(WidgetKind.Total, WidgetShape.Small, TotalBarReceiver::class.java, R.string.widget_total_bar, R.drawable.preview_total_bar),
}

abstract class StyledWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget = StyledWidget()

    // The first timetable widget starts the clock updates. They stop by themselves after the last one goes.
    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        if (WidgetDesign.entries.any { it.receiver == javaClass && it.kind == WidgetKind.Timetable }) scheduleNextTimetableTick(context)
    }
}

class RingsAdviceReceiver : StyledWidgetReceiver()
class RingsReceiver : StyledWidgetReceiver()
class SubjectListReceiver : StyledWidgetReceiver()
class SubjectBarsReceiver : StyledWidgetReceiver()
class MostUrgentReceiver : StyledWidgetReceiver()
class UpNextReceiver : StyledWidgetReceiver()
class DayCalendarReceiver : StyledWidgetReceiver()
class DayGridReceiver : StyledWidgetReceiver()
class FullDayReceiver : StyledWidgetReceiver()
class TotalRingReceiver : StyledWidgetReceiver()
class TotalColorReceiver : StyledWidgetReceiver()
class TotalBarReceiver : StyledWidgetReceiver()
