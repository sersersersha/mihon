package eu.kanade.tachiyomi.suite

import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import org.junit.jupiter.api.Test

class SuiteDeepLinkParserTest {

    private val library = listOf(
        SuiteSeriesCandidate(10, "Batman: Year One (2025)"),
        SuiteSeriesCandidate(11, "Saga"),
    )
    private val chapters = mapOf(
        10L to listOf(
            SuiteChapterCandidate(100, "Issue 5", "5"),
            SuiteChapterCandidate(101, "Issue 5.1", "5.1"),
        ),
    )

    @Test
    fun `parses open, series, and search links`() {
        val open = SuiteDeepLinkParser.parse(
            "mihonsuite://open?title=Batman&issue=5&mode=read&comicvine_id=123",
        ).shouldBeInstanceOf<SuiteDeepLink.Open>()
        open.title shouldBe "Batman"
        open.issue shouldBe "5"
        open.mode shouldBe SuiteOpenMode.READ
        open.comicVineId shouldBe "123"

        SuiteDeepLinkParser.parse("mihonsuite://series?title=Saga")
            .shouldBeInstanceOf<SuiteDeepLink.Series>().title shouldBe "Saga"

        val search = SuiteDeepLinkParser.parse("mihonsuite://search?q=Invincible&global=false")
            .shouldBeInstanceOf<SuiteDeepLink.Search>()
        search.query shouldBe "Invincible"
        search.global shouldBe false
    }

    @Test
    fun `rejects malformed links`() {
        SuiteDeepLinkParser.parse(null).shouldBeInstanceOf<SuiteDeepLink.Invalid>()
        SuiteDeepLinkParser.parse("https://example.com").shouldBeInstanceOf<SuiteDeepLink.Invalid>()
        SuiteDeepLinkParser.parse("mihonsuite://open").shouldBeInstanceOf<SuiteDeepLink.Invalid>()
        SuiteDeepLinkParser.parse("mihonsuite://open?title=").shouldBeInstanceOf<SuiteDeepLink.Invalid>()
        SuiteDeepLinkParser.parse("mihonsuite://unknown?title=Batman").shouldBeInstanceOf<SuiteDeepLink.Invalid>()
        SuiteDeepLinkParser.parse("mihonsuite://open?title=Batman&mode=explode")
            .shouldBeInstanceOf<SuiteDeepLink.Invalid>()
        SuiteDeepLinkParser.parse("not a uri").shouldBeInstanceOf<SuiteDeepLink.Invalid>()
    }

    @Test
    fun `routes exact chapter matches to the reader and falls back otherwise`() {
        val read = SuiteDeepLinkParser.parse("mihonsuite://open?title=Batman&issue=%235")
            .shouldBeInstanceOf<SuiteDeepLink.Open>()
        SuiteDeepLinkParser.resolveOpen(read, library, chapters) shouldBe SuiteRoute.Read(10, 100)

        val missingChapter = SuiteDeepLinkParser.parse("mihonsuite://open?title=Batman&issue=99")
            .shouldBeInstanceOf<SuiteDeepLink.Open>()
        SuiteDeepLinkParser.resolveOpen(missingChapter, library, chapters) shouldBe
            SuiteRoute.Details(10, SuiteFallbackReason.NO_CHAPTER)

        val details = SuiteDeepLinkParser.parse("mihonsuite://open?title=Batman&mode=details")
            .shouldBeInstanceOf<SuiteDeepLink.Open>()
        SuiteDeepLinkParser.resolveOpen(details, library, chapters) shouldBe
            SuiteRoute.Details(10, SuiteFallbackReason.DETAILS_MODE)

        val missingSeries = SuiteDeepLinkParser.parse("mihonsuite://open?title=Unknown&issue=1")
            .shouldBeInstanceOf<SuiteDeepLink.Open>()
        SuiteDeepLinkParser.resolveOpen(missingSeries, library, chapters) shouldBe
            SuiteRoute.Search("Unknown", SuiteFallbackReason.NO_SERIES)

        val series = SuiteDeepLinkParser.parse("mihonsuite://series?title=Saga")
            .shouldBeInstanceOf<SuiteDeepLink.Series>()
        SuiteDeepLinkParser.resolveSeries(series, library) shouldBe SuiteRoute.Details(11, null)
    }
}
