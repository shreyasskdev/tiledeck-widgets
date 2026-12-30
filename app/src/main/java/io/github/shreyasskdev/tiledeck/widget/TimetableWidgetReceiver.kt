package io.github.shreyasskdev.tiledeck.widget

import android.content.Context
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver

class TimetableWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = TimetableWidget()

    // First timetable widget placed: start the period-boundary tick chain.
    // It stops by itself once no timetable widget is left.
    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        scheduleNextTimetableTick(context)
    }
}