package com.jeroai.assistant

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale
import kotlin.math.abs

internal data class Candle(val close: Double)
internal data class BacktestSummary(val trades: Int, val wins: Int, val losses: Int, val netPercent: Double, val maxDrawdown: Double)

internal fun parseCandles(context: Context, uri: Uri): List<Candle> {
    val rows = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { reader ->
        val limited = mutableListOf<String>()
        while (limited.size < 10001) {
            val line = reader.readLine() ?: break
            limited.add(line.take(4096))
        }
        limited
    } ?: return emptyList()
    if (rows.size < 4) return emptyList()
    val header = rows.first().split(",").map { it.trim().lowercase() }
    val closeIndex = header.indexOf("close")
    if (closeIndex < 0) return emptyList()
    return rows.drop(1).mapNotNull { line ->
        val columns = line.split(",")
        columns.getOrNull(closeIndex)?.trim()?.toDoubleOrNull()?.takeIf { it.isFinite() && it > 0 }?.let(::Candle)
    }.take(10000)
}

internal fun runSmaBacktest(candles: List<Candle>, fast: Int, slow: Int, feePercent: Double): BacktestSummary? {
    if (fast < 2 || slow <= fast || candles.size <= slow + 2 || !feePercent.isFinite() || feePercent !in 0.0..10.0) return null
    var position = false
    var entry = 0.0
    var equity = 1.0
    var peak = 1.0
    var maxDrawdown = 0.0
    var trades = 0
    var wins = 0
    var losses = 0

    for (i in slow until candles.size) {
        val fastNow = candles.subList(i - fast + 1, i + 1).map { it.close }.average()
        val slowNow = candles.subList(i - slow + 1, i + 1).map { it.close }.average()
        val fastPrev = candles.subList(i - fast, i).map { it.close }.average()
        val slowPrev = candles.subList(i - slow, i).map { it.close }.average()
        val crossedUp = fastPrev <= slowPrev && fastNow > slowNow
        val crossedDown = fastPrev >= slowPrev && fastNow < slowNow
        val price = candles[i].close

        if (!position && crossedUp) {
            position = true
            entry = price * (1 + feePercent / 100.0)
        } else if (position && crossedDown) {
            val exit = price * (1 - feePercent / 100.0)
            val tradeReturn = exit / entry
            equity *= tradeReturn
            trades++
            if (tradeReturn > 1.0) wins++ else losses++
            position = false
            peak = maxOf(peak, equity)
            maxDrawdown = maxOf(maxDrawdown, (peak - equity) / peak)
        }
    }
    return BacktestSummary(trades, wins, losses, (equity - 1.0) * 100.0, maxDrawdown * 100.0)
}

@Composable
fun BacktestLab(context: Context) {
    var selectedUri by remember { mutableStateOf<Uri?>(null) }
    var candles by remember { mutableStateOf<List<Candle>>(emptyList()) }
    var fastText by remember { mutableStateOf("10") }
    var slowText by remember { mutableStateOf("30") }
    var feeText by remember { mutableStateOf("0.05") }
    var message by remember { mutableStateOf("Import a historical OHLC CSV with a 'close' column. The file is processed locally and is not uploaded.") }
    var summary by remember { mutableStateOf<BacktestSummary?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching {
                val parsed = parseCandles(context, uri)
                if (parsed.size >= 35) {
                    selectedUri = uri
                    candles = parsed
                    summary = null
                    message = "Loaded ${parsed.size} closing-price rows. Adjust the example settings and run the simulation."
                } else {
                    message = "Could not read enough valid rows. Ensure the CSV has a header containing 'close' and at least 35 numeric close values."
                }
            }.onFailure { message = "The selected file could not be read. Try another CSV file." }
        }
    }

    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF122033)), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("HISTORICAL STRATEGY LAB", color = Color(0xFF9BAFC4), fontSize = 10.sp, fontWeight = FontWeight.Bold)
            Text("A simple moving-average crossover example. It is a teaching exercise, not a trading recommendation.", color = Color.White, fontSize = 12.sp)
            Button(onClick = { picker.launch(arrayOf("text/*", "text/csv", "application/vnd.ms-excel")) }, modifier = Modifier.fillMaxWidth()) {
                Text("IMPORT HISTORICAL CSV")
            }
            Text(message, color = Color(0xFF9BAFC4), fontSize = 11.sp)
            OutlinedTextField(fastText, { fastText = it; summary = null }, label = { Text("Fast moving average periods") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
            OutlinedTextField(slowText, { slowText = it; summary = null }, label = { Text("Slow moving average periods") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
            OutlinedTextField(feeText, { feeText = it; summary = null }, label = { Text("Assumed fee per side (%)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
            Button(
                onClick = {
                    val fast = fastText.toIntOrNull()
                    val slow = slowText.toIntOrNull()
                    val fee = feeText.toDoubleOrNull()
                    summary = if (fast != null && slow != null && fee != null) runSmaBacktest(candles, fast, slow, fee) else null
                    message = if (summary == null) "Check the periods, fee and imported dataset. Slow period must be larger than fast period." else "Simulation complete. Results exclude spreads, slippage, taxes and many real-world constraints."
                },
                enabled = selectedUri != null,
                modifier = Modifier.fillMaxWidth()
            ) { Text("RUN HISTORICAL SIMULATION") }

            summary?.let { result ->
                Text("SIMULATION RESULTS", color = Color(0xFF9BAFC4), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Trades: ${result.trades}", color = Color.White, fontSize = 12.sp)
                    Text("Wins: ${result.wins}", color = Color(0xFF48D7C1), fontSize = 12.sp)
                    Text("Losses: ${result.losses}", color = Color(0xFFFFB4AB), fontSize = 12.sp)
                }
                Text("Hypothetical net change: ${String.format(Locale.US, "%.2f", result.netPercent)}%", color = Color.White)
                Text("Observed closed-trade drawdown: ${String.format(Locale.US, "%.2f", result.maxDrawdown)}%", color = Color.White)
            }
            TextButton(onClick = { selectedUri = null; candles = emptyList(); summary = null; message = "Dataset cleared from this session." }, enabled = selectedUri != null) {
                Text("CLEAR DATASET")
            }
            Text("Historical results are not forecasts. This basic example assumes long-only crossover entries, closes at opposite crosses, and does not model intrabar fills or open positions at the end.", color = Color(0xFF9BAFC4), fontSize = 10.sp)
        }
    }
}
