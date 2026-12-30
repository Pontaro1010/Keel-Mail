package top.shotaro.keel.data.security

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import top.shotaro.keel.data.preferences.MailAccountSettings
import top.shotaro.keel.data.preferences.MailAuthType
import java.io.IOException
import java.util.concurrent.TimeUnit

class OAuthTokenProvider(private val store: AndroidKeystoreCredentialStore) {
    suspend fun accessToken(account: MailAccountSettings): String {
        val current = store.oauthTokens(account.id)
            ?: throw ReauthenticationRequiredException("Sign in again to continue using this account.")
        if (current.expiresAtEpochSeconds > System.currentTimeMillis() / 1000 + REFRESH_EARLY_SECONDS) return current.accessToken
        val (endpoint, clientId, scope) = when (account.authType) {
            MailAuthType.GMAIL_OAUTH -> Triple("https://oauth2.googleapis.com/token", GOOGLE_CLIENT_ID, "https://mail.google.com/")
            MailAuthType.OUTLOOK_OAUTH -> Triple("https://login.microsoftonline.com/common/oauth2/v2.0/token", MICROSOFT_CLIENT_ID, "https://outlook.office.com/IMAP.AccessAsUser.All https://outlook.office.com/SMTP.Send offline_access")
            MailAuthType.PASSWORD -> return current.accessToken
        }
        return withContext(Dispatchers.IO) {
            val body = FormBody.Builder().add("client_id", clientId).add("grant_type", "refresh_token").add("refresh_token", current.refreshToken).add("scope", scope).build()
            val request = Request.Builder().url(endpoint).post(body).build()
            CLIENT.newCall(request).execute().use { response ->
                if (!response.isSuccessful) throw ReauthenticationRequiredException("OAuth token refresh failed (" + response.code + "). Sign in again.")
                val json = JSONObject(response.body?.string().orEmpty())
                val token = json.optString("access_token")
                if (token.isBlank()) throw IOException("OAuth refresh response did not contain an access token")
                store.saveOAuthTokens(account.id, StoredOAuthTokens(token, json.optString("refresh_token").ifBlank { current.refreshToken }, System.currentTimeMillis() / 1000 + json.optLong("expires_in", 3600)))
                token
            }
        }
    }
    companion object {
        const val GOOGLE_CLIENT_ID = "645719227584-5gtlg8fcf1umuj1mr83p4q8jjms6lpa7.apps.googleusercontent.com"
        const val MICROSOFT_CLIENT_ID = "6707c78b-97f0-42f2-8b00-b8e898076634"
        private const val REFRESH_EARLY_SECONDS = 120L
        private val CLIENT = OkHttpClient.Builder().callTimeout(20, TimeUnit.SECONDS).build()
    }
}

class ReauthenticationRequiredException(message: String) : IOException(message)