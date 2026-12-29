package com.jeroai.assistant

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.Slider
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private fun DrawScope.drawIndicatorSeries(values: List<Double?>, minimum: Double, maximum: Double, color: Color) {
    if (values.size < 2 || maximum <= minimum) return
    val path = Path()
    var started = false
    values.forEachIndexed { index, value ->
        if (value == null || !value.isFinite()) {
            started = false
        } else {
            val x = index.toFloat() / (values.size - 1).coerceAtLeast(1) * size.width
            val normalized = ((value - minimum) / (maximum - minimum)).coerceIn(0.0, 1.0)
            val y = size.height - normalized.toFloat() * size.height
            if (!started) path.moveTo(x, y) else path.lineTo(x, y)
            started = true
        }
    }
    drawPath(path, color, style = Stroke(width = 2.dp.toPx()))
}

private fun DrawScope.drawCandlestickSeries(bars: List<TimedOhlcCandle>, minimum: Double, maximum: Double) {
    if (bars.isEmpty() || maximum <= minimum) return
    val range = maximum - minimum
    val slot = size.width / bars.size
    val bodyWidth = (slot * 0.62f).coerceAtLeast(1.5f)
    bars.forEachIndexed { index, candle ->
        val x = slot * (index + 0.5f)
        fun y(price: Double): Float = size.height - ((price - minimum) / range).toFloat().coerceIn(0f, 1f) * size.height
        val highY = y(candle.high)
        val lowY = y(candle.low)
        val openY = y(candle.open)
        val closeY = y(candle.close)
        val rising = candle.close >= candle.open
        val candleColor = if (rising) Color(0xFF48D7C1) else Color(0xFFFF8A80)
        drawLine(candleColor, androidx.compose.ui.geometry.Offset(x, highY), androidx.compose.ui.geometry.Offset(x, lowY), strokeWidth = 1.dp.toPx())
        val top = minOf(openY, closeY)
        val bodyHeight = (kotlin.math.abs(closeY - openY)).coerceAtLeast(1.dp.toPx())
        drawRect(candleColor, topLeft = androidx.compose.ui.geometry.Offset(x - bodyWidth / 2f, top), size = androidx.compose.ui.geometry.Size(bodyWidth, bodyHeight))
    }
}

