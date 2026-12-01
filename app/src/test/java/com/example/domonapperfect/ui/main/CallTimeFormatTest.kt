package com.example.domonapperfect.ui.main

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale
import java.util.TimeZone

class CallTimeFormatTest {

    private val moscowTz: TimeZone = TimeZone.getTimeZone("Europe/Moscow")

    @Test
    fun formatCallTime_convertsUtcZuluToTargetTimezone() {
        val result = formatCallTime("2026-06-05T14:30:00Z", targetTimeZone = moscowTz, locale = Locale.US)
        assertEquals("05 Jun, 17:30", result)
    }

    @Test
    fun formatCallTime_handlesFractionalSecondsWithOffset() {
        val result = formatCallTime("2026-06-05T14:30:45.123456Z", targetTimeZone = moscowTz, locale = Locale.US)
        assertEquals("05 Jun, 17:30", result)
    }

    @Test
    fun formatCallTime_handlesExplicitOffset() {
        val result = formatCallTime("2026-06-05T17:30:00+03:00", targetTimeZone = moscowTz, locale = Locale.US)
        assertEquals("05 Jun, 17:30", result)
    }

    @Test
    fun formatCallTime_handlesBlankAndInvalidStrings() {
        assertEquals("Неизвестное время", formatCallTime(null))
        assertEquals("Неизвестное время", formatCallTime("   "))
        assertTrue(formatCallTime("not-a-date") == "not-a-date")
    }
}
