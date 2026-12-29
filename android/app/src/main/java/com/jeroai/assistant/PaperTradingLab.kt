package com.jeroai.assistant

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale
import kotlin.math.abs

@Composable
fun PaperTradingLab(context: Context) {
    val prefs = remember(context) { context.getSharedPreferences("jero_paper_lab", Context.MODE_PRIVATE) }
    var symbol by remember { mutableStateOf("EUR/USD") }
    var setup by remember { mutableStateOf("") }
    var entry by remember { mutableStateOf("1.1000") }
    var stop by remember { mutableStateOf("1.0950") }
    var target by remember { mutableStateOf("1.1100") }
    var outcome by remember { mutableStateOf("Win") }
    var actualRText by remember { mutableStateOf("1.50") }
    var direction by remember { mutableStateOf("Long") }
    var records by remember { mutableStateOf(prefs.getString("records", "") ?: "") }

    val e = entry.toDoubleOrNull()
    val s = stop.toDoubleOrNull()
    val t = target.toDoubleOrNull()
    val valid = e != null && s != null && t != null &&
        e.isFinite() && s.isFinite() && t.isFinite() && e > 0 && s > 0 && t > 0 &&
        if (direction == "Long") (s < e && t > e) else (s > e && t < e)
    val rMultiple = if (valid) abs(t!! - e!!) / abs(e!! - s!!) else null
    val lines = records.lines().filter { it.isNotBlank() }.take(100)
    // New entries carry timestamps; legacy entries get stable chronological fallback times.
    val journalRecords = lines.mapIndexedNotNull { index, line ->
        val parts = line.split("|", limit = 6)
        if (parts.size < 5) return@mapIndexedNotNull null
        val parsedOutcome = when (parts[0]) {
            "Win" -> PaperOutcome.WIN
            "Loss" -> PaperOutcome.LOSS
            "Break-even" -> PaperOutcome.BREAK_EVEN
            else -> return@mapIndexedNotNull null
        }
        val result = parts[4].removeSuffix("R").toDoubleOrNull() ?: return@mapIndexedNotNull null
        val timestamp = parts.getOrNull(5)?.toLongOrNull() ?: (lines.size - index).toLong() * 1000L
        PaperTradeRecord(parts[1], parts[2], parts[3], parsedOutcome, result, timestamp)
            .takeIf(::validatePaperTradeRecord)
    }
    val summary = summarizePaperJournal(journalRecords)
    val wins = summary.wins
    val losses = summary.losses
    val breakeven = summary.breakEvens
    val totalR = summary.totalR
    val expectancyR = summary.averageR
    val maxDrawdownR = summary.maxDrawdownR
    val closedCount = summary.closedCount
    val winRate = summary.winRatePercent
    val validRMultiple = rMultiple != null && rMultiple.isFinite() && rMultiple in 0.0..1000.0
    val actualR = actualRText.toDoubleOrNull()
    val validActualR = actualR != null && actualR.isFinite() && kotlin.math.abs(actualR) <= 1000.0 &&
        when (outcome) {
            "Win" -> actualR > 0.0
            "Loss" -> actualR < 0.0
            else -> actualR == 0.0
        }

    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF122033)), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("PAPER TRADING LAB", color = Color(0xFF9BAFC4), fontSize = 10.sp, fontWeight = FontWeight.Bold)
            Text("Record hypothetical setups and review consistency. No live orders or real-money balances.", color = Color.White, fontSize = 12.sp)
            OutlinedTextField(symbol, { symbol = it }, label = { Text("Instrument / symbol") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Long", "Short").forEach { side ->
                    FilterChip(selected = direction == side, onClick = { direction = side }, label = { Text(side) })
                }
            }
            OutlinedTextField(setup, { setup = it }, label = { Text("Setup and reason") }, modifier = Modifier.fillMaxWidth(), minLines = 2)
            OutlinedTextField(entry, { entry = it }, label = { Text("Example entry price") }, modifier = Modifier.fillMaxWidth(), singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
            OutlinedTextField(stop, { stop = it }, label = { Text("Example invalidation / stop level") }, modifier = Modifier.fillMaxWidth(), singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
            OutlinedTextField(target, { target = it }, label = { Text("Example target level") }, modifier = Modifier.fillMaxWidth(), singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("Win", "Loss", "Break-even").forEach { value ->
                    FilterChip(selected = outcome == value, onClick = {
                        outcome = value
                        actualRText = when (value) { "Win" -> "1.50"; "Loss" -> "-1.00"; else -> "0.00" }
                    }, label = { Text(value) })
                }
            }
            OutlinedTextField(actualRText, { actualRText = it }, label = { Text("Actual simulated result (R)") }, modifier = Modifier.fillMaxWidth(), singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
            if (!validActualR) {
                Text("Enter a finite result consistent with the selected outcome: positive for Win, negative for Loss, or zero for Break-even.", color = Color(0xFFFFB4AB), fontSize = 11.sp)
            }
            if (valid && validRMultiple && rMultiple != null) {
                Text("Example reward-to-risk: 1 : " + String.format(Locale.US, "%.2f", rMultiple), color = Color(0xFF48D7C1), fontWeight = FontWeight.SemiBold)
            } else {
                Text("Check positive finite prices, correct long/short stop and target placement, and a valid reward-to-risk calculation.", color = Color(0xFFFFB4AB), fontSize = 11.sp)
            }
            Button(
                onClick = {
                    if (valid && validRMultiple && validActualR && symbol.isNotBlank() && setup.isNotBlank() && actualR != null) {
                        val line = listOf(
                            outcome,
                            symbol.trim().replace("|", "/"),
                            direction,
                            setup.trim().replace("|", "/").replace("\n", " "),
                            String.format(Locale.US, "%.2fR", actualR),
                            System.currentTimeMillis().toString()
                        ).joinToString("|")
                        records = (listOf(line) + lines).take(100).joinToString("\n")
                        prefs.edit().putString("records", records).apply()
                        setup = ""
                    }
                },
                enabled = valid && validRMultiple && validActualR && symbol.isNotBlank() && setup.isNotBlank(),
                modifier = Modifier.fillMaxWidth()
            ) { Text("SAVE SIMULATED RESULT") }

            Text("REVIEW", color = Color(0xFF9BAFC4), fontSize = 10.sp, fontWeight = FontWeight.Bold)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Wins: $wins", color = Color(0xFF48D7C1), fontSize = 12.sp)
                Text("Losses: $losses", color = Color(0xFFFFB4AB), fontSize = 12.sp)
                Text("Break-even: $breakeven", color = Color.White, fontSize = 12.sp)
            }
            Text("Closed simulations: $closedCount • Win rate: ${String.format(Locale.US, "%.1f", winRate)}%", color = Color.White, fontSize = 12.sp)
            Text("Total result: ${String.format(Locale.US, "%.2f", totalR)}R • Average result: ${String.format(Locale.US, "%.2f", expectancyR)}R", color = Color(0xFF48D7C1), fontSize = 12.sp)
            Text("Observed drawdown: ${String.format(Locale.US, "%.2f", maxDrawdownR)}R • Saved examples: ${lines.size}", color = Color.White, fontSize = 12.sp)
            lines.take(10).forEach { line ->
                val parts = line.split("|")
                Text(parts.joinToString(" • "), color = Color(0xFFCBD5E1), fontSize = 11.sp)
            }
            TextButton(onClick = {
                val csv = paperJournalCsv(journalRecords)
                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/csv"
                    putExtra(Intent.EXTRA_SUBJECT, "JERO AI paper journal export")
                    putExtra(Intent.EXTRA_TEXT, csv)
                }
                context.startActivity(Intent.createChooser(shareIntent, "Share paper journal CSV"))
            }, enabled = journalRecords.isNotEmpty()) { Text("SHARE JOURNAL CSV") }
            TextButton(onClick = {
                records = ""
                prefs.edit().remove("records").apply()
            }, enabled = records.isNotBlank()) { Text("CLEAR PAPER RECORDS") }
            Text("This is a learning simulator, not a forecast. Hypothetical results do not predict future performance.", color = Color(0xFF9BAFC4), fontSize = 10.sp)
        }
    }
}
