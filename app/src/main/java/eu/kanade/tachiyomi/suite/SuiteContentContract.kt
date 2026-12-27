package eu.kanade.tachiyomi.suite

object SuiteContentContract {

    const val PATH_SERIES = "series"
    const val PATH_CHAPTERS = "chapters"
    const val PATH_STATUS = "status"

    val SERIES_COLUMNS = arrayOf(
        "series_id",
        "title",
        "in_library",
        "source_name",
        "chapter_count",
        "read_count",
        "downloaded_count",
        "last_read_at",
    )

    val CHAPTER_COLUMNS = arrayOf(
        "chapter_id",
        "series_id",
        "series_title",
        "chapter_name",
        "chapter_number",
        "read",
        "last_page_read",
        "date_read",
        "downloaded",
    )

    val STATUS_COLUMNS = arrayOf(
        "read",
        "last_page_read",
        "downloaded",
        "in_library",
        "chapter_id",
        "series_id",
    )

    fun authority(applicationId: String): String = "$applicationId.suite.provider"

    fun parse(rawUri: String?): SuiteProviderQuery {
        val uri = rawUri?.trim().orEmpty()
        if (uri.isEmpty()) return SuiteProviderQuery.Invalid("empty")
        val parsed = SuiteDeepLinkParser.parseUri(uri) ?: return SuiteProviderQuery.Invalid("malformed")
        if (!parsed.scheme.equals("content", ignoreCase = true)) {
            return SuiteProviderQuery.Invalid("scheme")
        }
        val path = parsed.path.substringBefore('/').lowercase().ifEmpty { parsed.host.lowercase() }
        return when (path) {
            PATH_SERIES -> SuiteProviderQuery.Series(title = parsed.query["title"].cleaned())
            PATH_CHAPTERS -> SuiteProviderQuery.Chapters(
                seriesId = parsed.query["series_id"].toLongOrNullSafe(),
                title = parsed.query["title"].cleaned(),
                since = parsed.query["since"].toLongOrNullSafe(),
            )
            PATH_STATUS -> {
                val title = parsed.query["title"].cleaned()
                val issue = parsed.query["issue"].cleaned() ?: parsed.query["chapter"].cleaned()
                if (title == null) {
                    SuiteProviderQuery.Invalid("title")
                } else {
                    SuiteProviderQuery.Status(title = title, issue = issue)
                }
            }
            else -> SuiteProviderQuery.Invalid("path")
        }
    }

    fun seriesRow(row: SuiteSeriesRow): Array<Any?> = arrayOf(
        row.seriesId,
        row.title,
        if (row.inLibrary) 1 else 0,
        row.sourceName,
        row.chapterCount,
        row.readCount,
        row.downloadedCount,
        row.lastReadAt,
    )

    fun chapterRow(row: SuiteChapterRow): Array<Any?> = arrayOf(
        row.chapterId,
        row.seriesId,
        row.seriesTitle,
        row.chapterName,
        row.chapterNumber,
        if (row.read) 1 else 0,
        row.lastPageRead,
        row.dateRead,
        if (row.downloaded) 1 else 0,
    )

    fun statusRow(row: SuiteStatusRow): Array<Any?> = arrayOf(
        if (row.read) 1 else 0,
        row.lastPageRead,
        if (row.downloaded) 1 else 0,
        if (row.inLibrary) 1 else 0,
        row.chapterId,
        row.seriesId,
    )

    fun isCallerAllowed(callingPackage: String?, allowedPackages: Set<String>): Boolean {
        if (callingPackage.isNullOrBlank()) return true
        return callingPackage in allowedPackages
    }

    private fun String?.cleaned(): String? {
        val value = this?.trim().orEmpty()
        if (value.isEmpty() || value.length > 300) return null
        if (value.any { it.isISOControl() }) return null
        return value
    }

    private fun String?.toLongOrNullSafe(): Long? {
        val value = this?.trim().orEmpty()
        if (value.isEmpty()) return null
        return value.toLongOrNull()
    }
}

sealed interface SuiteProviderQuery {
    data class Series(val title: String?) : SuiteProviderQuery

    data class Chapters(
        val seriesId: Long?,
        val title: String?,
        val since: Long?,
    ) : SuiteProviderQuery

    data class Status(
        val title: String,
        val issue: String?,
    ) : SuiteProviderQuery

    data class Invalid(val reason: String) : SuiteProviderQuery
}

data class SuiteSeriesRow(
    val seriesId: Long,
    val title: String,
    val inLibrary: Boolean,
    val sourceName: String,
    val chapterCount: Int,
    val readCount: Int,
    val downloadedCount: Int,
    val lastReadAt: Long,
)

data class SuiteChapterRow(
    val chapterId: Long,
    val seriesId: Long,
    val seriesTitle: String,
    val chapterName: String,
    val chapterNumber: String,
    val read: Boolean,
    val lastPageRead: Int,
    val dateRead: Long,
    val downloaded: Boolean,
)

data class SuiteStatusRow(
    val read: Boolean,
    val lastPageRead: Int,
    val downloaded: Boolean,
    val inLibrary: Boolean,
    val chapterId: Long,
    val seriesId: Long,
)
