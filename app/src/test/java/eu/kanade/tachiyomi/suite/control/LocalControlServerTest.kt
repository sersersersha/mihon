package eu.kanade.tachiyomi.suite.control

import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import org.junit.jupiter.api.Test
import java.net.InetSocketAddress
import java.net.Socket

class LocalControlServerTest {

    @Test
    fun `serves requests on loopback and stops cleanly`() {
        val server = LocalControlServer(port = 0) { request ->
            LocalControlResponse(200, """{"path":"${request.path}"}""")
        }
        server.start()
        try {
            server.isRunning shouldBe true
            Socket().use { socket ->
                socket.connect(InetSocketAddress(LocalControlServer.LOOPBACK_HOST, server.boundPort), 2_000)
                socket.soTimeout = 2_000
                socket.getOutputStream().write(
                    "GET /sources HTTP/1.1\r\nHost: 127.0.0.1\r\n\r\n".toByteArray(),
                )
                socket.getOutputStream().flush()
                val response = socket.getInputStream().bufferedReader().readText()
                response.shouldContain("HTTP/1.1 200 OK")
                response.shouldContain(""""path":"/sources"""")
            }
        } finally {
            server.stop()
        }
        server.isRunning shouldBe false
    }
}
