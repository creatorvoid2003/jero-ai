package com.jeroai.assistant.core

import java.net.URI

/**
 * Public connection settings for JERO's provider-neutral AI gateway.
 * Provider API keys belong only on the gateway server, never in this app.
 */
data class NeuralGatewayConfig(
    val baseUrl: String,
    val chatModel: String = "default",
    val embeddingModel: String = "default",
    val connectTimeoutMillis: Int = 10_000,
    val readTimeoutMillis: Int = 60_000
) {
    fun validated(): NeuralGatewayConfig {
        val normalized = baseUrl.trim().trimEnd('/')
        val parsed = runCatching { URI(normalized) }.getOrNull()
        require(
            parsed != null &&
                parsed.scheme.equals("https", ignoreCase = true) &&
                !parsed.host.isNullOrBlank() &&
                parsed.userInfo == null &&
                parsed.query == null &&
                parsed.fragment == null
        ) { "Use a valid HTTPS gateway URL without credentials, query or fragment." }
        require(chatModel.isNotBlank()) { "Chat model cannot be blank." }
        require(embeddingModel.isNotBlank()) { "Embedding model cannot be blank." }
        return copy(baseUrl = normalized)
    }
}

object NeuralGatewayContract {
    const val CHAT_PATH = "/v1/chat/completions"
    const val EMBEDDINGS_PATH = "/v1/embeddings"
}
