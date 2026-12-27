package eu.kanade.tachiyomi.suite.control

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import java.io.ByteArrayInputStream

class LocalControlHttpTest {

    @Test
    fun `parses a GET request with a query string`() {
        val raw = "GET /search?q=one%20piece&limit=10 HTTP/1.1\r\nHost: 127.0.0.1\r\n\r\n"
        val request = LocalControlHttp.readRequest(ByteArrayInputStream(raw.toByteArray()))
        request.method shouldBe "GET"
        request.path shouldBe "/search"
        request.query["q"] shouldBe "one piece"
        request.query["limit"] shouldBe "10"
        request.body shouldBe ""
    }

    @Test
    fun `parses all and ignoreLang query flags`() {
        val raw = "GET /sources?all=true&ignoreLang=true HTTP/1.1\r\nHost: 127.0.0.1\r\n\r\n"
        val request = LocalControlHttp.readRequest(ByteArrayInputStream(raw.toByteArray()))
        request.path shouldBe "/sources"
        request.query["all"] shouldBe "true"
        request.query["ignoreLang"] shouldBe "true"
        LocalControlModels.ignoreLangFilter(request.query) shouldBe true
    }

    @Test
    fun `parses a POST request body`() {
        val body = """{"source":1,"url":"/manga/1"}"""
        val raw = "POST /library/add HTTP/1.1\r\nContent-Length: ${body.length}\r\n\r\n$body"
        val request = LocalControlHttp.readRequest(ByteArrayInputStream(raw.toByteArray()))
        request.method shouldBe "POST"
        request.path shouldBe "/library/add"
        request.body shouldBe body
    }

    @Test
    fun `accepts a matching bearer token and rejects a missing one`() {
        val request = LocalControlRequest(
            method = "GET",
            path = "/sources",
            query = emptyMap(),
            headers = mapOf("authorization" to "Bearer secret"),
            body = "",
        )
        LocalControlHttp.isAuthorized(request, "secret") shouldBe true
        LocalControlHttp.isAuthorized(request, "other") shouldBe false
        LocalControlHttp.isAuthorized(request.copy(headers = emptyMap()), "secret") shouldBe false
        LocalControlHttp.isAuthorized(request.copy(headers = emptyMap()), "") shouldBe true
    }

    @Test
    fun `rejects chunked request bodies`() {
        val raw = "POST /library/add HTTP/1.1\r\nTransfer-Encoding: chunked\r\n\r\n"
        val error = runCatching {
            LocalControlHttp.readRequest(ByteArrayInputStream(raw.toByteArray()))
        }.exceptionOrNull() as LocalControlHttpException
        error.status shouldBe 400
    }
}
