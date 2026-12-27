package eu.kanade.tachiyomi.suite

import android.content.Context
import android.content.Intent
import logcat.LogPriority
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.chapter.model.Chapter

object SuiteReadNotifier {

    fun notifyChapterRead(
        context: Context,
        seriesTitle: String,
        chapter: Chapter,
    ) {
        try {
            val preferences = SuitePreferences.from(context)
            if (!preferences.notifyChapterRead.get()) return
            val action = "${context.packageName}.ACTION_CHAPTER_READ"
            val extras = Intent(action).apply {
                putExtra("series_title", seriesTitle)
                putExtra("chapter_name", chapter.name)
                putExtra("chapter_number", chapter.chapterNumber)
                putExtra("read", true)
                putExtra("last_page_read", chapter.lastPageRead)
                putExtra("timestamp", System.currentTimeMillis())
            }
            send(context, preferences.releaseDeckPackageName(), extras)
            send(context, preferences.halftonePackageName(), extras)
        } catch (e: Exception) {
            logcat(LogPriority.WARN, e) { "Could not notify companion apps that a chapter was read" }
        }
    }

    private fun send(context: Context, packageName: String, template: Intent) {
        try {
            val intent = Intent(template).setPackage(packageName)
            context.sendBroadcast(intent)
        } catch (e: Exception) {
            logcat(LogPriority.WARN, e) { "Could not send chapter-read broadcast to $packageName" }
        }
    }
}
