package eu.kanade.tachiyomi.suite

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.widget.Toast
import androidx.core.net.toUri
import logcat.LogPriority
import tachiyomi.core.common.util.system.logcat

object SuiteCompanionActions {

    fun trackSeriesInHalftone(context: Context, seriesTitle: String) {
        val preferences = SuitePreferences.from(context)
        val pkg = preferences.halftonePackageName()
        val uri = "halftone://series?title=${Uri.encode(seriesTitle)}".toUri()
        if (!launchView(context, uri, pkg)) {
            shareText(context, pkg, seriesTitle, "Track in Halftone")
        }
    }

    fun trackIssueInHalftone(context: Context, seriesTitle: String, issue: String, read: Boolean) {
        val preferences = SuitePreferences.from(context)
        val pkg = preferences.halftonePackageName()
        val uri = "halftone://issue?title=${Uri.encode(seriesTitle)}&issue=${Uri.encode(issue)}&read=$read".toUri()
        if (!launchView(context, uri, pkg)) {
            shareText(context, pkg, "$seriesTitle $issue", "Track in Halftone")
        }
    }

    fun checkReleasesInReleaseDeck(context: Context, seriesTitle: String) {
        val preferences = SuitePreferences.from(context)
        val pkg = preferences.releaseDeckPackageName()
        val uri = "releasedeck://series?title=${Uri.encode(seriesTitle)}".toUri()
        if (!launchView(context, uri, pkg)) {
            launchPackage(context, pkg)
        }
    }

    fun isInstalled(context: Context, packageName: String): Boolean {
        return try {
            context.packageManager.getPackageInfo(packageName, 0)
            true
        } catch (_: PackageManager.NameNotFoundException) {
            false
        } catch (e: Exception) {
            logcat(LogPriority.WARN, e) { "Could not check whether $packageName is installed" }
            false
        }
    }

    private fun launchView(context: Context, uri: Uri, packageName: String): Boolean {
        return try {
            val intent = Intent(Intent.ACTION_VIEW, uri).apply {
                setPackage(packageName)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (intent.resolveActivity(context.packageManager) == null) return false
            context.startActivity(intent)
            true
        } catch (_: ActivityNotFoundException) {
            false
        } catch (e: Exception) {
            logcat(LogPriority.WARN, e) { "Could not open $uri in $packageName" }
            false
        }
    }

    private fun launchPackage(context: Context, packageName: String) {
        try {
            val launch = context.packageManager.getLaunchIntentForPackage(packageName)
            if (launch == null) {
                toast(context, "ReleaseDeck is not installed")
                return
            }
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(launch)
        } catch (e: Exception) {
            logcat(LogPriority.WARN, e) { "Could not launch $packageName" }
            toast(context, "ReleaseDeck is not installed")
        }
    }

    private fun shareText(context: Context, packageName: String, text: String, chooserTitle: String) {
        try {
            val send = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, text)
                setPackage(packageName)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (send.resolveActivity(context.packageManager) != null) {
                context.startActivity(send)
                return
            }
            val fallback = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, text)
            }
            context.startActivity(Intent.createChooser(fallback, chooserTitle).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: Exception) {
            logcat(LogPriority.WARN, e) { "Could not share with $packageName" }
            toast(context, "Halftone is not installed")
        }
    }

    private fun toast(context: Context, message: String) {
        Toast.makeText(context.applicationContext, message, Toast.LENGTH_SHORT).show()
    }
}
