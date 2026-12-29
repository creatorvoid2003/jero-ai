package com.jeroai.assistant

/**
 * Time-stamped OHLC candle used for deterministic, local timeframe aggregation.
 * Timestamps are Unix epoch seconds and represent the candle's opening time.
 */
internal data class TimedOhlcCandle(
    val timestampSeconds: Long,
    val open: Double,
    val high: Double,
    val low: Double,
    val close: Double,
    val volume: Double? = null
)

internal enum class ChartTimeframe(val seconds: Long) {
    M1(60), M5(300), M15(900), M30(1_800), H1(3_600), H4(14_400), D1(86_400)
}

/**
 * Aggregates lower-timeframe candles into UTC-aligned buckets.
 * Input must be chronological and contain valid OHLC values. Incomplete final
 * buckets are retained and can be identified by the caller from their timestamps.
 */
internal fun aggregateCandles(
    candles: List<TimedOhlcCandle>,
    timeframe: ChartTimeframe
): List<TimedOhlcCandle> {
    if (candles.isEmpty()) return emptyList()
    if (candles.any { candle ->
            candle.timestampSeconds < 0L ||
                !candle.open.isFinite() || !candle.high.isFinite() ||
                !candle.low.isFinite() || !candle.close.isFinite() ||
                candle.low <= 0.0 || candle.high < candle.low ||
                candle.open !in candle.low..candle.high ||
                candle.close !in candle.low..candle.high ||
                (candle.volume != null && (!candle.volume.isFinite() || candle.volume < 0.0))
        }) return emptyList()
    if (candles.zipWithNext().any { (a, b) -> b.timestampSeconds <= a.timestampSeconds }) return emptyList()

    val groups = candles.groupBy { it.timestampSeconds / timeframe.seconds * timeframe.seconds }
    return groups.entries.sortedBy { it.key }.mapNotNull { (bucket, rows) ->
        val first = rows.first()
        val last = rows.last()
        val volume = if (rows.all { it.volume != null }) {
            rows.sumOf { it.volume!! }.takeIf { it.isFinite() }
        } else null
        TimedOhlcCandle(
            timestampSeconds = bucket,
            open = first.open,
            high = rows.maxOf { it.high },
            low = rows.minOf { it.low },
            close = last.close,
            volume = volume
        )
    }
}
