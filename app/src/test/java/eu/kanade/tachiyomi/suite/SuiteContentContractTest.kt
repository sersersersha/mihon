package eu.kanade.tachiyomi.suite

import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import org.junit.jupiter.api.Test

class SuiteContentContractTest {

    @Test
    fun `parses series, chapters, and status queries`() {
        val series = SuiteContentContract.parse("content://app.mihon.suite.suite.provider/series?title=Batman")
            .shouldBeInstanceOf<SuiteProviderQuery.Series>()
        series.title shouldBe "Batman"

        val chapters = SuiteContentContract.parse(
            "content://app.mihon.suite.suite.provider/chapters?series_id=10&title=Batman&since=1700000000000",
        ).shouldBeInstanceOf<SuiteProviderQuery.Chapters>()
        chapters.seriesId shouldBe 10L
        chapters.title shouldBe "Batman"
        chapters.since shouldBe 1_700_000_000_000L

        val status = SuiteContentContract.parse(
            "content://app.mihon.suite.suite.provider/status?title=Batman&issue=5",
        ).shouldBeInstanceOf<SuiteProviderQuery.Status>()
        status.title shouldBe "Batman"
        status.issue shouldBe "5"
    }

    @Test
    fun `rejects unknown or incomplete provider uris`() {
        SuiteContentContract.parse("content://app.mihon.suite.suite.provider/secrets")
            .shouldBeInstanceOf<SuiteProviderQuery.Invalid>()
        SuiteContentContract.parse("content://app.mihon.suite.suite.provider/status?issue=5")
            .shouldBeInstanceOf<SuiteProviderQuery.Invalid>()
        SuiteContentContract.parse("mihonsuite://open?title=Batman")
            .shouldBeInstanceOf<SuiteProviderQuery.Invalid>()
        SuiteContentContract.parse("").shouldBeInstanceOf<SuiteProviderQuery.Invalid>()
    }

    @Test
    fun `maps safe response rows and allowlists callers`() {
        SuiteContentContract.seriesRow(
            SuiteSeriesRow(1, "Batman", true, "Local", 12, 4, 2, 99L),
        ).toList() shouldBe listOf(1L, "Batman", 1, "Local", 12, 4, 2, 99L)

        SuiteContentContract.chapterRow(
            SuiteChapterRow(5, 1, "Batman", "Issue 5", "5", true, 20, 50L, false),
        ).toList() shouldBe listOf(5L, 1L, "Batman", "Issue 5", "5", 1, 20, 50L, 0)

        SuiteContentContract.statusRow(
            SuiteStatusRow(true, 20, true, true, 5, 1),
        ).toList() shouldBe listOf(1, 20, 1, 1, 5L, 1L)

        SuiteContentContract.authority("app.mihon.suite") shouldBe "app.mihon.suite.suite.provider"
        SuiteContentContract.isCallerAllowed("com.releasedeck.app", setOf("com.releasedeck.app")) shouldBe true
        SuiteContentContract.isCallerAllowed("com.other.app", setOf("com.releasedeck.app")) shouldBe false
        SuiteContentContract.isCallerAllowed(null, setOf("com.releasedeck.app")) shouldBe true
    }
}
