package com.jeroai.assistant

import android.content.Context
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale

@Composable
fun TimedBacktestLab(context: Context) {
    var candles by remember { mutableStateOf<List<TimedOhlcCandle>>(emptyList()) }
    var fast by remember { mutableStateOf("10") }
    var slow by remember { mutableStateOf("30") }
    var fee by remember { mutableStateOf("0.05") }
    var slippage by remember { mutableStateOf("0.02") }
    var result by remember { mutableStateOf<TimedBacktestResult?>(null) }
    var status by remember { mutableStateOf("Import a timestamped OHLC CSV. Accepted time columns: timestamp, time, date or datetime.") }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val parsed = runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { reader ->
                    val text = StringBuilder()
                    val buffer = CharArray(8192)
                    var total = 0
                    while (true) {
                        val count = reader.read(buffer)
                        if (count < 0) break
                        total += count
                        if (total > 2 * 1024 * 1024) throw IllegalArgumentException("CSV exceeds 2 MB.")
                        text.append(buffer, 0, count)
                    }
                    parseTimedOhlcCsv(text.toString())
                } ?: emptyList()
            }
            parsed.onSuccess { data ->
                if (data.size >= 35) {
                    candles = data
                    result = null
                    status = "Loaded " + data.size + " ordered OHLC candles. Data remains on this device."
                } else {
                    candles = emptyList()
                    result = null
                    status = "Import failed: provide at least 35 valid, chronologically ordered OHLC rows."
                }
            }.onFailure {
                candles = emptyList()
                result = null
                status = it.message ?: "Could not read this CSV."
            }
        }
    }

    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF122033)), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("TIMESTAMPED OHLC BACKTEST", color = Color(0xFF9BAFC4), fontSize = 10.sp, fontWeight = FontWeight.Bold)
            Text("Signals use completed candle closes and are filled at the next candle open. This reduces same-candle look-ahead bias.", color = Color.White, fontSize = 12.sp)
            Button(onClick = { picker.launch(arrayOf("text/*", "text/csv", "application/vnd.ms-excel")) }, modifier = Modifier.fillMaxWidth()) {
                Text("IMPORT TIMESTAMPED OHLC CSV")
            }
            Text(status, color = Color(0xFF9BAFC4), fontSize = 11.sp)
            if (candles.isNotEmpty()) {
                Text("Dataset: " + candles.size + " candles", color = Color(0xFF48D7C1), fontSize = 12.sp)
                OutlinedTextField(fast, { fast = it; result = null }, label = { Text("Fast SMA period") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(slow, { slow = it; result = null }, label = { Text("Slow SMA period") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(fee, { fee = it; result = null }, label = { Text("Fee per side (%)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(slippage, { slippage = it; result = null }, label = { Text("Slippage per side (%)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                Button(onClick = {
                    val f = fast.toIntOrNull()
                    val s = slow.toIntOrNull()
                    val fees = fee.toDoubleOrNull()
                    val slip = slippage.toDoubleOrNull()
                    result = if (f != null && s != null && fees != null && slip != null) {
                        runTimedSmaBacktest(candles, f, s, fees, slip)
                    } else null
                    status = if (result == null) "Invalid parameters or dataset. Check periods and non-negative costs." else
                        "Simulation complete. Any open position is excluded from closed-trade performance."
                }, modifier = Modifier.fillMaxWidth()) { Text("RUN OHLC SIMULATION") }
                result?.let { r ->
                    Text("SIMULATION RESULTS", color = Color(0xFF9BAFC4), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Closed: " + r.closedTrades, color = Color.White, fontSize = 11.sp)
                        Text("Wins: " + r.wins, color = Color(0xFF48D7C1), fontSize = 11.sp)
                        Text("Losses: " + r.losses, color = Color(0xFFFFB4AB), fontSize = 11.sp)
                    }
                    Text("Hypothetical net change: " + String.format(Locale.US, "%.2f", r.netPercent) + "%", color = Color.White)
                    Text("Win rate: " + String.format(Locale.US, "%.1f", r.winRatePercent) + "%", color = Color.White)
                    Text("Average closed trade: " + String.format(Locale.US, "%.2f", r.averageTradePercent) + "%", color = Color.White)
                    Text("Profit factor: " + (r.profitFactor?.let { String.format(Locale.US, "%.2f", it) } ?: "Not defined"), color = Color.White)
                    Text("Closed-trade drawdown: " + String.format(Locale.US, "%.2f", r.maxDrawdownPercent) + "%", color = Color.White)
                    Text(if (r.openPositionAtEnd) "Open position at dataset end: excluded, not force-closed." else "No open position at dataset end.", color = Color(0xFF9BAFC4), fontSize = 11.sp)
                }
                Text("Costs are applied to both sides. This version models a long-only SMA crossover using next-open fills. It does not model spread variability, partial fills, financing, taxes or market gaps beyond the observed next open. Historical simulations are not forecasts.", color = Color(0xFF9BAFC4), fontSize = 10.sp)
                FilterChip(selected = false, onClick = { candles = emptyList(); result = null; status = "Dataset cleared from this session." }, label = { Text("CLEAR DATASET") })
            }
        }
    }
}
