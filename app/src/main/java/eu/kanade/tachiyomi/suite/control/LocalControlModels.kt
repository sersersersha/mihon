package eu.kanade.tachiyomi.suite.control

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull

internal val localControlJson = Json {
    ignoreUnknownKeys = true
    explicitNulls = false
}

@Serializable
internal data class LocalControlSourceDto(
    val id: Long,
    val name: String,
    val lang: String,
)

@Serializable
internal data class LocalControlSourcesResponse(
    val sources: List<LocalControlSourceDto>,
)

@Serializable
internal data class LocalControlMangaDto(
    val title: String,
    val source: Long,
    val sourceName: String,
    val url: String,
    val cover: String? = null,
    val inLibrary: Boolean = false,
)

@Serializable
internal data class LocalControlSearchResponse(
    val results: List<LocalControlMangaDto>,
)

@Serializable
internal data class LocalControlLibraryResponse(
    val items: List<LocalControlMangaDto>,
)

@Serializable
internal data class LocalControlAddResultDto(
    val source: Long,
    val url: String,
    val success: Boolean,
    val id: Long? = null,
    val title: String? = null,
    val alreadyInLibrary: Boolean = false,
    val error: String? = null,
)

@Serializable
internal data class LocalControlAddResponse(
    val results: List<LocalControlAddResultDto>,
)

internal data class LocalControlAddItem(
    val source: Long,
    val url: String,
    val title: String? = null,
    val cover: String? = null,
)

internal object LocalControlModels {
    const val DEFAULT_SEARCH_LIMIT = 50
    const val MAX_SEARCH_LIMIT = 100
    const val MAX_ADD_ITEMS = 50

    fun parseSearchLimit(raw: String?): Int {
        val parsed = raw?.toIntOrNull() ?: DEFAULT_SEARCH_LIMIT
        return parsed.coerceIn(1, MAX_SEARCH_LIMIT)
    }

    /**
     * True when the companion asked to ignore the browse language filter.
     * `all=true` and `ignoreLang=true` are equivalent; any other value keeps the default filter.
     */
    fun ignoreLangFilter(query: Map<String, String>): Boolean {
        return isTrueQuery(query["all"]) || isTrueQuery(query["ignoreLang"])
    }

    /**
     * Whether a source should appear in control-server listing and search.
     * Disabled sources stay hidden. With [ignoreLang], every remaining installed source is included,
     * including comic sources whose language is outside the current browse filters.
     */
    fun includeSource(
        lang: String,
        isLocal: Boolean,
        disabled: Boolean,
        enabledLanguages: Set<String>,
        ignoreLang: Boolean,
    ): Boolean {
        if (disabled) return false
        if (ignoreLang) return true
        return isLocal || lang in enabledLanguages
    }

    private fun isTrueQuery(raw: String?): Boolean = raw.equals("true", ignoreCase = true)

    fun parseAddItems(body: String): List<LocalControlAddItem> {
        val trimmed = body.trim()
        if (trimmed.isEmpty()) {
            throw LocalControlHttpException(400, "Request body is required")
        }
        val element = try {
            localControlJson.parseToJsonElement(trimmed)
        } catch (_: Exception) {
            throw LocalControlHttpException(400, "Request body must be JSON")
        }
        val objects = when (element) {
            is JsonArray -> element.mapNotNull { it as? JsonObject }
            is JsonObject -> {
                val items = element["items"]
                if (items is JsonArray) {
                    items.mapNotNull { it as? JsonObject }
                } else {
                    listOf(element)
                }
            }
            else -> throw LocalControlHttpException(400, "Request body must be a JSON object or array")
        }
        if (objects.isEmpty()) {
            throw LocalControlHttpException(400, "At least one manga is required")
        }
        if (objects.size > MAX_ADD_ITEMS) {
            throw LocalControlHttpException(400, "Too many manga in one request")
        }
        return objects.map { parseAddItem(it) }
    }

    private fun parseAddItem(obj: JsonObject): LocalControlAddItem {
        val source = readLong(obj, "source") ?: readLong(obj, "sourceId")
            ?: throw LocalControlHttpException(400, "Each manga needs a source id")
        val url = readString(obj, "url") ?: readString(obj, "key")
            ?: throw LocalControlHttpException(400, "Each manga needs a url or key")
        return LocalControlAddItem(
            source = source,
            url = url,
            title = readString(obj, "title"),
            cover = readString(obj, "cover"),
        )
    }

    private fun readLong(obj: JsonObject, key: String): Long? {
        val primitive = obj[key] as? JsonPrimitive ?: return null
        return primitive.longOrNull ?: primitive.contentOrNull?.toLongOrNull()
    }

    private fun readString(obj: JsonObject, key: String): String? {
        val primitive = obj[key] as? JsonPrimitive ?: return null
        return primitive.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }
    }
}
