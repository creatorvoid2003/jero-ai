package com.jeroai.assistant

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TechnicalIndicatorsTest {
    @Test
    fun emaSeedsWithSimpleAverageThenSmooths() {
        val result = exponentialMovingAverage(listOf(1.0, 2.0, 3.0, 4.0, 5.0), 3)
        assertNull(result[1])
        assertEquals(2.0, result[2]!!, 0.000001)
        assertEquals(3.0, result[3]!!, 0.000001)
        assertEquals(4.0, result[4]!!, 0.000001)
    }

    @Test
    fun emaRejectsInvalidInputs() {
        assertTrue(exponentialMovingAverage(listOf(1.0, Double.NaN, 3.0), 2).all { it == null })
        assertTrue(exponentialMovingAverage(listOf(1.0, 2.0), 0).all { it == null })
    }

    @Test
    fun macdWaitsForSlowAndSignalPeriods() {
        val result = macd((1..60).map { it.toDouble() }, 3, 6, 3)
        assertNull(result.macd[4])
        assertTrue(result.macd[5] != null)
        assertNull(result.signal[6])
        assertTrue(result.signal[7] != null)
        assertTrue(result.histogram[7] != null)
    }

    @Test
    fun macdRejectsInvalidPeriodOrder() {
        val result = macd((1..40).map { it.toDouble() }, 26, 12, 9)
        assertTrue(result.macd.all { it == null })
    }

    @Test
    fun atrUsesTrueRangeAndWilderSmoothing() {
        val candles = listOf(
            OhlcCandle(10.0, 12.0, 9.0, 11.0),
            OhlcCandle(11.0, 14.0, 10.0, 13.0),
            OhlcCandle(13.0, 15.0, 12.0, 14.0)
        )
        val result = averageTrueRange(candles, 2)
        assertNull(result[0])
        assertEquals(3.5, result[1]!!, 0.000001)
        assertEquals(3.25, result[2]!!, 0.000001)
    }

    @Test
    fun atrRejectsMalformedCandles() {
        val candles = listOf(
            OhlcCandle(10.0, 9.0, 11.0, 10.0),
            OhlcCandle(10.0, 12.0, 9.0, 11.0)
        )
        assertTrue(averageTrueRange(candles, 2).all { it == null })
    }

    @Test
    fun swingPointsRequireConfirmedNeighbours() {
        val values = listOf(1.0, 3.0, 2.0, 5.0, 2.0, 1.0)
        assertEquals(listOf(1, 3), swingHighIndices(values, 1, 1))
        assertEquals(listOf(2, 5).filter { it in 1 until values.lastIndex }, swingLowIndices(values, 1, 1))
    }

    @Test
    fun swingPointsRejectInvalidWindowsAndNonFiniteValues() {
        assertTrue(swingHighIndices(listOf(1.0, 2.0), 0, 1).isEmpty())
        assertTrue(swingLowIndices(listOf(1.0, Double.NaN, 2.0), 1, 1).isEmpty())
    }
}
