package eu.kanade.tachiyomi.suite

import android.content.Context
import android.content.Intent
import android.widget.Toast
import eu.kanade.tachiyomi.ui.reader.ReaderActivity
import logcat.LogPriority
import mihon.core.navigation.GlobalSearchRoute
import mihon.core.navigation.MangaRoute
import mihon.core.navigation.Navigator
import tachiyomi.core.common.util.system.logcat

object SuiteDeepLinkHandler {

    suspend fun handle(
        context: Context,
        uriString: String?,
        navigator: Navigator,
    ) {
        try {
            val preferences = SuitePreferences.from(context)
            if (!preferences.deepLinksEnabled.get()) {
                toast(context, "Mihon Suite deep links are turned off")
                return
            }
            when (val link = SuiteDeepLinkParser.parse(uriString)) {
                is SuiteDeepLink.Invalid -> toast(context, "That Mihon Suite link is not valid")
                is SuiteDeepLink.Search -> openSearch(context, navigator, link.query, null)
                is SuiteDeepLink.Series -> applyRoute(
                    context,
                    navigator,
                    SuiteDeepLinkParser.resolveSeries(link, SuiteLibraryIndex.from(context).libraryCandidates()),
                )
                is SuiteDeepLink.Open -> {
                    val index = SuiteLibraryIndex.from(context)
                    val library = index.libraryCandidates()
                    val match = SuiteTitleMatcher.bestMatch(link.title, library)
                    val chapters = if (match != null) {
                        mapOf(match.id to index.chaptersFor(match.id))
                    } else {
                        emptyMap()
                    }
                    applyRoute(context, navigator, SuiteDeepLinkParser.resolveOpen(link, library, chapters))
                }
            }
        } catch (e: Exception) {
            logcat(LogPriority.ERROR, e) { "Failed to handle Mihon Suite deep link" }
            toast(context, "Could not open that Mihon Suite link")
        }
    }

    private fun applyRoute(context: Context, navigator: Navigator, route: SuiteRoute) {
        when (route) {
            is SuiteRoute.Read -> {
                context.startActivity(ReaderActivity.newIntent(context, route.seriesId, route.chapterId))
            }
            is SuiteRoute.Details -> {
                navigator.replaceAll(MangaRoute(route.seriesId, false))
                when (route.reason) {
                    SuiteFallbackReason.NO_CHAPTER -> {
                        toast(context, "That issue was not found, so the series page was opened")
                    }
                    SuiteFallbackReason.NO_CHAPTER_REQUESTED -> toast(context, "Opened the series page")
                    else -> Unit
                }
            }
            is SuiteRoute.Search -> openSearch(context, navigator, route.query, route.reason)
        }
    }

    private fun openSearch(
        context: Context,
        navigator: Navigator,
        query: String,
        reason: SuiteFallbackReason?,
    ) {
        navigator.replaceAll(GlobalSearchRoute(query))
        if (reason == SuiteFallbackReason.NO_SERIES) {
            toast(context, "That series is not in the library, so search was opened")
        }
    }

    private fun toast(context: Context, message: String) {
        Toast.makeText(context.applicationContext, message, Toast.LENGTH_SHORT).show()
    }
}

fun Intent.suiteDeepLinkUri(): String? {
    val data = data ?: return null
    return if (data.scheme.equals(SuiteDeepLinkParser.SCHEME, ignoreCase = true)) data.toString() else null
}
