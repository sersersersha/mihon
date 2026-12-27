package eu.kanade.tachiyomi.suite

object SuiteChapterMatcher {

    private val NUMBER = Regex("""-?\d+(?:\.\d+)?""")
    private val PREFIXED = Regex(
        """(?i)^\s*(?:#|no\.?|nr\.?|issue|iss\.?|ch(?:apter|\.)?|chap\.?|episode|ep\.?)?\s*#?\s*0*(\d+(?:\.\d+)?)\s*$""",
    )
    private val SPECIAL = Regex("""(?i)\b(?:special|extra|bonus|omake|prologue|epilogue|oneshot|one[ -]?shot)\b""")

    fun parseNumber(raw: String?): Double? {
        val value = raw?.trim().orEmpty()
        if (value.isEmpty()) return null
        PREFIXED.matchEntire(value)?.groupValues?.getOrNull(1)?.toDoubleOrNull()?.let { return it }
        val stripped = value
            .replace(Regex("(?i)\\b(?:issue|chapter|chap|ch|episode|ep|no|nr)\\.?\\b"), " ")
            .replace("#", " ")
            .trim()
        val numbers = NUMBER.findAll(stripped).map { it.value.trimStart('0').ifEmpty { "0" }.toDouble() }.toList()
        return numbers.singleOrNull() ?: numbers.lastOrNull()
    }

    fun matches(requested: String?, chapterName: String, chapterNumber: String?): Boolean {
        val request = requested?.trim().orEmpty()
        if (request.isEmpty()) return false

        val requestedNumber = parseNumber(request)
        val chapterParsed = parseNumber(chapterNumber) ?: parseNumber(chapterName)

        if (requestedNumber != null && chapterParsed != null) {
            return numbersEqual(requestedNumber, chapterParsed)
        }

        val requestNorm = SuiteTitleMatcher.normalize(request)
        val nameNorm = SuiteTitleMatcher.normalize(chapterName)
        if (requestNorm.isNotEmpty() && requestNorm == nameNorm) return true

        if (requestedNumber == null && SPECIAL.containsMatchIn(request) && SPECIAL.containsMatchIn(chapterName)) {
            return nameNorm.contains(requestNorm) || requestNorm.contains(nameNorm)
        }
        return false
    }

    fun findMatch(requested: String?, chapters: List<SuiteChapterCandidate>): SuiteChapterCandidate? {
        val request = requested?.trim().orEmpty()
        if (request.isEmpty()) return null
        val exact = chapters.filter { matches(request, it.name, it.number) }
        if (exact.isEmpty()) return null
        val requestedNumber = parseNumber(request)
        return exact.minWithOrNull(
            compareBy<SuiteChapterCandidate> { candidate ->
                val number = parseNumber(candidate.number) ?: parseNumber(candidate.name)
                if (requestedNumber != null && number != null && numbersEqual(requestedNumber, number)) 0 else 1
            }.thenBy { it.name.length },
        )
    }

    private fun numbersEqual(left: Double, right: Double): Boolean {
        return kotlin.math.abs(left - right) < 0.0001
    }
}

data class SuiteChapterCandidate(
    val id: Long,
    val name: String,
    val number: String?,
)
