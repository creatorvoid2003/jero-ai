package com.jeroai.assistant.core

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class NeuralCoreEngineTest {
    private lateinit var engine: NeuralCoreEngine

    @Before
    fun setUp() {
        val context = RuntimeEnvironment.getApplication()
        context.deleteDatabase("jero_neural_core.db")
        engine = NeuralCoreEngine(context)
    }

    @After
    fun tearDown() {
        engine.close()
    }

    @Test
    fun rememberRecallUpdateAndForgetWorkLocally() {
        val saved = engine.remember(
            title = "Gateway authentication",
            content = "The gateway requires a valid Supabase access token.",
            tags = listOf("security", "gateway")
        )

        assertNotNull(engine.get(saved.id))
        assertEquals(1, engine.status().storedNodeCount)
        assertTrue(engine.recall("gateway access token").any { it.node.id == saved.id })

        engine.update(saved.copy(content = "Access tokens are validated by Supabase Auth."))
        assertEquals(
            "Access tokens are validated by Supabase Auth.",
            engine.get(saved.id)?.content
        )

        assertTrue(engine.forget(saved.id))
        assertNull(engine.get(saved.id))
        assertFalse(engine.forget(saved.id))
    }

    @Test
    fun updateRejectsBlankFieldsAndNormalizesNodeData() {
        val saved = engine.remember("Original", "Original content")
        assertThrows(IllegalArgumentException::class.java) {
            engine.update(saved.copy(title = " "))
        }
        assertThrows(IllegalArgumentException::class.java) {
            engine.update(saved.copy(content = " "))
        }

        engine.update(
            saved.copy(
                title = "  Updated title  ",
                content = "  Updated content  ",
                tags = listOf(" one ", "", "one"),
                source = "  ",
                confidence = 3f,
                embedding = floatArrayOf(Float.NaN)
            )
        )
        val updated = engine.get(saved.id)!!
        assertEquals("Updated title", updated.title)
        assertEquals("Updated content", updated.content)
        assertEquals(listOf("one"), updated.tags)
        assertEquals("user", updated.source)
        assertEquals(1f, updated.confidence)
        assertNull(updated.embedding)
    }

    @Test
    fun blankInputIsRejectedAndEmptyRecallIsSafe() {
        assertThrows(IllegalArgumentException::class.java) {
            engine.remember(" ", "content")
        }
        assertThrows(IllegalArgumentException::class.java) {
            engine.remember("title", " ")
        }
        assertTrue(engine.recall("   ").isEmpty())
        assertNull(engine.answer("   "))
    }

    @Test
    fun confidenceAndFeedbackRatingAreBounded() {
        val saved = engine.remember("Confidence", "Confidence is bounded.", confidence = 4f)
        assertEquals(1f, engine.get(saved.id)!!.confidence)

        engine.recordFeedback(saved.id, rating = 9, note = " useful ")
        assertEquals(1, engine.status().storedNodeCount.toInt())
    }
    @Test
    fun semanticRecallUsesFiniteEmbeddingsAndRanksClosestNode() {
        val provider = object : EmbeddingProvider {
            override fun embed(text: String): FloatArray? = when {
                text == "query" -> floatArrayOf(1f, 0f)
                text.startsWith("Alpha") -> floatArrayOf(1f, 0f)
                text.startsWith("Beta") -> floatArrayOf(0f, 1f)
                else -> null
            }
        }
        val semanticEngine = NeuralCoreEngine(
            RuntimeEnvironment.getApplication(),
            embeddingProvider = provider
        )
        try {
            val alpha = semanticEngine.remember("Alpha", "first item")
            semanticEngine.remember("Beta", "second item")

            val results = semanticEngine.recall("query")
            assertEquals(alpha.id, results.first().node.id)
            assertEquals(1f, results.first().score, 0.0001f)
            assertEquals(2L, semanticEngine.status().vectorNodeCount)
        } finally {
            semanticEngine.close()
        }
    }

    @Test
    fun recallFallsBackToLexicalMatchingWhenEmbeddingDimensionsChange() {
        val provider = object : EmbeddingProvider {
            override fun embed(text: String): FloatArray? = if (text == "gateway") {
                floatArrayOf(1f, 0f, 0f)
            } else {
                floatArrayOf(1f, 0f)
            }
        }
        val semanticEngine = NeuralCoreEngine(
            RuntimeEnvironment.getApplication(),
            embeddingProvider = provider
        )
        try {
            val saved = semanticEngine.remember(
                "Gateway",
                "Gateway validates user access tokens."
            )
            val results = semanticEngine.recall("gateway")
            assertTrue(results.any { it.node.id == saved.id })
        } finally {
            semanticEngine.close()
        }
    }


    @Test
    fun semanticIndexRebuildsFromPersistedEmbeddingsAfterEngineRestart() {
        engine.close()
        val context = RuntimeEnvironment.getApplication()
        val provider = object : EmbeddingProvider {
            override fun embed(text: String): FloatArray? = when {
                text == "restart query" -> floatArrayOf(1f, 0f, 0f)
                text.startsWith("Persistent") -> floatArrayOf(1f, 0f, 0f)
                text.startsWith("Unrelated") -> floatArrayOf(0f, 1f, 0f)
                else -> null
            }
        }

        engine = NeuralCoreEngine(context, embeddingProvider = provider)
        val saved = engine.remember("Persistent memory", "Survives an engine restart.")
        engine.remember("Unrelated memory", "A different semantic direction.")
        engine.close()

        // A new engine instance must reconstruct its in-memory LSH index from
        // the embedding blobs persisted in the SQLite source of truth.
        engine = NeuralCoreEngine(context, embeddingProvider = provider)
        val results = engine.recall("restart query")

        assertEquals(saved.id, results.first().node.id)
        assertEquals(1f, results.first().score, 0.0001f)
        assertEquals(2L, engine.status().vectorNodeCount)
    }

    @Test
    fun answerPassesRetrievedMemoryToReasoningProvider() {
        var receivedContext: List<RetrievedNode> = emptyList()
        val reasoning = object : ReasoningProvider {
            override fun generate(prompt: String, retrievedContext: List<RetrievedNode>): String {
                receivedContext = retrievedContext
                return "Answer based on saved knowledge."
            }
        }
        val reasoningEngine = NeuralCoreEngine(
            RuntimeEnvironment.getApplication(),
            reasoningProvider = reasoning
        )
        try {
            reasoningEngine.remember("Gateway", "A gateway validates access tokens.")
            assertEquals(
                "Answer based on saved knowledge.",
                reasoningEngine.answer("How does gateway validate tokens?")
            )
            assertEquals(1, receivedContext.size)
            assertEquals("Gateway", receivedContext.single().node.title)
        } finally {
            reasoningEngine.close()
        }
    }

}
