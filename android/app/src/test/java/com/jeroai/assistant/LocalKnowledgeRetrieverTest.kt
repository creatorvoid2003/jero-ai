package com.jeroai.assistant

import org.junit.Assert.*
import org.junit.Test

class LocalKnowledgeRetrieverTest {
    private val retriever = LocalKnowledgeRetriever()

    @Test fun ranksRelevantTitleAndContentMatches() {
        val matches = retriever.retrieve(
            "Explain RSI momentum oscillator",
            listOf(
                KnowledgeSource("a", "Moving averages", "A moving average smooths historical price data."),
                KnowledgeSource("b", "RSI momentum oscillator", "RSI compares recent average gains and losses.")
            )
        )
        assertEquals("b", matches.first().sourceId)
    }

    @Test fun returnsNothingWhenNoTermsMatch() {
        val matches = retriever.retrieve(
            "What is liquidity?",
            listOf(KnowledgeSource("a", "Candlesticks", "Candles show open high low close data."))
        )
        assertTrue(matches.isEmpty())
    }

    @Test fun respectsSourceAndMatchLimits() {
        val small = LocalKnowledgeRetriever(maxSources = 2, maxMatches = 1)
        val sources = (1..5).map { KnowledgeSource("$it", "RSI guide $it", "RSI momentum explanation.") }
        assertEquals(1, small.retrieve("RSI momentum", sources).size)
    }

    @Test fun ignoresBlankAndVeryShortQueries() {
        assertTrue(retriever.retrieve("  ", listOf(KnowledgeSource("a", "RSI", "RSI guide"))).isEmpty())
        assertTrue(retriever.retrieve("a", listOf(KnowledgeSource("a", "A", "A"))).isEmpty())
    }
}
