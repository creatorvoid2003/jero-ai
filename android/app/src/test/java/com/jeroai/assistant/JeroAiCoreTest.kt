package com.jeroai.assistant

import org.junit.Assert.*
import org.junit.Test

class JeroAiCoreTest {
    @Test fun sendsBoundedConversationAndContextToModel() {
        var captured: AiModelInput? = null
        val core = JeroAiCore(AiModelAdapter { input -> captured = input; "RSI compares average gains and losses." })
        val result = core.ask("Explain RSI", AiContext(topic = "Indicators", verifiedFacts = listOf("RSI is a momentum oscillator.")))
        assertTrue(result is AiCoreResult.Answer)
        assertEquals("Explain RSI", captured?.userMessage)
        assertEquals(3, captured?.context?.verifiedFacts?.size)
        assertTrue(captured?.context?.verifiedFacts?.any { it.contains("not independently verified") } == true)
        assertTrue(captured?.context?.verifiedFacts?.any { it.contains("No current market-data timestamp") } == true)
        assertTrue(captured?.systemInstruction?.contains("Do not issue buy/sell signals") == true)
    }

    @Test fun rejectsEmptyAndOversizedPromptsWithoutCallingModel() {
        var calls = 0
        val core = JeroAiCore(AiModelAdapter { calls++; "A safe explanation." })
        assertTrue(core.ask(" ").isRejected())
        assertTrue(core.ask("x".repeat(4_001)).isRejected())
        assertEquals(0, calls)
    }

    @Test fun blocksActionableTradeInstructionsFromModelOutput() {
        val core = JeroAiCore(AiModelAdapter { "BUY now at 1.2345" })
        val result = core.ask("Explain the market")
        assertTrue(result is AiCoreResult.Rejected)
    }

    @Test fun acceptsEducationalExplanationAndStoresBoundedHistory() {
        val memory = BoundedAiMemoryStore(4)
        val core = JeroAiCore(AiModelAdapter { "A moving average smooths historical prices." }, memory)
        assertTrue(core.ask("What is a moving average?") is AiCoreResult.Answer)
        assertEquals(2, memory.recent().size)
        core.clearConversation()
        assertTrue(memory.recent().isEmpty())
    }

    @Test fun memoryRemainsWithinConfiguredCapacity() {
        val memory = BoundedAiMemoryStore(4)
        repeat(6) { memory.append(AiTurn(AiTurnRole.USER, "Question $it")) }
        assertEquals(4, memory.recent().size)
        assertEquals("Question 2", memory.recent().first().content)
        assertEquals("Question 5", memory.recent().last().content)
    }

    @Test fun handlesModelFailureAndEmptyOutput() {
        assertTrue(JeroAiCore(AiModelAdapter { throw IllegalStateException() }).ask("Explain spread") is AiCoreResult.Rejected)
        assertTrue(JeroAiCore(AiModelAdapter { " " }).ask("Explain spread") is AiCoreResult.Rejected)
    }

    private fun AiCoreResult.isRejected() = this is AiCoreResult.Rejected
}
