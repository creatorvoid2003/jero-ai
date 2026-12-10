package com.jeroai.assistant

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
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
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val Navy = Color(0xFF07111F)
private val Panel = Color(0xFF111F32)
private val Cyan = Color(0xFF45D7E8)
private val Muted = Color(0xFF9AAFC4)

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
                JeroHome()
            }
        }
    }
}

private data class Feature(val name: String, val description: String, val state: String)

private val features = listOf(
    Feature("Floating assistant bubble", "Reach JERO AI above other apps.", "Planned"),
    Feature("Offline AI chat", "Chat with an on-device model without internet.", "Planned"),
    Feature("Persistent local memory", "Keep selected memories on this device.", "Planned"),
    Feature("Voice interaction", "Speak to JERO AI and hear responses.", "Planned"),
    Feature("Document intelligence", "Import and understand your documents.", "Planned"),
    Feature("Personal knowledge base", "Search your saved notes and files.", "Planned"),
    Feature("Online AI connection", "Connect an online AI provider when wanted.", "Planned"),
    Feature("Device dashboard", "Monitor storage, memory and battery.", "Planned")
)

@Composable
private fun JeroHome() {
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
                        Text("The app shell is in place. Offline intelligence and device integrations will be added in the next stages.", color = Muted, fontSize = 13.sp)
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text("YOUR FEATURES", fontSize = 12.sp, color = Muted, fontWeight = FontWeight.Bold)
            }
            items(features) { feature -> FeatureCard(feature) }
            item {
                Spacer(Modifier.height(12.dp))
                Text("JERO AI • VERSION 0.1.0", color = Muted, fontSize = 11.sp, modifier = Modifier.padding(bottom = 28.dp))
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
