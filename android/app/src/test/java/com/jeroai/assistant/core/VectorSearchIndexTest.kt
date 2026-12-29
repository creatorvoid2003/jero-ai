package com.jeroai.assistant.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VectorSearchIndexTest {
    @Test
    fun indexFindsMatchingVectorAndTracksUpdatesAndDeletes() {
        val index = RandomProjectionVectorIndex()
        val first = floatArrayOf(1f, 0f, 0f)
        val second = floatArrayOf(0f, 1f, 0f)

        index.upsert("alpha", first)
        index.upsert("beta", second)
        assertTrue(index.candidates(first).contains("alpha"))
        assertEquals(2, index.indexedCount())

        index.upsert("alpha", second)
        assertFalse(index.candidates(first).contains("alpha"))
        assertTrue(index.candidates(second).contains("alpha"))

        index.remove("beta")
        assertEquals(1, index.indexedCount())
        assertFalse(index.candidates(second).contains("beta"))
    }

    @Test
    fun rebuildRestoresCandidatesFromStoredVectors() {
        val index = RandomProjectionVectorIndex()
        index.upsert("stale", floatArrayOf(1f, 0f))
        index.rebuild(
            sequenceOf(
                "north" to floatArrayOf(1f, 0f),
                "south" to floatArrayOf(0f, 1f)
            )
        )

        assertEquals(2, index.indexedCount())
        assertFalse(index.candidates(floatArrayOf(1f, 0f)).contains("stale"))
        assertTrue(index.candidates(floatArrayOf(1f, 0f)).contains("north"))
    }

    @Test
    fun invalidVectorsAreIgnoredAndDimensionMismatchesAreFiltered() {
        val index = RandomProjectionVectorIndex()
        index.upsert("invalid", floatArrayOf(Float.NaN, 1f))
        index.upsert("two-d", floatArrayOf(1f, 0f))
        index.upsert("three-d", floatArrayOf(1f, 0f, 0f))

        assertEquals(2, index.indexedCount())
        assertTrue(index.candidates(floatArrayOf(1f, 0f)).contains("two-d"))
        assertFalse(index.candidates(floatArrayOf(1f, 0f)).contains("three-d"))
        assertTrue(index.candidates(floatArrayOf(Float.NaN, 0f)).isEmpty())
    }

    @Test
    fun nearbyVectorsShareCandidatesForSmallAngularDifference() {
        val index = RandomProjectionVectorIndex()
        val query = floatArrayOf(1f, 0f, 0f, 0f)
        val angle = Math.toRadians(5.0)
        val nearby = floatArrayOf(
            kotlin.math.cos(angle).toFloat(),
            kotlin.math.sin(angle).toFloat(),
            0f,
            0f
        )
        index.upsert("nearby", nearby)
        index.upsert("orthogonal", floatArrayOf(0f, 0f, 1f, 0f))

        assertTrue(index.candidates(query).contains("nearby"))
    }

    @Test
    fun approximateCandidatesMeasureRecallAgainstExactCosineTopK() {
        val index = RandomProjectionVectorIndex()
        val random = java.util.Random(7319L)
        val corpus = (0 until 240).associate { id ->
            id.toString() to FloatArray(32) {
                random.nextGaussian().toFloat()
            }
        }
        corpus.forEach { (id, vector) -> index.upsert(id, vector) }

        val query = corpus.getValue("17").copyOf()
        val exactTopK = corpus.entries
            .map { (id, vector) -> id to cosineForTest(query, vector) }
            .sortedByDescending { it.second }
            .take(10)
            .map { it.first }
        val candidates = index.candidates(query, limit = 2000).toSet()
        val recallAt10 = exactTopK.count { it in candidates }.toDouble() / exactTopK.size

        // The query's own vector must be present; a lower threshold leaves
        // room to measure approximate-index misses without claiming exactness.
        assertTrue("Recall@10 was $recallAt10", recallAt10 >= 0.5)
        assertTrue(candidates.contains("17"))
    }

    @Test
    fun recallRegressionGuardAtLargerCorpusSize() {
        val index = RandomProjectionVectorIndex()
        val random = java.util.Random(204812L)
        val corpus = (0 until 1024).associate { id ->
            id.toString() to FloatArray(32) { random.nextGaussian().toFloat() }
        }
        corpus.forEach { (id, vector) -> index.upsert(id, vector) }

        val query = corpus.getValue("731").copyOf()
        val exactTopK = corpus.entries
            .map { (id, vector) -> id to cosineForTest(query, vector) }
            .sortedByDescending { it.second }
            .take(10)
            .map { it.first }
        val candidates = index.candidates(query, limit = 2000).toSet()
        val recallAt10 = exactTopK.count { it in candidates }.toDouble() / exactTopK.size

        assertTrue("Recall@10 at 1,024 nodes was $recallAt10", recallAt10 >= 0.3)
        assertTrue(candidates.contains("731"))
        assertTrue(candidates.size < corpus.size)
    }

    @Test
    fun candidateSetRemainsBoundedAsCorpusGrowsTo4096Nodes() {
        val index = RandomProjectionVectorIndex()
        val random = java.util.Random(409612L)
        val corpus = (0 until 4096).associate { id ->
            id.toString() to FloatArray(32) { random.nextGaussian().toFloat() }
        }
        corpus.forEach { (id, vector) -> index.upsert(id, vector) }

        val query = corpus.getValue("2048").copyOf()
        val candidates = index.candidates(query, limit = 2000).toSet()

        assertTrue(candidates.contains("2048"))
        assertTrue("Candidate set unexpectedly large: ${candidates.size}", candidates.size < corpus.size)
        assertTrue("Candidate cap was not respected", candidates.size <= 2000)
    }

    @Test
    fun candidateLimitIsAppliedAfterVoteRanking() {
        val vectors = (0 until 80).associate { id ->
            id.toString() to FloatArray(24) { index ->
                kotlin.math.sin((id + 1) * (index + 3) * 0.17).toFloat()
            }
        }
        val index = RandomProjectionVectorIndex()
        vectors.forEach { (id, vector) -> index.upsert(id, vector) }

        val query = vectors.getValue("37")
        val one = index.candidates(query, limit = 1)
        val repeated = index.candidates(query, limit = 1)

        assertEquals(1, one.size)
        assertEquals("37", one.single())
        assertEquals(one, repeated)
    }


    @Test
    fun invalidReplacementDoesNotErasePreviouslyIndexedVector() {
        val index = RandomProjectionVectorIndex()
        val valid = floatArrayOf(1f, 0f, 0f)
        index.upsert("stable", valid)

        index.upsert("stable", floatArrayOf(Float.NaN, 0f, 0f))
        assertTrue(index.candidates(valid).contains("stable"))
        assertEquals(1, index.indexedCount())

        index.upsert("stable", floatArrayOf())
        assertTrue(index.candidates(valid).contains("stable"))
        assertEquals(1, index.indexedCount())
    }

    @Test
    fun indexSeparatesDimensionsAndReturnsSelfAcrossDimensions() {
        val index = RandomProjectionVectorIndex()
        val random = java.util.Random(881204L)
        val dimensions = listOf(8, 16, 32, 64)

        dimensions.forEachIndexed { dimensionIndex, dimension ->
            repeat(40) { item ->
                val vector = FloatArray(dimension) {
                    random.nextGaussian().toFloat()
                }
                index.upsert("d${dimensionIndex}-${item}", vector)
            }
        }

        dimensions.forEachIndexed { dimensionIndex, dimension ->
            val queryId = "d${dimensionIndex}-17"
            val query = FloatArray(dimension) { indexValue ->
                // Deterministic query with a strong match to the stored vector.
                random.nextGaussian().toFloat() + indexValue * 0.0001f
            }
            val stored = FloatArray(dimension) { query[it] }
            index.upsert(queryId, stored)

            val candidates = index.candidates(stored, limit = 200)
            assertTrue("Missing self-match for dimension $dimension", queryId in candidates)
            assertTrue(
                "Cross-dimension candidate returned for dimension $dimension",
                candidates.all { it.startsWith("d${dimensionIndex}-") }
            )
        }
    }


    @Test
    fun repeatedMutationsAndRebuildKeepIndexConsistent() {
        val index = RandomProjectionVectorIndex()
        val live = linkedMapOf<String, FloatArray>()

        repeat(300) { step ->
            val id = "node-${step % 37}"
            when {
                step % 11 == 0 -> {
                    index.remove(id)
                    live.remove(id)
                }
                step % 7 == 0 -> {
                    // Invalid replacements must leave the last valid entry intact.
                    index.upsert(id, floatArrayOf(Float.POSITIVE_INFINITY, 1f))
                }
                else -> {
                    val vector = FloatArray(24) { position ->
                        kotlin.math.sin((step + 1) * (position + 2) * 0.071).toFloat()
                    }
                    index.upsert(id, vector)
                    live[id] = vector
                }
            }

            assertEquals("Index count diverged at step $step", live.size, index.indexedCount())
            live.forEach { (liveId, vector) ->
                assertTrue(
                    "Live node $liveId missing at step $step",
                    index.candidates(vector, limit = 200).contains(liveId)
                )
            }
        }

        index.rebuild(live.map { (id, vector) -> id to vector }.asSequence())
        assertEquals(live.size, index.indexedCount())
        live.forEach { (id, vector) ->
            assertTrue("Node $id missing after rebuild", index.candidates(vector, 200).contains(id))
        }

        index.clear()
        assertEquals(0, index.indexedCount())
        assertTrue(index.candidates(floatArrayOf(1f, 0f)).isEmpty())
    }

    private fun cosineForTest(left: FloatArray, right: FloatArray): Double {
        var dot = 0.0
        var leftNorm = 0.0
        var rightNorm = 0.0
        for (i in left.indices) {
            dot += left[i].toDouble() * right[i].toDouble()
            leftNorm += left[i].toDouble() * left[i].toDouble()
            rightNorm += right[i].toDouble() * right[i].toDouble()
        }
        return dot / (kotlin.math.sqrt(leftNorm) * kotlin.math.sqrt(rightNorm))
    }


    @Test
    fun cappedCandidateSelectionIsStableAcrossInsertionOrder() {
        val random = java.util.Random(991L)
        val vectors = (0 until 120).associate { id ->
            id.toString() to FloatArray(16) { random.nextGaussian().toFloat() }
        }
        val first = RandomProjectionVectorIndex()
        val second = RandomProjectionVectorIndex()
        vectors.forEach { (id, vector) -> first.upsert(id, vector) }
        vectors.entries.toList().asReversed().forEach { (id, vector) ->
            second.upsert(id, vector)
        }

        val query = vectors.getValue("0")
        assertEquals(
            first.candidates(query, limit = 12),
            second.candidates(query, limit = 12)
        )
    }

}
