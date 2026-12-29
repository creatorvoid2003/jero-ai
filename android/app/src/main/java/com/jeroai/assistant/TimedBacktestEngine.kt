package com.jeroai.assistant

import kotlin.math.abs

/**
 * Timestamp-aware SMA crossover simulation.
 * Signals are calculated from completed closes and orders are modelled at the
 * following candle open, avoiding same-candle look-ahead. Costs are charged on
 * both entry and exit. Any open position at the end is excluded and disclosed.
 */
internal data class TimedBacktestResult(
    val closedTrades: Int,
    val wins: Int,
    val losses: Int,
    val netPercent: Double,
    val maxDrawdownPercent: Double,
    val winRatePercent: Double,
    val averageTradePercent: Double,
    val profitFactor: Double?,
    val openPositionAtEnd: Boolean
)

internal fun runTimedSmaBacktest(
    candles: List<TimedOhlcCandle>,
    fastPeriod: Int,
    slowPeriod: Int,
    feePerSidePercent: Double,
    slippagePerSidePercent: Double
): TimedBacktestResult? {
    if (fastPeriod < 2 || slowPeriod <= fastPeriod || slowPeriod > 500 ||
        candles.size <= slowPeriod + 2 ||
        !feePerSidePercent.isFinite() || feePerSidePercent !in 0.0..5.0 ||
        !slippagePerSidePercent.isFinite() || slippagePerSidePercent !in 0.0..5.0
    ) return null
    if (candles.any { c ->
            c.timestampSeconds < 0L || !c.open.isFinite() || !c.high.isFinite() ||
                !c.low.isFinite() || !c.close.isFinite() || c.low <= 0.0 ||
                c.high < c.low || c.open !in c.low..c.high || c.close !in c.low..c.high
        } || candles.zipWithNext().any { (a, b) -> b.timestampSeconds <= a.timestampSeconds }
    ) return null

    val oneSideCost = (feePerSidePercent + slippagePerSidePercent) / 100.0
    if (oneSideCost >= 1.0) return null
    var inPosition = false
    var entryPrice = 0.0
    var equity = 1.0
    var peak = 1.0
    var maxDrawdown = 0.0
    val tradeReturns = mutableListOf<Double>()

    // A signal at close[i] is executed at open[i+1].
    for (i in slowPeriod until candles.lastIndex) {
        val fastPrevious = candles.subList(i - fastPeriod, i).map { it.close }.average()
        val slowPrevious = candles.subList(i - slowPeriod, i).map { it.close }.average()
        val fastCurrent = candles.subList(i - fastPeriod + 1, i + 1).map { it.close }.average()
        val slowCurrent = candles.subList(i - slowPeriod + 1, i + 1).map { it.close }.average()
        if (!listOf(fastPrevious, slowPrevious, fastCurrent, slowCurrent).all { it.isFinite() }) return null
        val crossUp = fastPrevious <= slowPrevious && fastCurrent > slowCurrent
        val crossDown = fastPrevious >= slowPrevious && fastCurrent < slowCurrent
        val nextOpen = candles[i + 1].open

        if (!inPosition && crossUp) {
            entryPrice = nextOpen * (1.0 + oneSideCost)
            if (!entryPrice.isFinite() || entryPrice <= 0.0) return null
            inPosition = true
        } else if (inPosition && crossDown) {
            val exitPrice = nextOpen * (1.0 - oneSideCost)
            val multiple = exitPrice / entryPrice
            val tradeReturn = (multiple - 1.0) * 100.0
            val nextEquity = equity * multiple
            if (!exitPrice.isFinite() || exitPrice <= 0.0 || !multiple.isFinite() ||
                multiple <= 0.0 || !tradeReturn.isFinite() || !nextEquity.isFinite() || nextEquity <= 0.0
            ) return null
            equity = nextEquity
            tradeReturns += tradeReturn
            inPosition = false
            peak = maxOf(peak, equity)
            maxDrawdown = maxOf(maxDrawdown, (peak - equity) / peak)
        }
    }

    val wins = tradeReturns.count { it > 0.0 }
    val losses = tradeReturns.size - wins
    val grossWins = tradeReturns.filter { it > 0.0 }.sum()
    val grossLosses = abs(tradeReturns.filter { it <= 0.0 }.sum())
    val net = (equity - 1.0) * 100.0
    val winRate = if (tradeReturns.isEmpty()) 0.0 else wins.toDouble() / tradeReturns.size * 100.0
    val average = tradeReturns.average().let { if (it.isNaN()) 0.0 else it }
    val factor = if (grossLosses > 0.0) grossWins / grossLosses else null
    if (!listOf(net, winRate, average, maxDrawdown).all { it.isFinite() } ||
        (factor != null && !factor.isFinite())
    ) return null
    return TimedBacktestResult(
        tradeReturns.size, wins, losses, net, maxDrawdown * 100.0,
        winRate, average, factor, inPosition
    )
}
