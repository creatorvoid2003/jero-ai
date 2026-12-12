package com.jeroai.assistant

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

import android.content.Context
import android.net.Uri
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.time.Instant

private data class VerifiedQuote(val symbol: String, val price: Double)
private data class QuoteSnapshot(val provider: String, val timestamp: Instant, val quotes: List<VerifiedQuote>) {
    val isStale: Boolean get() = kotlin.math.abs(System.currentTimeMillis() - timestamp.toEpochMilli()) > 120_000L
}

private object JeroMarketData {
    fun fetch(endpoint: String): QuoteSnapshot {
        require(endpoint.startsWith("https://", true)) { "Use a secure HTTPS market-data endpoint." }
        val uri = Uri.parse(endpoint).buildUpon()
            .appendQueryParameter("symbols", "EUR/USD,GBP/USD,USD/JPY,XAU/USD,BTC/USD")
            .build()
        val connection = (URL(uri.toString()).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            instanceFollowRedirects = false
            useCaches = false
            connectTimeout = 10000
            readTimeout = 12000
            setRequestProperty("Accept", "application/json")
        }
        try {
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val body = stream?.use { input ->
                val output = java.io.ByteArrayOutputStream()
                val buffer = ByteArray(2048)
                var total = 0
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    total += count
                    if (total > 64 * 1024) throw IllegalStateException("Market-data response exceeded the 64 KB safety limit.")
                    output.write(buffer, 0, count)
                }
                output.toString("UTF-8")
            }.orEmpty()
            if (code !in 200..299) throw IllegalStateException("Market-data backend returned HTTP $code.")
            val json = JSONObject(body)
            val provider = json.optString("provider").trim()
            val time = Instant.parse(json.optString("timestamp"))
            val rows = json.optJSONArray("quotes") ?: throw IllegalStateException("Response is missing quotes.")
            val quotes = (0 until rows.length()).mapNotNull { index ->
                val row = rows.optJSONObject(index) ?: return@mapNotNull null
                val symbol = row.optString("symbol").trim()
                val price = row.optDouble("price", Double.NaN)
                if (symbol.isNotBlank() && price.isFinite() && price > 0) VerifiedQuote(symbol, price) else null
            }
            if (provider.isBlank()) throw IllegalStateException("Response is missing the provider name.")
            if (quotes.isEmpty()) throw IllegalStateException("No valid quotes were returned.")
            return QuoteSnapshot(provider, time, quotes)
        } finally {
            connection.disconnect()
        }
    }
}

@androidx.compose.runtime.Composable
fun MarketDataLab(context: Context) {
    val prefs = androidx.compose.runtime.remember(context) { context.getSharedPreferences("jero_online_services", Context.MODE_PRIVATE) }
    var endpoint by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(prefs.getString("market_endpoint", "") ?: "") }
    var savedEndpoint by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(prefs.getString("market_endpoint", "") ?: "") }
    var snapshot by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<QuoteSnapshot?>(null) }
    var status by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf("No verified provider connected. Quotes remain blank until your endpoint returns a provider and timestamp.") }
    var busy by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()

    androidx.compose.material3.Card(
        colors = androidx.compose.material3.CardDefaults.cardColors(containerColor = androidx.compose.ui.graphics.Color(0xFF122033)),
        modifier = androidx.compose.ui.Modifier.fillMaxWidth()
    ) {
        androidx.compose.foundation.layout.Column(
            androidx.compose.ui.Modifier.padding(16.dp),
            verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(10.dp)
        ) {
            androidx.compose.material3.Text("VERIFIED MARKET DATA", color = androidx.compose.ui.graphics.Color(0xFF9BAFC4), fontSize = 10.sp, fontWeight = FontWeight.Bold)
            androidx.compose.material3.Text("Connect a market-data backend you control. Every displayed quote must include its provider and timestamp.", color = androidx.compose.ui.graphics.Color.White, fontSize = 12.sp)
            androidx.compose.material3.OutlinedTextField(
                value = endpoint,
                onValueChange = { if (it.length <= 500) endpoint = it },
                label = { androidx.compose.material3.Text("HTTPS quotes endpoint") },
                placeholder = { androidx.compose.material3.Text("https://your-domain.example/quotes") },
                modifier = androidx.compose.ui.Modifier.fillMaxWidth(),
                singleLine = true
            )
            androidx.compose.material3.Button(
                onClick = {
                    if (endpoint.trim().startsWith("https://", true)) {
                        savedEndpoint = endpoint.trim()
                        prefs.edit().putString("market_endpoint", savedEndpoint).apply()
                        status = "Endpoint saved. Refresh to request timestamped quotes."
                    } else status = "A secure HTTPS endpoint is required."
                },
                modifier = androidx.compose.ui.Modifier.fillMaxWidth()
            ) { androidx.compose.material3.Text("SAVE DATA ENDPOINT") }
            androidx.compose.material3.Button(
                enabled = !busy && savedEndpoint.isNotBlank(),
                onClick = {
                    busy = true
                    status = "Requesting quotes…"
                    scope.launch {
                        val result = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                            runCatching { JeroMarketData.fetch(savedEndpoint) }
                        }
                        result.onSuccess {
                            snapshot = it
                            status = if (it.isStale) "Data is stale or the device clock differs. Do not use these quotes as current." else "Received timestamped quotes from the named provider."
                        }.onFailure {
                            snapshot = null
                            status = it.message ?: "Could not retrieve market data."
                        }
                        busy = false
                    }
                },
                modifier = androidx.compose.ui.Modifier.fillMaxWidth()
            ) { androidx.compose.material3.Text(if (busy) "REFRESHING…" else "REFRESH LIVE DATA") }
            androidx.compose.material3.Text(status, color = androidx.compose.ui.graphics.Color(0xFF9BAFC4), fontSize = 11.sp)
            androidx.compose.material3.TextButton(onClick = {
                endpoint = ""
                savedEndpoint = ""
                snapshot = null
                prefs.edit().remove("market_endpoint").apply()
                status = "Market-data endpoint cleared from this phone."
            }, enabled = savedEndpoint.isNotBlank()) { androidx.compose.material3.Text("CLEAR DATA ENDPOINT") }
            snapshot?.let { data ->
                androidx.compose.material3.Text("Source: ${data.provider}", color = androidx.compose.ui.graphics.Color(0xFF48D7C1), fontSize = 12.sp)
                androidx.compose.material3.Text("Timestamp: ${data.timestamp}", color = androidx.compose.ui.graphics.Color(0xFF9BAFC4), fontSize = 10.sp)
                data.quotes.forEach { quote ->
                    androidx.compose.foundation.layout.Row(
                        androidx.compose.ui.Modifier.fillMaxWidth(),
                        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.SpaceBetween
                    ) {
                        androidx.compose.material3.Text(quote.symbol, color = androidx.compose.ui.graphics.Color.White, fontSize = 12.sp)
                        androidx.compose.material3.Text(quote.price.toString(), color = androidx.compose.ui.graphics.Color.White, fontSize = 12.sp)
                    }
                }
                if (data.isStale) androidx.compose.material3.Text("STALE DATA — verify with provider", color = androidx.compose.ui.graphics.Color(0xFFFFB4AB), fontSize = 11.sp)
            }
            androidx.compose.material3.Text("Backend contract: GET with a symbols query parameter; return JSON { provider, timestamp, quotes: [{ symbol, price }] }. No keys are stored in JERO.", color = androidx.compose.ui.graphics.Color(0xFF9BAFC4), fontSize = 10.sp)
        }
    }
}
