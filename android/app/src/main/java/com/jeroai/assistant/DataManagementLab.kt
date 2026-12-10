package com.jeroai.assistant

import android.content.Context
import android.net.Uri
import java.io.ByteArrayOutputStream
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
import org.json.JSONObject

private fun buildLocalBackup(context: Context): String {
    val backup = JSONObject()
        .put("format", "jero-ai-local-backup")
        .put("format_version", 1)
        .put("exported_at_epoch_ms", System.currentTimeMillis())
        .put("trade_journal", JSONObject(context.getSharedPreferences("jero_trade_journal", Context.MODE_PRIVATE).all))
        .put("paper_lab", JSONObject(context.getSharedPreferences("jero_paper_lab", Context.MODE_PRIVATE).all))
        .put("chart_notes", JSONObject(context.getSharedPreferences("jero_chart_notes", Context.MODE_PRIVATE).all))
        .put("knowledge_base", JSONObject(context.getSharedPreferences("jero_knowledge_base", Context.MODE_PRIVATE).all))
        .put("online_service_endpoints", JSONObject(context.getSharedPreferences("jero_online_services", Context.MODE_PRIVATE).all))
    return backup.toString(2)
}

private fun readBackupBounded(context: Context, uri: Uri): JSONObject {
    val input = context.contentResolver.openInputStream(uri) ?: throw IllegalStateException("Could not open the selected backup.")
    val raw = input.use { stream ->
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(4096)
        var total = 0
        while (true) {
            val count = stream.read(buffer)
            if (count < 0) break
            total += count
            if (total > 1024 * 1024) throw IllegalStateException("Backup exceeds the 1 MB import limit.")
            output.write(buffer, 0, count)
        }
        output.toString("UTF-8")
    }
    return JSONObject(raw)
}

private fun restoreLocalBackup(context: Context, backup: JSONObject) {
    require(backup.optString("format") == "jero-ai-local-backup") { "This is not a JERO AI backup." }
    require(backup.optInt("format_version", -1) == 1) { "This backup format version is not supported." }
    val sections = listOf(
        "jero_trade_journal" to "trade_journal",
        "jero_paper_lab" to "paper_lab",
        "jero_chart_notes" to "chart_notes",
        "jero_knowledge_base" to "knowledge_base",
        "jero_online_services" to "online_service_endpoints"
    )
    val prepared = sections.map { (prefsName, jsonName) ->
        val section = backup.optJSONObject(jsonName) ?: throw IllegalStateException("Backup is missing the $jsonName section.")
        val values = mutableMapOf<String, String>()
        val keys = section.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            val value = section.opt(key)
            require(value is String) { "Backup contains an unsupported value in $jsonName." }
            values[key] = value
        }
        prefsName to values
    }
    prepared.forEach { (prefsName, values) ->
        val editor = context.getSharedPreferences(prefsName, Context.MODE_PRIVATE).edit().clear()
        values.forEach { (key, value) -> editor.putString(key, value) }
        editor.apply()
    }
}

@Composable
fun DataManagementLab(context: Context) {
    var status by remember { mutableStateOf("Export a private backup of your journals, chart notes, knowledge base and configured endpoint URLs.") }
    var busy by remember { mutableStateOf(false) }
    var pendingImport by remember { mutableStateOf<Uri?>(null) }
    val scope = rememberCoroutineScope()
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) pendingImport = uri
    }
    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) {
            busy = true
            scope.launch {
                val result = withContext(Dispatchers.IO) {
                    runCatching {
                        val json = buildLocalBackup(context)
                        context.contentResolver.openOutputStream(uri)?.use { output ->
                            output.write(json.toByteArray(Charsets.UTF_8))
                            output.flush()
                        } ?: throw IllegalStateException("Could not write to the selected destination.")
                    }
                }
                result.onSuccess { status = "Backup exported. Store it somewhere private; it includes your saved notes and endpoint URLs." }
                    .onFailure { status = it.message ?: "Backup export failed." }
                busy = false
            }
        }
    }

    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF122033)), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("LOCAL DATA BACKUP", color = Color(0xFF9BAFC4), fontSize = 10.sp, fontWeight = FontWeight.Bold)
            Text("Create a JSON backup using Android's document picker. JERO does not upload the backup.", color = Color.White, fontSize = 12.sp)
            Button(
                enabled = !busy,
                onClick = { exporter.launch("jero-ai-backup-${System.currentTimeMillis()}.json") },
                modifier = Modifier.fillMaxWidth()
            ) { Text(if (busy) "EXPORTING…" else "EXPORT LOCAL DATA") }
            Button(
                enabled = !busy,
                onClick = { importer.launch(arrayOf("application/json", "text/json")) },
                modifier = Modifier.fillMaxWidth()
            ) { Text("RESTORE FROM BACKUP") }
            Text(status, color = Color(0xFF9BAFC4), fontSize = 11.sp)
            Text("Included: trade journal, paper-trade records, chart notes, imported text documents and configured AI/market endpoint URLs. Screenshots are excluded. No API-provider keys are stored in the app.", color = Color(0xFF9BAFC4), fontSize = 10.sp)
            Text("A backup may contain private trading notes or document text. Keep it private and only share it with someone you trust.", color = Color(0xFFFFC28B), fontSize = 10.sp)
        }
    }
    pendingImport?.let { uri ->
        AlertDialog(
            onDismissRequest = { pendingImport = null },
            title = { Text("Replace local JERO data?") },
            text = { Text("Restoring replaces the current trade journal, paper records, chart notes, knowledge documents and endpoint URLs with the backup contents. Screenshots are not included. Export your current data first if you want to keep it.") },
            confirmButton = {
                TextButton(enabled = !busy, onClick = {
                    pendingImport = null
                    busy = true
                    scope.launch {
                        val result = withContext(Dispatchers.IO) {
                            runCatching {
                                val backup = readBackupBounded(context, uri)
                                restoreLocalBackup(context, backup)
                            }
                        }
                        result.onSuccess { status = "Backup restored to this phone. Reopen the relevant sections to refresh their views." }
                            .onFailure { status = it.message ?: "Backup restore failed. Existing data was not intentionally cleared." }
                        busy = false
                    }
                }) { Text("REPLACE LOCAL DATA") }
            },
            dismissButton = { TextButton(onClick = { pendingImport = null }) { Text("CANCEL") } }
        )
    }
}
