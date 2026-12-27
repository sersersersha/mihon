package eu.kanade.tachiyomi.suite

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import eu.kanade.presentation.more.settings.Preference
import eu.kanade.presentation.more.settings.screen.SearchableSettings
import eu.kanade.tachiyomi.BuildConfig
import eu.kanade.tachiyomi.suite.control.LocalControlServer
import eu.kanade.tachiyomi.util.system.copyToClipboard
import kotlinx.serialization.Serializable
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.collectAsState

@Serializable
data object SettingsSuiteScreen : SearchableSettings {

    @ReadOnlyComposable
    @Composable
    override fun getTitleRes() = MR.strings.pref_category_suite

    @Composable
    override fun getPreferences(): List<Preference> {
        val context = LocalContext.current
        val preferences = remember { SuitePreferences.from(context) }
        val releaseDeckPackage by preferences.releaseDeckPackage.collectAsState()
        val halftonePackage by preferences.halftonePackage.collectAsState()
        val releaseDeckInstalled = remember(releaseDeckPackage) {
            SuiteCompanionActions.isInstalled(
                context,
                SuitePreferences.sanitizePackageName(
                    releaseDeckPackage,
                    SuitePreferences.DEFAULT_RELEASEDECK_PACKAGE,
                ),
            )
        }
        val halftoneInstalled = remember(halftonePackage) {
            SuiteCompanionActions.isInstalled(
                context,
                SuitePreferences.sanitizePackageName(
                    halftonePackage,
                    SuitePreferences.DEFAULT_HALFTONE_PACKAGE,
                ),
            )
        }
        val applicationId = BuildConfig.APPLICATION_ID
        val authority = SuiteContentContract.authority(applicationId)
        val controlServerUrl = "http://${LocalControlServer.LOOPBACK_HOST}:${LocalControlServer.DEFAULT_PORT}"

        return listOf(
            Preference.PreferenceGroup(
                title = stringResource(MR.strings.pref_suite_group_features),
                preferenceItems = listOf(
                    Preference.PreferenceItem.SwitchPreference(
                        preference = preferences.deepLinksEnabled,
                        title = stringResource(MR.strings.pref_suite_deeplinks),
                        subtitle = stringResource(MR.strings.pref_suite_deeplinks_summary),
                    ),
                    Preference.PreferenceItem.SwitchPreference(
                        preference = preferences.syncProviderEnabled,
                        title = stringResource(MR.strings.pref_suite_sync),
                        subtitle = stringResource(MR.strings.pref_suite_sync_summary),
                    ),
                    Preference.PreferenceItem.InfoPreference(
                        title = stringResource(MR.strings.pref_suite_sync_warning),
                    ),
                    Preference.PreferenceItem.SwitchPreference(
                        preference = preferences.notifyChapterRead,
                        title = stringResource(MR.strings.pref_suite_notify_read),
                        subtitle = stringResource(MR.strings.pref_suite_notify_read_summary),
                    ),
                    Preference.PreferenceItem.SwitchPreference(
                        preference = preferences.returnTripActionsEnabled,
                        title = stringResource(MR.strings.pref_suite_return_trip),
                        subtitle = stringResource(MR.strings.pref_suite_return_trip_summary),
                    ),
                ),
            ),
            Preference.PreferenceGroup(
                title = stringResource(MR.strings.pref_suite_group_control_server),
                preferenceItems = listOf(
                    Preference.PreferenceItem.InfoPreference(
                        title = stringResource(MR.strings.pref_suite_control_server_info),
                    ),
                    Preference.PreferenceItem.SwitchPreference(
                        preference = preferences.controlServerEnabled,
                        title = stringResource(MR.strings.pref_suite_control_server),
                        subtitle = stringResource(MR.strings.pref_suite_control_server_summary),
                    ),
                    Preference.PreferenceItem.EditTextPreference(
                        preference = preferences.controlServerToken,
                        title = stringResource(MR.strings.pref_suite_control_server_token),
                    ),
                    Preference.PreferenceItem.InfoPreference(
                        title = stringResource(MR.strings.pref_suite_control_server_token_summary),
                    ),
                    Preference.PreferenceItem.TextPreference(
                        title = stringResource(MR.strings.pref_suite_control_server_address),
                        subtitle = controlServerUrl,
                        onClick = { context.copyToClipboard(controlServerUrl, controlServerUrl) },
                    ),
                ),
            ),
            Preference.PreferenceGroup(
                title = stringResource(MR.strings.pref_suite_group_apps),
                preferenceItems = listOf(
                    Preference.PreferenceItem.EditTextPreference(
                        preference = preferences.releaseDeckPackage,
                        title = stringResource(MR.strings.pref_suite_releasedeck_package),
                    ),
                    Preference.PreferenceItem.EditTextPreference(
                        preference = preferences.halftonePackage,
                        title = stringResource(MR.strings.pref_suite_halftone_package),
                    ),
                    Preference.PreferenceItem.EditTextPreference(
                        preference = preferences.extraAllowlistPackages,
                        title = stringResource(MR.strings.pref_suite_allowlist),
                    ),
                    Preference.PreferenceItem.InfoPreference(
                        title = stringResource(MR.strings.pref_suite_allowlist_summary),
                    ),
                    Preference.PreferenceItem.TextPreference(
                        title = stringResource(MR.strings.pref_suite_releasedeck_status),
                        subtitle = stringResource(
                            if (releaseDeckInstalled) {
                                MR.strings.pref_suite_installed
                            } else {
                                MR.strings.pref_suite_not_installed
                            },
                        ),
                    ),
                    Preference.PreferenceItem.TextPreference(
                        title = stringResource(MR.strings.pref_suite_halftone_status),
                        subtitle = stringResource(
                            if (halftoneInstalled) {
                                MR.strings.pref_suite_installed
                            } else {
                                MR.strings.pref_suite_not_installed
                            },
                        ),
                    ),
                ),
            ),
            Preference.PreferenceGroup(
                title = stringResource(MR.strings.pref_suite_group_ids),
                preferenceItems = listOf(
                    Preference.PreferenceItem.TextPreference(
                        title = stringResource(MR.strings.pref_suite_application_id),
                        subtitle = applicationId,
                        onClick = { context.copyToClipboard(applicationId, applicationId) },
                    ),
                    Preference.PreferenceItem.TextPreference(
                        title = stringResource(MR.strings.pref_suite_uri_scheme),
                        subtitle = SuiteDeepLinkParser.SCHEME,
                        onClick = { context.copyToClipboard(SuiteDeepLinkParser.SCHEME, SuiteDeepLinkParser.SCHEME) },
                    ),
                    Preference.PreferenceItem.TextPreference(
                        title = stringResource(MR.strings.pref_suite_provider_authority),
                        subtitle = authority,
                        onClick = { context.copyToClipboard(authority, authority) },
                    ),
                ),
            ),
        )
    }
}
