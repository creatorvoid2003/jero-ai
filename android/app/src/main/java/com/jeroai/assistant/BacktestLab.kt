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
import androidx.compose.material3.FilterChip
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

/** Reads OHLC rows for descriptive indicator calculations; no file leaves the device. */
internal fun parseOhlcCandles(context: Context, uri: Uri): List<OhlcCandle> {
    val rows = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { reader ->
        val limited = mutableListOf<String>()
        while (limited.size < 10001) {
            val line = reader.readLine() ?: break
            limited.add(line.take(4096))
        }
        limited
    } ?: return emptyList()
    if (rows.size < 2) return emptyList()
    val header = rows.first().split(",").map { it.trim().lowercase() }
    val openIndex = header.indexOf("open")
    val highIndex = header.indexOf("high")
    val lowIndex = header.indexOf("low")
    val closeIndex = header.indexOf("close")
    if (listOf(openIndex, highIndex, lowIndex, closeIndex).any { it < 0 }) return emptyList()

    return rows.drop(1).mapNotNull { line ->
        val columns = line.split(",")
        val open = columns.getOrNull(openIndex)?.trim()?.toDoubleOrNull()
        val high = columns.getOrNull(highIndex)?.trim()?.toDoubleOrNull()
        val low = columns.getOrNull(lowIndex)?.trim()?.toDoubleOrNull()
        val close = columns.getOrNull(closeIndex)?.trim()?.toDoubleOrNull()
        if (open == null || high == null || low == null || close == null) return@mapNotNull null
        if (!open.isFinite() || !high.isFinite() || !low.isFinite() || !close.isFinite() ||
            low <= 0.0 || high < low || open !in low..high || close !in low..high) return@mapNotNull null
        OhlcCandle(open, high, low, close)
    }.take(10000)
}

internal data class BacktestSummary(
    val trades: Int,
    val wins: Int,
    val losses: Int,
    val netPercent: Double,
    val maxDrawdown: Double,
    val winRatePercent: Double,
    val averageTradePercent: Double,
    val profitFactor: Double?
)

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

private fun stablePositiveMean(values: List<Double>): Double {
    val scale = values.maxOrNull() ?: return Double.NaN
    if (!scale.isFinite() || scale <= 0.0) return Double.NaN
    val normalizedMean = (values.sumOf { it / scale } / values.size).coerceIn(0.0, 1.0)
    return scale * normalizedMean
}

private fun buildBacktestSummary(returns: List<Double>, maxDrawdown: Double, equity: Double): BacktestSummary? {
    if (!equity.isFinite() || equity <= 0.0 || !maxDrawdown.isFinite() || maxDrawdown !in 0.0..1.0 || returns.any { !it.isFinite() }) return null
    val wins = returns.count { it > 0.0 }
    val losses = returns.count { it <= 0.0 }
    val grossWins = returns.filter { it > 0.0 }.fold(0.0) { total, value -> total + value }
    val grossLosses = abs(returns.filter { it <= 0.0 }.fold(0.0) { total, value -> total + value })
    val netPercent = (equity - 1.0) * 100.0
    val drawdownPercent = maxDrawdown * 100.0
    val winRate = if (returns.isEmpty()) 0.0 else wins.toDouble() / returns.size * 100.0
    val average = if (returns.isEmpty()) 0.0 else returns.average()
    val factor = if (grossLosses > 0.0) grossWins / grossLosses else null
    if (!grossWins.isFinite() || !grossLosses.isFinite() || !netPercent.isFinite() || !drawdownPercent.isFinite() || !winRate.isFinite() || !average.isFinite() || (factor != null && !factor.isFinite())) return null
    return BacktestSummary(returns.size, wins, losses, netPercent, drawdownPercent, winRate, average, factor)
}

internal fun runSmaBacktest(candles: List<Candle>, fast: Int, slow: Int, feePercent: Double): BacktestSummary? {
    if (fast < 2 || slow <= fast || slow > 500 || candles.size <= slow + 2 ||
        !feePercent.isFinite() || feePercent !in 0.0..10.0 || candles.any { !it.close.isFinite() || it.close <= 0.0 }) return null
    var position = false
    var entry = 0.0
    var equity = 1.0
    var peak = 1.0
    var maxDrawdown = 0.0
    val returns = mutableListOf<Double>()

    for (i in slow until candles.size) {
        val fastNow = stablePositiveMean(candles.subList(i - fast + 1, i + 1).map { it.close })
        val slowNow = stablePositiveMean(candles.subList(i - slow + 1, i + 1).map { it.close })
        val fastPrev = stablePositiveMean(candles.subList(i - fast, i).map { it.close })
        val slowPrev = stablePositiveMean(candles.subList(i - slow, i).map { it.close })
        if (!fastNow.isFinite() || !slowNow.isFinite() || !fastPrev.isFinite() || !slowPrev.isFinite()) return null
        val crossedUp = fastPrev <= slowPrev && fastNow > slowNow
        val crossedDown = fastPrev >= slowPrev && fastNow < slowNow
        val price = candles[i].close

        if (!position && crossedUp) {
            position = true
            entry = price * (1 + feePercent / 100.0)
            if (!entry.isFinite() || entry <= 0.0) return null
        } else if (position && crossedDown) {
            val exit = price * (1 - feePercent / 100.0)
            val tradeReturn = exit / entry
            val tradePercent = (tradeReturn - 1.0) * 100.0
            val nextEquity = equity * tradeReturn
            if (!exit.isFinite() || exit <= 0.0 || !tradeReturn.isFinite() || tradeReturn <= 0.0 || !tradePercent.isFinite() || !nextEquity.isFinite() || nextEquity <= 0.0) return null
            equity = nextEquity
            returns.add(tradePercent)
            position = false
            peak = maxOf(peak, equity)
            maxDrawdown = maxOf(maxDrawdown, (peak - equity) / peak)
        }
    }
    return buildBacktestSummary(returns, maxDrawdown, equity)
}

