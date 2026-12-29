package com.jeroai.assistant

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TimedBacktestTest {
    @Test
    fun validatesTimestampOrderAndOhlc() {
        val good = listOf(
            TimedOhlcCandle(1, 10.0, 11.0, 9.0, 10.0),
            TimedOhlcCandle(2, 10.0, 11.0, 9.0, 10.0),
            TimedOhlcCandle(3, 10.0, 11.0, 9.0, 10.0),
            TimedOhlcCandle(4, 10.0, 11.0, 9.0, 10.0),
            TimedOhlcCandle(5, 10.0, 11.0, 9.0, 10.0),
            TimedOhlcCandle(6, 10.0, 11.0, 9.0, 10.0)
        )
        assertNotNull(runTimedSmaBacktest(good, 2, 3, 0.0, 0.0))
        assertNull(runTimedSmaBacktest(good.reversed(), 2, 3, 0.0, 0.0))
        assertNull(runTimedSmaBacktest(good.dropLast(1) + good.last().copy(high = 8.0), 2, 3, 0.0, 0.0))
    }

    @Test
    fun rejectsInvalidPeriodsAndCosts() {
        val candles = List(20) { index ->
            TimedOhlcCandle(index.toLong(), 10.0, 11.0, 9.0, 10.0)
        }
        assertNull(runTimedSmaBacktest(candles, 3, 3, 0.0, 0.0))
        assertNull(runTimedSmaBacktest(candles, 2, 5, -0.1, 0.0))
        assertNull(runTimedSmaBacktest(candles, 2, 5, 0.0, Double.NaN))
    }

    @Test
    fun flatSeriesProducesNoTradesAndZeroNetChange() {
        val candles = List(40) { index ->
            TimedOhlcCandle(index.toLong(), 10.0, 10.0, 10.0, 10.0)
        }
        val result = runTimedSmaBacktest(candles, 2, 5, 0.05, 0.02)
        assertNotNull(result)
        assertEquals(0, result!!.closedTrades)
        assertEquals(0.0, result.netPercent, 0.0)
        assertEquals(0.0, result.winRatePercent, 0.0)
    }

    @Test
    fun reportsAnyUnclosedPositionWithoutForcingAnEndOfDataExit() {
        val closes = listOf(10.0, 9.0, 8.0, 7.0, 8.0, 9.0, 10.0, 11.0, 12.0, 13.0, 14.0)
        val candles = closes.mapIndexed { index, close ->
            TimedOhlcCandle(index.toLong(), close, close + 0.2, close - 0.2, close)
        }
        val result = runTimedSmaBacktest(candles, 2, 4, 0.0, 0.0)
        assertNotNull(result)
        assertTrue(result!!.openPositionAtEnd)
    }
}
