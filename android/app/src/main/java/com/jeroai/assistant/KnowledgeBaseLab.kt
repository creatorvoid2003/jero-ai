package com.jeroai.assistant

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.text.DateFormat
import java.util.Date

private data class KnowledgeDocument(val id: Long, val title: String, val content: String)

private fun encodeDocuments(documents: List<KnowledgeDocument>): String {
    val array = JSONArray()
    documents.forEach { doc ->
        array.put(JSONObject().put("id", doc.id).put("title", doc.title).put("content", doc.content))
    }
    return array.toString()
}

private fun decodeDocuments(raw: String): List<KnowledgeDocument> = runCatching {
    val array = JSONArray(raw)
    (0 until array.length()).mapNotNull { index ->
        val item = array.optJSONObject(index) ?: return@mapNotNull null
        KnowledgeDocument(item.optLong("id"), item.optString("title"), item.optString("content"))
    }.take(10)
}.getOrDefault(emptyList())

private fun documentName(context: Context, uri: Uri): String {
    val cursor = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
    return cursor?.use {
        if (it.moveToFirst()) it.getString(0) else null
    } ?: "Imported document"
}

private fun readDocumentBounded(context: Context, uri: Uri): String {
    val input = context.contentResolver.openInputStream(uri) ?: throw IllegalStateException("Could not open selected document.")
    input.use { stream ->
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(2048)
        var total = 0
        while (true) {
            val count = stream.read(buffer)
            if (count < 0) break
            total += count
            if (total > 48 * 1024) throw IllegalStateException("This document is larger than the 48 KB import limit.")
            output.write(buffer, 0, count)
        }
        return output.toString("UTF-8").take(6000)
    }
}

@Composable
fun KnowledgeBaseLab(context: Context) {
    val prefs = remember(context) { context.getSharedPreferences("jero_knowledge_base", Context.MODE_PRIVATE) }
    var documents by remember { mutableStateOf(decodeDocuments(prefs.getString("documents", "[]") ?: "[]")) }
    var search by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("Import text notes or research documents. Files are kept locally unless you explicitly choose AI review.") }
    var pendingReview by remember { mutableStateOf<KnowledgeDocument?>(null) }
    var busy by remember { mutableStateOf(false) }
    var aiReply by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                val result = withContext(Dispatchers.IO) {
                    runCatching {
                        val title = documentName(context, uri).take(100)
                        val text = readDocumentBounded(context, uri)
                        require(text.isNotBlank()) { "The selected document contains no readable text." }
                        KnowledgeDocument(System.currentTimeMillis(), title, text)
                    }
                }
                result.onSuccess { doc ->
                    documents = (listOf(doc) + documents).take(10)
                    prefs.edit().putString("documents", encodeDocuments(documents)).apply()
                    status = "Imported locally. Up to 6,000 characters are stored; original file is unchanged."
                }.onFailure { status = it.message ?: "Document import failed." }
            }
        }
    }

    val filtered = documents.filter { doc ->
        search.isBlank() || doc.title.contains(search, true) || doc.content.contains(search, true)
    }

    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF122033)), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("PERSONAL KNOWLEDGE BASE", color = Color(0xFF9BAFC4), fontSize = 10.sp, fontWeight = FontWeight.Bold)
            Text("Import small text-based research files, search them offline, and optionally ask your configured AI backend to explain one.", color = Color.White, fontSize = 12.sp)
            Button(onClick = { picker.launch(arrayOf("text/plain", "text/markdown", "text/csv", "application/json")) }, modifier = Modifier.fillMaxWidth()) {
                Text("IMPORT TEXT DOCUMENT")
            }
            OutlinedTextField(search, { search = it.take(100) }, label = { Text("Search saved documents") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
            Text(status, color = Color(0xFF9BAFC4), fontSize = 11.sp)
            Text("SAVED DOCUMENTS (${documents.size}/10)", color = Color(0xFF9BAFC4), fontSize = 10.sp, fontWeight = FontWeight.Bold)
            filtered.forEach { doc ->
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(doc.title, color = Color(0xFF48D7C1), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Text(DateFormat.getDateTimeInstance().format(Date(doc.id)), color = Color(0xFF9BAFC4), fontSize = 10.sp)
                    Text(doc.content.take(500) + if (doc.content.length > 500) "…" else "", color = Color.White, fontSize = 11.sp)
                    TextButton(onClick = { pendingReview = doc }) { Text("ASK AI TO EXPLAIN") }
                    TextButton(onClick = {
                        documents = documents.filterNot { it.id == doc.id }
                        prefs.edit().putString("documents", encodeDocuments(documents)).apply()
                        status = "Document removed from the local knowledge base."
                    }) { Text("DELETE DOCUMENT") }
                }
                androidx.compose.material3.Divider(color = Color(0xFF9BAFC4).copy(alpha = 0.2f))
            }
            if (filtered.isEmpty()) Text("No matching documents.", color = Color(0xFF9BAFC4), fontSize = 12.sp)
            if (aiReply.isNotBlank()) {
                Text("AI DOCUMENT EXPLANATION", color = Color(0xFF9BAFC4), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                Text(aiReply, color = Color.White, fontSize = 12.sp)
            }
            TextButton(onClick = {
                documents = emptyList()
                prefs.edit().remove("documents").apply()
                status = "All imported document text was cleared from this app."
                aiReply = ""
            }, enabled = documents.isNotEmpty()) { Text("CLEAR KNOWLEDGE BASE") }
        }
    }

    pendingReview?.let { doc ->
        AlertDialog(
            onDismissRequest = { pendingReview = null },
            title = { Text("Send document text to AI?") },
            text = { Text("This sends up to 3,500 characters from '${doc.title}' to the HTTPS AI endpoint configured in Online AI. Review the text for personal or confidential details. Nothing is sent unless you confirm.") },
            confirmButton = {
                TextButton(enabled = !busy, onClick = {
                    pendingReview = null
                    val endpoint = context.getSharedPreferences("jero_online_services", Context.MODE_PRIVATE).getString("ai_endpoint", "").orEmpty()
                    if (!endpoint.startsWith("https://", true)) {
                        status = "Configure an HTTPS AI backend first."
                    } else {
                        busy = true
                        status = "Sending your confirmed document excerpt…"
                        scope.launch {
                            val prompt = "Explain this educational research document in clear sections. Summarize its main points, define key terms, distinguish facts from claims, and note uncertainties. Do not give trade recommendations.\n\nDocument: ${doc.title}\n\n${doc.content.take(3500)}"
                            val result = withContext(Dispatchers.IO) { runCatching { JeroOnlineAi.ask(endpoint, prompt) } }
                            result.onSuccess { aiReply = it; status = "Explanation received from your configured backend." }
                                .onFailure { status = it.message ?: "Could not retrieve the explanation." }
                            busy = false
                        }
                    }
                }) { Text("SEND ONCE") }
            },
            dismissButton = { TextButton(onClick = { pendingReview = null }) { Text("CANCEL") } }
        )
    }
}
