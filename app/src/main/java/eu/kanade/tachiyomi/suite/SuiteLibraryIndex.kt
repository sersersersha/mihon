package eu.kanade.tachiyomi.suite

import android.content.Context
import eu.kanade.tachiyomi.data.download.DownloadManager
import mihon.app.di.AppGraph
import mihon.app.di.appGraph
import tachiyomi.domain.chapter.model.Chapter
import tachiyomi.domain.manga.model.Manga
import tachiyomi.domain.source.service.SourceManager

class SuiteLibraryIndex(
    private val graph: AppGraph,
) {
    suspend fun libraryCandidates(): List<SuiteSeriesCandidate> {
        return graph.getFavorites.await().map { manga ->
            SuiteSeriesCandidate(
                id = manga.id,
                title = manga.title,
                altTitles = manga.altTitles,
            )
        }
    }

    suspend fun chaptersFor(seriesId: Long): List<SuiteChapterCandidate> {
        return graphChapterRepository().getChapterByMangaId(seriesId).map { chapter ->
            SuiteChapterCandidate(chapter.id, chapter.name, chapter.number)
        }
    }

    suspend fun seriesRows(titleFilter: String?): List<SuiteSeriesRow> {
        val library = graph.mangaRepository.getLibraryManga()
        val filtered = if (titleFilter.isNullOrBlank()) {
            library
        } else {
            library.filter { item ->
                SuiteTitleMatcher.matches(titleFilter, item.manga.title) ||
                    item.manga.altTitles.any { SuiteTitleMatcher.matches(titleFilter, it) }
            }
        }
        val sourceManager = graph.sourceManager
        val downloadManager = graph.downloadManager
        return filtered.map { item ->
            val chapters = graphChapterRepository().getChapterByMangaId(item.manga.id)
            SuiteSeriesRow(
                seriesId = item.manga.id,
                title = item.manga.title,
                inLibrary = item.manga.favorite,
                sourceName = sourceName(sourceManager, item.manga),
                chapterCount = chapters.size,
                readCount = chapters.count { it.read },
                downloadedCount = chapters.count { isDownloaded(downloadManager, item.manga, it) },
                lastReadAt = item.lastRead?.toEpochMilliseconds() ?: 0L,
            )
        }
    }

    suspend fun chapterRows(
        seriesId: Long?,
        titleFilter: String?,
        since: Long?,
    ): List<SuiteChapterRow> {
        val library = graph.getFavorites.await()
        val series = library.filter { manga ->
            val idMatches = seriesId == null || manga.id == seriesId
            val titleMatches = titleFilter.isNullOrBlank() ||
                SuiteTitleMatcher.matches(titleFilter, manga.title) ||
                manga.altTitles.any { SuiteTitleMatcher.matches(titleFilter, it) }
            idMatches && titleMatches
        }
        if (series.isEmpty()) return emptyList()
        val chaptersByManga = graphChapterRepository().getChaptersByMangaIds(series.map { it.id })
        val historyByManga = graphHistoryRepository().getHistoryByMangaIds(series.map { it.id })
        val downloadManager = graph.downloadManager
        return series.flatMap { manga ->
            val history = historyByManga[manga.id].orEmpty().associateBy { it.chapterId }
            chaptersByManga[manga.id].orEmpty().mapNotNull { chapter ->
                val dateRead = history[chapter.id]?.readAt?.toEpochMilliseconds() ?: 0L
                if (since != null && dateRead < since) return@mapNotNull null
                SuiteChapterRow(
                    chapterId = chapter.id,
                    seriesId = manga.id,
                    seriesTitle = manga.title,
                    chapterName = chapter.name,
                    chapterNumber = chapter.number ?: chapter.chapterNumber.takeIf { it >= 0 }?.toString().orEmpty(),
                    read = chapter.read,
                    lastPageRead = chapter.lastPageRead,
                    dateRead = dateRead,
                    downloaded = isDownloaded(downloadManager, manga, chapter),
                )
            }
        }
    }

    suspend fun statusRow(title: String, issue: String?): SuiteStatusRow {
        val match = SuiteTitleMatcher.bestMatch(title, libraryCandidates())
            ?: return SuiteStatusRow(
                read = false,
                lastPageRead = 0,
                downloaded = false,
                inLibrary = false,
                chapterId = -1L,
                seriesId = -1L,
            )
        val manga = graph.getFavorites.await().first { it.id == match.id }
        val chapters = graphChapterRepository().getChapterByMangaId(manga.id)
        val chapter = if (issue.isNullOrBlank()) {
            null
        } else {
            val candidate = SuiteChapterMatcher.findMatch(
                issue,
                chapters.map { SuiteChapterCandidate(it.id, it.name, it.number) },
            )
            chapters.firstOrNull { it.id == candidate?.id }
        }
        return SuiteStatusRow(
            read = chapter?.read == true,
            lastPageRead = chapter?.lastPageRead ?: 0,
            downloaded = chapter?.let { isDownloaded(graph.downloadManager, manga, it) } == true,
            inLibrary = manga.favorite,
            chapterId = chapter?.id ?: -1L,
            seriesId = manga.id,
        )
    }

    private fun graphChapterRepository() = graph.chapterRepository

    private fun graphHistoryRepository() = graph.historyRepository

    private suspend fun sourceName(sourceManager: SourceManager, manga: Manga): String {
        return sourceManager.getOrStub(manga.source).name
    }

    private fun isDownloaded(downloadManager: DownloadManager, manga: Manga, chapter: Chapter): Boolean {
        return downloadManager.isChapterDownloaded(
            chapterName = chapter.name,
            chapterScanlator = chapter.scanlator,
            chapterUrl = chapter.url,
            mangaTitle = manga.title,
            sourceId = manga.source,
        )
    }

    companion object {
        fun from(context: Context): SuiteLibraryIndex = SuiteLibraryIndex(context.appGraph)
    }
}
