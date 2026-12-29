package com.jeroai.assistant.core

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import org.json.JSONArray
import java.nio.ByteBuffer
import java.nio.ByteOrder

internal class NeuralCoreDatabase(context: Context) :
    SQLiteOpenHelper(context.applicationContext, DATABASE_NAME, null, DATABASE_VERSION) {

    override fun onCreate(db: SQLiteDatabase) {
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
        db.execSQL("CREATE INDEX idx_nodes_kind ON knowledge_nodes(kind)")
        db.execSQL("CREATE INDEX idx_nodes_updated ON knowledge_nodes(updated_at DESC, id DESC)")
        createTokenIndex(db)
        db.execSQL(
            """CREATE TABLE core_feedback (
                id TEXT PRIMARY KEY NOT NULL,
                node_id TEXT,
                rating INTEGER NOT NULL,
                note TEXT NOT NULL,
                created_at INTEGER NOT NULL
            )""".trimIndent()
        )
        db.execSQL("CREATE INDEX idx_feedback_node ON core_feedback(node_id)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) createSearchIndex(db)
        if (oldVersion < 3) {
            db.execSQL("DROP TRIGGER IF EXISTS knowledge_nodes_ai")
            db.execSQL("DROP TRIGGER IF EXISTS knowledge_nodes_au")
            db.execSQL("DROP TRIGGER IF EXISTS knowledge_nodes_ad")
            db.execSQL("DROP TABLE IF EXISTS knowledge_nodes_fts")
            createTokenIndex(db)
            db.rawQuery("SELECT id, title, content, tags FROM knowledge_nodes", null).use { cursor ->
                while (cursor.moveToNext()) {
                    val tags = runCatching { JSONArray(cursor.getString(3)).join(",") }.getOrDefault("")
                    replaceIndexedTerms(db, cursor.getString(0), cursor.getString(1), cursor.getString(2), tags)
                }
            }
        }
    }

    private fun createSearchIndex(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE VIRTUAL TABLE IF NOT EXISTS knowledge_nodes_fts " +
                "USING fts4(node_id, title, content, tags)"
        )
        // FTS writes are synchronized explicitly in save(); keeping INSERT/UPDATE
        // triggers as well can leave stale rows on some Android SQLite builds.
        db.execSQL("DROP TRIGGER IF EXISTS knowledge_nodes_ai")
        db.execSQL(
            """CREATE TRIGGER IF NOT EXISTS knowledge_nodes_ad AFTER DELETE ON knowledge_nodes BEGIN
                DELETE FROM knowledge_nodes_fts WHERE node_id = old.id;
            END""".trimIndent()
        )
        db.execSQL("DROP TRIGGER IF EXISTS knowledge_nodes_au")
        db.execSQL(
            """INSERT INTO knowledge_nodes_fts(node_id, title, content, tags)
                SELECT id, title, content, tags FROM knowledge_nodes
                WHERE NOT EXISTS (SELECT 1 FROM knowledge_nodes_fts)""".trimIndent()
        )
    }

    private fun createTokenIndex(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE IF NOT EXISTS knowledge_node_terms (
                node_id TEXT NOT NULL,
                term TEXT NOT NULL,
                PRIMARY KEY(node_id, term)
            )""".trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_node_terms_term ON knowledge_node_terms(term)")
        db.execSQL(
            """CREATE TRIGGER IF NOT EXISTS knowledge_nodes_terms_ad AFTER DELETE ON knowledge_nodes BEGIN
                DELETE FROM knowledge_node_terms WHERE node_id = old.id;
            END""".trimIndent()
        )
    }

    private fun tokenize(value: String): List<String> =
        value.lowercase().split(Regex("[^\\\\p{L}\\\\p{N}]+"))
            .filter { it.length > 1 }.distinct()

    private fun replaceIndexedTerms(
        db: SQLiteDatabase, id: String, title: String, content: String, tags: String
    ) {
        db.delete("knowledge_node_terms", "node_id = ?", arrayOf(id))
        tokenize("$title $content $tags").forEach { term ->
            val values = ContentValues().apply {
                put("node_id", id)
                put("term", term)
            }
            db.insertWithOnConflict(
                "knowledge_node_terms", null, values, SQLiteDatabase.CONFLICT_IGNORE
            )
        }
    }

    @Synchronized
    fun save(node: KnowledgeNode) {
        val values = ContentValues().apply {
            put("id", node.id)
            put("title", node.title)
            put("content", node.content)
            put("kind", node.kind.name)
            put("tags", JSONArray(node.tags).toString())
            put("source", node.source)
            put("confidence", node.confidence.coerceIn(0f, 1f))
            put("created_at", node.createdAt)
            put("updated_at", node.updatedAt)
            if (node.embedding == null) putNull("embedding")
            else put("embedding", encodeVector(node.embedding))
        }
        // Use a real UPDATE for existing rows so the FTS update trigger runs
        // reliably; REPLACE can bypass delete-trigger behavior on SQLite.
        val db = writableDatabase
        db.beginTransaction()
        try {
            val updated = db.update(
                "knowledge_nodes", values, "id = ?", arrayOf(node.id)
            )
            if (updated == 0) {
                db.insertOrThrow("knowledge_nodes", null, values)
            }
            replaceIndexedTerms(
                db, node.id, node.title, node.content, node.tags.joinToString(" ")
            )
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    @Synchronized
    fun get(id: String): KnowledgeNode? {
        readableDatabase.query(
            "knowledge_nodes", null, "id = ?", arrayOf(id),
            null, null, null, "1"
        ).use { cursor ->
            return if (cursor.moveToFirst()) cursor.toNode() else null
        }
    }

    @Synchronized
    fun all(limit: Int = 5000): List<KnowledgeNode> {
        val result = ArrayList<KnowledgeNode>()
        readableDatabase.query(
            "knowledge_nodes", null, null, null,
            null, null, "updated_at DESC", limit.coerceIn(1, 10000).toString()
        ).use { cursor ->
            while (cursor.moveToNext()) result.add(cursor.toNode())
        }
        return result
    }

    /**
     * Visits every node in bounded keyset pages. Memory use stays proportional to
     * pageSize rather than total database size, and the (updated_at, id) cursor
     * gives deterministic ordering without OFFSET scans.
     */
    @Synchronized
    fun forEachNodePage(pageSize: Int = 256, visit: (KnowledgeNode) -> Unit) {
        val safePageSize = pageSize.coerceIn(1, 1000)
        var lastUpdated: Long? = null
        var lastId: String? = null

        while (true) {
            val selection: String?
            val args: Array<String>?
            if (lastUpdated == null || lastId == null) {
                selection = null
                args = null
            } else {
                selection = "updated_at < ? OR (updated_at = ? AND id < ?)"
                args = arrayOf(lastUpdated.toString(), lastUpdated.toString(), lastId)
            }

            var pageCount = 0
            readableDatabase.query(
                "knowledge_nodes",
                null,
                selection,
                args,
                null,
                null,
                "updated_at DESC, id DESC",
                safePageSize.toString()
            ).use { cursor ->
                while (cursor.moveToNext()) {
                    val node = cursor.toNode()
                    lastUpdated = node.updatedAt
                    lastId = node.id
                    visit(node)
                    pageCount++
                }
            }
            if (pageCount < safePageSize) break
        }
    }

    @Synchronized
    fun lexicalCandidates(query: String, limit: Int = 1000): List<KnowledgeNode> {
        val terms = tokenize(query)
        if (terms.isEmpty()) return emptyList()
        val placeholders = terms.joinToString(",") { "?" }
        val result = ArrayList<KnowledgeNode>()
        readableDatabase.rawQuery(
            """SELECT DISTINCT n.* FROM knowledge_nodes n
                JOIN knowledge_node_terms t ON t.node_id = n.id
                WHERE t.term IN ($placeholders)
                ORDER BY n.updated_at DESC, n.id DESC LIMIT ?""".trimIndent(),
            (terms + limit.coerceIn(1, 5000).toString()).toTypedArray()
        ).use { cursor ->
            while (cursor.moveToNext()) result.add(cursor.toNode())
        }
        return result
    }

    @Synchronized
    fun deleteNode(id: String): Boolean =
        writableDatabase.delete("knowledge_nodes", "id = ?", arrayOf(id)) > 0

    @Synchronized
    fun count(): Long = readableDatabase.rawQuery(
        "SELECT COUNT(*) FROM knowledge_nodes", null
    ).use { cursor -> if (cursor.moveToFirst()) cursor.getLong(0) else 0L }

    @Synchronized
    fun vectorCount(): Long = readableDatabase.rawQuery(
        "SELECT COUNT(*) FROM knowledge_nodes WHERE embedding IS NOT NULL", null
    ).use { cursor -> if (cursor.moveToFirst()) cursor.getLong(0) else 0L }

    @Synchronized
    fun saveFeedback(feedback: CoreFeedback) {
        val values = ContentValues().apply {
            put("id", feedback.id)
            if (feedback.nodeId == null) putNull("node_id") else put("node_id", feedback.nodeId)
            put("rating", feedback.rating.coerceIn(-1, 1))
            put("note", feedback.note)
            put("created_at", feedback.createdAt)
        }
        writableDatabase.insertWithOnConflict(
            "core_feedback", null, values, SQLiteDatabase.CONFLICT_REPLACE
        )
    }

    private fun android.database.Cursor.toNode(): KnowledgeNode {
        val tagsJson = JSONArray(getString(getColumnIndexOrThrow("tags")))
        val tags = (0 until tagsJson.length()).map { tagsJson.optString(it) }
        val embeddingIndex = getColumnIndexOrThrow("embedding")
        val vector = if (isNull(embeddingIndex)) null else decodeVector(getBlob(embeddingIndex))
        return KnowledgeNode(
            id = getString(getColumnIndexOrThrow("id")),
            title = getString(getColumnIndexOrThrow("title")),
            content = getString(getColumnIndexOrThrow("content")),
            kind = runCatching {
                KnowledgeKind.valueOf(getString(getColumnIndexOrThrow("kind")))
            }.getOrDefault(KnowledgeKind.FACT),
            tags = tags,
            source = getString(getColumnIndexOrThrow("source")),
            confidence = getFloat(getColumnIndexOrThrow("confidence")),
            createdAt = getLong(getColumnIndexOrThrow("created_at")),
            updatedAt = getLong(getColumnIndexOrThrow("updated_at")),
            embedding = vector
        )
    }

    private fun encodeVector(vector: FloatArray): ByteArray {
        val buffer = ByteBuffer.allocate(vector.size * 4).order(ByteOrder.LITTLE_ENDIAN)
        vector.forEach { buffer.putFloat(if (it.isFinite()) it else 0f) }
        return buffer.array()
    }

    private fun decodeVector(bytes: ByteArray): FloatArray? {
        if (bytes.isEmpty() || bytes.size % 4 != 0) return null
        val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val vector = FloatArray(bytes.size / 4) { buffer.float }
        // Reject corrupted or legacy non-finite values instead of allowing them
        // to poison similarity scores throughout retrieval.
        return vector.takeIf { values -> values.all(Float::isFinite) }
    }

    companion object {
        private const val DATABASE_NAME = "jero_neural_core.db"
        private const val DATABASE_VERSION = 3
    }
}
