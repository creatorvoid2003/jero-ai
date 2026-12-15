package com.jeroai.assistant

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import com.jeroai.assistant.core.NeuralCorePanel
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val Navy = Color(0xFF07111F)
private val Panel = Color(0xFF111F32)
private val Cyan = Color(0xFF45D7E8)
private val Muted = Color(0xFF9AAFC4)
private const val MEMORY_PREFS = "jero_local_memory"
private const val MEMORY_KEY = "saved_notes"

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(
                primary = Cyan,
                background = Navy,
                surface = Panel,
                onBackground = Color.White,
                onSurface = Color.White
            )) {
                JeroHome(this)
            }
        }
    }
}

private data class Feature(val name: String, val description: String, val state: String)

private val features = listOf(
    Feature("Floating assistant bubble", "A movable bubble that opens above other apps.", "In progress"),
    Feature("Offline AI chat", "Chat with an on-device model without internet.", "Planned"),
    Feature("Persistent local memory", "Save and manage notes on this device.", "Working"),
    Feature("Voice interaction", "Speak to JERO AI and hear responses.", "Planned"),
    Feature("Document intelligence", "Import and understand your documents.", "Planned"),
    Feature("Personal knowledge base", "Search your saved notes and files.", "Planned"),
    Feature("Online AI connection", "Connect an online AI provider when wanted.", "Planned"),
    Feature("Device dashboard", "Monitor storage, memory and battery.", "Planned")
)

@Composable
private fun JeroHome(context: Context) {
    Surface(modifier = Modifier.fillMaxSize(), color = Navy) {
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Spacer(Modifier.height(28.dp))
                Text("JERO AI", color = Cyan, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                Text("Your personal intelligence.", fontSize = 27.sp, fontWeight = FontWeight.Bold)
                Text("Local-first. Private by design. Ready when you are.", color = Muted, fontSize = 13.sp)
                Spacer(Modifier.height(20.dp))
                Card(
                    colors = CardDefaults.cardColors(containerColor = Panel),
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(18.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("SYSTEM OVERVIEW", color = Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.weight(1f))
                            Text("FOUNDATION", color = Cyan, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        }
                        Spacer(Modifier.height(12.dp))
                        Text("JERO is being prepared for this device.", fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(6.dp))
                        Text("Local memory is available. The floating assistant is being added; offline AI will follow after device testing.", color = Muted, fontSize = 13.sp)
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text("FLOATING ASSISTANT", fontSize = 12.sp, color = Muted, fontWeight = FontWeight.Bold)
            }
            item { OverlayLaunchCard(context) }
            item {
                Spacer(Modifier.height(8.dp))
                Text("LOCAL MEMORY", fontSize = 12.sp, color = Muted, fontWeight = FontWeight.Bold)
            }
            item { LocalMemoryPanel(context) }
            item {
                Spacer(Modifier.height(8.dp))
                Text("CENTRAL INTELLIGENCE", fontSize = 12.sp, color = Muted, fontWeight = FontWeight.Bold)
            }
            item { NeuralCorePanel(context) }
            item {
                Spacer(Modifier.height(8.dp))
                Text("YOUR FEATURES", fontSize = 12.sp, color = Muted, fontWeight = FontWeight.Bold)
            }
            items(features) { feature -> FeatureCard(feature) }
            item {
                Spacer(Modifier.height(12.dp))
                Text("JERO AI • VERSION 0.3.0", color = Muted, fontSize = 11.sp, modifier = Modifier.padding(bottom = 28.dp))
            }
        }
    }
}

@Composable
private fun OverlayLaunchCard(context: Context) {
    Card(
        colors = CardDefaults.cardColors(containerColor = Panel),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Use JERO over other apps", fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
            Text("Android requires you to grant display-over-other-apps permission. You can turn the assistant off by closing its panel.", color = Muted, fontSize = 12.sp)
            Button(
                onClick = {
                    if (Settings.canDrawOverlays(context)) {
                        val intent = Intent(context, FloatingAssistantService::class.java)
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                            context.startForegroundService(intent)
                        } else {
                            context.startService(intent)
                        }
                    } else {
                        val intent = Intent(
                            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                            Uri.parse("package:${context.packageName}")
                        )
                        context.startActivity(intent)
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(if (Settings.canDrawOverlays(context)) "Start floating assistant" else "Grant overlay permission")
            }
        }
    }
}

@Composable
private fun LocalMemoryPanel(context: Context) {
    val preferences = remember(context) {
        context.getSharedPreferences(MEMORY_PREFS, Context.MODE_PRIVATE)
    }
    val memories = remember {
        mutableStateListOf<String>().apply {
            addAll(preferences.getStringSet(MEMORY_KEY, emptySet())?.toList().orEmpty())
        }
    }
    var draft by remember { mutableStateOf("") }

    fun persist() {
        preferences.edit().putStringSet(MEMORY_KEY, memories.toSet()).apply()
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = Panel),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Save a note on this phone", fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
            Text("These notes stay in JERO AI's private app storage on this device.", color = Muted, fontSize = 12.sp)
            OutlinedTextField(
                value = draft,
                onValueChange = { draft = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Write a memory or note") },
                minLines = 2,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences)
            )
            Button(
                onClick = {
                    val note = draft.trim()
                    if (note.isNotEmpty() && note !in memories) {
                        memories.add(0, note)
                        persist()
                        draft = ""
                    }
                },
                enabled = draft.isNotBlank(),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Save to local memory")
            }
            if (memories.isEmpty()) {
                Text("No saved memories yet.", color = Muted, fontSize = 12.sp)
            } else {
                memories.forEach { note ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(note, modifier = Modifier.weight(1f), fontSize = 13.sp)
                        TextButton(onClick = {
                            memories.remove(note)
                            persist()
                        }) {
                            Text("Delete", color = Cyan)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FeatureCard(feature: Feature) {
    Card(
        colors = CardDefaults.cardColors(containerColor = Panel),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(feature.name, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                Spacer(Modifier.height(4.dp))
                Text(feature.description, color = Muted, fontSize = 12.sp)
            }
            Text(feature.state.uppercase(), color = Cyan, fontSize = 9.sp, fontWeight = FontWeight.Bold)
        }
    }
}
