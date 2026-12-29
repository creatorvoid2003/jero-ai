package com.jeroai.assistant

import java.time.Duration
import java.time.Instant

/** Deterministic checklist describing what the educational AI must do for each request. */
enum class AiReasoningStage {
    INPUT_CHECK,
    LOCAL_KNOWLEDGE_RETRIEVAL,
    EVIDENCE_LABELING,
    DATA_FRESHNESS_CHECK,
    MODEL_GENERATION,
    RESPONSE_VALIDATION
}

data class AiEvidence(
    val sourceId: String,
    val title: String,
    val excerpt: String,
    val origin: EvidenceOrigin = EvidenceOrigin.USER_SAVED_NOTE,
    val observedAt: Instant? = null
)

enum class EvidenceOrigin { USER_SAVED_NOTE, APP_CALCULATION, CONFIGURED_PROVIDER }

data class AiReasoningPlan(
    val stages: List<AiReasoningStage>,
    val evidence: List<AiEvidence>,
    val evidenceDisclosure: String,
    val marketDataDisclosure: String
)

/**
 * Builds explicit provenance and freshness disclosures. Saved notes are not treated as
 * verified market facts; only timestamped provider data can be described as provider data.
 */
object AiReasoningPipeline {
    fun plan(
        evidence: List<AiEvidence>,
        marketDataObservedAt: Instant?,
        now: Instant = Instant.now(),
        maxEvidence: Int = 3
    ): AiReasoningPlan {
        require(maxEvidence in 1..10)
        val bounded = evidence.take(maxEvidence).map {
            it.copy(title = it.title.take(100), excerpt = it.excerpt.take(700))
        }
        val noteCount = bounded.count { it.origin == EvidenceOrigin.USER_SAVED_NOTE }
        val evidenceDisclosure = when {
            bounded.isEmpty() -> "No local evidence was retrieved."
            noteCount == bounded.size -> "Retrieved from user-saved notes; these notes are not independently verified."
            else -> "Evidence includes local notes and/or calculated or provider-supplied data; check each source and timestamp."
        }
        val marketDisclosure = when {
            marketDataObservedAt == null -> "No current market-data timestamp was supplied; do not infer live conditions."
            marketDataObservedAt.isAfter(now.plusSeconds(60)) -> "Market-data timestamp is in the future; treat the data as invalid."
            Duration.between(marketDataObservedAt, now).toMinutes() > 15 -> "Market data is older than 15 minutes; disclose that it may be stale."
            else -> "A recent market-data timestamp was supplied; freshness still depends on the provider and instrument."
        }
        return AiReasoningPlan(
            stages = AiReasoningStage.entries,
            evidence = bounded,
            evidenceDisclosure = evidenceDisclosure,
            marketDataDisclosure = marketDisclosure
        )
    }
}
