package com.jeroai.assistant

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TimeframeAggregationTest {
    @Test
    fun aggregatesOhlcAndVolumeWithinUtcBucket() {
        val candles = listOf(
            TimedOhlcCandle(60, 1.10, 1.12, 1.09, 1.11, 10.0),
            TimedOhlcCandle(120, 1.11, 1.15, 1.10, 1.14, 12.0),
            TimedOhlcCandle(300, 1.14, 1.16, 1.13, 1.15, 8.0)
        )
        val result = aggregateCandles(candles, ChartTimeframe.M5)
        assertEquals(2, result.size)
        assertEquals(0L, result[0].timestampSeconds)
        assertEquals(1.10, result[0].open, 0.0)
        assertEquals(1.15, result[0].high, 0.0)
        assertEquals(1.09, result[0].low, 0.0)
        assertEquals(1.14, result[0].close, 0.0)
        assertEquals(22.0, result[0].volume!!, 0.0)
    }

    @Test
    fun leavesVolumeUnknownWhenAnySourceCandleOmitsIt() {
        val candles = listOf(
            TimedOhlcCandle(0, 10.0, 12.0, 9.0, 11.0, 2.0),
            TimedOhlcCandle(60, 11.0, 13.0, 10.0, 12.0)
        )
        assertNull(aggregateCandles(candles, ChartTimeframe.M5).single().volume)
    }

    @Test
    fun rejectsInvalidOrUnorderedInput() {
        val unordered = listOf(
            TimedOhlcCandle(60, 10.0, 12.0, 9.0, 11.0),
            TimedOhlcCandle(0, 11.0, 13.0, 10.0, 12.0)
        )
        assertTrue(aggregateCandles(unordered, ChartTimeframe.M5).isEmpty())
        val invalid = listOf(TimedOhlcCandle(0, 10.0, 8.0, 9.0, 10.0))
        assertTrue(aggregateCandles(invalid, ChartTimeframe.M1).isEmpty())
    }

    @Test
    fun handlesEmptyInput() {
        assertTrue(aggregateCandles(emptyList(), ChartTimeframe.H1).isEmpty())
    }
}
