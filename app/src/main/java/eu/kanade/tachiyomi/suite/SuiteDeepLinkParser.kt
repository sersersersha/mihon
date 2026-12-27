package eu.kanade.tachiyomi.suite

object SuiteDeepLinkParser {

    const val SCHEME = "mihonsuite"
    private const val MAX_VALUE_LENGTH = 300

    fun parse(raw: String?): SuiteDeepLink {
        val uri = raw?.trim().orEmpty()
        if (uri.isEmpty()) return SuiteDeepLink.Invalid("empty")
        val parsed = parseUri(uri) ?: return SuiteDeepLink.Invalid("malformed")
        if (!parsed.scheme.equals(SCHEME, ignoreCase = true)) return SuiteDeepLink.Invalid("scheme")

        return when (parsed.host.lowercase()) {
            "open" -> parseOpen(parsed)
            "series" -> parseSeries(parsed)
            "search" -> parseSearch(parsed)
            else -> SuiteDeepLink.Invalid("host")
        }
    }

    fun resolveOpen(
        link: SuiteDeepLink.Open,
        library: List<SuiteSeriesCandidate>,
        chaptersBySeries: Map<Long, List<SuiteChapterCandidate>>,
    ): SuiteRoute {
        val series = SuiteTitleMatcher.bestMatch(link.title, library)
            ?: return SuiteRoute.Search(link.title, SuiteFallbackReason.NO_SERIES)
        if (link.mode == SuiteOpenMode.DETAILS) {
            return SuiteRoute.Details(series.id, SuiteFallbackReason.DETAILS_MODE)
        }
        val requested = link.chapter ?: link.issue
        if (requested.isNullOrBlank()) {
            return SuiteRoute.Details(series.id, SuiteFallbackReason.NO_CHAPTER_REQUESTED)
        }
        val chapter = SuiteChapterMatcher.findMatch(requested, chaptersBySeries[series.id].orEmpty())
        return if (chapter != null) {
            SuiteRoute.Read(series.id, chapter.id)
        } else {
            SuiteRoute.Details(series.id, SuiteFallbackReason.NO_CHAPTER)
        }
    }

    fun resolveSeries(
        link: SuiteDeepLink.Series,
        library: List<SuiteSeriesCandidate>,
    ): SuiteRoute {
        val series = SuiteTitleMatcher.bestMatch(link.title, library)
        return if (series != null) {
            SuiteRoute.Details(series.id, null)
        } else {
            SuiteRoute.Search(link.title, SuiteFallbackReason.NO_SERIES)
        }
    }

    private fun parseOpen(parsed: ParsedUri): SuiteDeepLink {
        val title = parsed.query["title"].cleaned() ?: return SuiteDeepLink.Invalid("title")
        val mode = when (parsed.query["mode"]?.trim()?.lowercase()) {
            null, "", "read" -> SuiteOpenMode.READ
            "details" -> SuiteOpenMode.DETAILS
            else -> return SuiteDeepLink.Invalid("mode")
        }
        return SuiteDeepLink.Open(
            title = title,
            issue = parsed.query["issue"].cleaned(),
            chapter = parsed.query["chapter"].cleaned(),
            mode = mode,
            source = parsed.query["source"].cleaned(),
            comicVineId = parsed.query["comicvine_id"].cleaned(),
            metronId = parsed.query["metron_id"].cleaned(),
        )
    }

    private fun parseSeries(parsed: ParsedUri): SuiteDeepLink {
        val title = parsed.query["title"].cleaned() ?: return SuiteDeepLink.Invalid("title")
        return SuiteDeepLink.Series(title)
    }

    private fun parseSearch(parsed: ParsedUri): SuiteDeepLink {
        val query = parsed.query["q"].cleaned() ?: parsed.query["query"].cleaned()
            ?: return SuiteDeepLink.Invalid("q")
        val global = when (parsed.query["global"]?.trim()?.lowercase()) {
            null, "", "true", "1", "yes" -> true
            "false", "0", "no" -> false
            else -> return SuiteDeepLink.Invalid("global")
        }
        return SuiteDeepLink.Search(query, global)
    }

