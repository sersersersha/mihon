package eu.kanade.tachiyomi.suite.control

import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.security.MessageDigest

internal data class LocalControlRequest(
    val method: String,
    val path: String,
    val query: Map<String, String>,
    val headers: Map<String, String>,
    val body: String,
)

internal data class LocalControlResponse(
    val status: Int,
    val body: String,
    val contentType: String = "application/json; charset=utf-8",
) {
    fun toHttpBytes(): ByteArray {
        val payload = body.toByteArray(StandardCharsets.UTF_8)
        val reason = LocalControlHttp.reasonPhrase(status)
        val header = buildString {
            append("HTTP/1.1 ").append(status).append(' ').append(reason).append("\r\n")
            append("Content-Type: ").append(contentType).append("\r\n")
            append("Content-Length: ").append(payload.size).append("\r\n")
            append("Connection: close\r\n")
            append("Cache-Control: no-store\r\n")
            append("\r\n")
        }
        return header.toByteArray(StandardCharsets.US_ASCII) + payload
    }
}

internal object LocalControlHttp {
    const val MAX_HEADER_BYTES = 8 * 1024
    const val MAX_BODY_BYTES = 64 * 1024

    fun readRequest(input: InputStream): LocalControlRequest {
        val headerBytes = readUntilHeaderEnd(input)
        val headerText = headerBytes.toString(StandardCharsets.ISO_8859_1)
        val lines = headerText.split("\r\n")
        val requestLine = lines.firstOrNull()?.trim().orEmpty()
        val parts = requestLine.split(' ')
        if (parts.size < 2) {
            throw LocalControlHttpException(400, "Malformed request line")
        }

        val method = parts[0].uppercase()
        val rawTarget = parts[1]
        val path = rawTarget.substringBefore('?').ifEmpty { "/" }
        val query = parseQuery(rawTarget.substringAfter('?', missingDelimiterValue = ""))
        val headers = linkedMapOf<String, String>()
        for (line in lines.drop(1)) {
            if (line.isEmpty()) continue
            val separator = line.indexOf(':')
            if (separator <= 0) continue
            val name = line.substring(0, separator).trim().lowercase()
            val value = line.substring(separator + 1).trim()
            headers[name] = value
        }

        if (headers["transfer-encoding"]?.contains("chunked", ignoreCase = true) == true) {
            throw LocalControlHttpException(400, "Chunked bodies are not supported")
        }

        val contentLength = headers["content-length"]?.toIntOrNull() ?: 0
        if (contentLength < 0 || contentLength > MAX_BODY_BYTES) {
            throw LocalControlHttpException(413, "Request body is too large")
        }
        val body = if (contentLength == 0) {
            ""
        } else {
            val buffer = ByteArray(contentLength)
            var offset = 0
            while (offset < contentLength) {
                val read = input.read(buffer, offset, contentLength - offset)
                if (read < 0) {
                    throw LocalControlHttpException(400, "Unexpected end of request body")
                }
                offset += read
            }
            buffer.toString(StandardCharsets.UTF_8)
        }

        return LocalControlRequest(
            method = method,
            path = path,
            query = query,
            headers = headers,
            body = body,
        )
    }

    fun isAuthorized(request: LocalControlRequest, token: String): Boolean {
        val expected = token.trim()
        if (expected.isEmpty()) return true
        val bearer = request.headers["authorization"]
            ?.takeIf { it.startsWith("Bearer ", ignoreCase = true) }
            ?.substring(7)
            ?.trim()
        val headerToken = request.headers["x-auth-token"]?.trim()
        return tokensMatch(bearer, expected) || tokensMatch(headerToken, expected)
    }

    fun jsonError(status: Int, message: String): LocalControlResponse {
        val escaped = message.replace("\\", "\\\\").replace("\"", "\\\"")
        return LocalControlResponse(status, """{"error":"$escaped"}""")
    }

    private fun readUntilHeaderEnd(input: InputStream): ByteArray {
        val output = ByteArrayOutputStream()
        var match = 0
        while (output.size() < MAX_HEADER_BYTES) {
            val next = input.read()
            if (next < 0) {
                throw LocalControlHttpException(400, "Unexpected end of request headers")
            }
            output.write(next)
            match = when {
                match == 0 && next == '\r'.code -> 1
                match == 1 && next == '\n'.code -> 2
                match == 2 && next == '\r'.code -> 3
                match == 3 && next == '\n'.code -> return output.toByteArray()
                next == '\r'.code -> 1
                else -> 0
            }
        }
        throw LocalControlHttpException(431, "Request headers are too large")
    }

    private fun parseQuery(rawQuery: String): Map<String, String> {
        if (rawQuery.isEmpty()) return emptyMap()
        return rawQuery.split('&')
            .mapNotNull { pair ->
                if (pair.isEmpty()) return@mapNotNull null
                val key = decode(pair.substringBefore('='))
                if (key.isEmpty()) return@mapNotNull null
                val value = decode(pair.substringAfter('=', missingDelimiterValue = ""))
                key to value
            }
            .toMap()
    }

    private fun decode(value: String): String {
        return URLDecoder.decode(value, "UTF-8")
    }

    private fun tokensMatch(actual: String?, expected: String): Boolean {
        if (actual.isNullOrEmpty()) return false
        val actualBytes = actual.toByteArray(StandardCharsets.UTF_8)
        val expectedBytes = expected.toByteArray(StandardCharsets.UTF_8)
        return MessageDigest.isEqual(actualBytes, expectedBytes)
    }

    internal fun reasonPhrase(status: Int): String = when (status) {
        200 -> "OK"
        400 -> "Bad Request"
        401 -> "Unauthorized"
        404 -> "Not Found"
        405 -> "Method Not Allowed"
        413 -> "Payload Too Large"
        431 -> "Request Header Fields Too Large"
        500 -> "Internal Server Error"
        else -> "OK"
    }
}

internal class LocalControlHttpException(
    val status: Int,
    override val message: String,
) : Exception(message)
