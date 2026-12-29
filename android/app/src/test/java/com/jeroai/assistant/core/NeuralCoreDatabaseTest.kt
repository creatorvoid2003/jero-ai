package com.jeroai.assistant.core

import android.content.ContentValues
import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.assertNull
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class NeuralCoreDatabaseTest {

    @Test
    fun corruptedNonFiniteStoredVectorIsDiscardedOnRead() {
        val context = RuntimeEnvironment.getApplication()
        context.deleteDatabase("jero_neural_core.db")
        val database = NeuralCoreDatabase(context)
        try {
            val now = System.currentTimeMillis()
            val node = KnowledgeNode(
                id = "vector-test",
                title = "Vector test",
                content = "Stored vector validation",
                kind = KnowledgeKind.FACT,
                tags = emptyList(),
                source = "test",
                confidence = 1f,
                createdAt = now,
                updatedAt = now,
                embedding = floatArrayOf(1f, 0f)
            )
            database.save(node)
            assertNotNull(database.get(node.id)?.embedding)

            val corrupted = ByteBuffer.allocate(8)
                .order(ByteOrder.LITTLE_ENDIAN)
                .putFloat(Float.NaN)
                .putFloat(1f)
                .array()
            val values = ContentValues().apply { put("embedding", corrupted) }
            database.writableDatabase.update(
                "knowledge_nodes",
                values,
                "id = ?",
                arrayOf(node.id)
            )

            assertNull(database.get(node.id)?.embedding)
        } finally {
            database.close()
            context.deleteDatabase("jero_neural_core.db")
        }
    }
    @Test
    fun keysetPagingVisitsEveryNodeAcrossSmallPages() {
        val context = RuntimeEnvironment.getApplication()
        context.deleteDatabase("jero_neural_core.db")
        val database = NeuralCoreDatabase(context)
        try {
            repeat(7) { index ->
                val now = 1_000L + index
                database.save(
                    KnowledgeNode(
                        id = "page-$index",
                        title = "Page $index",
                        content = "Paging test node $index",
                        kind = KnowledgeKind.FACT,
                        tags = emptyList(),
                        source = "test",
                        confidence = 1f,
                        createdAt = now,
                        updatedAt = now,
                        embedding = null
                    )
                )
            }

            val visited = mutableListOf<String>()
            database.forEachNodePage(pageSize = 2) { visited.add(it.id) }

            assertEquals(7, visited.size)
            assertEquals(7, visited.distinct().size)
            assertTrue(visited.containsAll((0..6).map { "page-$it" }))
        } finally {
            database.close()
            context.deleteDatabase("jero_neural_core.db")
        }
    }

    @Test
    fun fullTextIndexFindsAndRemovesMatchingMemory() {
        val context = RuntimeEnvironment.getApplication()
        context.deleteDatabase("jero_neural_core.db")
        val database = NeuralCoreDatabase(context)
        try {
            val now = System.currentTimeMillis()
            val node = KnowledgeNode(
                id = "fts-kampala",
                title = "Kampala learning plan",
                content = "Remember the science project notes",
                kind = KnowledgeKind.FACT,
                tags = listOf("school"),
                source = "test",
                confidence = 1f,
                createdAt = now,
                updatedAt = now,
                embedding = null
            )
            database.save(node)

            assertEquals(listOf(node.id), database.lexicalCandidates("Kampala").map { it.id })
            assertTrue(database.lexicalCandidates("science").any { it.id == node.id })

            database.save(node.copy(title = "Updated robotics plan", content = "Build a small rover"))
            assertTrue(database.lexicalCandidates("Kampala").isEmpty())
            assertEquals(listOf(node.id), database.lexicalCandidates("robotics").map { it.id })

            assertTrue(database.deleteNode(node.id))
            assertTrue(database.lexicalCandidates("Kampala").isEmpty())
        } finally {
            database.close()
            context.deleteDatabase("jero_neural_core.db")
        }
    }

}
