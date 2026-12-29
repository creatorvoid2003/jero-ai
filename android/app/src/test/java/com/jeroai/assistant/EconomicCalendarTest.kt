package com.jeroai.assistant

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EconomicCalendarTest {
    private fun event(
        id: String,
        time: Long,
        currency: String = "USD",
        impact: CalendarImpact = CalendarImpact.HIGH,
        updated: Long? = 100L
    ) = EconomicCalendarEvent(
        id = id,
        timestampSeconds = time,
        currency = currency,
        title = "$currency event",
        impact = impact,
        source = "Local fixture",
        sourceUpdatedAtSeconds = updated
    )

    @Test
    fun filtersByTimeCurrencyAndImpactAndSortsChronologically() {
        val events = listOf(
            event("later", 300L),
            event("eur-low", 150L, "EUR", CalendarImpact.LOW),
            event("earlier", 120L),
            event("outside", 900L)
        )
        val result = filterCalendarEvents(
            events, 100L, 400L,
            currencies = setOf("USD"),
            impacts = setOf(CalendarImpact.HIGH)
        )
        assertEquals(listOf("earlier", "later"), result.map { it.id })
    }

    @Test
    fun rejectsMalformedEventsAndInvalidRanges() {
        val malformed = event("bad", 100L).copy(currency = "US")
        assertTrue(filterCalendarEvents(listOf(malformed), 0L, 200L).isEmpty())
        assertTrue(filterCalendarEvents(listOf(event("ok", 100L)), 200L, 100L).isEmpty())
    }

    @Test
    fun reportsAgeOnlyWhenSourceTimestampIsKnownAndNotInFuture() {
        val known = event("known", 100L, updated = 80L)
        assertEquals(20L, calendarDataAgeSeconds(known, 100L))
        assertNull(calendarDataAgeSeconds(event("unknown", 100L, updated = null), 100L))
        assertNull(calendarDataAgeSeconds(event("future", 100L, updated = 110L), 100L))
    }
}
