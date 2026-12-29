package com.jeroai.assistant

/**
 * Economic-calendar entry for locally supplied or provider-sourced event data.
 * Times are UTC epoch seconds; no network feed is implied by this model.
 */
internal enum class CalendarImpact { LOW, MEDIUM, HIGH }

internal data class EconomicCalendarEvent(
    val id: String,
    val timestampSeconds: Long,
    val currency: String,
    val title: String,
    val impact: CalendarImpact,
    val actual: String? = null,
    val forecast: String? = null,
    val previous: String? = null,
    val source: String,
    val sourceUpdatedAtSeconds: Long? = null
)

internal fun validateCalendarEvent(event: EconomicCalendarEvent): Boolean {
    return event.id.isNotBlank() &&
        event.timestampSeconds >= 0L &&
        event.currency.matches(Regex("[A-Z]{3}")) &&
        event.title.isNotBlank() &&
        event.source.isNotBlank() &&
        (event.sourceUpdatedAtSeconds == null || event.sourceUpdatedAtSeconds >= 0L)
}

/** Returns valid events in chronological order, optionally limited by currency and impact. */
internal fun filterCalendarEvents(
    events: List<EconomicCalendarEvent>,
    fromInclusiveSeconds: Long,
    toInclusiveSeconds: Long,
    currencies: Set<String> = emptySet(),
    impacts: Set<CalendarImpact> = emptySet()
): List<EconomicCalendarEvent> {
    if (fromInclusiveSeconds < 0L || toInclusiveSeconds < fromInclusiveSeconds) return emptyList()
    return events.asSequence()
        .filter(::validateCalendarEvent)
        .filter { it.timestampSeconds in fromInclusiveSeconds..toInclusiveSeconds }
        .filter { currencies.isEmpty() || it.currency in currencies }
        .filter { impacts.isEmpty() || it.impact in impacts }
        .sortedWith(compareBy<EconomicCalendarEvent> { it.timestampSeconds }.thenBy { it.id })
        .toList()
}

/** Data freshness is measured against the provider's update time, not event time. */
internal fun calendarDataAgeSeconds(
    event: EconomicCalendarEvent,
    nowSeconds: Long
): Long? {
    val updatedAt = event.sourceUpdatedAtSeconds ?: return null
    if (nowSeconds < updatedAt) return null
    return nowSeconds - updatedAt
}
