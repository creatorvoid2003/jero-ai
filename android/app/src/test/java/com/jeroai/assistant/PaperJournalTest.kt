package com.jeroai.assistant

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class PaperJournalTest {
    private fun record(outcome: PaperOutcome, r: Double, time: Long) = PaperTradeRecord(
        symbol = "EUR/USD",
        direction = "Long",
        setup = "Practice example",
        outcome = outcome,
        resultR = r,
        recordedAtEpochMillis = time
    )

    @Test fun validatesOutcomeAndRequiredFields() {
        assertTrue(validatePaperTradeRecord(record(PaperOutcome.WIN, 1.5, 100L)))
        assertTrue(validatePaperTradeRecord(record(PaperOutcome.LOSS, -1.0, 100L)))
        assertTrue(validatePaperTradeRecord(record(PaperOutcome.BREAK_EVEN, 0.0, 100L)))
        assertFalse(validatePaperTradeRecord(record(PaperOutcome.WIN, -1.0, 100L)))
        assertFalse(validatePaperTradeRecord(record(PaperOutcome.LOSS, 0.0, 100L)))
        assertFalse(validatePaperTradeRecord(record(PaperOutcome.BREAK_EVEN, 0.1, 100L)))
        assertFalse(validatePaperTradeRecord(record(PaperOutcome.WIN, 1.0, 0L)))
    }

    @Test fun calculatesSummaryAndChronologicalDrawdown() {
        val summary = summarizePaperJournal(
            listOf(
                record(PaperOutcome.LOSS, -1.0, 200L),
                record(PaperOutcome.WIN, 2.0, 100L),
                record(PaperOutcome.BREAK_EVEN, 0.0, 300L)
            )
        )
        assertEquals(3, summary.closedCount)
        assertEquals(1, summary.wins)
        assertEquals(1, summary.losses)
        assertEquals(1, summary.breakEvens)
        assertEquals(100.0 / 3.0, summary.winRatePercent, 0.0001)
        assertEquals(1.0, summary.totalR, 0.0001)
        assertEquals(1.0 / 3.0, summary.averageR, 0.0001)
        assertEquals(1.0, summary.maxDrawdownR, 0.0001)
    }

    @Test fun emptyJournalHasZeroMetrics() {
        val summary = summarizePaperJournal(emptyList())
        assertEquals(0, summary.closedCount)
        assertEquals(0.0, summary.totalR, 0.0)
        assertEquals(0.0, summary.maxDrawdownR, 0.0)
    }


    @Test fun exportsRecordsInChronologicalOrder() {
        val rows = listOf(
            record(PaperOutcome.LOSS, -1.0, 200L),
            record(PaperOutcome.WIN, 1.5, 100L)
        )
        val lines = paperJournalCsv(rows).lines()
        assertEquals("recorded_at_utc,symbol,direction,setup,outcome,result_r", lines.first())
        assertTrue(lines[1].endsWith(",WIN,1.50"))
        assertTrue(lines[2].endsWith(",LOSS,-1.00"))
    }

    @Test fun csvExportRejectsInvalidRecords() {
        assertThrows(IllegalArgumentException::class.java) {
            paperJournalCsv(listOf(record(PaperOutcome.WIN, -1.0, 100L)))
        }
    }

    @Test fun rejectsInvalidRecordsDuringSummary() {
        val invalid = record(PaperOutcome.WIN, -1.0, 100L)
        assertThrows(IllegalArgumentException::class.java) {
            summarizePaperJournal(listOf(invalid))
        }
    }
}
