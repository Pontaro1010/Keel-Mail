package top.shotaro.keel.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.mailSettingsDataStore by preferencesDataStore(name = "mail_settings")
private val accountIdsKey = stringSetPreferencesKey("account_ids")
const val LEGACY_DEMO_MAIL_ACCOUNT_ID = "keelmail-demo-account"

enum class TransportSecurity {
    SSL_TLS,
    STARTTLS,
}

enum class MailAuthType { PASSWORD, GMAIL_OAUTH, OUTLOOK_OAUTH }

enum class AccountLogo {
    MAIL,
    WORK,
    PERSON,
    HOME,
    SCHOOL,
    STAR,
    FAVORITE,
    FLIGHT,
    PETS,
    SHOPPING,
    BUSINESS,
    MUSIC,
}

data class MailAccountSettings(
    val id: String,
    val emailAddress: String,
    val displayName: String,
    val drawerName: String = "",
    val username: String,
    val imapHost: String,
    val imapPort: Int,
    val imapSecurity: TransportSecurity,
    val smtpHost: String,
    val smtpPort: Int,
    val smtpSecurity: TransportSecurity,
    val iconColorArgb: Int? = null,
    val iconImageUri: String? = null,
    val icon: AccountLogo? = null,
    val authType: MailAuthType = MailAuthType.PASSWORD,
)

class AccountSettingsStore(context: Context) {
    private val dataStore: DataStore<Preferences> = context.applicationContext.mailSettingsDataStore

    val accounts: Flow<List<MailAccountSettings>> = dataStore.data.map { preferences ->
        preferences[accountIdsKey].orEmpty().filterNot { it == LEGACY_DEMO_MAIL_ACCOUNT_ID }.sorted().map { id ->
            MailAccountSettings(
                id = id,
                emailAddress = preferences.requiredString(id, "email"),
                displayName = preferences.requiredString(id, "display_name"),
                drawerName = preferences[stringPreferencesKey(key(id, "drawer_name"))].orEmpty(),
                username = preferences.requiredString(id, "username"),
                imapHost = preferences.requiredString(id, "imap_host"),
                imapPort = preferences.requiredInt(id, "imap_port"),
                imapSecurity = preferences.requiredSecurity(id, "imap_security"),
                smtpHost = preferences.requiredString(id, "smtp_host"),
                smtpPort = preferences.requiredInt(id, "smtp_port"),
                smtpSecurity = preferences.requiredSecurity(id, "smtp_security"),
                authType = preferences[stringPreferencesKey(key(id, "auth_type"))]
                    ?.let { stored -> MailAuthType.entries.firstOrNull { it.name == stored } }
                    ?: MailAuthType.PASSWORD,
                iconColorArgb = preferences[intPreferencesKey(key(id, "icon_color_argb"))],
                iconImageUri = preferences[stringPreferencesKey(key(id, "icon_image_uri"))],
                icon = preferences[stringPreferencesKey(key(id, "icon"))]
                    ?.let { stored -> AccountLogo.entries.firstOrNull { it.name == stored } },
            )
        }
    }

    suspend fun save(account: MailAccountSettings) {
        account.validate()

        dataStore.edit { preferences ->
            preferences[accountIdsKey] = preferences[accountIdsKey].orEmpty() + account.id
            preferences[stringPreferencesKey(key(account.id, "email"))] = account.emailAddress
            preferences[stringPreferencesKey(key(account.id, "display_name"))] = account.displayName
            preferences[stringPreferencesKey(key(account.id, "drawer_name"))] = account.drawerName
            preferences[stringPreferencesKey(key(account.id, "username"))] = account.username
            preferences[stringPreferencesKey(key(account.id, "imap_host"))] = account.imapHost
            preferences[intPreferencesKey(key(account.id, "imap_port"))] = account.imapPort
            preferences[stringPreferencesKey(key(account.id, "imap_security"))] = account.imapSecurity.name
            preferences[stringPreferencesKey(key(account.id, "smtp_host"))] = account.smtpHost
            preferences[intPreferencesKey(key(account.id, "smtp_port"))] = account.smtpPort
            preferences[stringPreferencesKey(key(account.id, "smtp_security"))] = account.smtpSecurity.name
            preferences[stringPreferencesKey(key(account.id, "auth_type"))] = account.authType.name
            account.iconColorArgb?.let { preferences[intPreferencesKey(key(account.id, "icon_color_argb"))] = it }
                ?: preferences.remove(intPreferencesKey(key(account.id, "icon_color_argb")))
            account.iconImageUri?.let { preferences[stringPreferencesKey(key(account.id, "icon_image_uri"))] = it }
                ?: preferences.remove(stringPreferencesKey(key(account.id, "icon_image_uri")))
            account.icon?.let { preferences[stringPreferencesKey(key(account.id, "icon"))] = it.name }
                ?: preferences.remove(stringPreferencesKey(key(account.id, "icon")))
        }
    }

    suspend fun remove(accountId: String) {
        dataStore.edit { preferences ->
            preferences[accountIdsKey] = preferences[accountIdsKey].orEmpty() - accountId
            listOf(
                "email",
                "display_name",
                "drawer_name",
                "username",
                "imap_host",
                "imap_security",
                "smtp_host",
                "smtp_security",
                "icon_image_uri",
                "icon",
            ).forEach { suffix ->
                preferences.remove(stringPreferencesKey(key(accountId, suffix)))
            }
            preferences.remove(booleanPreferencesKey(key(accountId, "is_demo")))
            listOf("catch_all_domains", "trusted_headers").forEach { suffix ->
                preferences.remove(stringSetPreferencesKey(key(accountId, suffix)))
            }
            listOf("imap_port", "smtp_port", "icon_color_argb").forEach { suffix ->
                preferences.remove(intPreferencesKey(key(accountId, suffix)))
            }
        }
    }

    suspend fun removeLegacyDemoAccount() = remove(LEGACY_DEMO_MAIL_ACCOUNT_ID)
}

fun MailAccountSettings.validate() {
    require(id.isNotBlank()) { "Account id must not be blank" }
    require(emailAddress.none { it == '\r' || it == '\n' }) { "Email address must not contain line breaks" }
    require(drawerName.length <= 40 && drawerName.none { it == '\r' || it == '\n' }) {
        "Drawer name must be 40 characters or fewer and must not contain line breaks"
    }
    val atIndex = emailAddress.indexOf('@')
    require(
        atIndex > 0 &&
            atIndex == emailAddress.lastIndexOf('@') &&
            atIndex < emailAddress.lastIndex,
    ) { "Email address must contain one @" }
    require(username.isNotBlank() && username.none { it == '\r' || it == '\n' }) { "Username must not be blank" }
    require(
        imapHost.isNotBlank() &&
            smtpHost.isNotBlank() &&
            imapHost.none { it == '\r' || it == '\n' } &&
            smtpHost.none { it == '\r' || it == '\n' },
    ) { "Server hosts must not be blank" }
    require(imapPort in 1..65535 && smtpPort in 1..65535) { "Server ports must be valid" }
}

private fun Preferences.requiredString(accountId: String, field: String): String =
    requireNotNull(this[stringPreferencesKey(key(accountId, field))]) {
        "Missing '$field' settings for account '$accountId'"
    }

private fun Preferences.requiredInt(accountId: String, field: String): Int =
    requireNotNull(this[intPreferencesKey(key(accountId, field))]) {
        "Missing '$field' settings for account '$accountId'"
    }

private fun Preferences.requiredSecurity(accountId: String, field: String): TransportSecurity =
    enumValueOf(requiredString(accountId, field))

private fun key(accountId: String, field: String) = "account.$accountId.$field"
