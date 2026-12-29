package com.jeroai.assistant

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TimedOhlcCsvTest {
    @Test
    fun parsesEpochSecondsAndAggregatesIntoFiveMinuteBars() {
        val csv = """timestamp,open,high,low,close,volume
0,1.10,1.12,1.09,1.11,10
60,1.11,1.15,1.10,1.14,12
300,1.14,1.16,1.13,1.15,8"""
        val candles = parseTimedOhlcCsv(csv)
        assertEquals(3, candles.size)
        val bars = aggregateCandles(candles, ChartTimeframe.M5)
        assertEquals(2, bars.size)
        assertEquals(1.14, bars[0].close, 0.0)
        assertEquals(22.0, bars[0].volume!!, 0.0)
    }

    @Test
    fun parsesIsoTimestampsAndEpochMilliseconds() {
        val iso = parseTimedOhlcCsv(
            "datetime,open,high,low,close\n2024-01-01T00:00:00Z,10,12,9,11"
        )
        assertEquals(1_704_067_200L, iso.single().timestampSeconds)
        val millis = parseTimedOhlcCsv(
            "time,open,high,low,close\n1704067200000,10,12,9,11"
        )
        assertEquals(1_704_067_200L, millis.single().timestampSeconds)
    }

    @Test
    fun rejectsMissingColumnsInvalidPricesAndUnorderedTimes() {
        assertTrue(parseTimedOhlcCsv("open,high,low,close\n10,12,9,11").isEmpty())
        assertTrue(parseTimedOhlcCsv("timestamp,open,high,low,close\n0,10,8,9,10").isEmpty())
        assertTrue(parseTimedOhlcCsv(
            "timestamp,open,high,low,close\n60,10,12,9,11\n0,11,13,10,12"
        ).isEmpty())
    }

    @Test
    fun rejectsNegativeOrInvalidVolume() {
        assertTrue(parseTimedOhlcCsv(
            "timestamp,open,high,low,close,volume\n0,10,12,9,11,-1"
        ).isEmpty())
        assertNull(aggregateCandles(listOf(TimedOhlcCandle(0,10.0,12.0,9.0,11.0,Double.NaN)), ChartTimeframe.M1).singleOrNull())
    }
}