    private fun String?.cleaned(): String? {
        val value = this?.trim().orEmpty()
        if (value.isEmpty() || value.length > MAX_VALUE_LENGTH) return null
        if (value.any { it.isISOControl() }) return null
        return value
    }

    internal fun parseUri(raw: String): ParsedUri? {
        val schemeSplit = raw.split("://", limit = 2)
        if (schemeSplit.size != 2) return null
        val scheme = schemeSplit[0]
        if (scheme.isEmpty() || scheme.any { !it.isLetterOrDigit() && it != '+' && it != '.' && it != '-' }) {
            return null
        }
        val rest = schemeSplit[1]
        val fragmentSplit = rest.split("#", limit = 2)
        val withoutFragment = fragmentSplit[0]
        val querySplit = withoutFragment.split("?", limit = 2)
        val hostAndPath = querySplit[0].trim('/')
        if (hostAndPath.isEmpty()) return null
        val host = hostAndPath.substringBefore('/')
        if (host.isEmpty() || host.any { it.isWhitespace() }) return null
        val path = hostAndPath.substringAfter('/', missingDelimiterValue = "").trim('/')
        val query = if (querySplit.size == 2) parseQuery(querySplit[1]) else emptyMap()
        return ParsedUri(scheme = scheme, host = host, path = path, query = query)
    }

    private fun parseQuery(raw: String): Map<String, String> {
        if (raw.isEmpty()) return emptyMap()
        return raw.split('&')
            .mapNotNull { pair ->
                if (pair.isEmpty()) return@mapNotNull null
                val key = decode(pair.substringBefore('='))?.lowercase() ?: return@mapNotNull null
                val value = decode(pair.substringAfter('=', missingDelimiterValue = "")) ?: return@mapNotNull null
                if (key.isEmpty()) null else key to value
            }
            .toMap()
    }

    private fun decode(value: String): String? {
        return try {
            buildString(value.length) {
                var i = 0
                while (i < value.length) {
                    val c = value[i]
                    when {
                        c == '+' -> {
                            append(' ')
                            i++
                        }
                        c == '%' && i + 2 < value.length -> {
                            val hex = value.substring(i + 1, i + 3)
                            val decoded = hex.toIntOrNull(16) ?: return null
                            append(decoded.toChar())
                            i += 3
                        }
                        c == '%' -> return null
                        else -> {
                            append(c)
                            i++
                        }
                    }
                }
            }
        } catch (_: Exception) {
            null
        }
    }

    internal data class ParsedUri(
        val scheme: String,
        val host: String,
        val path: String,
        val query: Map<String, String>,
    )
}

enum class SuiteOpenMode { READ, DETAILS }

enum class SuiteFallbackReason {
    NO_SERIES,
    NO_CHAPTER,
    NO_CHAPTER_REQUESTED,
    DETAILS_MODE,
}

sealed interface SuiteDeepLink {
    data class Open(
        val title: String,
        val issue: String?,
        val chapter: String?,
        val mode: SuiteOpenMode,
        val source: String?,
        val comicVineId: String?,
        val metronId: String?,
    ) : SuiteDeepLink

    data class Series(val title: String) : SuiteDeepLink

    data class Search(val query: String, val global: Boolean) : SuiteDeepLink

    data class Invalid(val reason: String) : SuiteDeepLink
}

sealed interface SuiteRoute {
    data class Read(val seriesId: Long, val chapterId: Long) : SuiteRoute

    data class Details(val seriesId: Long, val reason: SuiteFallbackReason?) : SuiteRoute

    data class Search(val query: String, val reason: SuiteFallbackReason?) : SuiteRoute
}
