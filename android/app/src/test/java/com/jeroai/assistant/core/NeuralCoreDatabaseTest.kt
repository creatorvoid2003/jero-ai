package com.jeroai.assistant.core

import android.content.ContentValues
import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.assertNull
import org.junit.Assert.assertNotNull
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
}
