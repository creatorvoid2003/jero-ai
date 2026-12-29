package com.jeroai.assistant

/**
 * Immutable record for a hypothetical paper-trading exercise.
 * Values are educational journal data, never broker orders or account balances.
 */
internal enum class PaperOutcome { WIN, LOSS, BREAK_EVEN }

internal data class PaperTradeRecord(
    val symbol: String,
    val direction: String,
    val setup: String,
    val outcome: PaperOutcome,
    val resultR: Double,
    val recordedAtEpochMillis: Long
)

internal data class PaperJournalSummary(
    val closedCount: Int,
    val wins: Int,
    val losses: Int,
    val breakEvens: Int,
    val winRatePercent: Double,
    val totalR: Double,
    val averageR: Double,
    val maxDrawdownR: Double
)

/** Validates a manually entered simulated journal record. */
internal fun validatePaperTradeRecord(record: PaperTradeRecord): Boolean {
    if (record.symbol.isBlank() || record.symbol.length > 32) return false
    if (record.direction != "Long" && record.direction != "Short") return false
    if (record.setup.isBlank() || record.setup.length > 500) return false
    if (!record.resultR.isFinite() || kotlin.math.abs(record.resultR) > 1000.0) return false
    if (record.recordedAtEpochMillis <= 0L) return false
    return when (record.outcome) {
        PaperOutcome.WIN -> record.resultR > 0.0
        PaperOutcome.LOSS -> record.resultR < 0.0
        PaperOutcome.BREAK_EVEN -> record.resultR == 0.0
    }
}

/**
 * Summarizes completed simulations in chronological order.
 * Drawdown is measured from the running cumulative R peak.
 */
internal fun summarizePaperJournal(records: List<PaperTradeRecord>): PaperJournalSummary {
    require(records.all(::validatePaperTradeRecord)) { "Journal contains an invalid record" }
    val ordered = records.sortedBy { it.recordedAtEpochMillis }
    val wins = ordered.count { it.outcome == PaperOutcome.WIN }
    val losses = ordered.count { it.outcome == PaperOutcome.LOSS }
    val breakEvens = ordered.count { it.outcome == PaperOutcome.BREAK_EVEN }
    val values = ordered.map { it.resultR }
    val total = values.sum()
    var equity = 0.0
    var peak = 0.0
    var drawdown = 0.0
    values.forEach { value ->
        equity += value
        peak = maxOf(peak, equity)
        drawdown = maxOf(drawdown, peak - equity)
    }
    val count = ordered.size
    return PaperJournalSummary(
        closedCount = count,
        wins = wins,
        losses = losses,
        breakEvens = breakEvens,
        winRatePercent = if (count == 0) 0.0 else wins.toDouble() / count * 100.0,
        totalR = total,
        averageR = if (count == 0) 0.0 else total / count,
        maxDrawdownR = drawdown
    )
}


/** Builds a portable CSV snapshot of validated simulated journal records. */
internal fun paperJournalCsv(records: List<PaperTradeRecord>): String {
    require(records.all(::validatePaperTradeRecord)) { "Journal contains an invalid record" }
    fun cell(value: String): String = "\"" + value.replace("\"", "\"\"") + "\""
    val header = "recorded_at_utc,symbol,direction,setup,outcome,result_r"
    val rows = records.sortedBy { it.recordedAtEpochMillis }.map { record ->
        val timestamp = java.time.Instant.ofEpochMilli(record.recordedAtEpochMillis).toString()
        listOf(
            cell(timestamp),
            cell(record.symbol),
            cell(record.direction),
            cell(record.setup),
            cell(record.outcome.name),
            String.format(java.util.Locale.US, "%.2f", record.resultR)
        ).joinToString(",")
    }
    return (listOf(header) + rows).joinToString("\n")
}
