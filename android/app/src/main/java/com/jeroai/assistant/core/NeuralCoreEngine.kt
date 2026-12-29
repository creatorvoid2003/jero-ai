package com.jeroai.assistant.core

import android.content.Context
import java.util.UUID
import java.util.PriorityQueue
import kotlin.math.sqrt

/**
 * Local-first knowledge and retrieval engine.
 *
 * It stores real records on-device. Embeddings and language-model reasoning are
 * supplied through adapters; the core never pretends that a model is present
 * when no provider has been connected.
 */
class NeuralCoreEngine(
    context: Context,
    private val embeddingProvider: EmbeddingProvider? = null,
    private val reasoningProvider: ReasoningProvider? = null
) : AutoCloseable {

    private val database = NeuralCoreDatabase(context)
    private val vectorIndex: VectorSearchIndex = RandomProjectionVectorIndex().also { index ->
        // Rebuild incrementally from bounded database pages without retaining a
        // second full copy of every stored embedding in memory.
        index.clear()
        database.forEachNodePage(pageSize = 256) { node ->
            node.embedding?.let { index.upsert(node.id, it) }
        }
    }

    fun remember(
        title: String,
        content: String,
        kind: KnowledgeKind = KnowledgeKind.FACT,
        tags: List<String> = emptyList(),
        source: String = "user",
        confidence: Float = 1.0f
    ): KnowledgeNode {
        require(title.isNotBlank()) { "A knowledge node needs a title." }
        require(content.isNotBlank()) { "A knowledge node needs content." }
        val cleanContent = content.trim()
        val vector = embeddingProvider?.let { provider ->
            runCatching { provider.embed("$title\n$cleanContent") }.getOrNull()
                ?.takeIf { it.isNotEmpty() && it.all(Float::isFinite) }
        }
        val now = System.currentTimeMillis()
        val node = KnowledgeNode(
            id = UUID.randomUUID().toString(),
            title = title.trim(),
            content = cleanContent,
            kind = kind,
            tags = tags.map(String::trim).filter(String::isNotEmpty).distinct(),
            source = source,
            confidence = confidence.coerceIn(0f, 1f),
            createdAt = now,
            updatedAt = now,
            embedding = vector
        )
        database.save(node)
        vector?.let { vectorIndex.upsert(node.id, it) }
        return node
    }

    fun update(node: KnowledgeNode) {
        require(node.id.isNotBlank()) { "A knowledge node needs an id." }
        require(node.title.isNotBlank()) { "A knowledge node needs a title." }
        require(node.content.isNotBlank()) { "A knowledge node needs content." }
        val safeEmbedding = node.embedding?.takeIf { vector ->
            vector.isNotEmpty() && vector.all(Float::isFinite)
        }
        val normalized = node.copy(
                title = node.title.trim(),
                content = node.content.trim(),
                tags = node.tags.map(String::trim).filter(String::isNotEmpty).distinct(),
                source = node.source.trim().ifBlank { "user" },
                confidence = node.confidence.coerceIn(0f, 1f),
                updatedAt = System.currentTimeMillis(),
                embedding = safeEmbedding
            )
        database.save(normalized)
        if (safeEmbedding == null) vectorIndex.remove(node.id)
        else vectorIndex.upsert(node.id, safeEmbedding)
    }

    fun get(id: String): KnowledgeNode? = database.get(id)

    fun forget(id: String): Boolean {
        val deleted = database.deleteNode(id)
        if (deleted) vectorIndex.remove(id)
        return deleted
    }

    /**
     * Uses cosine similarity when both stored and query embeddings are available.
     * Otherwise falls back to transparent lexical matching, not fabricated vectors.
     */
    fun recall(query: String, limit: Int = 8): List<RetrievedNode> {
        if (query.isBlank()) return emptyList()
        val queryVector = embeddingProvider?.let {
            runCatching { it.embed(query) }.getOrNull()
                ?.takeIf { vector -> vector.isNotEmpty() && vector.all(Float::isFinite) }
        }
        val terms = query.lowercase()
            .split(Regex("[^\\p{L}\\p{N}]+"))
            .filter { it.length > 1 }
            .toSet()

        val resultLimit = limit.coerceIn(1, 50)
        // Keep only the strongest matches in memory. Without embeddings,
        // use the SQLite FTS index so lexical recall avoids a full table scan.
        val best = PriorityQueue<RetrievedNode>(compareBy { it.score })
        fun consider(node: KnowledgeNode, score: Float) {
            if (score > 0f) {
                best.add(RetrievedNode(node, score))
                if (best.size > resultLimit) best.poll()
            }
        }
        if (queryVector == null) {
            database.lexicalCandidates(query, limit = 1000).forEach { node ->
                consider(node, lexicalScore(node, terms))
            }
        } else {
            // LSH narrows semantic candidates; cosine similarity provides
            // the final exact ranking. If no bucket matches, preserve correctness
            // with the bounded-memory exact scan fallback.
            val candidateIds = vectorIndex.candidates(queryVector, limit = 2000)
            // A very small candidate set is a warning that the hash buckets may
            // have missed useful neighbours. Fall back to exact paged scoring
            // rather than returning an under-filled or misleading result list.
            val minimumCandidateCount = minOf(resultLimit * 4, vectorIndex.indexedCount())
            if (candidateIds.isNotEmpty() && candidateIds.size >= minimumCandidateCount) {
                candidateIds.forEach { id ->
                    database.get(id)?.let { node ->
                        val vector = node.embedding
                        val score = if (vector != null && queryVector.size == vector.size) {
                            cosine(queryVector, vector)
                        } else {
                            lexicalScore(node, terms)
                        }
                        consider(node, score)
                    }
                }
            } else {
                database.forEachNodePage(pageSize = 256) { node ->
                    val vector = node.embedding
                    val score = if (vector != null && queryVector.size == vector.size) {
                        cosine(queryVector, vector)
                    } else {
                        lexicalScore(node, terms)
                    }
                    consider(node, score)
                }
            }
        }
        return best.toList().sortedByDescending { it.score }
    }

    fun answer(prompt: String): String? {
        if (prompt.isBlank()) return null
        val context = recall(prompt, 8)
        return reasoningProvider?.generate(prompt, context)
    }

    fun recordFeedback(nodeId: String?, rating: Int, note: String = "") {
        database.saveFeedback(
            CoreFeedback(
                id = UUID.randomUUID().toString(),
                nodeId = nodeId,
                rating = rating.coerceIn(-1, 1),
                note = note.trim()
            )
        )
    }

    fun status(): CoreStatus = CoreStatus(
        storedNodeCount = database.count(),
        vectorNodeCount = database.vectorCount(),
        logicalTarget = NeuralCoreCapacity.initialLogicalTarget.toString(),
        growthPolicy = NeuralCoreCapacity.growthPolicy,
        embeddingProviderAvailable = embeddingProvider != null,
        reasoningProviderAvailable = reasoningProvider != null
    )

    override fun close() = database.close()

    private fun lexicalScore(node: KnowledgeNode, terms: Set<String>): Float {
        if (terms.isEmpty()) return 0f
        val title = node.title.lowercase()
        val content = node.content.lowercase()
        val tags = node.tags.joinToString(" ").lowercase()
        var score = 0f
        terms.forEach { term ->
            if (title.contains(term)) score += 3f
            if (tags.contains(term)) score += 2f
            if (content.contains(term)) score += 1f
        }
        return score / (terms.size * 3f)
    }

    private fun cosine(a: FloatArray, b: FloatArray): Float {
        if (a.isEmpty() || a.size != b.size) return 0f
        var dot = 0.0
        var normA = 0.0
        var normB = 0.0
        for (i in a.indices) {
            dot += a[i].toDouble() * b[i].toDouble()
            normA += a[i].toDouble() * a[i].toDouble()
            normB += b[i].toDouble() * b[i].toDouble()
        }
        if (normA == 0.0 || normB == 0.0) return 0f
        return (dot / (sqrt(normA) * sqrt(normB))).toFloat().coerceIn(-1f, 1f)
    }
}
