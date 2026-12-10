package com.jeroai.assistant

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun IndicatorLab(context: Context) {
    var closes by remember { mutableStateOf<List<Double>>(emptyList()) }
    var status by remember { mutableStateOf("Import a historical CSV with a 'close' column. Calculations run locally; no file is uploaded.") }
    val scope = rememberCoroutineScope()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val result = withContext(Dispatchers.IO) {
                    runCatching { parseCandles(context, uri).map { it.close } }
                }
                result.onSuccess { values ->
                    if (values.size >= 15) {
                        closes = values
                        status = "Loaded ${values.size} historical closing prices from your selected file."
                    } else status = "Not enough valid close prices. Import at least 15 numeric rows."
                }.onFailure { status = "Could not read this CSV. Check the close column and file format." }
            }
        }
    }
    val sma20 = simpleMovingAverage(closes, 20)
    val sma50 = simpleMovingAverage(closes, 50)
    val rsi14 = relativeStrengthIndex(closes, 14)

    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF122033)), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("INDICATOR WORKSPACE", color = Color(0xFF9BAFC4), fontSize = 10.sp, fontWeight = FontWeight.Bold)
            Text("Calculate simple moving averages and RSI from a historical CSV. These are descriptive indicators, not forecasts or trade signals.", color = Color.White, fontSize = 12.sp)
            Button(onClick = { picker.launch(arrayOf("text/*", "text/csv", "application/vnd.ms-excel")) }, modifier = Modifier.fillMaxWidth()) {
                Text("IMPORT HISTORICAL CLOSE DATA")
            }
            Text(status, color = Color(0xFF9BAFC4), fontSize = 11.sp)
            if (closes.isNotEmpty()) {
                Text("ROWS LOADED: ${closes.size}", color = Color(0xFF9BAFC4), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                IndicatorRow("Latest close", closes.last().toString())
                IndicatorRow("SMA 20", sma20?.toString() ?: "Need 20 rows")
                IndicatorRow("SMA 50", sma50?.toString() ?: "Need 50 rows")
                IndicatorRow("RSI 14", rsi14?.let { String.format(java.util.Locale.US, "%.2f", it) } ?: "Need 15 rows")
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
                Button(onClick = { closes = emptyList(); status = "Historical data cleared from this session." }, modifier = Modifier.fillMaxWidth()) {
                    Text("CLEAR IMPORTED DATA")
                }
            }
            Text("This workspace uses only the close values you import. It has no live feed, does not know the chart timeframe, and does not include volume or spread.", color = Color(0xFF9BAFC4), fontSize = 10.sp)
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
