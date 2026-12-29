package com.jeroai.assistant

import java.time.Instant

/**
 * Educational orchestration layer. It does not place orders or produce trade signals.
 * A real model adapter must be supplied by a separately configured, trusted backend.
 */
enum class AiTurnRole { USER, ASSISTANT }

data class AiTurn(val role: AiTurnRole, val content: String, val createdAt: Instant = Instant.now())

data class AiContext(
    val topic: String? = null,
    val verifiedFacts: List<String> = emptyList(),
    val sourceLabel: String? = null,
    val observedAt: Instant? = null
)

interface AiMemoryStore {
    fun recent(limit: Int = 12): List<AiTurn>
    fun append(turn: AiTurn)
    fun clear()
}

/** Small bounded in-memory conversation store; it is cleared when the process is recreated. */
class BoundedAiMemoryStore(private val capacity: Int = 24) : AiMemoryStore {
    private val turns = ArrayDeque<AiTurn>()

    init { require(capacity in 2..200) }

    @Synchronized
    override fun recent(limit: Int): List<AiTurn> {
        require(limit >= 1)
        return turns.takeLast(minOf(limit, capacity))
    }

    @Synchronized
    override fun append(turn: AiTurn) {
        if (turn.content.isBlank()) return
        turns.addLast(turn.copy(content = turn.content.take(8_000)))
        while (turns.size > capacity) turns.removeFirst()
    }

    @Synchronized
    override fun clear() = turns.clear()
}

data class AiModelInput(
    val systemInstruction: String,
    val userMessage: String,
    val context: AiContext,
    val conversation: List<AiTurn>
)

fun interface AiModelAdapter {
    fun generate(input: AiModelInput): String
}

sealed class AiCoreResult {
    data class Answer(val text: String) : AiCoreResult()
    data class Rejected(val reason: String) : AiCoreResult()
}

/**
 * Coordinates bounded context, conversation memory and an injected model adapter.
 * The core intentionally has no network, broker, account or order-execution capability.
 */
class JeroAiCore(
    private val model: AiModelAdapter,
    private val memory: AiMemoryStore = BoundedAiMemoryStore()
) {
    fun ask(message: String, context: AiContext = AiContext()): AiCoreResult {
        val prompt = message.trim()
        if (prompt.isBlank()) return AiCoreResult.Rejected("Enter a question first.")
        if (prompt.length > 4_000) return AiCoreResult.Rejected("Keep questions under 4,000 characters.")
        if (context.verifiedFacts.size > 30 || context.verifiedFacts.any { it.length > 1_000 }) {
            return AiCoreResult.Rejected("The supplied learning context is too large.")
        }

        val reasoningPlan = AiReasoningPipeline.plan(
            evidence = context.verifiedFacts.mapIndexed { index, fact ->
                AiEvidence(sourceId = "context-$index", title = context.sourceLabel ?: "Supplied learning context", excerpt = fact)
            },
            marketDataObservedAt = context.observedAt
        )
        val preparedContext = context.copy(
            verifiedFacts = reasoningPlan.evidence.map { "${it.title}: ${it.excerpt}" } +
                reasoningPlan.evidenceDisclosure + reasoningPlan.marketDataDisclosure,
            sourceLabel = reasoningPlan.evidenceDisclosure
        )
        val input = AiModelInput(
            systemInstruction = SYSTEM_INSTRUCTION,
            userMessage = prompt,
            context = preparedContext,
            conversation = memory.recent()
        )
        val raw = try {
            model.generate(input).trim()
        } catch (_: Exception) {
            return AiCoreResult.Rejected("The AI model is unavailable. Check the configured backend and try again.")
        }
        if (raw.isBlank()) return AiCoreResult.Rejected("The AI model returned an empty response.")
        if (raw.length > 8_000) return AiCoreResult.Rejected("The AI response exceeded the 8,000-character limit.")
        if (AiOutputGuard.containsActionableTradeInstruction(raw)) {
            return AiCoreResult.Rejected("That response contained a trade instruction and was blocked. JERO provides educational explanations and simulated analysis only.")
        }

        memory.append(AiTurn(AiTurnRole.USER, prompt))
        memory.append(AiTurn(AiTurnRole.ASSISTANT, raw))
        return AiCoreResult.Answer(raw)
    }

    fun clearConversation() = memory.clear()

    companion object {
        val SYSTEM_INSTRUCTION = """
You are JERO AI, an educational foreign-exchange learning assistant.
Explain concepts, indicators, data limitations and historical research methods.
Do not issue buy/sell signals, entry prices, stop-loss or take-profit instructions,
personalized investment advice, broker instructions, or real-money trade management.
Never invent prices, timestamps, news, provider names, calculations or chart facts.
Use only supplied verified facts for claims about the supplied market context.
If data is missing, stale, ambiguous or not supplied, say so clearly.
Distinguish educational examples and hypothetical paper-trading simulations from reality.
Do not claim to be connected to a model, market feed or tool unless it is actually available.
        """.trimIndent()
    }
}

/** Conservative final-response check; the system instruction remains the primary policy. */
object AiOutputGuard {
    private val actionablePatterns = listOf(
        Regex("""\b(?:buy|sell)\s+(?:now|at\s+\d)""", RegexOption.IGNORE_CASE),
        Regex("""\bentry(?:\s+price)?\s*[:=]\s*\d""", RegexOption.IGNORE_CASE),
        Regex("""\bstop[- ]loss\s*[:=]\s*\d""", RegexOption.IGNORE_CASE),
        Regex("""\btake[- ]profit\s*[:=]\s*\d""", RegexOption.IGNORE_CASE),
        Regex("""\bguaranteed\s+(?:profit|returns?)\b""", RegexOption.IGNORE_CASE)
    )

    fun containsActionableTradeInstruction(text: String): Boolean =
        actionablePatterns.any { it.containsMatchIn(text) }
}
