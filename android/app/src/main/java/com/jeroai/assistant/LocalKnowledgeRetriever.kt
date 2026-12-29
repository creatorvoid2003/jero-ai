package com.jeroai.assistant

/**
 * Small, deterministic local retrieval for educational notes.
 * This is keyword retrieval, not embeddings or a semantic search model.
 */
data class KnowledgeSource(val id: String, val title: String, val text: String)

data class KnowledgeMatch(
    val sourceId: String,
    val title: String,
    val excerpt: String,
    val score: Int
)

class LocalKnowledgeRetriever(
    private val maxSources: Int = 20,
    private val maxCharsPerSource: Int = 12_000,
    private val maxMatches: Int = 4
) {
    init {
        require(maxSources in 1..100)
        require(maxCharsPerSource in 200..50_000)
        require(maxMatches in 1..10)
    }

    fun retrieve(query: String, sources: List<KnowledgeSource>): List<KnowledgeMatch> {
        val terms = tokenize(query).filter { it.length >= 3 }.toSet()
        if (terms.isEmpty()) return emptyList()

        return sources.take(maxSources).mapNotNull { source ->
            val text = source.text.take(maxCharsPerSource)
            if (text.isBlank()) return@mapNotNull null
            val titleTerms = tokenize(source.title).toSet()
            val bodyTerms = tokenize(text)
            val frequencies = bodyTerms.groupingBy { it }.eachCount()
            val titleScore = terms.count { it in titleTerms } * 4
            val bodyScore = terms.sumOf { term ->
                minOf(frequencies[term] ?: 0, 5)
            }
            val score = titleScore + bodyScore
            if (score == 0) null else {
                val excerpt = findExcerpt(text, terms)
                KnowledgeMatch(source.id, source.title.take(100), excerpt, score)
            }
        }.sortedWith(compareByDescending<KnowledgeMatch> { it.score }.thenBy { it.title })
            .take(maxMatches)
    }

    private fun findExcerpt(text: String, terms: Set<String>): String {
        val lower = text.lowercase()
        val firstHit = terms.map { lower.indexOf(it) }.filter { it >= 0 }.minOrNull() ?: 0
        val start = (firstHit - 180).coerceAtLeast(0)
        val end = (start + 700).coerceAtMost(text.length)
        return text.substring(start, end).trim()
    }

    private fun tokenize(value: String): List<String> =
        Regex("[\\p{L}\\p{N}]{2,}").findAll(value.lowercase()).map { it.value }.toList()
}
