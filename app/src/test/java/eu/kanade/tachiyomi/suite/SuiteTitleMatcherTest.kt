package eu.kanade.tachiyomi.suite

import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

class SuiteTitleMatcherTest {

    @Test
    fun `normalizes punctuation, year tags, and leading articles`() {
        SuiteTitleMatcher.normalize("The Batman: Year One (2025)!") shouldBe "batman year one"
        SuiteTitleMatcher.normalize("  Saga [2012]  ") shouldBe "saga"
    }

    @Test
    fun `matches subtitle and volume variants`() {
        SuiteTitleMatcher.matches("Batman", "Batman: The Court of Owls") shouldBe true
        SuiteTitleMatcher.matches("Invincible Vol. 1", "Invincible") shouldBe true
        SuiteTitleMatcher.matches("Paper Girls", "Saga") shouldBe false
    }

    @Test
    fun `picks the closest library title`() {
        val library = listOf(
            SuiteSeriesCandidate(1, "Something Else"),
            SuiteSeriesCandidate(2, "Absolute Batman (2024)", listOf("Batman")),
        )
        SuiteTitleMatcher.bestMatch("batman", library).shouldNotBeNull().id shouldBe 2
        SuiteTitleMatcher.bestMatch("unknown series", library).shouldBeNull()
    }
}
