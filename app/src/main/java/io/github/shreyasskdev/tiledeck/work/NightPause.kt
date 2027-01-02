package io.github.shreyasskdev.tiledeck.work

import java.time.LocalTime

private val NIGHT_START = LocalTime.of(23, 0)
private val NIGHT_END = LocalTime.of(6, 0)

/** Longer than the night, so updates that only run once or twice a day are never skipped. */
private const val FRESH_ENOUGH_MS = 8 * 60 * 60_000L

/**
 * Attendance doesn't change while everyone sleeps, so the background update leaves the college's
 * server and the battery alone. [age] is how old the saved attendance is, in milliseconds.
 */
internal fun canSkipAtNight(now: LocalTime, age: Long): Boolean =
    (now >= NIGHT_START || now < NIGHT_END) && age in 0 until FRESH_ENOUGH_MS
