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
import android.util.Base64
import java.io.File
import java.io.ByteArrayOutputStream

import android.content.Context
import android.content.Intent
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

object JeroOnlineAi {
    fun ask(endpoint: String, prompt: String): String {
        require(prompt.isNotBlank() && prompt.length <= 8000) { "Enter a question up to 8,000 characters." }
        return post(endpoint, JSONObject().put("message", prompt).put("client", "jero-android").put("mode", "educational"))
    }

    fun analyzeChart(endpoint: String, imageBytes: ByteArray): String {
        require(imageBytes.isNotEmpty() && imageBytes.size <= 2_000_000) { "Choose a screenshot smaller than 2 MB." }
        val payload = JSONObject()
            .put("client", "jero-android")
            .put("mode", "educational_chart_review")
            .put("prompt", "Explain visible chart structure and indicators for learning. Describe uncertainty and missing context. Do not make trade recommendations.")
            .put("mime_type", "image/jpeg")
            .put("image_base64", Base64.encodeToString(imageBytes, Base64.NO_WRAP))
        return post(endpoint, payload)
    }

    private fun post(endpoint: String, payload: JSONObject): String {
        require(endpoint.startsWith("https://", ignoreCase = true)) {
            "Use a secure HTTPS backend URL. API-provider keys must stay on your server."
        }
        val connection = (URL(endpoint.trim()).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            instanceFollowRedirects = false
            useCaches = false
            connectTimeout = 12000
            readTimeout = 20000
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
            setRequestProperty("Accept", "application/json")
        }
        try {
            connection.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val body = stream?.use { input ->
                val output = ByteArrayOutputStream()
                val buffer = ByteArray(4096)
                var total = 0
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    total += count
                    if (total > 64 * 1024) throw IllegalStateException("Backend response exceeded the 64 KB safety limit.")
                    output.write(buffer, 0, count)
                }
                output.toString("UTF-8")
            }.orEmpty()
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

private fun retrieveSavedKnowledge(context: Context, question: String): List<String> {
    val raw = context.getSharedPreferences("jero_knowledge_base", Context.MODE_PRIVATE)
        .getString("documents", "[]").orEmpty()
    val sources = runCatching {
        val array = org.json.JSONArray(raw)
        (0 until array.length()).mapNotNull { index ->
            val item = array.optJSONObject(index) ?: return@mapNotNull null
            KnowledgeSource(
                id = item.optLong("id", index.toLong()).toString(),
                title = item.optString("title", "Saved note"),
                text = item.optString("content", "")
            )
        }
    }.getOrDefault(emptyList())
    return LocalKnowledgeRetriever(maxSources = 10, maxMatches = 3)
        .retrieve(question, sources)
        .map { match -> "Source: ${match.title}\\n${match.excerpt}" }
}

@androidx.compose.runtime.Composable
fun OnlineAiLab(context: Context) {
    val prefs = androidx.compose.runtime.remember(context) { context.getSharedPreferences("jero_online_services", Context.MODE_PRIVATE) }
    var endpoint by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(prefs.getString("ai_endpoint", "") ?: "") }
    var draft by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf("") }
    var savedEndpoint by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(prefs.getString("ai_endpoint", "") ?: "") }
    var status by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf("Not connected. Add your own HTTPS backend endpoint. JERO does not contain an AI-provider key.") }
    var busy by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    var speechReady by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    val speechEngine = androidx.compose.runtime.remember(context) {
        TextToSpeech(context) { result -> speechReady = result == TextToSpeech.SUCCESS }
    }
    androidx.compose.runtime.DisposableEffect(speechEngine) {
        onDispose {
            speechEngine.stop()
            speechEngine.shutdown()
        }
    }
    val messages = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateListOf<AiMessage>() }
    var confirmChartUpload by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    val screenshotFile = androidx.compose.runtime.remember(context) { File(context.filesDir, ScreenCaptureService.SCREENSHOT_FILE) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val aiCore = androidx.compose.runtime.remember(savedEndpoint) {
        JeroAiCore(AiModelAdapter { input ->
            val conversationContext = input.conversation.takeLast(8).joinToString("\n") {
                (if (it.role == AiTurnRole.USER) "Learner" else "JERO") + ": " + it.content
            }
            val verifiedContext = input.context.verifiedFacts.joinToString("\n")
            val composedPrompt = buildString {
                append(input.systemInstruction)
                if (conversationContext.isNotBlank()) append("\nRecent conversation (context only):\n").append(conversationContext)
                if (verifiedContext.isNotBlank()) append("\nVerified learning facts:\n").append(verifiedContext)
                append("\nLearner question:\n").append(input.userMessage)
            }
            JeroOnlineAi.ask(savedEndpoint, composedPrompt)
        })
    }
    val voiceLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val spoken = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
        if (!spoken.isNullOrBlank()) draft = (draft + " " + spoken).trim().take(4000)
        else status = "No speech text was returned. You can type your question instead."
    }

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
                onValueChange = { if (it.length <= 500) endpoint = it },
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
            androidx.compose.material3.TextButton(onClick = {
                endpoint = ""
                savedEndpoint = ""
                prefs.edit().remove("ai_endpoint").apply()
                status = "AI backend URL cleared from this phone."
            }, enabled = savedEndpoint.isNotBlank()) { androidx.compose.material3.Text("CLEAR AI BACKEND URL") }
            androidx.compose.material3.TextButton(onClick = { messages.clear() }, enabled = messages.isNotEmpty()) { androidx.compose.material3.Text("CLEAR CHAT") }
            androidx.compose.material3.Divider(color = androidx.compose.ui.graphics.Color(0xFF9BAFC4).copy(alpha = 0.25f))
            messages.takeLast(12).forEach { message ->
                androidx.compose.material3.Text(
                    (if (message.fromUser) "YOU: " else "JERO AI: ") + message.text,
                    color = if (message.fromUser) androidx.compose.ui.graphics.Color(0xFF9BAFC4) else androidx.compose.ui.graphics.Color.White,
                    fontSize = 12.sp
                )
            }
            val latestAiReply = messages.lastOrNull { !it.fromUser }?.text.orEmpty()
            androidx.compose.material3.Button(
                enabled = speechReady && latestAiReply.isNotBlank(),
                onClick = { speechEngine.speak(latestAiReply, TextToSpeech.QUEUE_FLUSH, null, "jero-ai-last-reply") },
                modifier = androidx.compose.ui.Modifier.fillMaxWidth()
            ) { androidx.compose.material3.Text("READ LAST AI RESPONSE ALOUD") }
            androidx.compose.material3.Text(if (speechReady) "Voice output is ready. Tap to hear the latest AI reply." else "Preparing Android voice output…", color = androidx.compose.ui.graphics.Color(0xFF9BAFC4), fontSize = 10.sp)
            androidx.compose.material3.Button(
                onClick = {
                    val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                        putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak your educational question")
                    }
                    runCatching { voiceLauncher.launch(intent) }
                        .onFailure { status = "Voice input is unavailable on this phone. You can type your question." }
                },
                modifier = androidx.compose.ui.Modifier.fillMaxWidth()
            ) { androidx.compose.material3.Text("DICTATE QUESTION") }
            androidx.compose.material3.Text("Voice input starts only when you tap this button and Android opens its speech recognizer. JERO does not listen in the background.", color = androidx.compose.ui.graphics.Color(0xFF9BAFC4), fontSize = 10.sp)
            androidx.compose.material3.OutlinedTextField(
                value = draft,
                onValueChange = { if (it.length <= 4000) draft = it },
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
                            val retrievedFacts = retrieveSavedKnowledge(context, prompt)
                            aiCore.ask(prompt, AiContext(
                                topic = "Local educational knowledge retrieval",
                                verifiedFacts = retrievedFacts,
                                sourceLabel = if (retrievedFacts.isEmpty()) null else "Locally saved documents"
                            ))
                        }
                        when (result) {
                            is AiCoreResult.Answer -> {
                                messages.add(AiMessage(false, result.text))
                                status = "Educational response received. Verify important information independently."
                            }
                            is AiCoreResult.Rejected -> {
                                status = result.reason
                                messages.add(AiMessage(false, result.reason))
                            }
                        }
                        while (messages.size > 24) messages.removeAt(0)
                        busy = false
                    }
                },
                modifier = androidx.compose.ui.Modifier.fillMaxWidth()
            ) { androidx.compose.material3.Text(if (busy) "CONNECTING…" else "SEND TO ONLINE AI") }
            androidx.compose.material3.Divider(color = androidx.compose.ui.graphics.Color(0xFF9BAFC4).copy(alpha = 0.25f))
            androidx.compose.material3.Text("OPTIONAL CHART REVIEW", color = androidx.compose.ui.graphics.Color(0xFF9BAFC4), fontSize = 10.sp, fontWeight = FontWeight.Bold)
            androidx.compose.material3.Text("Your latest approved screenshot stays on this phone unless you explicitly choose to send it. Check that it contains no account, identity or private information first.", color = androidx.compose.ui.graphics.Color(0xFF9BAFC4), fontSize = 11.sp)
            androidx.compose.material3.Button(
                enabled = !busy && savedEndpoint.isNotBlank() && screenshotFile.exists(),
                onClick = { confirmChartUpload = true },
                modifier = androidx.compose.ui.Modifier.fillMaxWidth()
            ) { androidx.compose.material3.Text("REVIEW LATEST SCREENSHOT WITH AI") }
            androidx.compose.material3.Text("Backend contract: POST JSON { message, client, mode } for chat, or { prompt, mime_type, image_base64, mode } for an image review; return JSON { reply }. The image is sent only after your confirmation.", color = androidx.compose.ui.graphics.Color(0xFF9BAFC4), fontSize = 10.sp)
        }
    }
    if (confirmChartUpload) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { confirmChartUpload = false },
            title = { androidx.compose.material3.Text("Send screenshot to your AI backend?") },
            text = { androidx.compose.material3.Text("This sends the latest saved screen image over HTTPS to the backend URL you configured. Make sure it shows only the chart and no account or personal details. Nothing is sent unless you confirm.") },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = {
                    confirmChartUpload = false
                    busy = true
                    status = "Preparing your approved screenshot…"
                    scope.launch {
                        val result = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                            runCatching {
                                require(screenshotFile.exists() && screenshotFile.length() in 1..2_000_000) { "The saved screenshot is missing or exceeds 2 MB." }
                                val bytes = screenshotFile.readBytes()
                                JeroOnlineAi.analyzeChart(savedEndpoint, bytes)
                            }
                        }
                        result.onSuccess { messages.add(AiMessage(false, it)); status = "Chart explanation received. Treat it as educational and verify observations." }
                            .onFailure { status = it.message ?: "Chart review failed." }
                        while (messages.size > 24) messages.removeAt(0)
                        busy = false
                    }
                }) { androidx.compose.material3.Text("SEND ONCE") }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(onClick = { confirmChartUpload = false }) { androidx.compose.material3.Text("CANCEL") }
            }
        )
    }
}
