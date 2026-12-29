package com.jeroai.assistant

import org.junit.Assert.*
import org.junit.Test
import java.time.Instant

class AiReasoningPipelineTest {
    @Test fun labelsSavedNotesAsUnverified() {
        val plan = AiReasoningPipeline.plan(
            listOf(AiEvidence("n1", "My note", "RSI notes")),
            null
        )
        assertTrue(plan.evidenceDisclosure.contains("not independently verified"))
        assertTrue(plan.marketDataDisclosure.contains("No current market-data timestamp"))
        assertEquals(AiReasoningStage.RESPONSE_VALIDATION, plan.stages.last())
    }

    @Test fun capsEvidenceAndExcerptLength() {
        val evidence = (1..5).map { AiEvidence("$it", "title", "x".repeat(900)) }
        val plan = AiReasoningPipeline.plan(evidence, null, maxEvidence = 2)
        assertEquals(2, plan.evidence.size)
        assertEquals(700, plan.evidence.first().excerpt.length)
    }

    @Test fun flagsOldAndFutureMarketTimestamps() {
        val now = Instant.parse("2026-12-29T08:00:00Z")
        assertTrue(AiReasoningPipeline.plan(emptyList(), now.minusSeconds(1200), now).marketDataDisclosure.contains("older than 15 minutes"))
        assertTrue(AiReasoningPipeline.plan(emptyList(), now.plusSeconds(300), now).marketDataDisclosure.contains("future"))
    }
}
