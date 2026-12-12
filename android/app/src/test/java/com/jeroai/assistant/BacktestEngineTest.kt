package com.jeroai.assistant

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BacktestEngineTest {
    private val sample = listOf(10.0, 9.0, 8.0, 7.0, 8.0, 9.0, 10.0, 11.0, 12.0, 11.0, 10.0, 9.0, 8.0, 7.0, 6.0, 7.0, 8.0, 9.0, 10.0).map(::Candle)

    @Test
    fun rejectsInvalidPeriodsAndInsufficientData() {
        assertNull(runSmaBacktest(sample, 0, 3, 0.0))
        assertNull(runSmaBacktest(sample, 3, 3, 0.0))
        assertNull(runSmaBacktest(sample.take(5), 2, 4, 0.0))
    }

    @Test
    fun returnsClosedTradeStatistics() {
        val result = runSmaBacktest(sample, 2, 3, 0.0)
        assertNotNull(result)
        assertEquals(1, result!!.trades)
        assertEquals(result.trades, result.wins + result.losses)
        assertTrue(result.netPercent.isFinite())
        assertTrue(result.maxDrawdown >= 0.0)
    }

    @Test
    fun feesDoNotImproveTheSameLongOnlyResult() {
        val free = runSmaBacktest(sample, 2, 3, 0.0)!!
        val withFees = runSmaBacktest(sample, 2, 3, 0.1)!!
        assertTrue(withFees.netPercent < free.netPercent)
    }

    @Test
    fun rsiBacktestReturnsBoundedPerformanceMetrics() {
        val result = runRsiBacktest(sample, 3, 0.05)
        assertNotNull(result)
        assertTrue(result!!.winRatePercent in 0.0..100.0)
        assertTrue(result.averageTradePercent.isFinite())
        assertTrue(result.maxDrawdown >= 0.0)
        assertNull(runRsiBacktest(sample, 0, 0.05))
        assertNull(runRsiBacktest(sample, 3, Double.NaN))
    }

    @Test
    fun rejectsFinitePricesThatCauseUnrepresentableTradeReturns() {
        val extreme = listOf(
            1e300, 1e-300, 1e-300, 1e300, 1e300, 1e-300,
            1e-300, 1e-300, 1e-300, 1e-300
        ).map(::Candle)
        assertNull(runSmaBacktest(extreme, 2, 3, 0.0))
    }

    @Test
    fun handlesVeryLargeConstantPricesWithoutOverflowingMovingAverages() {
        val largeFlat = List(40) { Candle(Double.MAX_VALUE) }
        val result = runSmaBacktest(largeFlat, 2, 3, 0.0)
        assertNotNull(result)
        assertEquals(0, result!!.trades)
        assertEquals(0.0, result.netPercent, 0.0)
    }

    @Test
    fun rejectsNegativeAndNonFiniteFees() {
        assertNull(runSmaBacktest(sample, 2, 3, -0.01))
        assertNull(runSmaBacktest(sample, 2, 3, Double.NaN))
        assertNull(runSmaBacktest(sample, 2, 3, Double.POSITIVE_INFINITY))
        assertNull(runSmaBacktest(sample, 2, 3, 11.0))
    }
}
