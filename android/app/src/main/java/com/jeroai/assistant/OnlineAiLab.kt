package com.jeroai.assistant

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

import android.content.Context
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

object JeroOnlineAi {
    fun ask(endpoint: String, prompt: String): String {
        require(endpoint.startsWith("https://", ignoreCase = true)) {
            "Use a secure HTTPS backend URL. API-provider keys must stay on your server."
        }
        val connection = (URL(endpoint.trim()).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 12000
            readTimeout = 20000
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
            setRequestProperty("Accept", "application/json")
        }
        try {
            val payload = JSONObject()
                .put("message", prompt)
                .put("client", "jero-android")
                .put("mode", "educational")
            connection.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val body = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code !in 200..299) {
                val detail = runCatching { JSONObject(body).optString("error") }.getOrNull().orEmpty()
                throw IllegalStateException(if (detail.isNotBlank()) "Backend error ($code): $detail" else "Backend returned HTTP $code.")
            }
            val json = JSONObject(body)
            val reply = json.optString("reply").trim()
            if (reply.isBlank()) throw IllegalStateException("The backend response did not include a non-empty 'reply' field.")
            return reply
        } finally {
            connection.disconnect()
        }
    }
}

private data class AiMessage(val fromUser: Boolean, val text: String)

@androidx.compose.runtime.Composable
fun OnlineAiLab(context: Context) {
    val prefs = androidx.compose.runtime.remember(context) { context.getSharedPreferences("jero_online_services", Context.MODE_PRIVATE) }
    var endpoint by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(prefs.getString("ai_endpoint", "") ?: "") }
    var draft by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf("") }
    var savedEndpoint by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(prefs.getString("ai_endpoint", "") ?: "") }
    var status by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf("Not connected. Add your own HTTPS backend endpoint. JERO does not contain an AI-provider key.") }
    var busy by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    val messages = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateListOf<AiMessage>() }
    val scope = androidx.compose.runtime.rememberCoroutineScope()

    androidx.compose.material3.Card(
        colors = androidx.compose.material3.CardDefaults.cardColors(containerColor = androidx.compose.ui.graphics.Color(0xFF122033)),
        modifier = androidx.compose.ui.Modifier.fillMaxWidth()
    ) {
        androidx.compose.foundation.layout.Column(
            androidx.compose.ui.Modifier.padding(16.dp),
            verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(10.dp)
        ) {
            androidx.compose.material3.Text("ONLINE AI CONNECTION", color = androidx.compose.ui.graphics.Color(0xFF9BAFC4), fontSize = 10.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
            androidx.compose.material3.Text("Connect to a backend you control. Provider credentials belong on that server, never in this APK.", color = androidx.compose.ui.graphics.Color.White, fontSize = 12.sp)
            androidx.compose.material3.OutlinedTextField(
                value = endpoint,
                onValueChange = { endpoint = it },
                label = { androidx.compose.material3.Text("HTTPS AI backend URL") },
                placeholder = { androidx.compose.material3.Text("https://your-domain.example/chat") },
                modifier = androidx.compose.ui.Modifier.fillMaxWidth(),
                singleLine = true
            )
            androidx.compose.material3.Button(
                onClick = {
                    val candidate = endpoint.trim()
                    if (candidate.startsWith("https://", true)) {
                        savedEndpoint = candidate
                        prefs.edit().putString("ai_endpoint", candidate).apply()
                        status = "Backend URL saved on this phone. Send a message to check the connection."
                    } else {
                        status = "A secure HTTPS endpoint is required."
                    }
                },
                modifier = androidx.compose.ui.Modifier.fillMaxWidth()
            ) { androidx.compose.material3.Text("SAVE BACKEND URL") }
            androidx.compose.material3.Text(status, color = androidx.compose.ui.graphics.Color(0xFF9BAFC4), fontSize = 11.sp)
            androidx.compose.material3.Divider(color = androidx.compose.ui.graphics.Color(0xFF9BAFC4).copy(alpha = 0.25f))
            messages.takeLast(12).forEach { message ->
                androidx.compose.material3.Text(
                    (if (message.fromUser) "YOU: " else "JERO AI: ") + message.text,
                    color = if (message.fromUser) androidx.compose.ui.graphics.Color(0xFF9BAFC4) else androidx.compose.ui.graphics.Color.White,
                    fontSize = 12.sp
                )
            }
            androidx.compose.material3.OutlinedTextField(
                value = draft,
                onValueChange = { draft = it },
                label = { androidx.compose.material3.Text("Ask an educational question") },
                modifier = androidx.compose.ui.Modifier.fillMaxWidth(),
                minLines = 2
            )
            androidx.compose.material3.Button(
                enabled = !busy && savedEndpoint.isNotBlank() && draft.isNotBlank(),
                onClick = {
                    val prompt = draft.trim()
                    draft = ""
                    messages.add(AiMessage(true, prompt))
                    busy = true
                    status = "Connecting to your backend…"
                    scope.launch {
                        val result = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                            runCatching { JeroOnlineAi.ask(savedEndpoint, prompt) }
                        }
                        result.onSuccess { reply ->
                            messages.add(AiMessage(false, reply))
                            status = "Response received from your configured backend. Verify important information independently."
                        }.onFailure { error ->
                            status = error.message ?: "Could not reach the configured backend."
                            messages.add(AiMessage(false, "I couldn't retrieve a response. Check the endpoint and server logs, then try again."))
                        }
                        while (messages.size > 24) messages.removeAt(0)
                        busy = false
                    }
                },
                modifier = androidx.compose.ui.Modifier.fillMaxWidth()
            ) { androidx.compose.material3.Text(if (busy) "CONNECTING…" else "SEND TO ONLINE AI") }
            androidx.compose.material3.Text("Backend contract: POST JSON { message, client, mode } and return JSON { reply }. No broker connection or order execution.", color = androidx.compose.ui.graphics.Color(0xFF9BAFC4), fontSize = 10.sp)
        }
    }
}
