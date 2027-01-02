package io.github.shreyasskdev.tiledeck.work

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalTime

class NightPauseTest {
    private val hour = 60 * 60_000L

    @Test
    fun hourlyUpdatesPauseFromElevenToSix() {
        assertFalse(canSkipAtNight(LocalTime.of(22, 59), hour))
        assertTrue(canSkipAtNight(LocalTime.of(23, 0), hour))
        assertTrue(canSkipAtNight(LocalTime.MIDNIGHT, 2 * hour))
        assertTrue(canSkipAtNight(LocalTime.of(5, 59), 7 * hour))
        assertFalse(canSkipAtNight(LocalTime.of(6, 0), 7 * hour))
    }

    @Test
    fun rareUpdatesStillRunAtNight() {
        assertFalse(canSkipAtNight(LocalTime.of(2, 0), 12 * hour))
        assertFalse(canSkipAtNight(LocalTime.of(2, 0), 24 * hour))
    }

    @Test
    fun missingOrFutureDataIsNotSkipped() {
        assertFalse(canSkipAtNight(LocalTime.of(2, 0), System.currentTimeMillis()))   // never updated
        assertFalse(canSkipAtNight(LocalTime.of(2, 0), -hour))   // the clock was changed
    }
}
