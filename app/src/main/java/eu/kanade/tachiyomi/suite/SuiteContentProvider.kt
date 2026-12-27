package eu.kanade.tachiyomi.suite

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.Binder
import android.os.Process
import logcat.LogPriority
import tachiyomi.core.common.util.system.logcat

class SuiteContentProvider : ContentProvider() {

    override fun onCreate(): Boolean = true

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?,
    ): Cursor {
        val context = context ?: return emptyCursor(SuiteContentContract.SERIES_COLUMNS)
        return try {
            val preferences = SuitePreferences.from(context)
            if (!preferences.syncProviderEnabled.get()) {
                return emptyCursor(columnsFor(uri))
            }
            if (!callerAllowed(preferences)) {
                logcat(LogPriority.WARN) { "Suite provider denied caller ${callingPackageName()}" }
                return emptyCursor(columnsFor(uri))
            }
            val parsed = SuiteContentContract.parse(uri.toString())
            kotlinx.coroutines.runBlocking {
                when (parsed) {
                    is SuiteProviderQuery.Series -> seriesCursor(context, parsed, projection)
                    is SuiteProviderQuery.Chapters -> chaptersCursor(context, parsed, projection)
                    is SuiteProviderQuery.Status -> statusCursor(context, parsed, projection)
                    is SuiteProviderQuery.Invalid -> emptyCursor(columnsFor(uri))
                }
            }
        } catch (e: Exception) {
            logcat(LogPriority.ERROR, e) { "Suite provider query failed" }
            emptyCursor(columnsFor(uri))
        }
    }

    override fun getType(uri: Uri): String? {
        return when (SuiteContentContract.parse(uri.toString())) {
            is SuiteProviderQuery.Series -> "vnd.android.cursor.dir/vnd.mihonsuite.series"
            is SuiteProviderQuery.Chapters -> "vnd.android.cursor.dir/vnd.mihonsuite.chapters"
            is SuiteProviderQuery.Status -> "vnd.android.cursor.item/vnd.mihonsuite.status"
            is SuiteProviderQuery.Invalid -> null
        }
    }

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0

    override fun update(
        uri: Uri,
        values: ContentValues?,
        selection: String?,
        selectionArgs: Array<out String>?,
    ): Int = 0

    private suspend fun seriesCursor(
        context: android.content.Context,
        query: SuiteProviderQuery.Series,
        projection: Array<out String>?,
    ): Cursor {
        val columns = projected(SuiteContentContract.SERIES_COLUMNS, projection)
        val cursor = MatrixCursor(columns)
        SuiteLibraryIndex.from(context).seriesRows(query.title).forEach { row ->
            cursor.addRow(project(columns, SuiteContentContract.SERIES_COLUMNS, SuiteContentContract.seriesRow(row)))
        }
        return cursor
    }

    private suspend fun chaptersCursor(
        context: android.content.Context,
        query: SuiteProviderQuery.Chapters,
        projection: Array<out String>?,
    ): Cursor {
        val columns = projected(SuiteContentContract.CHAPTER_COLUMNS, projection)
        val cursor = MatrixCursor(columns)
        SuiteLibraryIndex.from(context).chapterRows(query.seriesId, query.title, query.since).forEach { row ->
            cursor.addRow(project(columns, SuiteContentContract.CHAPTER_COLUMNS, SuiteContentContract.chapterRow(row)))
        }
        return cursor
    }

    private suspend fun statusCursor(
        context: android.content.Context,
        query: SuiteProviderQuery.Status,
        projection: Array<out String>?,
    ): Cursor {
        val columns = projected(SuiteContentContract.STATUS_COLUMNS, projection)
        val cursor = MatrixCursor(columns)
        val row = SuiteLibraryIndex.from(context).statusRow(query.title, query.issue)
        cursor.addRow(project(columns, SuiteContentContract.STATUS_COLUMNS, SuiteContentContract.statusRow(row)))
        return cursor
    }

    private fun callerAllowed(preferences: SuitePreferences): Boolean {
        val callingPackage = callingPackageName()
        return SuiteContentContract.isCallerAllowed(callingPackage, preferences.allowedPackages())
    }

    private fun callingPackageName(): String? {
        callingPackage?.let { return it }
        val uid = Binder.getCallingUid()
        if (uid == Process.myUid()) return context?.packageName
        return context?.packageManager?.getPackagesForUid(uid)?.firstOrNull()
    }

    private fun columnsFor(uri: Uri): Array<String> {
        return when (SuiteContentContract.parse(uri.toString())) {
            is SuiteProviderQuery.Chapters -> SuiteContentContract.CHAPTER_COLUMNS
            is SuiteProviderQuery.Status -> SuiteContentContract.STATUS_COLUMNS
            else -> SuiteContentContract.SERIES_COLUMNS
        }
    }

    private fun emptyCursor(columns: Array<String>): Cursor = MatrixCursor(columns)

    private fun projected(all: Array<String>, projection: Array<out String>?): Array<String> {
        if (projection.isNullOrEmpty()) return all
        val allowed = all.toSet()
        val filtered = projection.filter { it in allowed }.toTypedArray()
        return if (filtered.isEmpty()) all else filtered
    }

    private fun project(columns: Array<String>, all: Array<String>, row: Array<Any?>): Array<Any?> {
        if (columns.contentEquals(all)) return row
        val index = all.withIndex().associate { it.value to it.index }
        return Array(columns.size) { i -> row[index.getValue(columns[i])] }
    }
}
