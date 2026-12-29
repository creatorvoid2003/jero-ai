package com.jeroai.assistant

/**
 * Pure, deterministic indicator calculations for historical learning charts.
 * These functions return null until enough valid observations exist. They do not
 * produce trade instructions or forecasts.
 */
internal data class OhlcCandle(
    val open: Double,
    val high: Double,
    val low: Double,
    val close: Double
)

internal data class MacdSeries(
    val macd: List<Double?>,
    val signal: List<Double?>,
    val histogram: List<Double?>
)

internal fun exponentialMovingAverage(values: List<Double>, period: Int): List<Double?> {
    val result = MutableList<Double?>(values.size) { null }
    if (period <= 0 || values.size < period || values.any { !it.isFinite() }) return result

    var previous = values.take(period).sumOf { it / period }
    if (!previous.isFinite()) return result
    result[period - 1] = previous
    val alpha = 2.0 / (period + 1.0)

    for (index in period until values.size) {
        previous = alpha * values[index] + (1.0 - alpha) * previous
        if (!previous.isFinite()) return result
        result[index] = previous
    }
    return result
}

internal fun macd(
    values: List<Double>,
    fastPeriod: Int = 12,
    slowPeriod: Int = 26,
    signalPeriod: Int = 9
): MacdSeries {
    val empty = List<Double?>(values.size) { null }
    if (fastPeriod <= 0 || slowPeriod <= fastPeriod || signalPeriod <= 0 ||
        values.any { !it.isFinite() }) return MacdSeries(empty, empty, empty)

    val fast = exponentialMovingAverage(values, fastPeriod)
    val slow = exponentialMovingAverage(values, slowPeriod)
    val line = MutableList<Double?>(values.size) { null }
    for (index in values.indices) {
        val f = fast[index]
        val s = slow[index]
        if (f != null && s != null) {
            val value = f - s
            if (!value.isFinite()) return MacdSeries(empty, empty, empty)
            line[index] = value
        }
    }

    val compact = line.mapIndexedNotNull { index, value -> value?.let { index to it } }
    val compactSignal = exponentialMovingAverage(compact.map { it.second }, signalPeriod)
    val signal = MutableList<Double?>(values.size) { null }
    val histogram = MutableList<Double?>(values.size) { null }
    compact.forEachIndexed { compactIndex, pair ->
        val signalValue = compactSignal[compactIndex]
        if (signalValue != null) {
            signal[pair.first] = signalValue
            histogram[pair.first] = pair.second - signalValue
        }
    }
    return MacdSeries(line, signal, histogram)
}

internal fun averageTrueRange(candles: List<OhlcCandle>, period: Int = 14): List<Double?> {
    val result = MutableList<Double?>(candles.size) { null }
    if (period <= 0 || candles.isEmpty()) return result
    if (candles.any { candle ->
            !candle.open.isFinite() || !candle.high.isFinite() ||
                !candle.low.isFinite() || !candle.close.isFinite() ||
                candle.low <= 0.0 || candle.high < candle.low ||
                candle.open !in candle.low..candle.high ||
                candle.close !in candle.low..candle.high
        }) return result

    val ranges = candles.mapIndexed { index, candle ->
        if (index == 0) candle.high - candle.low
        else {
            val previousClose = candles[index - 1].close
            maxOf(
                candle.high - candle.low,
                kotlin.math.abs(candle.high - previousClose),
                kotlin.math.abs(candle.low - previousClose)
            )
        }
    }
    if (ranges.any { !it.isFinite() }) return result
    if (ranges.size < period) return result

    var atr = ranges.take(period).sumOf { it / period }
    if (!atr.isFinite()) return result
    result[period - 1] = atr
    for (index in period until ranges.size) {
        atr = (atr * (period - 1) + ranges[index]) / period
        if (!atr.isFinite()) return result
        result[index] = atr
    }
    return result
}

internal fun swingHighIndices(values: List<Double>, left: Int = 2, right: Int = 2): List<Int> {
    if (left < 1 || right < 1 || values.any { !it.isFinite() } || values.size < left + right + 1) return emptyList()
    return (left until values.size - right).filter { index ->
        val value = values[index]
        (index - left until index).all { value > values[it] } &&
            (index + 1..index + right).all { value > values[it] }
    }
}

internal fun swingLowIndices(values: List<Double>, left: Int = 2, right: Int = 2): List<Int> {
    if (left < 1 || right < 1 || values.any { !it.isFinite() } || values.size < left + right + 1) return emptyList()
    return (left until values.size - right).filter { index ->
        val value = values[index]
        (index - left until index).all { value < values[it] } &&
            (index + 1..index + right).all { value < values[it] }
    }
}
