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

    @Test
    fun versionOneDatabaseMigratesExistingMemoriesIntoFullTextIndex() {
        val context = RuntimeEnvironment.getApplication()
        context.deleteDatabase("jero_neural_core.db")
        val legacy = object : android.database.sqlite.SQLiteOpenHelper(
            context, "jero_neural_core.db", null, 1
        ) {
            override fun onCreate(db: android.database.sqlite.SQLiteDatabase) {
                db.execSQL(
                    """CREATE TABLE knowledge_nodes (
                        id TEXT PRIMARY KEY NOT NULL,
                        title TEXT NOT NULL,
                        content TEXT NOT NULL,
                        kind TEXT NOT NULL,
                        tags TEXT NOT NULL,
                        source TEXT NOT NULL,
                        confidence REAL NOT NULL,
                        created_at INTEGER NOT NULL,
                        updated_at INTEGER NOT NULL,
                        embedding BLOB
                    )""".trimIndent()
                )
                db.execSQL(
                    """INSERT INTO knowledge_nodes
                        (id,title,content,kind,tags,source,confidence,created_at,updated_at,embedding)
                        VALUES ('legacy-1','Legacy migration note','Preserve old memories',
                        'FACT','[\"migration\"]','test',1.0,100,100,NULL)""".trimIndent()
                )
            }
            override fun onUpgrade(
                db: android.database.sqlite.SQLiteDatabase,
                oldVersion: Int,
                newVersion: Int
            ) = Unit
        }
        legacy.writableDatabase
        legacy.close()

        val upgraded = NeuralCoreDatabase(context)
        try {
            assertEquals(
                listOf("legacy-1"),
                upgraded.lexicalCandidates("migration").map { it.id }
            )
            assertEquals("Legacy migration note", upgraded.get("legacy-1")?.title)
        } finally {
            upgraded.close()
            context.deleteDatabase("jero_neural_core.db")
        }
    }

}
