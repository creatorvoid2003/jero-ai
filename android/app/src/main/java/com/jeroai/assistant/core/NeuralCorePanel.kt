package com.jeroai.assistant.core

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun NeuralCorePanel(context: Context) {
    val preferences = remember(context) {
        context.getSharedPreferences("jero_gateway_settings", Context.MODE_PRIVATE)
    }
    var projectUrl by remember { mutableStateOf(preferences.getString("project_url", JeroSupabaseDefaults.PROJECT_URL) ?: JeroSupabaseDefaults.PROJECT_URL) }
    var publicKey by remember { mutableStateOf(preferences.getString("public_key", JeroSupabaseDefaults.PUBLISHABLE_KEY) ?: JeroSupabaseDefaults.PUBLISHABLE_KEY) }
    var gatewayUrl by remember { mutableStateOf(preferences.getString("gateway_url", "") ?: "") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var authClient by remember { mutableStateOf<SupabaseAuthClient?>(null) }
    var gatewayProvider by remember { mutableStateOf<NeuralGatewayProvider?>(null) }
    var authMessage by remember { mutableStateOf("Connect a JERO gateway to enable online reasoning and semantic memory.") }
    var busy by remember { mutableStateOf(false) }
    var title by remember { mutableStateOf("") }
    var content by remember { mutableStateOf("") }
    var query by remember { mutableStateOf("") }
    var prompt by remember { mutableStateOf("") }
    var answer by remember { mutableStateOf("") }
    var results by remember { mutableStateOf(emptyList<RetrievedNode>()) }
    var storedCount by remember { mutableStateOf(0L) }
    val scope = rememberCoroutineScope()

    val core = remember(context, gatewayProvider) {
        NeuralCoreEngine(
            context = context,
            embeddingProvider = gatewayProvider,
            reasoningProvider = gatewayProvider
        )
    }
    DisposableEffect(core) { onDispose { core.close() } }

    LaunchedEffect(core) {
        storedCount = withContext(Dispatchers.IO) { core.status().storedNodeCount }
    }

    // Restore an existing encrypted Supabase session when saved public settings exist.
    LaunchedEffect(Unit) {
        if (projectUrl.isNotBlank() && publicKey.isNotBlank() && gatewayUrl.isNotBlank()) {
            runCatching {
                val auth = SupabaseAuthClient(
                    context,
                    SupabaseAuthConfig(projectUrl, publicKey)
                )
                val token = withContext(Dispatchers.IO) { auth.getValidAccessToken() }
                if (!token.isNullOrBlank()) {
                    val provider = NeuralGatewayProvider(
                        NeuralGatewayConfig(baseUrl = gatewayUrl),
                        auth::getValidAccessToken
                    )
                    authClient = auth
                    gatewayProvider = provider
                    authMessage = "JERO account session restored. Gateway settings loaded; live AI availability has not yet been verified."
                }
            }.onFailure {
                authMessage = "Saved connection settings need attention: ${it.message ?: "connection unavailable"}"
            }
        }
    }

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
                "Persistent local knowledge • provider-neutral online intelligence",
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
                "The target is a logical architecture goal, not pre-created or provisioned storage.",
                style = MaterialTheme.typography.bodySmall
            )

            Spacer(Modifier.height(4.dp))
            Text("ONLINE AI CONNECTION", fontWeight = FontWeight.SemiBold)
            Text(
                "Use your JERO Supabase project details and the deployed gateway URL. The public key is client configuration; never enter a service-role or AI-provider secret here.",
                style = MaterialTheme.typography.bodySmall
            )
            OutlinedTextField(
                value = projectUrl,
                onValueChange = { projectUrl = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Supabase project URL") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, capitalization = KeyboardCapitalization.None)
            )
            OutlinedTextField(
                value = publicKey,
                onValueChange = { publicKey = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Supabase public anon / publishable key") },
                singleLine = true
            )
            OutlinedTextField(
                value = gatewayUrl,
                onValueChange = { gatewayUrl = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("JERO gateway HTTPS URL") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, capitalization = KeyboardCapitalization.None)
            )
            OutlinedTextField(
                value = email,
                onValueChange = { email = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("JERO account email") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, capitalization = KeyboardCapitalization.None)
            )
            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Password") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, capitalization = KeyboardCapitalization.None)
            )
            Button(
                onClick = {
                    scope.launch {
                        busy = true
                        authMessage = "Signing in securely…"
                        val result = runCatching {
                            val auth = SupabaseAuthClient(
                                context,
                                SupabaseAuthConfig(projectUrl, publicKey)
                            )
                            val gateway = NeuralGatewayConfig(baseUrl = gatewayUrl).validated()
                            withContext(Dispatchers.IO) {
                                auth.signInWithPassword(email, password)
                            }
                            preferences.edit()
                                .putString("project_url", projectUrl.trim())
                                .putString("public_key", publicKey.trim())
                                .putString("gateway_url", gateway.baseUrl)
                                .apply()
                            auth to NeuralGatewayProvider(gateway, auth::getValidAccessToken)
                        }
                        result.onSuccess { (auth, provider) ->
                            authClient = auth
                            gatewayProvider = provider
                            password = ""
                            authMessage = "Signed in successfully. The AI gateway must be deployed and configured before online reasoning and embeddings can work."
                        }.onFailure {
                            authMessage = it.message ?: "Could not connect. Check the settings and try again."
                        }
                        busy = false
                    }
                },
                enabled = !busy && projectUrl.isNotBlank() && publicKey.isNotBlank() &&
                    gatewayUrl.isNotBlank() && email.isNotBlank() && password.isNotBlank(),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(if (busy) "Connecting…" else "Connect JERO account")
            }
            if (gatewayProvider != null) {
                TextButton(
                    onClick = {
                        authClient?.signOutLocally()
                        authClient = null
                        gatewayProvider = null
                        answer = ""
                        authMessage = "Signed out. Local knowledge remains on this device."
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Sign out of online AI") }
            }
            Text(authMessage, style = MaterialTheme.typography.bodySmall)

            Spacer(Modifier.height(4.dp))
            Text("ASK JERO", fontWeight = FontWeight.SemiBold)
            OutlinedTextField(
                value = prompt,
                onValueChange = { prompt = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Ask a question") },
                minLines = 2,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences)
            )
            Button(
                onClick = {
                    scope.launch {
                        busy = true
                        answer = "JERO is thinking…"
                        val response = runCatching {
                            withContext(Dispatchers.IO) { core.answer(prompt) }
                        }
                        answer = response.getOrNull()
                            ?: response.exceptionOrNull()?.message
                            ?: "Online reasoning is not connected yet. Your local memory is still available."
                        busy = false
                    }
                },
                enabled = !busy && prompt.isNotBlank() && gatewayProvider != null,
                modifier = Modifier.fillMaxWidth()
            ) { Text("Ask online intelligence") }
            if (answer.isNotBlank()) {
                Text(answer, style = MaterialTheme.typography.bodyMedium)
            }

            Spacer(Modifier.height(4.dp))
            Text("LOCAL KNOWLEDGE MEMORY", fontWeight = FontWeight.SemiBold)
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
                    scope.launch {
                        busy = true
                        val saved = runCatching {
                            withContext(Dispatchers.IO) { core.remember(title, content) }
                        }
                        saved.onSuccess {
                            title = ""
                            content = ""
                            storedCount = withContext(Dispatchers.IO) { core.status().storedNodeCount }
                            authMessage = "Knowledge saved on this device."
                        }.onFailure {
                            authMessage = it.message ?: "Could not save this knowledge."
                        }
                        busy = false
                    }
                },
                enabled = !busy && title.isNotBlank() && content.isNotBlank(),
                modifier = Modifier.fillMaxWidth()
            ) { Text("Add to neural memory") }

            Text("RECALL KNOWLEDGE", fontWeight = FontWeight.SemiBold)
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Search the knowledge store") },
                singleLine = true
            )
            Button(
                onClick = {
                    scope.launch {
                        busy = true
                        results = withContext(Dispatchers.IO) { core.recall(query) }
                        busy = false
                    }
                },
                enabled = !busy && query.isNotBlank(),
                modifier = Modifier.fillMaxWidth()
            ) { Text("Search memory") }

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
                        TextButton(onClick = {
                            scope.launch {
                                withContext(Dispatchers.IO) { core.forget(result.node.id) }
                                storedCount = withContext(Dispatchers.IO) { core.status().storedNodeCount }
                                results = results.filterNot { it.node.id == result.node.id }
                                authMessage = "Knowledge node deleted."
                            }
                        }) { Text("Delete") }
                    }
                }
            }
        }
    }
}