internal fun runRsiBacktest(candles: List<Candle>, period: Int, feePercent: Double): BacktestSummary? {
    if (period < 2 || period > 500 || candles.size <= period + 2 ||
        !feePercent.isFinite() || feePercent !in 0.0..10.0 || candles.any { !it.close.isFinite() || it.close <= 0.0 }) return null
    val closes = candles.map { it.close }
    val rsi = relativeStrengthIndexSeries(closes, period)
    var position = false
    var entry = 0.0
    var equity = 1.0
    var peak = 1.0
    var maxDrawdown = 0.0
    val returns = mutableListOf<Double>()

    for (i in 1 until candles.size) {
        val previousRsi = rsi[i - 1] ?: continue
        val currentRsi = rsi[i] ?: continue
        val price = candles[i].close
        if (!position && previousRsi > 30.0 && currentRsi <= 30.0) {
            position = true
            entry = price * (1 + feePercent / 100.0)
            if (!entry.isFinite() || entry <= 0.0) return null
        } else if (position && previousRsi < 50.0 && currentRsi >= 50.0) {
            val exit = price * (1 - feePercent / 100.0)
            val tradeReturn = exit / entry
            val tradePercent = (tradeReturn - 1.0) * 100.0
            val nextEquity = equity * tradeReturn
            if (!exit.isFinite() || exit <= 0.0 || !tradeReturn.isFinite() || tradeReturn <= 0.0 || !tradePercent.isFinite() || !nextEquity.isFinite() || nextEquity <= 0.0) return null
            equity = nextEquity
            returns.add(tradePercent)
            position = false
            peak = maxOf(peak, equity)
            maxDrawdown = maxOf(maxDrawdown, (peak - equity) / peak)
        }
    }
    return buildBacktestSummary(returns, maxDrawdown, equity)
}

@Composable
fun BacktestLab(context: Context) {
    var selectedUri by remember { mutableStateOf<Uri?>(null) }
    var candles by remember { mutableStateOf<List<Candle>>(emptyList()) }
    var fastText by remember { mutableStateOf("10") }
    var slowText by remember { mutableStateOf("30") }
    var feeText by remember { mutableStateOf("0.05") }
    var strategy by remember { mutableStateOf("SMA crossover") }
    var rsiPeriodText by remember { mutableStateOf("14") }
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
            Text("Two simple historical examples. Results are educational simulations, not forecasts or trade recommendations.", color = Color.White, fontSize = 12.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("SMA crossover", "RSI example").forEach { option ->
                    FilterChip(selected = strategy == option, onClick = { strategy = option; summary = null }, label = { Text(option) })
                }
            }
            Button(onClick = { picker.launch(arrayOf("text/*", "text/csv", "application/vnd.ms-excel")) }, modifier = Modifier.fillMaxWidth()) {
                Text("IMPORT HISTORICAL CSV")
            }
            Text(message, color = Color(0xFF9BAFC4), fontSize = 11.sp)
            if (strategy == "SMA crossover") {
                OutlinedTextField(fastText, { fastText = it; summary = null }, label = { Text("Fast moving average periods") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(slowText, { slowText = it; summary = null }, label = { Text("Slow moving average periods") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
            } else {
                OutlinedTextField(rsiPeriodText, { rsiPeriodText = it; summary = null }, label = { Text("RSI period") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
            }
            OutlinedTextField(feeText, { feeText = it; summary = null }, label = { Text("Assumed fee per side (%)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
            Button(
                onClick = {
                    val fee = feeText.toDoubleOrNull()
                    summary = if (fee == null) null else if (strategy == "SMA crossover") {
                        val fast = fastText.toIntOrNull()
                        val slow = slowText.toIntOrNull()
                        if (fast != null && slow != null) runSmaBacktest(candles, fast, slow, fee) else null
                    } else {
                        val period = rsiPeriodText.toIntOrNull()
                        if (period != null) runRsiBacktest(candles, period, fee) else null
                    }
                    message = if (summary == null) "Check the strategy periods, fee and imported dataset." else "Simulation complete. Results exclude spreads, slippage, taxes, intrabar fills and open positions at the end."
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
                Text("Win rate: ${String.format(Locale.US, "%.1f", result.winRatePercent)}%", color = Color.White)
                Text("Average closed trade: ${String.format(Locale.US, "%.2f", result.averageTradePercent)}%", color = Color.White)
                Text("Profit factor: ${result.profitFactor?.let { String.format(Locale.US, "%.2f", it) } ?: "Not defined"}", color = Color.White)
                Text("Observed closed-trade drawdown: ${String.format(Locale.US, "%.2f", result.maxDrawdown)}%", color = Color.White)
            }
            TextButton(onClick = { selectedUri = null; candles = emptyList(); summary = null; message = "Dataset cleared from this session." }, enabled = selectedUri != null) {
                Text("CLEAR DATASET")
            }
            Text("Both examples are long-only. SMA enters on an upward crossover and exits on a downward crossover. RSI enters below 30 and exits above 50. The simulator assumes full-notional compounding, close-price fills and no open position at the end. Historical results are not forecasts.", color = Color(0xFF9BAFC4), fontSize = 10.sp)
        }
    }
}
