package eu.kanade.tachiyomi.suite

object SuiteTitleMatcher {

    private val YEAR_TAG = Regex("""[\(\[\{]\s*(?:19|20)\d{2}\s*[\)\]\}]""")
    private val VOLUME_TAG = Regex("""\b(?:vol(?:ume)?|v)\.?\s*\d+(?:\.\d+)?\b""")
    private val NON_ALNUM = Regex("""[^\p{L}\p{N}]+""")
    private val SUBTITLE_SPLIT = Regex("""\s*[:|–—-]\s+""")
    private val LEADING_ARTICLE = Regex("""^(?:the|a|an)\s+""")

    fun normalize(title: String): String {
        val withoutYear = YEAR_TAG.replace(title.lowercase(), " ")
        val withoutVolume = VOLUME_TAG.replace(withoutYear, " ")
        val collapsed = NON_ALNUM.replace(withoutVolume, " ").trim().replace(Regex("\\s+"), " ")
        return LEADING_ARTICLE.replace(collapsed, "").trim()
    }

    fun coreTitle(title: String): String {
        val normalized = normalize(title)
        val subtitleSplit = SUBTITLE_SPLIT.split(title, limit = 2).firstOrNull().orEmpty()
        val core = normalize(subtitleSplit)
        return core.ifBlank { normalized }
    }

    fun matches(query: String, candidate: String): Boolean {
        val queryNorm = normalize(query)
        val candidateNorm = normalize(candidate)
        if (queryNorm.isEmpty() || candidateNorm.isEmpty()) return false
        if (queryNorm == candidateNorm) return true

        val queryCore = coreTitle(query)
        val candidateCore = coreTitle(candidate)
        if (queryCore.isNotEmpty() && queryCore == candidateCore) return true
        if (queryNorm == candidateCore || candidateNorm == queryCore) return true

        val queryTokens = tokens(queryNorm)
        val candidateTokens = tokens(candidateNorm)
        if (queryTokens.isEmpty() || candidateTokens.isEmpty()) return false
        return queryTokens == candidateTokens ||
            (queryTokens.size >= 2 && candidateTokens.containsAll(queryTokens)) ||
            (candidateTokens.size >= 2 && queryTokens.containsAll(candidateTokens))
    }

    fun bestMatch(query: String, candidates: List<SuiteSeriesCandidate>): SuiteSeriesCandidate? {
        if (normalize(query).isEmpty()) return null
        val scored = candidates.mapNotNull { candidate ->
            val titles = listOf(candidate.title) + candidate.altTitles
            val score = titles.maxOf { titleScore(query, it) }
            if (score <= 0) null else candidate to score
        }
        return scored.maxWithOrNull(compareBy<Pair<SuiteSeriesCandidate, Int>> { it.second }.thenBy { it.first.title })
            ?.first
    }

    private fun titleScore(query: String, candidate: String): Int {
        val queryNorm = normalize(query)
        val candidateNorm = normalize(candidate)
        if (queryNorm.isEmpty() || candidateNorm.isEmpty()) return 0
        if (queryNorm == candidateNorm) return 100
        val queryCore = coreTitle(query)
        val candidateCore = coreTitle(candidate)
        if (queryCore.isNotEmpty() && queryCore == candidateCore) return 90
        if (queryNorm == candidateCore || candidateNorm == queryCore) return 80
        if (!matches(query, candidate)) return 0
        val queryTokens = tokens(queryNorm)
        val candidateTokens = tokens(candidateNorm)
        val overlap = queryTokens.intersect(candidateTokens).size
        return 40 + overlap
    }

    private fun tokens(normalized: String): Set<String> {
        return normalized.split(' ').filter { it.isNotBlank() && it !in STOP_WORDS }.toSet()
    }

    private val STOP_WORDS = setOf("the", "a", "an", "of", "and")
}

data class SuiteSeriesCandidate(
    val id: Long,
    val title: String,
    val altTitles: List<String> = emptyList(),
)
