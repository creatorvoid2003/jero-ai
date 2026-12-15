package com.jeroai.assistant.core

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp

@Composable
fun NeuralCorePanel(context: Context) {
    val core = remember(context) { NeuralCoreEngine(context) }
    DisposableEffect(core) { onDispose { core.close() } }

    var title by remember { mutableStateOf("") }
    var content by remember { mutableStateOf("") }
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf(emptyList<RetrievedNode>()) }
    var storedCount by remember { mutableStateOf(core.status().storedNodeCount) }
    var message by remember { mutableStateOf("Local knowledge storage is ready.") }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("JERO NEURAL CORE", fontWeight = FontWeight.Bold)
            Text(
                "Persistent knowledge store • expandable logical capacity",
                style = MaterialTheme.typography.bodySmall
            )
            Row {
                Column(Modifier.weight(1f)) {
                    Text("STORED NODES", style = MaterialTheme.typography.labelSmall)
                    Text(storedCount.toString(), fontWeight = FontWeight.Bold)
                }
                Column(Modifier.weight(1f)) {
                    Text("DESIGN TARGET", style = MaterialTheme.typography.labelSmall)
                    Text("10²¹+", fontWeight = FontWeight.Bold)
                }
            }
            Text(
                "The target is logical architecture, not pre-created or provisioned storage.",
                style = MaterialTheme.typography.bodySmall
            )
            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Knowledge title") },
                singleLine = true
            )
            OutlinedTextField(
                value = content,
                onValueChange = { content = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Knowledge or memory") },
                minLines = 2,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences)
            )
            Button(
                onClick = {
                    runCatching { core.remember(title, content) }
                        .onSuccess {
                            title = ""
                            content = ""
                            storedCount = core.status().storedNodeCount
                            message = "Knowledge saved on this device."
                        }
                        .onFailure { message = it.message ?: "Could not save this knowledge." }
                },
                enabled = title.isNotBlank() && content.isNotBlank(),
                modifier = Modifier.fillMaxWidth()
            ) { Text("Add to neural memory") }

            Spacer(Modifier.height(4.dp))
            Text("RECALL KNOWLEDGE", fontWeight = FontWeight.SemiBold)
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Search the knowledge store") },
                singleLine = true
            )
            Button(
                onClick = { results = core.recall(query) },
                enabled = query.isNotBlank(),
                modifier = Modifier.fillMaxWidth()
            ) { Text("Search memory") }

            Text(message, style = MaterialTheme.typography.bodySmall)
            results.forEach { result ->
                Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                    Text(result.node.title, fontWeight = FontWeight.SemiBold)
                    Text(result.node.content, style = MaterialTheme.typography.bodySmall)
                    Row {
                        Text(
                            "Match score: %.2f".format(result.score),
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.labelSmall
                        )
                        androidx.compose.material3.TextButton(onClick = {
                            core.forget(result.node.id)
                            storedCount = core.status().storedNodeCount
                            results = results.filterNot { it.node.id == result.node.id }
                            message = "Knowledge node deleted."
                        }) { Text("Delete") }
                    }
                }
            }
        }
    }
}
