package com.jeroai.assistant.core

import java.util.PriorityQueue
import java.util.Random

/**
 * Candidate-generation contract for local vector retrieval.
 * Implementations may be approximate; callers must rerank candidates.
 */
interface VectorSearchIndex {
    fun upsert(nodeId: String, vector: FloatArray)
    fun remove(nodeId: String)
    fun candidates(query: FloatArray, limit: Int = 2000): List<String>
    fun rebuild(vectors: Sequence<Pair<String, FloatArray>>)
    fun clear()
    fun indexedCount(): Int
}

/**
 * Multi-table random-hyperplane LSH index.
 *
 * Each table hashes a vector by the signs of deterministic random projections.
 * Similar vectors have a higher probability of sharing a bucket. This is an
 * in-process index reconstructed from SQLite embeddings when the engine starts;
 * it is not a persistent source of truth. Exact cosine reranking remains required.
 */
internal class RandomProjectionVectorIndex(
    private val tableCount: Int = 12,
    private val bitsPerTable: Int = 10
) : VectorSearchIndex {
    private data class Bucket(val table: Int, val signature: Long)

    private val buckets = HashMap<Bucket, MutableSet<String>>()
    private val nodeBuckets = HashMap<String, List<Bucket>>()
    private val nodeDimensions = HashMap<String, Int>()

    init {
        require(tableCount in 1..32)
        require(bitsPerTable in 1..20)
    }

    @Synchronized
    override fun upsert(nodeId: String, vector: FloatArray) {
        // Reject invalid replacements before removing an existing entry. A
        // malformed update must not silently erase the last valid vector.
        if (nodeId.isBlank() || vector.isEmpty() || vector.any { !it.isFinite() }) return
        remove(nodeId)
        val keys = signatures(vector).mapIndexed { table, signature ->
            Bucket(table, signature)
        }
        keys.forEach { key -> buckets.getOrPut(key) { LinkedHashSet() }.add(nodeId) }
        nodeBuckets[nodeId] = keys
        nodeDimensions[nodeId] = vector.size
    }

    @Synchronized
    override fun remove(nodeId: String) {
        nodeBuckets.remove(nodeId)?.forEach { key ->
            buckets[key]?.let { ids ->
                ids.remove(nodeId)
                if (ids.isEmpty()) buckets.remove(key)
            }
        }
        nodeDimensions.remove(nodeId)
    }

    @Synchronized
    override fun candidates(query: FloatArray, limit: Int): List<String> {
        if (query.isEmpty() || query.any { !it.isFinite() } || limit <= 0) return emptyList()
        val votes = HashMap<String, Int>()
        val querySignatures = signatures(query)
        for (table in querySignatures.indices) {
            val signature = querySignatures[table]
            // Probe the exact bucket plus every one-bit neighbour. A small
            // angular change can flip one projection sign; neighbouring-bucket
            // probes recover those candidates without scanning the full index.
            fun countBucket(probe: Long) {
                buckets[Bucket(table, probe)]?.forEach { id ->
                    if (nodeDimensions[id] == query.size) {
                        votes[id] = (votes[id] ?: 0) + 1
                    }
                }
            }
            countBucket(signature)
            for (bit in 0 until bitsPerTable) {
                countBucket(signature xor (1L shl bit))
            }
        }
        // Keep only the requested best candidates while collecting votes.
        // This avoids sorting a potentially large bucket union when the caller
        // needs only a small reranking window.
        data class CandidateVote(val id: String, val votes: Int)
        val candidateLimit = limit.coerceAtMost(10000)
        val candidateOrder =
            compareBy<CandidateVote> { it.votes }.thenByDescending { it.id }
        val best = PriorityQueue(candidateOrder)
        votes.forEach { (id, count) ->
            val candidate = CandidateVote(id, count)
            if (best.size < candidateLimit) {
                best.add(candidate)
            } else if (candidateOrder.compare(candidate, best.peek()) > 0) {
                best.poll()
                best.add(candidate)
            }
        }
        // Stable ID tie-breaking makes capped results reproducible regardless
        // of insertion order or hash-map iteration order.
        return best.toList()
            .sortedWith(compareByDescending<CandidateVote> { it.votes }.thenBy { it.id })
            .map { it.id }
    }

    @Synchronized
    override fun rebuild(vectors: Sequence<Pair<String, FloatArray>>) {
        clear()
        vectors.forEach { (id, vector) -> upsert(id, vector) }
    }

    @Synchronized
    override fun clear() {
        buckets.clear()
        nodeBuckets.clear()
        nodeDimensions.clear()
    }

    @Synchronized
    override fun indexedCount(): Int = nodeBuckets.size

    // Hyperplanes are generated once per embedding dimension. Reusing them
    // avoids constructing tableCount * bitsPerTable Random instances for every
    // insert and query while keeping signatures deterministic across restarts.
    private val projectionCache = HashMap<Int, Array<Array<FloatArray>>>()

    private fun signatures(vector: FloatArray): List<Long> {
        val projections = projectionCache.getOrPut(vector.size) {
            Array(tableCount) { table ->
                Array(bitsPerTable) { bit ->
                    val random = Random(
                        0x4A45524F4C53484CL xor
                            (vector.size.toLong() shl 32) xor
                            (table.toLong() shl 16) xor bit.toLong()
                    )
                    FloatArray(vector.size) {
                        (random.nextDouble() * 2.0 - 1.0).toFloat()
                    }
                }
            }
        }
        return (0 until tableCount).map { table ->
            var signature = 0L
            for (bit in 0 until bitsPerTable) {
                val weights = projections[table][bit]
                var dot = 0.0
                for (index in vector.indices) {
                    dot += vector[index].toDouble() * weights[index].toDouble()
                }
                if (dot >= 0.0) signature = signature or (1L shl bit)
            }
            signature
        }
    }
}
