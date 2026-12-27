package eu.kanade.tachiyomi.suite.control

import eu.kanade.tachiyomi.source.Source
import eu.kanade.tachiyomi.suite.SuitePreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.encodeToString
import mihon.app.di.AppGraph
import mihon.domain.manga.model.toDomainManga
import tachiyomi.domain.manga.model.Manga
import tachiyomi.domain.source.model.legacyLang
import tachiyomi.source.local.isLocal
import kotlin.time.Duration.Companion.seconds

internal class LocalControlApi(
    private val graph: AppGraph,
    private val preferences: SuitePreferences,
) {
    suspend fun handle(request: LocalControlRequest): LocalControlResponse {
        if (!LocalControlHttp.isAuthorized(request, preferences.controlServerToken.get())) {
            return LocalControlHttp.jsonError(401, "Unauthorized")
        }

        return when (request.path) {
            "/sources" -> method(request, "GET") { sources(request) }
            "/search" -> method(request, "GET") { search(request) }
            "/library" -> method(request, "GET") { library() }
            "/library/add", "/library/add-bulk" -> method(request, "POST") { add(request.body) }
            else -> LocalControlHttp.jsonError(404, "Not found")
        }
    }

    private suspend fun method(
        request: LocalControlRequest,
        expected: String,
        block: suspend () -> LocalControlResponse,
    ): LocalControlResponse {
        if (request.method != expected) {
            return LocalControlHttp.jsonError(405, "Method not allowed")
        }
        return block()
    }

    private suspend fun sources(request: LocalControlRequest): LocalControlResponse {
        val sources = enabledSources(ignoreLang = request.ignoresLangFilter()).map { source ->
            LocalControlSourceDto(
                id = source.id,
                name = source.name,
                lang = source.legacyLang,
            )
        }
        return json(LocalControlSourcesResponse(sources))
    }

    private suspend fun search(request: LocalControlRequest): LocalControlResponse {
        val query = request.query["q"]?.trim().orEmpty()
        if (query.isEmpty()) {
            return LocalControlHttp.jsonError(400, "Query parameter q is required")
        }
        val limit = LocalControlModels.parseSearchLimit(request.query["limit"])
        val selectedSourceId = request.query["source"]?.toLongOrNull()
            ?: request.query["sourceId"]?.toLongOrNull()
        val sources = enabledSources(ignoreLang = request.ignoresLangFilter()).let { enabled ->
            if (selectedSourceId == null) {
                enabled
            } else {
                enabled.filter { it.id == selectedSourceId }
            }
        }
        if (selectedSourceId != null && sources.isEmpty()) {
            return LocalControlHttp.jsonError(404, "Source is not installed or enabled")
        }

        val results = coroutineScope {
            val dispatcher = Dispatchers.IO.limitedParallelism(5)
            sources.map { source ->
                async(dispatcher) { searchSource(source, query) }
            }.awaitAll()
        }.flatten().take(limit)

        return json(LocalControlSearchResponse(results))
    }

    private suspend fun searchSource(source: Source, query: String): List<LocalControlMangaDto> {
        return try {
            val page = withTimeoutOrNull(20.seconds) {
                withContext(Dispatchers.IO) {
                    source.getSearchManga(1, query, source.getFilterList())
                }
            } ?: return emptyList()
            val manga = page.mangas
                .map { it.toDomainManga(source.id) }
                .distinctBy { it.url }
                .let { graph.networkToLocalManga(it) }
            manga.map { it.toDto(source.name) }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private suspend fun library(): LocalControlResponse {
        val items = graph.getFavorites.await().map { manga ->
            val sourceName = graph.sourceManager.getOrStub(manga.source).name
            manga.toDto(sourceName)
        }
        return json(LocalControlLibraryResponse(items))
    }

    private suspend fun add(body: String): LocalControlResponse {
        val items = LocalControlModels.parseAddItems(body)
        val results = items.map { addOne(it) }
        return json(LocalControlAddResponse(results))
    }

    private suspend fun addOne(item: LocalControlAddItem): LocalControlAddResultDto {
        // A companion that listed a source with all=true still needs to add from it afterwards.
        val source = enabledSources(ignoreLang = true).find { it.id == item.source }
            ?: return LocalControlAddResultDto(
                source = item.source,
                url = item.url,
                success = false,
                error = "Source is not installed or enabled",
            )

        return try {
            var manga = graph.getMangaByUrlAndSourceId.await(item.url, source.id)
            if (manga == null) {
                manga = graph.networkToLocalManga(
                    Manga.create().copy(
                        url = item.url,
                        title = item.title ?: item.url,
                        source = source.id,
                        thumbnailUrl = item.cover,
                    ),
                )
            }
            if (!manga.initialized) {
                val remoteUpdate = graph.updateMangaFromRemote(
                    manga = manga,
                    updateDetails = true,
                    updateChapters = true,
                    manualFetch = true,
                )
                manga = remoteUpdate.getOrNull()?.manga
                    ?: graph.getMangaByUrlAndSourceId.await(item.url, source.id)
                    ?: manga
            }
            if (manga.favorite) {
                return LocalControlAddResultDto(
                    source = source.id,
                    url = manga.url,
                    success = true,
                    id = manga.id,
                    title = manga.title,
                    alreadyInLibrary = true,
                )
            }

            applyDefaultCategory(manga)
            graph.setMangaDefaultChapterFlags.await(manga)
            graph.addTracks.bindEnhancedTrackers(manga, source)
            val added = graph.updateManga.awaitUpdateFavorite(manga.id, true)
            if (!added) {
                return LocalControlAddResultDto(
                    source = source.id,
                    url = manga.url,
                    success = false,
                    id = manga.id,
                    title = manga.title,
                    error = "Could not add manga to the library",
                )
            }
            val stored = graph.getMangaByUrlAndSourceId.await(item.url, source.id) ?: manga
            LocalControlAddResultDto(
                source = source.id,
                url = stored.url,
                success = true,
                id = stored.id,
                title = stored.title,
            )
        } catch (e: Exception) {
            LocalControlAddResultDto(
                source = item.source,
                url = item.url,
                success = false,
                error = e.message ?: "Could not add manga to the library",
            )
        }
    }

    private suspend fun applyDefaultCategory(manga: Manga) {
        val categories = graph.getCategories.await().filterNot { it.isSystemCategory }
        val defaultCategoryId = graph.libraryPreferences.defaultCategory.get()
        val defaultCategory = categories.find { it.id == defaultCategoryId.toLong() }
        val categoryIds = when {
            defaultCategory != null -> listOf(defaultCategory.id)
            else -> emptyList()
        }
        graph.setMangaCategories.await(manga.id, categoryIds)
    }

    /**
     * Installed sources the control server may use. Default matches browse language filters.
     * [ignoreLang] skips those filters so comic and other-language sources remain available,
     * while sources the user disabled stay excluded.
     */
    private suspend fun enabledSources(ignoreLang: Boolean = false): List<Source> {
        val enabledLanguages = graph.sourcePreferences.enabledLanguages.get()
        val disabledSources = graph.sourcePreferences.disabledSources.get()
        val pinnedSources = graph.sourcePreferences.pinnedSources.get()
        return graph.sourceManager.getAll()
            .filter { source ->
                LocalControlModels.includeSource(
                    lang = source.legacyLang,
                    isLocal = source.isLocal(),
                    disabled = "${source.id}" in disabledSources,
                    enabledLanguages = enabledLanguages,
                    ignoreLang = ignoreLang,
                )
            }
            .sortedWith(
                compareBy(
                    { "${it.id}" !in pinnedSources },
                    { "${it.name.lowercase()} (${it.legacyLang})" },
                ),
            )
    }

    private fun LocalControlRequest.ignoresLangFilter(): Boolean {
        return LocalControlModels.ignoreLangFilter(query)
    }

    private fun Manga.toDto(sourceName: String) = LocalControlMangaDto(
        title = title,
        source = source,
        sourceName = sourceName,
        url = url,
        cover = thumbnailUrl,
        inLibrary = favorite,
    )

    private inline fun <reified T> json(value: T): LocalControlResponse {
        return LocalControlResponse(200, localControlJson.encodeToString(value))
    }
}
