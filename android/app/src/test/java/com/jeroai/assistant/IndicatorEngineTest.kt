package com.jeroai.assistant

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IndicatorEngineTest {
    @Test
    fun movingAverageUsesMostRecentWindow() {
        assertEquals(4.0, simpleMovingAverage(listOf(1.0, 2.0, 3.0, 4.0, 5.0), 3)!!, 0.0001)
        assertNull(simpleMovingAverage(listOf(1.0, 2.0), 3))
    }

    @Test
    fun rsiHandlesRisingFallingAndFlatSeries() {
        val rising = (1..20).map { it.toDouble() }
        val falling = (20 downTo 1).map { it.toDouble() }
        val flat = List(20) { 5.0 }
        assertTrue(relativeStrengthIndex(rising)!! > 50.0)
        assertTrue(relativeStrengthIndex(falling)!! < 50.0)
        assertEquals(50.0, relativeStrengthIndex(flat)!!, 0.0001)
    }

    @Test
    fun rsiUsesZeroAndHundredForOneSidedMovement() {
        val rising = (1..20).map { it.toDouble() }
        val falling = (20 downTo 1).map { it.toDouble() }
        assertEquals(100.0, relativeStrengthIndex(rising, 5)!!, 0.0001)
        assertEquals(0.0, relativeStrengthIndex(falling, 5)!!, 0.0001)
    }

    @Test
    fun movingAverageRejectsNonFiniteValues() {
        assertNull(simpleMovingAverage(listOf(1.0, Double.POSITIVE_INFINITY, 3.0), 3))
        assertNull(simpleMovingAverage(listOf(1.0, 2.0, 3.0), 0))
    }

    @Test
    fun largeFiniteValuesDoNotOverflowIndicatorAverages() {
        val large = List(20) { Double.MAX_VALUE }
        assertEquals(Double.MAX_VALUE, simpleMovingAverage(large, 10)!!, 0.0)
        assertEquals(50.0, relativeStrengthIndex(large, 5)!!, 0.0001)
    }

    @Test
    fun rsiRejectsOverflowingPriceChanges() {
        val values = listOf(-Double.MAX_VALUE, Double.MAX_VALUE, 1.0, 2.0, 3.0, 4.0)
        assertNull(relativeStrengthIndex(values, 2))
    }

    @Test
    fun rsiRejectsInsufficientOrInvalidData() {
        assertNull(relativeStrengthIndex(List(10) { it.toDouble() }))
        assertNull(relativeStrengthIndex(listOf(1.0, 2.0, Double.NaN, 4.0, 5.0, 6.0, 7.0, 8.0, 9.0, 10.0, 11.0, 12.0, 13.0, 14.0, 15.0)))
    }
}
