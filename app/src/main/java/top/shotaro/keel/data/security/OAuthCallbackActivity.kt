package top.shotaro.keel.data.security

import android.app.Activity
import android.app.PendingIntent
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import net.openid.appauth.AuthorizationException
import net.openid.appauth.AuthorizationRequest
import net.openid.appauth.AuthorizationResponse
import net.openid.appauth.AuthorizationService
import net.openid.appauth.AuthorizationServiceConfiguration
import net.openid.appauth.ResponseTypeValues
import net.openid.appauth.TokenRequest
import top.shotaro.keel.data.preferences.AccountSettingsStore
import top.shotaro.keel.data.preferences.MailAccountSettings
import top.shotaro.keel.data.preferences.MailAuthType
import top.shotaro.keel.data.preferences.TransportSecurity
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.json.JSONObject
import android.util.Base64
import android.widget.Toast

class OAuthCallbackActivity : Activity() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var authService: AuthorizationService? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val provider = intent.getStringExtra(EXTRA_PROVIDER)
        if (provider == null || intent.getBooleanExtra(EXTRA_CANCELLED, false)) {
            setResult(RESULT_CANCELED)
            finish()
            return
        }
        val response = AuthorizationResponse.fromIntent(intent)
        val exception = AuthorizationException.fromIntent(intent)
        if (response == null) {
            val detail = exception?.errorDescription ?: "Sign-in was cancelled."
            Toast.makeText(this, detail, Toast.LENGTH_LONG).show()
            setResult(RESULT_CANCELED, Intent().putExtra(EXTRA_ERROR, detail))
            finish()
            return
        }
        authService = AuthorizationService(this)
        authService?.performTokenRequest(response.createTokenExchangeRequest()) { tokenResponse, tokenError ->
            if (tokenResponse == null) {
                val detail = tokenError?.errorDescription ?: "Token exchange failed."
                Toast.makeText(applicationContext, detail, Toast.LENGTH_LONG).show()
                returnToMainActivity()
                return@performTokenRequest
            }
            scope.launch {
                try {
                    val identity = tokenResponse.idToken?.let(::emailFromIdToken)
                        ?: throw IllegalStateException("The provider did not return an email identity.")
                    val type = if (provider == PROVIDER_GOOGLE) MailAuthType.GMAIL_OAUTH else MailAuthType.OUTLOOK_OAUTH
                    val accountId = UUID.randomUUID().toString()
                    AndroidKeystoreCredentialStore(applicationContext).saveOAuthTokens(
                        accountId,
                        StoredOAuthTokens(
                            tokenResponse.accessToken ?: throw IllegalStateException("No access token returned."),
                            tokenResponse.refreshToken ?: throw IllegalStateException("No refresh token returned. Grant offline access and try again."),
                            tokenResponse.accessTokenExpirationTime?.div(1000) ?: (System.currentTimeMillis() / 1000 + 3600),
                        ),
                    )
                    val gmail = type == MailAuthType.GMAIL_OAUTH
                    AccountSettingsStore(applicationContext).save(
                        MailAccountSettings(
                            id = accountId,
                            emailAddress = identity,
                            displayName = identity.substringBefore('@'),
                            username = identity,
                            imapHost = if (gmail) "imap.gmail.com" else "outlook.office365.com",
                            imapPort = 993,
                            imapSecurity = TransportSecurity.SSL_TLS,
                            smtpHost = if (gmail) "smtp.gmail.com" else "smtp.office365.com",
                            smtpPort = if (gmail) 465 else 587,
                            smtpSecurity = if (gmail) TransportSecurity.SSL_TLS else TransportSecurity.STARTTLS,
                            authType = type,
                        ),
                    )
                } catch (error: Exception) {
                    Toast.makeText(applicationContext, "エラー: ${error.message}", Toast.LENGTH_LONG).show()
                } finally {
                    returnToMainActivity()
                }
            }
        }
    }

    private fun returnToMainActivity() {
        val intent = Intent(applicationContext, top.shotaro.keel.MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_NEW_TASK
        }
        startActivity(intent)
        finish()
    }

    private fun emailFromIdToken(idToken: String): String {
        val pieces = idToken.split('.')
        require(pieces.size >= 2) { "Invalid identity token." }
        val json = JSONObject(String(Base64.decode(pieces[1], Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)))
        return json.optString("email").ifBlank { json.optString("preferred_username") }
            .ifBlank { throw IllegalStateException("No email address was returned by the provider.") }
    }

    override fun onDestroy() {
        authService?.dispose()
        scope.coroutineContext[kotlinx.coroutines.Job]?.cancel()
        super.onDestroy()
    }

    companion object {
        const val EXTRA_PROVIDER = "oauth_provider"
        const val EXTRA_CANCELLED = "oauth_cancelled"
        const val EXTRA_ERROR = "oauth_error"
        const val PROVIDER_GOOGLE = "google"
        const val PROVIDER_MICROSOFT = "microsoft"

        fun begin(activity: Activity, provider: String) {
            try {
                require(provider == PROVIDER_GOOGLE || provider == PROVIDER_MICROSOFT) { "Unsupported sign-in provider." }
                val google = provider == PROVIDER_GOOGLE
                val config = AuthorizationServiceConfiguration(
                    Uri.parse(if (google) "https://accounts.google.com/o/oauth2/v2/auth" else "https://login.microsoftonline.com/common/oauth2/v2.0/authorize"),
                    Uri.parse(if (google) "https://oauth2.googleapis.com/token" else "https://login.microsoftonline.com/common/oauth2/v2.0/token"),
                )
                val request = AuthorizationRequest.Builder(
                    config,
                    if (google) OAuthTokenProvider.GOOGLE_CLIENT_ID else OAuthTokenProvider.MICROSOFT_CLIENT_ID,
                    ResponseTypeValues.CODE,
                    Uri.parse(if (google) "com.googleusercontent.apps.645719227584-5gtlg8fcf1umuj1mr83p4q8jjms6lpa7:/oauth2redirect" else "msauth://top.shotaro.keel/E6PJyYFPEYxke1YVh1jxuafgKFI%3D"),
                )
                    .setScopes(
                        if (google) listOf("openid", "email", "profile", "https://mail.google.com/")
                        else listOf("openid", "profile", "email", "offline_access", "https://outlook.office.com/IMAP.AccessAsUser.All", "https://outlook.office.com/SMTP.Send"),
                    )
                    .setAdditionalParameters(if (google) mapOf("access_type" to "offline") else emptyMap())
                    .setPrompt(if (google) "consent" else null)
                    .build()
                val resultIntent = Intent(activity, OAuthCallbackActivity::class.java).putExtra(EXTRA_PROVIDER, provider)
                val cancelIntent = Intent(activity, OAuthCallbackActivity::class.java)
                    .putExtra(EXTRA_PROVIDER, provider).putExtra(EXTRA_CANCELLED, true)
                val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
                val result = PendingIntent.getActivity(activity, provider.hashCode(), resultIntent, flags)
                val cancel = PendingIntent.getActivity(activity, provider.hashCode() + 1, cancelIntent, flags)
                AuthorizationService(activity).performAuthorizationRequest(request, result, cancel)
            } catch (error: Exception) {
                Toast.makeText(activity, error.message ?: "Unable to open sign-in. Check that a browser is installed.", Toast.LENGTH_LONG).show()
            }
        }
    }
}
