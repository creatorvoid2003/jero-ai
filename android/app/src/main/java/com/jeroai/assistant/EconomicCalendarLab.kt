package com.jeroai.assistant

import android.content.Context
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
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val CalendarPanel = Color(0xFF122033)
private val CalendarMuted = Color(0xFF9BAFC4)
private val CalendarAccent = Color(0xFF48D7C1)

@Composable
fun EconomicCalendarLab(context: Context) {
    val prefs = remember(context) { context.getSharedPreferences("jero_economic_calendar", Context.MODE_PRIVATE) }
    var rawEvents by remember { mutableStateOf(prefs.getString("events", "[]") ?: "[]") }
    var currency by remember { mutableStateOf("USD") }
    var title by remember { mutableStateOf("") }
    var utcTime by remember { mutableStateOf("") }
    var impact by remember { mutableStateOf(CalendarImpact.MEDIUM) }
    var status by remember { mutableStateOf("No external calendar feed is connected. Add your own event notes below.") }
    var filter by remember { mutableStateOf("ALL") }

    val events = remember(rawEvents) {
        runCatching {
            val array = JSONArray(rawEvents)
            (0 until array.length()).mapNotNull { index ->
                val row = array.optJSONObject(index) ?: return@mapNotNull null
                EconomicCalendarEvent(
                    id = row.optString("id"),
                    timestampSeconds = row.optLong("timestamp"),
                    currency = row.optString("currency"),
                    title = row.optString("title"),
                    impact = runCatching { CalendarImpact.valueOf(row.optString("impact")) }.getOrNull() ?: return@mapNotNull null,
                    source = "User-entered (unverified)"
                )
            }.filter(::validateCalendarEvent)
        }.getOrDefault(emptyList())
    }
    val visibleEvents = events.filter { filter == "ALL" || it.impact.name == filter }.sortedBy { it.timestampSeconds }
    val deviceZone = remember { ZoneId.systemDefault() }
    val localTimeFormatter = remember(deviceZone) { DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm z").withZone(deviceZone) }
    val nowSeconds = Instant.now().epochSecond

    Card(colors = CardDefaults.cardColors(containerColor = CalendarPanel), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("ECONOMIC CALENDAR", color = CalendarMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            Text("Local event planner. Entries are manually supplied and are not verified economic releases or trading signals.", color = Color.White, fontSize = 12.sp)
            OutlinedTextField(currency, { if (it.length <= 3) currency = it.uppercase() }, label = { Text("Currency (3 letters)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
            OutlinedTextField(title, { if (it.length <= 100) title = it }, label = { Text("Event title") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
            OutlinedTextField(utcTime, { if (it.length <= 35) utcTime = it }, label = { Text("UTC time (e.g. 2027-01-15T13:30:00Z)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                CalendarImpact.entries.forEach { level ->
                    FilterChip(selected = impact == level, onClick = { impact = level }, label = { Text(level.name) })
                }
            }
            Button(
                enabled = currency.matches(Regex("[A-Z]{3}")) && title.isNotBlank() && utcTime.isNotBlank(),
                onClick = {
                    val parsed = runCatching { Instant.parse(utcTime.trim()).epochSecond }.getOrNull()
                    if (parsed == null || parsed < 0L) {
                        status = "Enter a valid UTC ISO-8601 time, for example 2027-01-15T13:30:00Z."
                    } else {
                        val newEvent = EconomicCalendarEvent(
                            id = java.util.UUID.randomUUID().toString(),
                            timestampSeconds = parsed,
                            currency = currency,
                            title = title.trim(),
                            impact = impact,
                            source = "User-entered (unverified)"
                        )
                        val next = JSONArray().apply {
                            events.forEach { item ->
                                put(JSONObject().put("id", item.id).put("timestamp", item.timestampSeconds)
                                    .put("currency", item.currency).put("title", item.title).put("impact", item.impact.name))
                            }
                            put(JSONObject().put("id", newEvent.id).put("timestamp", newEvent.timestampSeconds)
                                .put("currency", newEvent.currency).put("title", newEvent.title).put("impact", newEvent.impact.name))
                        }.toString()
                        rawEvents = next
                        prefs.edit().putString("events", next).apply()
                        title = ""
                        utcTime = ""
                        status = "Saved locally and labelled as unverified."
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text("SAVE LOCAL EVENT") }
            Text(status, color = CalendarMuted, fontSize = 11.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("ALL", "HIGH", "MEDIUM", "LOW").forEach { value ->
                    FilterChip(selected = filter == value, onClick = { filter = value }, label = { Text(value) })
                }
            }
            if (visibleEvents.isEmpty()) {
                Text("No events in this filter.", color = CalendarMuted, fontSize = 12.sp)
            } else {
                visibleEvents.forEach { item ->
                    Column(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
                        Text(item.currency + " • " + item.impact.name, color = CalendarAccent, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        Text(item.title, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        Text("UTC: " + Instant.ofEpochSecond(item.timestampSeconds).toString(), color = CalendarMuted, fontSize = 10.sp)
                        Text("Device local: " + localTimeFormatter.format(Instant.ofEpochSecond(item.timestampSeconds)), color = CalendarMuted, fontSize = 10.sp)
                        Text(if (item.timestampSeconds >= nowSeconds) "Upcoming (manual entry)" else "Past event (manual entry)", color = CalendarMuted, fontSize = 9.sp)
                        Text(item.source, color = CalendarMuted, fontSize = 9.sp)
                    }
                }
            }
            TextButton(onClick = {
                rawEvents = "[]"
                prefs.edit().remove("events").apply()
                status = "Local calendar entries cleared."
            }, enabled = events.isNotEmpty()) { Text("CLEAR LOCAL EVENTS") }
        }
    }
}
