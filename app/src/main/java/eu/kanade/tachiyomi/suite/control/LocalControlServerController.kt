package eu.kanade.tachiyomi.suite.control

import android.content.Context
import eu.kanade.tachiyomi.suite.SuitePreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import logcat.LogPriority
import mihon.app.di.appGraph
import tachiyomi.core.common.util.system.logcat

class LocalControlServerController(
    context: Context,
) {
    private val appContext = context.applicationContext
    private val preferences = SuitePreferences.from(appContext)
    private var server: LocalControlServer? = null

    fun startObserving(scope: CoroutineScope) {
        preferences.controlServerEnabled.changes()
            .onEach { enabled ->
                if (enabled) start() else stop()
            }
            .launchIn(scope)
    }

    @Synchronized
    fun start() {
        if (server?.isRunning == true) return
        val api = LocalControlApi(appContext.appGraph, preferences)
        val next = LocalControlServer(LocalControlServer.DEFAULT_PORT) { request ->
            api.handle(request)
        }
        try {
            next.start()
            server = next
        } catch (e: Exception) {
            next.stop()
            logcat(LogPriority.ERROR, e) { "Failed to start the local control server" }
        }
    }

    @Synchronized
    fun stop() {
        server?.stop()
        server = null
    }

    companion object {
        fun from(context: Context): LocalControlServerController = LocalControlServerController(context)
    }
}
