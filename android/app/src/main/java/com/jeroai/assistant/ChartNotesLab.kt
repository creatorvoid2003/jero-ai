package com.jeroai.assistant

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.text.DateFormat
import java.util.Date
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

private data class ChartNote(
    val time: Long,
    val symbol: String,
    val timeframe: String,
    val trend: String,
    val structure: String,
    val levels: String,
    val invalidation: String,
    val observation: String
)

private fun encodeChartNotes(notes: List<ChartNote>): String {
    val array = JSONArray()
    notes.forEach { note ->
        array.put(JSONObject()
            .put("time", note.time)
            .put("symbol", note.symbol)
            .put("timeframe", note.timeframe)
            .put("trend", note.trend)
            .put("structure", note.structure)
            .put("levels", note.levels)
            .put("invalidation", note.invalidation)
            .put("observation", note.observation))
    }
    return array.toString()
}

private fun decodeChartNotes(raw: String): List<ChartNote> = runCatching {
    val array = JSONArray(raw)
    (0 until array.length()).mapNotNull { index ->
        val item = array.optJSONObject(index) ?: return@mapNotNull null
        ChartNote(
            item.optLong("time"),
            item.optString("symbol"),
            item.optString("timeframe"),
            item.optString("trend"),
            item.optString("structure"),
            item.optString("levels"),
            item.optString("invalidation"),
            item.optString("observation")
        )
    }.take(50)
}.getOrDefault(emptyList())

@Composable
fun ChartNotesLab(context: Context) {
    val prefs = remember(context) { context.getSharedPreferences("jero_chart_notes", Context.MODE_PRIVATE) }
    var symbol by remember { mutableStateOf("EUR/USD") }
    var timeframe by remember { mutableStateOf("1H") }
    var trend by remember { mutableStateOf("Range / unclear") }
    var structure by remember { mutableStateOf("") }
    var levels by remember { mutableStateOf("") }
    var invalidation by remember { mutableStateOf("") }
    var observation by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("Record what you observe before reviewing the outcome.") }
    var notes by remember { mutableStateOf(decodeChartNotes(prefs.getString("notes", "[]") ?: "[]")) }

    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF122033)), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("CHART OBSERVATION JOURNAL", color = Color(0xFF9BAFC4), fontSize = 10.sp, fontWeight = FontWeight.Bold)
            Text("A manual chart-review worksheet. It records your observations, not an AI signal or trade recommendation.", color = Color.White, fontSize = 12.sp)
            OutlinedTextField(symbol, { symbol = it.take(24) }, label = { Text("Instrument") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
            Text("Chart timeframe", color = Color(0xFF9BAFC4), fontSize = 11.sp)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("M1", "M5", "M15", "M30", "H1", "H4", "D1").chunked(4).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        row.forEach { interval ->
                            FilterChip(
                                selected = timeframe == interval,
                                onClick = { timeframe = interval },
                                label = { Text(interval) }
                            )
                        }
                    }
                }
            }
            Text("Observed direction", color = Color(0xFF9BAFC4), fontSize = 11.sp)
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf("Uptrend", "Downtrend", "Range / unclear").forEach { value ->
                    FilterChip(selected = trend == value, onClick = { trend = value }, label = { Text(value) })
                }
            }
            OutlinedTextField(structure, { structure = it.take(500) }, label = { Text("Market structure notes") }, modifier = Modifier.fillMaxWidth(), minLines = 2)
            OutlinedTextField(levels, { levels = it.take(500) }, label = { Text("Support / resistance observations") }, modifier = Modifier.fillMaxWidth(), minLines = 2)
            OutlinedTextField(invalidation, { invalidation = it.take(400) }, label = { Text("What would invalidate this idea?") }, modifier = Modifier.fillMaxWidth(), minLines = 2)
            OutlinedTextField(observation, { observation = it.take(1000) }, label = { Text("Full observation and learning notes") }, modifier = Modifier.fillMaxWidth(), minLines = 3)
            Button(
                onClick = {
                    if (symbol.isNotBlank() && timeframe.isNotBlank() && observation.isNotBlank()) {
                        val entry = ChartNote(System.currentTimeMillis(), symbol.trim(), timeframe.trim(), trend, structure.trim(), levels.trim(), invalidation.trim(), observation.trim())
                        notes = (listOf(entry) + notes).take(50)
                        prefs.edit().putString("notes", encodeChartNotes(notes)).apply()
                        structure = ""
                        levels = ""
                        invalidation = ""
                        observation = ""
                        status = "Observation saved privately on this phone."
                    } else status = "Add an instrument, timeframe and observation before saving."
                },
                enabled = symbol.isNotBlank() && timeframe.isNotBlank() && observation.isNotBlank(),
                modifier = Modifier.fillMaxWidth()
            ) { Text("SAVE CHART OBSERVATION") }
            Text(status, color = Color(0xFF9BAFC4), fontSize = 11.sp)
            Text("SAVED OBSERVATIONS (${notes.size}/50)", color = Color(0xFF9BAFC4), fontSize = 10.sp, fontWeight = FontWeight.Bold)
            notes.take(10).forEach { note ->
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("${note.symbol} • ${note.timeframe} • ${note.trend}", color = Color(0xFF48D7C1), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Text(DateFormat.getDateTimeInstance().format(Date(note.time)), color = Color(0xFF9BAFC4), fontSize = 10.sp)
                    if (note.structure.isNotBlank()) Text("Structure: ${note.structure}", color = Color.White, fontSize = 11.sp)
                    if (note.levels.isNotBlank()) Text("Levels: ${note.levels}", color = Color.White, fontSize = 11.sp)
                    if (note.invalidation.isNotBlank()) Text("Invalidation: ${note.invalidation}", color = Color.White, fontSize = 11.sp)
                    Text(note.observation, color = Color.White, fontSize = 12.sp)
                    TextButton(onClick = {
                        notes = notes.filterNot { it.time == note.time }
                        prefs.edit().putString("notes", encodeChartNotes(notes)).apply()
                        status = "Chart observation deleted."
                    }) { Text("DELETE THIS OBSERVATION") }
                }
                androidx.compose.material3.Divider(color = Color(0xFF9BAFC4).copy(alpha = 0.2f))
            }
            TextButton(onClick = {
                notes = emptyList()
                prefs.edit().remove("notes").apply()
                status = "All saved chart observations were cleared from this app."
            }, enabled = notes.isNotEmpty()) { Text("CLEAR CHART NOTES") }
        }
    }
}
