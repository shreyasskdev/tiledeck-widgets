package io.github.shreyasskdev.tiledeck.data

/** The two attendance percentages the app judges everything against. */
data class Cutoffs(val safe: Int = 75, val excellent: Int = 85)

enum class Standing { NoClasses, Critical, AtLimit, Safe, Excellent }

/**
 * What a student can do next in one subject.
 *
 * All counts assume every class weighs the same, and that the student attends (or skips)
 * the classes one after another from now on.
 */
data class AttendanceAdvice(
    val standing: Standing,
    /** Classes to attend in a row to get back to the safe cutoff. */
    val neededForSafe: Int,
    /** Classes that can be skipped in a row while staying at or above the safe cutoff. */
    val canSkip: Int,
    /** Classes to attend in a row to reach the excellent cutoff. */
    val neededForExcellent: Int,
    /** Classes that can be skipped in a row while staying at or above the excellent cutoff. */
    val canSkipExcellent: Int,
)

fun adviseAttendance(present: Int, total: Int, cutoffs: Cutoffs): AttendanceAdvice {
    if (total <= 0) return AttendanceAdvice(Standing.NoClasses, 0, 0, 0, 0)

    val neededForSafe = classesNeeded(present, total, cutoffs.safe)
    val canSkip = classesToSpare(present, total, cutoffs.safe)
    val neededForExcellent = classesNeeded(present, total, cutoffs.excellent)
    return AttendanceAdvice(
        standing = when {
            neededForSafe > 0 -> Standing.Critical
            neededForExcellent == 0 -> Standing.Excellent
            canSkip == 0 -> Standing.AtLimit
            else -> Standing.Safe
        },
        neededForSafe = neededForSafe,
        canSkip = canSkip,
        neededForExcellent = neededForExcellent,
        canSkipExcellent = classesToSpare(present, total, cutoffs.excellent),
    )
}

/** Smallest n with (present + n) / (total + n) >= percent. Integer maths, so no rounding surprises. */
internal fun classesNeeded(present: Int, total: Int, percent: Int): Int {
    val shortfall = percent * total - 100 * present
    if (shortfall <= 0) return 0
    val gain = 100 - percent
    return (shortfall + gain - 1) / gain
}

/** Largest n with present / (total + n) >= percent. */
internal fun classesToSpare(present: Int, total: Int, percent: Int): Int =
    ((100 * present - percent * total) / percent).coerceAtLeast(0)

/** True before the first class of a semester, when 0% says nothing about the student. */
internal val SubjectAttendance.noClassesYet get() = total <= 0 && percent <= 0.0
internal val AttendanceResult.noClassesYet get() = totalHours <= 0 && overallPercent <= 0.0

/** How a percentage is written in the app and in every widget: 92.9, or 100 without decimals. */
internal fun Double.percentText(): String = "%.1f".format(java.util.Locale.ENGLISH, this).removeSuffix("100.0").ifEmpty { "100" }
