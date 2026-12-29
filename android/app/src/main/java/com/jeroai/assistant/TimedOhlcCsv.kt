package com.jeroai.assistant

import java.time.Instant

/**
 * Parses a plain OHLC CSV containing timestamp, open, high, low and close columns.
 * Timestamp values may be ISO-8601 UTC instants or Unix seconds/milliseconds.
 * This deliberately supports simple comma-separated numeric exports, not quoted CSV fields.
 */
internal fun parseTimedOhlcCsv(csv: String): List<TimedOhlcCandle> {
    val lines = csv.lineSequence().take(10_001).map { it.take(4096) }.toList()
    if (lines.size < 2) return emptyList()
    val header = lines.first().split(",").map { it.trim().lowercase() }
    fun column(vararg names: String): Int = header.indexOfFirst { it in names }
    val timeIndex = column("timestamp", "time", "date", "datetime")
    val openIndex = column("open")
    val highIndex = column("high")
    val lowIndex = column("low")
    val closeIndex = column("close")
    val volumeIndex = column("volume")
    if (listOf(timeIndex, openIndex, highIndex, lowIndex, closeIndex).any { it < 0 }) return emptyList()

    val parsed = lines.drop(1).mapNotNull { line ->
        val cells = line.split(",")
        val timestampText = cells.getOrNull(timeIndex)?.trim().orEmpty()
        val timestamp = parseTimestampSeconds(timestampText) ?: return@mapNotNull null
        val open = cells.getOrNull(openIndex)?.trim()?.toDoubleOrNull() ?: return@mapNotNull null
        val high = cells.getOrNull(highIndex)?.trim()?.toDoubleOrNull() ?: return@mapNotNull null
        val low = cells.getOrNull(lowIndex)?.trim()?.toDoubleOrNull() ?: return@mapNotNull null
        val close = cells.getOrNull(closeIndex)?.trim()?.toDoubleOrNull() ?: return@mapNotNull null
        val volume = if (volumeIndex >= 0) cells.getOrNull(volumeIndex)?.trim()?.toDoubleOrNull() else null
        val candle = TimedOhlcCandle(timestamp, open, high, low, close, volume)
        candle.takeIf {
            it.timestampSeconds >= 0L && listOf(open, high, low, close).all(Double::isFinite) &&
                low > 0.0 && high >= low && open in low..high && close in low..high &&
                (volume == null || (volume.isFinite() && volume >= 0.0))
        }
    }.take(10_000)

    if (parsed.zipWithNext().any { (a, b) -> b.timestampSeconds <= a.timestampSeconds }) return emptyList()
    return parsed
}

private fun parseTimestampSeconds(value: String): Long? {
    val numeric = value.toLongOrNull()
    if (numeric != null) {
        return when {
            numeric < 0L -> null
            numeric >= 100_000_000_000L -> numeric / 1000L
            else -> numeric
        }
    }
    return runCatching { Instant.parse(value).epochSecond }.getOrNull()
}
