package top.shotaro.keel.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.net.URI

private val Context.davSettingsDataStore by preferencesDataStore(name = "dav_settings")
private val davAccountIdsKey = stringSetPreferencesKey("dav_account_ids")

enum class DavServiceType {
    CALDAV_AND_CARDDAV,
    CALDAV,
    CARDDAV,
    WEBDAV,
}

data class DavAccountSettings(
    val id: String,
    val displayName: String,
    val serverUrl: String,
    val username: String,
    val serviceType: DavServiceType = DavServiceType.CALDAV_AND_CARDDAV,
    val enabled: Boolean = true,
    val principalUrl: String? = null,
) {
    fun credentialKeyId(): String = "dav.$id"
}

fun DavAccountSettings.validate() {
    require(id.isNotBlank()) { "DAVアカウントIDが空です。" }
    require(serverUrl.isNotBlank() && serverUrl.none { it == '\r' || it == '\n' }) {
        "サーバーURLを入力してください。"
    }
    val uri = try {
        URI(serverUrl.trim())
    } catch (_: Exception) {
        throw IllegalArgumentException("サーバーURLの形式が不正です。")
    }
    require(uri.scheme.equals("https", ignoreCase = true) && !uri.host.isNullOrBlank()) {
        "安全のため https:// で始まるURLのみ指定できます。"
    }
    principalUrl?.takeIf(String::isNotBlank)?.let { configuredPrincipalUrl ->
        require(configuredPrincipalUrl.none { it == '\r' || it == '\n' }) {
            "Principal URLの形式が不正です。"
        }
        val principalUri = runCatching { URI(configuredPrincipalUrl.trim()) }
            .getOrElse { throw IllegalArgumentException("Principal URLの形式が不正です。") }
        require(principalUri.scheme.equals("https", ignoreCase = true) && !principalUri.host.isNullOrBlank()) {
            "Principal URLはhttps://で始めてください。"
        }
        require(
            principalUri.scheme.equals(uri.scheme, ignoreCase = true) &&
                principalUri.host.equals(uri.host, ignoreCase = true) &&
                (if (principalUri.port == -1) 443 else principalUri.port) ==
                (if (uri.port == -1) 443 else uri.port),
        ) {
            "Principal URLはサーバーURLと同じHTTPSホストを指定してください。"
        }
    }
    require(username.isNotBlank() && username.none { it == '\r' || it == '\n' }) {
        "ユーザー名を入力してください。"
    }
}

class DavAccountSettingsStore(context: Context) {
    private val dataStore: DataStore<Preferences> = context.applicationContext.davSettingsDataStore

    val accounts: Flow<List<DavAccountSettings>> = dataStore.data.map { preferences ->
        preferences[davAccountIdsKey].orEmpty().sorted().mapNotNull { id ->
            val url = preferences[stringPreferencesKey(davKey(id, "url"))] ?: return@mapNotNull null
            val username = preferences[stringPreferencesKey(davKey(id, "username"))] ?: return@mapNotNull null
            val displayName = preferences[stringPreferencesKey(davKey(id, "display_name"))].orEmpty()
            val serviceRaw = preferences[stringPreferencesKey(davKey(id, "service_type"))]
            val serviceType = DavServiceType.entries.firstOrNull { it.name == serviceRaw }
                ?: DavServiceType.CALDAV_AND_CARDDAV
            val enabled = preferences[booleanPreferencesKey(davKey(id, "enabled"))] ?: true
            DavAccountSettings(
                id = id,
                displayName = displayName,
                serverUrl = url,
                username = username,
                serviceType = serviceType,
                enabled = enabled,
                principalUrl = preferences[stringPreferencesKey(davKey(id, "principal_url"))],
            )
        }
    }

    suspend fun save(account: DavAccountSettings) {
        account.validate()
        dataStore.edit { preferences ->
            preferences[davAccountIdsKey] = preferences[davAccountIdsKey].orEmpty() + account.id
            preferences[stringPreferencesKey(davKey(account.id, "display_name"))] = account.displayName.trim()
            preferences[stringPreferencesKey(davKey(account.id, "url"))] = account.serverUrl.trim()
            preferences[stringPreferencesKey(davKey(account.id, "username"))] = account.username.trim()
            preferences[stringPreferencesKey(davKey(account.id, "service_type"))] = account.serviceType.name
            account.principalUrl?.trim()?.takeIf(String::isNotEmpty)?.let {
                preferences[stringPreferencesKey(davKey(account.id, "principal_url"))] = it
            } ?: preferences.remove(stringPreferencesKey(davKey(account.id, "principal_url")))
            preferences[booleanPreferencesKey(davKey(account.id, "enabled"))] = account.enabled
        }
    }

    suspend fun remove(accountId: String) {
        dataStore.edit { preferences ->
            preferences[davAccountIdsKey] = preferences[davAccountIdsKey].orEmpty() - accountId
            listOf("display_name", "url", "username", "service_type", "principal_url").forEach { suffix ->
                preferences.remove(stringPreferencesKey(davKey(accountId, suffix)))
            }
            preferences.remove(booleanPreferencesKey(davKey(accountId, "enabled")))
        }
    }
}

private fun davKey(accountId: String, field: String) = "dav.$accountId.$field"
