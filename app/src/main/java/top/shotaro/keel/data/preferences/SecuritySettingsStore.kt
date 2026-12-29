package top.shotaro.keel.data.preferences

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.securitySettingsDataStore by preferencesDataStore(name = "security_settings")

data class SecuritySettings(
    val appLockEnabled: Boolean = false,
    val appLockTimeoutSeconds: Int = 0,
    val blockScreenshots: Boolean = false,
    val confirmExternalLinks: Boolean = true,
    val stripTrackingParams: Boolean = true,
    val warnNonHttpsLinks: Boolean = true,
    val warnPunycodeLinks: Boolean = true,
    val hideNotificationContentOnLockScreen: Boolean = false,
) {
    fun toMap(): Map<String, String> = linkedMapOf(
        "appLockEnabled" to appLockEnabled.toString(),
        "appLockTimeoutSeconds" to appLockTimeoutSeconds.toString(),
        "blockScreenshots" to blockScreenshots.toString(),
        "confirmExternalLinks" to confirmExternalLinks.toString(),
        "stripTrackingParams" to stripTrackingParams.toString(),
        "warnNonHttpsLinks" to warnNonHttpsLinks.toString(),
        "warnPunycodeLinks" to warnPunycodeLinks.toString(),
        "hideNotificationContentOnLockScreen" to hideNotificationContentOnLockScreen.toString(),
    )

    companion object {
        fun fromMap(map: Map<String, String>): SecuritySettings {
            val d = SecuritySettings()
            return SecuritySettings(
                appLockEnabled = map["appLockEnabled"]?.toBooleanStrictOrNull() ?: d.appLockEnabled,
                appLockTimeoutSeconds = map["appLockTimeoutSeconds"]?.toIntOrNull()?.coerceIn(0, 3600)
                    ?: d.appLockTimeoutSeconds,
                blockScreenshots = map["blockScreenshots"]?.toBooleanStrictOrNull() ?: d.blockScreenshots,
                confirmExternalLinks = map["confirmExternalLinks"]?.toBooleanStrictOrNull() ?: d.confirmExternalLinks,
                stripTrackingParams = map["stripTrackingParams"]?.toBooleanStrictOrNull() ?: d.stripTrackingParams,
                warnNonHttpsLinks = map["warnNonHttpsLinks"]?.toBooleanStrictOrNull() ?: d.warnNonHttpsLinks,
                warnPunycodeLinks = map["warnPunycodeLinks"]?.toBooleanStrictOrNull() ?: d.warnPunycodeLinks,
                hideNotificationContentOnLockScreen =
                    map["hideNotificationContentOnLockScreen"]?.toBooleanStrictOrNull()
                        ?: d.hideNotificationContentOnLockScreen,
            )
        }
    }
}

class SecuritySettingsStore(private val context: Context) {
    val settings: Flow<SecuritySettings> = context.securitySettingsDataStore.data.map { values ->
        val d = SecuritySettings()
        SecuritySettings(
            appLockEnabled = values[APP_LOCK_ENABLED] ?: d.appLockEnabled,
            appLockTimeoutSeconds = (values[APP_LOCK_TIMEOUT] ?: d.appLockTimeoutSeconds).coerceIn(0, 3600),
            blockScreenshots = values[BLOCK_SCREENSHOTS] ?: d.blockScreenshots,
            confirmExternalLinks = values[CONFIRM_EXTERNAL_LINKS] ?: d.confirmExternalLinks,
            stripTrackingParams = values[STRIP_TRACKING_PARAMS] ?: d.stripTrackingParams,
            warnNonHttpsLinks = values[WARN_NON_HTTPS_LINKS] ?: d.warnNonHttpsLinks,
            warnPunycodeLinks = values[WARN_PUNYCODE_LINKS] ?: d.warnPunycodeLinks,
            hideNotificationContentOnLockScreen = values[HIDE_NOTIFICATION_CONTENT]
                ?: d.hideNotificationContentOnLockScreen,
        )
    }

    suspend fun save(settings: SecuritySettings) {
        context.securitySettingsDataStore.edit { values ->
            values[APP_LOCK_ENABLED] = settings.appLockEnabled
            values[APP_LOCK_TIMEOUT] = settings.appLockTimeoutSeconds.coerceIn(0, 3600)
            values[BLOCK_SCREENSHOTS] = settings.blockScreenshots
            values[CONFIRM_EXTERNAL_LINKS] = settings.confirmExternalLinks
            values[STRIP_TRACKING_PARAMS] = settings.stripTrackingParams
            values[WARN_NON_HTTPS_LINKS] = settings.warnNonHttpsLinks
            values[WARN_PUNYCODE_LINKS] = settings.warnPunycodeLinks
            values[HIDE_NOTIFICATION_CONTENT] = settings.hideNotificationContentOnLockScreen
        }
    }

    private companion object {
        val APP_LOCK_ENABLED = booleanPreferencesKey("app_lock_enabled")
        val APP_LOCK_TIMEOUT = intPreferencesKey("app_lock_timeout_seconds")
        val BLOCK_SCREENSHOTS = booleanPreferencesKey("block_screenshots")
        val CONFIRM_EXTERNAL_LINKS = booleanPreferencesKey("confirm_external_links")
        val STRIP_TRACKING_PARAMS = booleanPreferencesKey("strip_tracking_params")
        val WARN_NON_HTTPS_LINKS = booleanPreferencesKey("warn_non_https_links")
        val WARN_PUNYCODE_LINKS = booleanPreferencesKey("warn_punycode_links")
        val HIDE_NOTIFICATION_CONTENT = booleanPreferencesKey("hide_notification_content_on_lock_screen")
    }
}
