package com.jeroai.assistant.core

import java.math.BigInteger

/**
 * Logical knowledge-node target. This is a design ceiling, not provisioned
 * storage or a claim that nodes already exist. The architecture may grow past it.
 */
object NeuralCoreCapacity {
    val initialLogicalTarget: BigInteger = BigInteger("1000000000000000000000")
    const val growthPolicy: String = "UNBOUNDED_BY_DESIGN"
}

enum class KnowledgeKind {
    FACT, NOTE, DOCUMENT, CONVERSATION, PROCEDURE, CONCEPT, FEEDBACK
}

data class KnowledgeNode(
    val id: String,
    val title: String,
    val content: String,
    val kind: KnowledgeKind = KnowledgeKind.FACT,
    val tags: List<String> = emptyList(),
    val source: String = "user",
    val confidence: Float = 1.0f,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = createdAt,
    val embedding: FloatArray? = null
)

data class RetrievedNode(
    val node: KnowledgeNode,
    val score: Float
)

data class CoreFeedback(
    val id: String,
    val nodeId: String?,
    val rating: Int,
    val note: String,
    val createdAt: Long = System.currentTimeMillis()
)

data class CoreStatus(
    val storedNodeCount: Long,
    val vectorNodeCount: Long,
    val logicalTarget: String,
    val growthPolicy: String,
    val embeddingProviderAvailable: Boolean,
    val reasoningProviderAvailable: Boolean
)

interface EmbeddingProvider {
    /** Return a stable, finite vector for text, or null when unavailable. */
    fun embed(text: String): FloatArray?
}

interface ReasoningProvider {
    /** Connect a real language model here. Null means no model response is available. */
    fun generate(prompt: String, retrievedContext: List<RetrievedNode>): String?
}
