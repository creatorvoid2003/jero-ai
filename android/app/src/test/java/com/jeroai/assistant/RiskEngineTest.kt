package com.jeroai.assistant

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertNotNull
import org.junit.Test

class RiskEngineTest {
    @Test
    fun calculatesLongExample() {
        val result = calculateRiskMetrics(1000.0, 1.0, 1.1000, 1.0950, 1.1100, true)
        assertNotNull(result)
        assertEquals(10.0, result!!.riskAmount, 0.000001)
        assertEquals(0.005, result.stopDistance, 0.000001)
        assertEquals(2.0, result.rewardRisk, 0.000001)
        assertEquals(2000.0, result.theoreticalUnits, 0.000001)
        assertEquals(20.0, result.illustrativeReward, 0.000001)
    }

    @Test
    fun calculatesShortExample() {
        val result = calculateRiskMetrics(500.0, 2.0, 100.0, 105.0, 90.0, false)
        assertNotNull(result)
        assertEquals(10.0, result!!.riskAmount, 0.000001)
        assertEquals(2.0, result.rewardRisk, 0.000001)
    }

    @Test
    fun rejectsWrongLevelOrientation() {
        assertNull(calculateRiskMetrics(1000.0, 1.0, 100.0, 101.0, 110.0, true))
        assertNull(calculateRiskMetrics(1000.0, 1.0, 100.0, 99.0, 90.0, false))
    }

    @Test
    fun rejectsInvalidAndNonFiniteInputs() {
        assertNull(calculateRiskMetrics(0.0, 1.0, 100.0, 95.0, 110.0, true))
        assertNull(calculateRiskMetrics(1000.0, 101.0, 100.0, 95.0, 110.0, true))
        assertNull(calculateRiskMetrics(Double.NaN, 1.0, 100.0, 95.0, 110.0, true))
        assertNull(calculateRiskMetrics(1000.0, 1.0, 100.0, 100.0, 110.0, true))
    }

    @Test
    fun rejectsArithmeticOverflow() {
        assertNull(calculateRiskMetrics(Double.MAX_VALUE, 100.0, 1.0, 0.5, 2.0, true))
    }
}
