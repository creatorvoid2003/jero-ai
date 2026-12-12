package com.jeroai.assistant

internal fun simpleMovingAverage(values: List<Double>, period: Int): Double? {
    if (period <= 0 || values.size < period) return null
    val sample = values.takeLast(period)
    if (sample.any { !it.isFinite() }) return null
    return sample.sumOf { it / period }
}

internal fun relativeStrengthIndexSeries(values: List<Double>, period: Int = 14): List<Double?> {
    val result = MutableList<Double?>(values.size) { null }
    if (period <= 0 || values.size <= period || values.any { !it.isFinite() }) return result
    val changes = values.zipWithNext { previous, current -> current - previous }
    if (changes.any { !it.isFinite() }) return result
    var averageGain = changes.take(period).sumOf { maxOf(it, 0.0) / period }
    var averageLoss = changes.take(period).sumOf { maxOf(-it, 0.0) / period }

    fun currentRsi(): Double {
        if (averageGain == 0.0 && averageLoss == 0.0) return 50.0
        if (averageLoss == 0.0) return 100.0
        if (averageGain == 0.0) return 0.0
        val relativeStrength = averageGain / averageLoss
        return (100.0 - 100.0 / (1.0 + relativeStrength)).coerceIn(0.0, 100.0)
    }

    result[period] = currentRsi()
    for (index in period until changes.size) {
        val gain = maxOf(changes[index], 0.0)
        val loss = maxOf(-changes[index], 0.0)
        averageGain = averageGain * ((period - 1).toDouble() / period) + gain / period
        averageLoss = averageLoss * ((period - 1).toDouble() / period) + loss / period
        if (!averageGain.isFinite() || !averageLoss.isFinite()) return result
        result[index + 1] = currentRsi()
    }
    return result
}

internal fun relativeStrengthIndex(values: List<Double>, period: Int = 14): Double? =
    relativeStrengthIndexSeries(values, period).lastOrNull()
