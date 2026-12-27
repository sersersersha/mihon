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
    fun `rejects an add request without a url`() {
        val error = runCatching {
            LocalControlModels.parseAddItems("""{"source":1}""")
        }.exceptionOrNull() as LocalControlHttpException
        error.status shouldBe 400
    }
}
