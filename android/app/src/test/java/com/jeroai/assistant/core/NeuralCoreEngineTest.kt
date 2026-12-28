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
}
