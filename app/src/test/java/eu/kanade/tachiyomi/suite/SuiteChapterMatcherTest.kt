package eu.kanade.tachiyomi.suite

import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

class SuiteChapterMatcherTest {

    @Test
    fun `parses common issue and chapter formats`() {
        SuiteChapterMatcher.parseNumber("5") shouldBe 5.0
        SuiteChapterMatcher.parseNumber("#5") shouldBe 5.0
        SuiteChapterMatcher.parseNumber("005") shouldBe 5.0
        SuiteChapterMatcher.parseNumber("Issue 5") shouldBe 5.0
        SuiteChapterMatcher.parseNumber("Ch. 5") shouldBe 5.0
        SuiteChapterMatcher.parseNumber("Chapter 5") shouldBe 5.0
        SuiteChapterMatcher.parseNumber("5.1") shouldBe 5.1
    }

    @Test
    fun `matches chapters by number and special names`() {
        SuiteChapterMatcher.matches("5", "Chapter 5: Hello", "5") shouldBe true
        SuiteChapterMatcher.matches("#005", "Issue 5", null) shouldBe true
        SuiteChapterMatcher.matches("5.1", "Chapter 5.1", "5.1") shouldBe true
        SuiteChapterMatcher.matches("Special", "Summer Special", null) shouldBe true
        SuiteChapterMatcher.matches("Annual", "Chapter 5", "5") shouldBe false
    }

    @Test
    fun `finds the matching chapter candidate`() {
        val chapters = listOf(
            SuiteChapterCandidate(1, "Chapter 4", "4"),
            SuiteChapterCandidate(2, "Chapter 5", "5"),
            SuiteChapterCandidate(3, "Special", null),
        )
        SuiteChapterMatcher.findMatch("Issue 5", chapters).shouldNotBeNull().id shouldBe 2
        SuiteChapterMatcher.findMatch("Special", chapters).shouldNotBeNull().id shouldBe 3
        SuiteChapterMatcher.findMatch("99", chapters).shouldBeNull()
    }
}
