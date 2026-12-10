package com.gumah.noor

import com.batoulapps.adhan.*
import com.batoulapps.adhan.data.DateComponents
import org.junit.Assert.*
import org.junit.Test

class PrayerTest {
    @Test fun methodFollowsCountry() {
        assertEquals(CalculationMethod.EGYPTIAN, method("LY"))
        assertEquals(CalculationMethod.UMM_AL_QURA, method("SA"))
        assertEquals(CalculationMethod.MUSLIM_WORLD_LEAGUE, method(""))
    }

    @Test fun prayersAreInOrder() {
        val t = PrayerTimes(Coordinates(32.88, 13.19), DateComponents(2026, 12, 10), method("LY").parameters)
        val times = listOf(t.fajr, t.sunrise, t.dhuhr, t.asr, t.maghrib, t.isha)
        assertEquals(times.sorted(), times)
    }
}
