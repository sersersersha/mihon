package eu.kanade.tachiyomi.suite

import android.content.Context
import tachiyomi.core.common.preference.AndroidPreferenceStore
import tachiyomi.core.common.preference.Preference
import tachiyomi.core.common.preference.PreferenceStore

class SuitePreferences(
    preferenceStore: PreferenceStore,
) {
    val deepLinksEnabled: Preference<Boolean> = preferenceStore.getBoolean("suite_deeplinks_enabled", true)

    val syncProviderEnabled: Preference<Boolean> = preferenceStore.getBoolean("suite_sync_provider_enabled", false)

    val notifyChapterRead: Preference<Boolean> = preferenceStore.getBoolean("suite_notify_chapter_read", false)

    val returnTripActionsEnabled: Preference<Boolean> = preferenceStore.getBoolean("suite_return_trip_actions", true)

    val releaseDeckPackage: Preference<String> = preferenceStore.getString(
        "suite_releasedeck_package",
        DEFAULT_RELEASEDECK_PACKAGE,
    )

    val halftonePackage: Preference<String> = preferenceStore.getString(
        "suite_halftone_package",
        DEFAULT_HALFTONE_PACKAGE,
    )

    val extraAllowlistPackages: Preference<String> = preferenceStore.getString("suite_allowlist_packages", "")

    val controlServerEnabled: Preference<Boolean> = preferenceStore.getBoolean("suite_control_server_enabled", false)

    val controlServerToken: Preference<String> = preferenceStore.getString("suite_control_server_token", "")

    fun releaseDeckPackageName(): String = sanitizePackageName(releaseDeckPackage.get(), DEFAULT_RELEASEDECK_PACKAGE)

    fun halftonePackageName(): String = sanitizePackageName(halftonePackage.get(), DEFAULT_HALFTONE_PACKAGE)

    fun allowedPackages(): Set<String> {
        val extras = extraAllowlistPackages.get()
            .split(',', ';', ' ', '\n')
            .map { it.trim() }
            .filter { isValidPackageName(it) }
        return buildSet {
            add(releaseDeckPackageName())
            add(halftonePackageName())
            addAll(extras)
        }
    }

    companion object {
        const val DEFAULT_RELEASEDECK_PACKAGE = "com.releasedeck.app"
        const val DEFAULT_HALFTONE_PACKAGE = "com.aistudio.halftone.krmxpz"

        private val PACKAGE_NAME = Regex("^[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)+$")

        fun from(context: Context): SuitePreferences {
            return SuitePreferences(AndroidPreferenceStore(context.applicationContext))
        }

        fun isValidPackageName(value: String): Boolean = PACKAGE_NAME.matches(value)

        fun sanitizePackageName(value: String, fallback: String): String {
            val trimmed = value.trim()
            return if (isValidPackageName(trimmed)) trimmed else fallback
        }
    }
}
