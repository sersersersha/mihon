package eu.kanade.tachiyomi.suite.control

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

class LocalControlModelsTest {

    @Test
    fun `parses a single manga and a bulk list`() {
        val single = LocalControlModels.parseAddItems("""{"source":12,"url":"/m/1","title":"Saga"}""")
        single.single().source shouldBe 12L
        single.single().url shouldBe "/m/1"
        single.single().title shouldBe "Saga"

        val bulk = LocalControlModels.parseAddItems(
            """{"items":[{"sourceId":"99","key":"/m/2"},{"source":7,"url":"/m/3"}]}""",
        )
        bulk.map { it.source to it.url } shouldBe listOf(99L to "/m/2", 7L to "/m/3")
    }

    @Test
    fun `clamps the search limit`() {
        LocalControlModels.parseSearchLimit(null) shouldBe 50
        LocalControlModels.parseSearchLimit("0") shouldBe 1
        LocalControlModels.parseSearchLimit("250") shouldBe 100
    }

    @Test
    fun `reads all and ignoreLang as a request to skip language filters`() {
        LocalControlModels.ignoreLangFilter(emptyMap()) shouldBe false
        LocalControlModels.ignoreLangFilter(mapOf("all" to "false")) shouldBe false
        LocalControlModels.ignoreLangFilter(mapOf("all" to "true")) shouldBe true
        LocalControlModels.ignoreLangFilter(mapOf("ignoreLang" to "TRUE")) shouldBe true
        LocalControlModels.ignoreLangFilter(mapOf("all" to "true", "q" to "batman")) shouldBe true
    }

    @Test
    fun `keeps language filters by default and includes every enabled comic source when asked`() {
        val englishComic = sourceIncluded(lang = "en", enabledLanguages = setOf("ja"))
        englishComic shouldBe false

        val englishComicIgnoringLang = sourceIncluded(
            lang = "en",
            enabledLanguages = setOf("ja"),
            ignoreLang = true,
        )
        englishComicIgnoringLang shouldBe true

        val otherLangComic = sourceIncluded(
            lang = "fr",
            enabledLanguages = setOf("en"),
            ignoreLang = true,
        )
        otherLangComic shouldBe true

        val disabledComic = sourceIncluded(
            lang = "en",
            disabled = true,
            enabledLanguages = setOf("ja"),
            ignoreLang = true,
        )
        disabledComic shouldBe false
    }

    @Test
    fun `rejects an add request without a url`() {
        val error = runCatching {
            LocalControlModels.parseAddItems("""{"source":1}""")
        }.exceptionOrNull() as LocalControlHttpException
        error.status shouldBe 400
    }

    private fun sourceIncluded(
        lang: String,
        enabledLanguages: Set<String>,
        isLocal: Boolean = false,
        disabled: Boolean = false,
        ignoreLang: Boolean = false,
    ): Boolean {
        return LocalControlModels.includeSource(
            lang = lang,
            isLocal = isLocal,
            disabled = disabled,
            enabledLanguages = enabledLanguages,
            ignoreLang = ignoreLang,
        )
    }
}