@Composable
fun IndicatorLab(context: Context) {
    var candles by remember { mutableStateOf<List<OhlcCandle>>(emptyList()) }
    var closes by remember { mutableStateOf<List<Double>>(emptyList()) }
    var timedCandles by remember { mutableStateOf<List<TimedOhlcCandle>>(emptyList()) }
    var selectedTimeframe by remember { mutableStateOf(ChartTimeframe.H1) }
    var selectedBarIndex by remember { mutableIntStateOf(-1) }
    var chartStartIndex by remember { mutableIntStateOf(0) }
    var chartVisibleCount by remember { mutableIntStateOf(40) }
    var status by remember { mutableStateOf("Import a historical CSV with a 'close' column. Calculations run locally; no file is uploaded.") }
    val scope = rememberCoroutineScope()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val result = withContext(Dispatchers.IO) {
                    runCatching { parseOhlcCandles(context, uri) }
                }
                result.onSuccess { rows ->
                    if (rows.size >= 15) {
                        candles = rows
                        closes = rows.map { it.close }
                        status = "Loaded ${rows.size} historical OHLC candles from your selected file."
                    } else status = "Not enough valid close prices. Import at least 15 numeric rows."
                }.onFailure { status = "Could not read this CSV. Check the close column and file format." }
            }
        }
    }
    val timedPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val result = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                            ?.let(::parseTimedOhlcCsv) ?: emptyList()
                    }
                }
                result.onSuccess { rows ->
                    if (rows.size >= 2) {
                        timedCandles = rows
                        selectedTimeframe = ChartTimeframe.H1
                        chartStartIndex = (aggregateCandles(rows, ChartTimeframe.H1).size - chartVisibleCount).coerceAtLeast(0)
                        selectedBarIndex = -1
                        status = "Loaded ${rows.size} timestamped OHLC candles. Choose a timeframe to aggregate locally."
                    } else {
                        timedCandles = emptyList()
                        status = "Timestamped CSV needs timestamp, open, high, low and close columns with ordered valid rows."
                    }
                }.onFailure { status = "Could not read timestamped OHLC CSV." }
            }
        }
    }
    val aggregatedBars = aggregateCandles(timedCandles, selectedTimeframe)
    val sma20 = simpleMovingAverage(closes, 20)
    val sma50 = simpleMovingAverage(closes, 50)
    val rsi14 = relativeStrengthIndex(closes, 14)
    val ema50 = exponentialMovingAverage(closes, 50).lastOrNull()
    val ema200 = exponentialMovingAverage(closes, 200).lastOrNull()
    val macdValues = macd(closes)
    val macdLine = macdValues.macd.lastOrNull()
    val macdSignal = macdValues.signal.lastOrNull()
    val macdHistogram = macdValues.histogram.lastOrNull()
    val atr14 = averageTrueRange(candles, 14).lastOrNull()
    val swingHigh = swingHighIndices(candles.map { it.high }).lastOrNull()?.let { candles[it].high }
    val swingLow = swingLowIndices(candles.map { it.low }).lastOrNull()?.let { candles[it].low }
    val chartWindow = closes.takeLast(100)
    val chartOffset = closes.size - chartWindow.size
    val sma20Series = chartWindow.indices.map { simpleMovingAverage(closes.take(chartOffset + it + 1), 20) }
    val sma50Series = chartWindow.indices.map { simpleMovingAverage(closes.take(chartOffset + it + 1), 50) }
    val rsiSeries = chartWindow.indices.map { relativeStrengthIndex(closes.take(chartOffset + it + 1), 14) }

    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF122033)), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("INDICATOR WORKSPACE", color = Color(0xFF9BAFC4), fontSize = 10.sp, fontWeight = FontWeight.Bold)
            Text("Calculate EMA, SMA, RSI, MACD, ATR and confirmed swing points from imported historical OHLC data. These are descriptive learning tools, not forecasts or trade signals.", color = Color.White, fontSize = 12.sp)
            Button(onClick = { picker.launch(arrayOf("text/*", "text/csv", "application/vnd.ms-excel")) }, modifier = Modifier.fillMaxWidth()) {
                Text("IMPORT HISTORICAL CLOSE DATA")
            }
            Button(onClick = { timedPicker.launch(arrayOf("text/*", "text/csv", "application/vnd.ms-excel")) }, modifier = Modifier.fillMaxWidth()) {
                Text("IMPORT TIMESTAMPED OHLC FOR TIMEFRAMES")
            }
            if (timedCandles.isNotEmpty()) {
                Text("AGGREGATED CHART TIMEFRAME", color = Color(0xFF9BAFC4), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                ChartTimeframe.entries.chunked(4).forEach { row ->
                    androidx.compose.foundation.layout.Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        row.forEach { interval ->
                            FilterChip(selected = selectedTimeframe == interval, onClick = { selectedTimeframe = interval; selectedBarIndex = -1; chartStartIndex = (aggregateCandles(timedCandles, interval).size - chartVisibleCount).coerceAtLeast(0) }, label = { Text(interval.name) })
                        }
                    }
                }
                Text("${timedCandles.size} source candles → ${aggregatedBars.size} ${selectedTimeframe.name} bars", color = Color(0xFF48D7C1), fontSize = 12.sp)
                if (aggregatedBars.isNotEmpty()) {
                    Text("VISIBLE CANDLES", color = Color(0xFF9BAFC4), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    androidx.compose.foundation.layout.Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(20, 40, 60, 80).forEach { count ->
                            FilterChip(selected = chartVisibleCount == count, onClick = { chartVisibleCount = count; chartStartIndex = (aggregatedBars.size - count).coerceAtLeast(0); selectedBarIndex = -1 }, label = { Text("$count") })
                        }
                    }
                    val maxChartStart = (aggregatedBars.size - chartVisibleCount).coerceAtLeast(0)
                    val effectiveChartStartIndex = chartStartIndex.coerceIn(0, maxChartStart)
                    val visibleBars = aggregatedBars.drop(effectiveChartStartIndex).take(chartVisibleCount)
                    val chartMinimum = visibleBars.minOf { it.low }
                    val chartMaximum = visibleBars.maxOf { it.high }
                    Text("OHLC CANDLE CHART — BARS ${effectiveChartStartIndex + 1}–${effectiveChartStartIndex + visibleBars.size} OF ${aggregatedBars.size}", color = Color(0xFF9BAFC4), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    if (maxChartStart > 0) {
                        Text("HISTORICAL WINDOW", color = Color(0xFF9BAFC4), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        Slider(value = effectiveChartStartIndex.toFloat(), onValueChange = { chartStartIndex = it.toInt(); selectedBarIndex = -1 }, valueRange = 0f..maxChartStart.toFloat(), steps = (maxChartStart - 1).coerceAtLeast(0).coerceAtMost(98))
                        Text("Slide to browse earlier or later candles. Chart rendering is limited to 80 bars at a time; choose fewer bars for a closer view.", color = Color(0xFF9BAFC4), fontSize = 10.sp)
                    }
                    Canvas(
                        Modifier.fillMaxWidth().height(190.dp).pointerInput(visibleBars.size) {
                            detectTapGestures { tap ->
                                val slotWidth = size.width.toFloat() / visibleBars.size.coerceAtLeast(1)
                                selectedBarIndex = (tap.x / slotWidth).toInt().coerceIn(0, visibleBars.lastIndex)
                            }
                        }
                    ) {
                        for (line in 1..3) {
                            val y = size.height * line / 4f
                            drawLine(Color(0xFF334155), androidx.compose.ui.geometry.Offset(0f, y), androidx.compose.ui.geometry.Offset(size.width, y), strokeWidth = 1.dp.toPx())
                        }
                        val paddedRange = (chartMaximum - chartMinimum).takeIf { it > 0.0 } ?: 1.0
                        val padding = paddedRange * 0.04
                        drawCandlestickSeries(visibleBars, chartMinimum - padding, chartMaximum + padding)
                        if (selectedBarIndex in visibleBars.indices) {
                            val slot = size.width / visibleBars.size
                            val x = slot * (selectedBarIndex + 0.5f)
                            drawLine(Color.White.copy(alpha = 0.7f), androidx.compose.ui.geometry.Offset(x, 0f), androidx.compose.ui.geometry.Offset(x, size.height), strokeWidth = 1.dp.toPx())
                        }
                    }
                    androidx.compose.foundation.layout.Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("High ${String.format(java.util.Locale.US, "%.5f", chartMaximum)}", color = Color(0xFF9BAFC4), fontSize = 10.sp)
                        Text("Low ${String.format(java.util.Locale.US, "%.5f", chartMinimum)}", color = Color(0xFF9BAFC4), fontSize = 10.sp)
                    }
                    androidx.compose.foundation.layout.Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        val timeFormatter = java.time.format.DateTimeFormatter.ofPattern("MM-dd HH:mm")
                            .withZone(java.time.ZoneOffset.UTC)
                        Text(timeFormatter.format(java.time.Instant.ofEpochSecond(visibleBars.first().timestampSeconds)) + " UTC", color = Color(0xFF9BAFC4), fontSize = 9.sp)
                        Text(timeFormatter.format(java.time.Instant.ofEpochSecond(visibleBars.last().timestampSeconds)) + " UTC", color = Color(0xFF9BAFC4), fontSize = 9.sp)
                    }
                    if (selectedBarIndex in visibleBars.indices) {
                        val selected = visibleBars[selectedBarIndex]
                        Text("SELECTED CANDLE • ${java.time.Instant.ofEpochSecond(selected.timestampSeconds)}", color = Color(0xFF48D7C1), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        Text("Open ${selected.open}  High ${selected.high}  Low ${selected.low}  Close ${selected.close}" + (selected.volume?.let { "  Volume $it" } ?: ""), color = Color.White, fontSize = 11.sp)
                    } else {
                        Text("Tap a candle to inspect its timestamp and OHLC values.", color = Color(0xFF9BAFC4), fontSize = 10.sp)
                    }
                    Text("Teal: close ≥ open • Coral: close < open", color = Color(0xFF9BAFC4), fontSize = 10.sp)
                }
                aggregatedBars.takeLast(8).forEach { bar ->
                    Text("${java.time.Instant.ofEpochSecond(bar.timestampSeconds)}  O ${bar.open}  H ${bar.high}  L ${bar.low}  C ${bar.close}", color = Color.White, fontSize = 10.sp)
                }
            }
            Text(status, color = Color(0xFF9BAFC4), fontSize = 11.sp)
            if (closes.isNotEmpty()) {
                Text("ROWS LOADED: ${closes.size}", color = Color(0xFF9BAFC4), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                IndicatorRow("Latest close", closes.last().toString())
                IndicatorRow("SMA 20", sma20?.toString() ?: "Need 20 rows")
                IndicatorRow("SMA 50", sma50?.toString() ?: "Need 50 rows")
                IndicatorRow("EMA 50", ema50?.toString() ?: "Need 50 rows")
                IndicatorRow("EMA 200", ema200?.toString() ?: "Need 200 rows")
                IndicatorRow("RSI 14", rsi14?.let { String.format(java.util.Locale.US, "%.2f", it) } ?: "Need 15 rows")
                IndicatorRow("MACD 12/26/9", macdLine?.let { String.format(java.util.Locale.US, "%.6f", it) } ?: "Need 26 rows")
                IndicatorRow("MACD signal", macdSignal?.let { String.format(java.util.Locale.US, "%.6f", it) } ?: "Need 34 rows")
                IndicatorRow("MACD histogram", macdHistogram?.let { String.format(java.util.Locale.US, "%.6f", it) } ?: "Need 34 rows")
                IndicatorRow("ATR 14", atr14?.let { String.format(java.util.Locale.US, "%.6f", it) } ?: "Need 14 candles")
                IndicatorRow("Latest confirmed swing high", swingHigh?.toString() ?: "Not enough candles")
                IndicatorRow("Latest confirmed swing low", swingLow?.toString() ?: "Not enough candles")
                val priceValues = chartWindow + sma20Series.filterNotNull() + sma50Series.filterNotNull()
                val priceMin = priceValues.minOrNull() ?: 0.0
                val priceMax = priceValues.maxOrNull() ?: 1.0
                Text("PRICE + MOVING AVERAGES (LAST 100 ROWS)", color = Color(0xFF9BAFC4), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                Canvas(Modifier.fillMaxWidth().height(170.dp)) {
                    val range = (priceMax - priceMin).takeIf { it > 0 } ?: 1.0
                    for (line in 1..3) {
                        val y = size.height * line / 4f
                        drawLine(Color(0xFF334155), androidx.compose.ui.geometry.Offset(0f, y), androidx.compose.ui.geometry.Offset(size.width, y), strokeWidth = 1.dp.toPx())
                    }
                    drawIndicatorSeries(chartWindow.map { it }, priceMin, priceMin + range, Color(0xFF48D7C1))
                    drawIndicatorSeries(sma20Series, priceMin, priceMin + range, Color(0xFF82B1FF))
                    drawIndicatorSeries(sma50Series, priceMin, priceMin + range, Color(0xFFFFC28B))
                }
                Text("Close", color = Color(0xFF48D7C1), fontSize = 10.sp)
                Text("SMA 20", color = Color(0xFF82B1FF), fontSize = 10.sp)
                Text("SMA 50", color = Color(0xFFFFC28B), fontSize = 10.sp)
                Text("RSI 14 (0–100)", color = Color(0xFF9BAFC4), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                Canvas(Modifier.fillMaxWidth().height(100.dp)) {
                    val y30 = size.height * 0.7f
                    val y70 = size.height * 0.3f
                    drawLine(Color(0xFF475569), androidx.compose.ui.geometry.Offset(0f, y30), androidx.compose.ui.geometry.Offset(size.width, y30), strokeWidth = 1.dp.toPx())
                    drawLine(Color(0xFF475569), androidx.compose.ui.geometry.Offset(0f, y70), androidx.compose.ui.geometry.Offset(size.width, y70), strokeWidth = 1.dp.toPx())
                    drawIndicatorSeries(rsiSeries, 0.0, 100.0, Color(0xFFB39DDB))
                }
                val relationship = when {
                    sma20 == null || sma50 == null -> "Not enough data to compare SMA 20 and SMA 50."
                    sma20 > sma50 -> "SMA 20 is above SMA 50 in this imported sample."
                    sma20 < sma50 -> "SMA 20 is below SMA 50 in this imported sample."
                    else -> "SMA 20 and SMA 50 are equal in this imported sample."
                }
                Text(relationship, color = Color.White, fontSize = 12.sp)
                rsi14?.let {
                    val description = when {
                        it >= 70 -> "RSI is in a traditionally high range. This does not predict a reversal."
                        it <= 30 -> "RSI is in a traditionally low range. This does not predict a reversal."
                        else -> "RSI is between the traditional 30 and 70 reference levels."
                    }
                    Text(description, color = Color(0xFF9BAFC4), fontSize = 11.sp)
                }
                Button(onClick = { closes = emptyList(); candles = emptyList(); timedCandles = emptyList(); selectedBarIndex = -1; chartStartIndex = 0; status = "Historical data cleared from this session." }, modifier = Modifier.fillMaxWidth()) {
                    Text("CLEAR IMPORTED DATA")
                }
            }
            Text("This workspace uses only the OHLC candles you import. It has no live feed or timeframe metadata and does not include volume or spread. Swing points appear only after the required candles to their right have closed.", color = Color(0xFF9BAFC4), fontSize = 10.sp)
        }
    }
}

@Composable
private fun IndicatorRow(label: String, value: String) {
    androidx.compose.foundation.layout.Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, color = Color(0xFF9BAFC4), fontSize = 12.sp)
        Text(value, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    }
}
