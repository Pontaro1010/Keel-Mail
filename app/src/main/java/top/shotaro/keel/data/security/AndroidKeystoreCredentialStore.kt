package top.shotaro.keel.data.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.nio.ByteBuffer
import java.nio.charset.StandardCharsets
import java.security.GeneralSecurityException
import java.security.KeyStore
import java.security.MessageDigest
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

private val Context.credentialDataStore by preferencesDataStore(name = "mail_credentials")

data class StoredOAuthTokens(val accessToken: String, val refreshToken: String, val expiresAtEpochSeconds: Long)

class AndroidKeystoreCredentialStore(context: Context) {
    private val dataStore: DataStore<Preferences> = context.applicationContext.credentialDataStore

    suspend fun savePassword(accountId: String, password: String) {
        require(accountId.isNotBlank()) { "Account id must not be blank" }
        require(password.isNotEmpty()) { "Password must not be blank" }
        val encrypted = withContext(Dispatchers.IO) { encrypt(accountId, password) }
        dataStore.edit { preferences -> preferences[credentialKey(accountId)] = encrypted }
    }

    suspend fun password(accountId: String): String? {
        val encrypted = dataStore.data.first()[credentialKey(accountId)] ?: return null
        return withContext(Dispatchers.IO) { decrypt(accountId, encrypted) }
    }

    suspend fun saveOAuthTokens(accountId: String, tokens: StoredOAuthTokens) {
        require(tokens.accessToken.isNotBlank() && tokens.refreshToken.isNotBlank())
        val serialized = listOf(tokens.accessToken, tokens.refreshToken, tokens.expiresAtEpochSeconds).joinToString("\\n")
        val encrypted = withContext(Dispatchers.IO) { encrypt(accountId, serialized) }
        dataStore.edit { it[oAuthKey(accountId)] = encrypted }
    }

    suspend fun oauthTokens(accountId: String): StoredOAuthTokens? {
        val encrypted = dataStore.data.first()[oAuthKey(accountId)] ?: return null
        val values = withContext(Dispatchers.IO) { decrypt(accountId, encrypted) }.split("\\n")
        if (values.size != 3) throw GeneralSecurityException("Stored OAuth credential is invalid")
        return StoredOAuthTokens(values[0], values[1], values[2].toLongOrNull() ?: 0L)
    }

    suspend fun removePassword(accountId: String) {
        dataStore.edit { preferences ->
            preferences.remove(credentialKey(accountId))
            preferences.remove(oAuthKey(accountId))
        }
        withContext(Dispatchers.IO) {
            val keyStore = KeyStore.getInstance(ANDROID_KEY_STORE).apply { load(null) }
            keyStore.deleteEntry(keyAlias(accountId))
        }
    }

    private fun encrypt(accountId: String, password: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, secretKey(accountId))
        val encrypted = cipher.doFinal(password.toByteArray(StandardCharsets.UTF_8))
        val payload = ByteBuffer.allocate(cipher.iv.size + encrypted.size)
            .put(cipher.iv)
            .put(encrypted)
            .array()
        return Base64.encodeToString(payload, Base64.NO_WRAP)
    }

    private fun decrypt(accountId: String, encoded: String): String {
        val payload = Base64.decode(encoded, Base64.NO_WRAP)
        if (payload.size <= GCM_IV_LENGTH_BYTES) {
            throw GeneralSecurityException("Stored credential is truncated")
        }
        val buffer = ByteBuffer.wrap(payload)
        val iv = ByteArray(GCM_IV_LENGTH_BYTES).also(buffer::get)
        val ciphertext = ByteArray(buffer.remaining()).also(buffer::get)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, secretKey(accountId), GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv))
        return String(cipher.doFinal(ciphertext), StandardCharsets.UTF_8)
    }

    private fun secretKey(accountId: String): SecretKey {
        val alias = keyAlias(accountId)
        val keyStore = KeyStore.getInstance(ANDROID_KEY_STORE).apply { load(null) }
        (keyStore.getKey(alias, null) as? SecretKey)?.let { return it }

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEY_STORE)
        generator.init(
            KeyGenParameterSpec.Builder(
                alias,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .build(),
        )
        return generator.generateKey()
    }

    private fun keyAlias(accountId: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(accountId.toByteArray(StandardCharsets.UTF_8))
        val encodedId = digest.joinToString(separator = "") { byte -> "%02x".format(byte.toInt() and 0xff) }
        return "keelmail.account.$encodedId"
    }

    private fun credentialKey(accountId: String) = stringPreferencesKey("credential.$accountId")
    private fun oAuthKey(accountId: String) = stringPreferencesKey("oauth.$accountId")

    private companion object {
        const val ANDROID_KEY_STORE = "AndroidKeyStore"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val GCM_IV_LENGTH_BYTES = 12
        const val GCM_TAG_LENGTH_BITS = 128
    }
}
