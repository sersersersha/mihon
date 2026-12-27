package eu.kanade.tachiyomi.suite.control

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import logcat.LogPriority
import tachiyomi.core.common.util.system.logcat
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.atomic.AtomicBoolean

internal class LocalControlServer(
    private val port: Int,
    private val handler: suspend (LocalControlRequest) -> LocalControlResponse,
) {
    private val running = AtomicBoolean(false)
    private var serverSocket: ServerSocket? = null
    private var acceptThread: Thread? = null
    private var scope: CoroutineScope? = null

    val isRunning: Boolean
        get() = running.get()

    val boundPort: Int
        get() = serverSocket?.localPort ?: port

    @Synchronized
    fun start() {
        if (running.get()) return

        val bindAddress = InetAddress.getByName(LOOPBACK_HOST)
        check(bindAddress.isLoopbackAddress) { "Local control server must bind to a loopback address" }

        val socket = ServerSocket()
        socket.reuseAddress = true
        socket.bind(InetSocketAddress(bindAddress, port))
        val localAddress = socket.inetAddress
        check(localAddress.isLoopbackAddress) { "Local control server bound to a non-loopback address" }

        val serverScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        serverSocket = socket
        scope = serverScope
        running.set(true)
        acceptThread = Thread({ acceptLoop(socket, serverScope) }, "LocalControlServer").apply {
            isDaemon = true
            start()
        }
        logcat { "Local control server listening on $LOOPBACK_HOST:$port" }
    }

    @Synchronized
    fun stop() {
        if (!running.getAndSet(false)) return
        try {
            serverSocket?.close()
        } catch (e: Exception) {
            logcat(LogPriority.WARN, e) { "Failed to close the local control server socket" }
        }
        serverSocket = null
        scope?.cancel()
        scope = null
        acceptThread = null
        logcat { "Local control server stopped" }
    }

    private fun acceptLoop(socket: ServerSocket, serverScope: CoroutineScope) {
        while (running.get()) {
            val client = try {
                socket.accept()
            } catch (e: Exception) {
                if (running.get()) {
                    logcat(LogPriority.WARN, e) { "Local control server accept failed" }
                }
                break
            }
            serverScope.launch {
                handleClient(client)
            }
        }
    }

    private suspend fun handleClient(client: Socket) {
        client.use { socket ->
            socket.soTimeout = SOCKET_TIMEOUT_MS
            val remote = socket.inetAddress
            if (remote == null || !remote.isLoopbackAddress) {
                logcat(LogPriority.WARN) { "Rejected a non-loopback local control connection" }
                return
            }
            val response = try {
                val request = LocalControlHttp.readRequest(socket.getInputStream())
                handler(request)
            } catch (e: LocalControlHttpException) {
                LocalControlHttp.jsonError(e.status, e.message)
            } catch (e: Exception) {
                logcat(LogPriority.ERROR, e) { "Local control request failed" }
                LocalControlHttp.jsonError(500, "Internal server error")
            }
            try {
                socket.getOutputStream().write(response.toHttpBytes())
                socket.getOutputStream().flush()
            } catch (e: Exception) {
                logcat(LogPriority.WARN, e) { "Failed to write a local control response" }
            }
        }
    }

    companion object {
        const val LOOPBACK_HOST = "127.0.0.1"
        const val DEFAULT_PORT = 8080
        private const val SOCKET_TIMEOUT_MS = 15_000
    }
}
