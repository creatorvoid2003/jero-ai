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
}
