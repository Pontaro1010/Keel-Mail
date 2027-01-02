package top.shotaro.keel.data.backup

import top.shotaro.keel.data.preferences.MailAccountSettings
import top.shotaro.keel.data.preferences.AccountLogo
import top.shotaro.keel.data.preferences.TransportSecurity
import top.shotaro.keel.data.preferences.validate
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.nio.charset.StandardCharsets
import java.security.GeneralSecurityException
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

data class BackedUpMailAccount(
    val settings: MailAccountSettings,
    val password: String?,
)

data class DecodedAccountBackup(
    val accounts: List<BackedUpMailAccount>,
    val appSettings: Map<String, String>,
)

object AccountBackupCodec {
    private const val MAGIC = "KEELMAIL-BACKUP"
    private const val VERSION = 4
    private const val KDF_ITERATIONS = 210_000
    private const val SALT_BYTES = 16
    private const val IV_BYTES = 12
    private const val MAX_ACCOUNTS = 100
    private const val MAX_SETTINGS_ENTRIES = 1_024
    private const val MAX_FIELD_BYTES = 16 * 1024
    private const val MAX_BACKUP_BYTES = 5 * 1024 * 1024

    fun encode(
        accounts: List<BackedUpMailAccount>,
        passphrase: String,
        appSettings: Map<String, String> = emptyMap(),
    ): ByteArray {
        requireValidPassphrase(passphrase)
        require(accounts.size <= MAX_ACCOUNTS) { "バックアップできるアカウント数を超えています。" }
        require(accounts.map { it.settings.id }.distinct().size == accounts.size) {
            "バックアップ内に重複したアカウントがあります。"
        }

        val plaintext = ByteArrayOutputStream().use { buffer ->
            DataOutputStream(buffer).use { output ->
                output.writeInt(accounts.size)
                accounts.forEach { backedUp ->
                    val account = backedUp.settings
                    account.validate()
                    output.writeString(account.id)
                    output.writeString(account.emailAddress)
                    output.writeString(account.displayName)
                    output.writeString(account.drawerName)
                    output.writeString(account.username)
                    output.writeString(account.imapHost)
                    output.writeInt(account.imapPort)
                    output.writeString(account.imapSecurity.name)
                    output.writeString(account.smtpHost)
                    output.writeInt(account.smtpPort)
                    output.writeString(account.smtpSecurity.name)
                    output.writeString(account.icon?.name.orEmpty())
                    output.writeBoolean(backedUp.password != null)
                    backedUp.password?.let { output.writeString(it) }
                }
                require(appSettings.size <= MAX_SETTINGS_ENTRIES) { "設定項目が多すぎます。" }
                output.writeInt(appSettings.size)
                appSettings.toSortedMap().forEach { (key, value) ->
                    output.writeString(key)
                    output.writeString(value)
                }
            }
            buffer.toByteArray()
        }
        require(plaintext.size <= MAX_BACKUP_BYTES) { "バックアップデータが大きすぎます。" }

        val salt = ByteArray(SALT_BYTES).also(SecureRandom()::nextBytes)
        val iv = ByteArray(IV_BYTES).also(SecureRandom()::nextBytes)
        val encrypted = Cipher.getInstance(TRANSFORMATION).run {
            init(Cipher.ENCRYPT_MODE, deriveKey(passphrase, salt), GCMParameterSpec(GCM_TAG_BITS, iv))
            doFinal(plaintext)
        }
        return ByteArrayOutputStream().use { buffer ->
            DataOutputStream(buffer).use { output ->
                output.writeUTF(MAGIC)
                output.writeInt(VERSION)
                output.writeInt(KDF_ITERATIONS)
                output.write(salt)
                output.write(iv)
                output.writeInt(encrypted.size)
                output.write(encrypted)
            }
            buffer.toByteArray()
        }
    }

    @Throws(IOException::class, GeneralSecurityException::class)
    fun decode(encoded: ByteArray, passphrase: String): List<BackedUpMailAccount> =
        decodePackage(encoded, passphrase).accounts

    fun decodePackage(encoded: ByteArray, passphrase: String): DecodedAccountBackup {
        requireValidPassphrase(passphrase)
        if (encoded.size > MAX_BACKUP_BYTES || encoded.isEmpty()) {
            throw IOException("バックアップファイルのサイズが不正です。")
        }
        var version = 0
        val payload = DataInputStream(ByteArrayInputStream(encoded)).use { input ->
            if (input.readUTF() != MAGIC) throw IOException("KeelMailのバックアップファイルではありません。")
            version = input.readInt()
            if (version !in 1..VERSION) throw IOException("未対応のバックアップ形式です。")
            if (input.readInt() != KDF_ITERATIONS) throw IOException("不正なバックアップ暗号化設定です。")
            val salt = ByteArray(SALT_BYTES).also(input::readFully)
            val iv = ByteArray(IV_BYTES).also(input::readFully)
            val encryptedSize = input.readInt()
            if (encryptedSize !in 1..MAX_BACKUP_BYTES || encryptedSize != input.available()) {
                throw IOException("バックアップファイルが破損しています。")
            }
            val encrypted = ByteArray(encryptedSize).also(input::readFully)
            Triple(salt, iv, encrypted)
        }
        val plaintext = Cipher.getInstance(TRANSFORMATION).run {
            init(Cipher.DECRYPT_MODE, deriveKey(passphrase, payload.first), GCMParameterSpec(GCM_TAG_BITS, payload.second))
            doFinal(payload.third)
        }
        if (plaintext.size > MAX_BACKUP_BYTES) throw IOException("バックアップデータが大きすぎます。")

        return DataInputStream(ByteArrayInputStream(plaintext)).use { input ->
            val count = input.readInt()
            if (count !in 0..MAX_ACCOUNTS) throw IOException("アカウント数が不正です。")
            val accounts = List(count) {
                val settings = MailAccountSettings(
                    id = input.readString(),
                    emailAddress = input.readString(),
                    displayName = input.readString(),
                    drawerName = if (version >= 3) input.readString() else "",
                    username = input.readString(),
                    imapHost = input.readString(),
                    imapPort = input.readInt(),
                    imapSecurity = input.readSecurity(),
                    smtpHost = input.readString(),
                    smtpPort = input.readInt(),
                    smtpSecurity = input.readSecurity(),
                    icon = if (version >= 4) {
                        input.readString().takeIf(String::isNotBlank)?.let { stored ->
                            AccountLogo.entries.firstOrNull { it.name == stored }
                                ?: throw IOException("アカウントアイコンの設定が不正です。")
                        }
                    } else {
                        null
                    },
                )
                val password = if (input.readBoolean()) input.readString() else null
                settings.validate()
                if (password != null && password.isEmpty()) throw IOException("空のパスワードが含まれています。")
                BackedUpMailAccount(settings, password)
            }
            val appSettings = if (version >= 2) {
                val settingCount = input.readInt()
                if (settingCount !in 0..MAX_SETTINGS_ENTRIES) throw IOException("設定項目数が不正です。")
                buildMap {
                    repeat(settingCount) {
                        val key = input.readString()
                        val value = input.readString()
                        if (key.isBlank() || put(key, value) != null) throw IOException("バックアップ設定が不正です。")
                    }
                }
            } else emptyMap()
            if (input.available() != 0 || accounts.map { it.settings.id }.distinct().size != accounts.size) {
                throw IOException("バックアップ内のデータが不正です。")
            }
            DecodedAccountBackup(accounts, appSettings)
        }
    }

    private fun deriveKey(passphrase: String, salt: ByteArray): SecretKeySpec {
        val spec = PBEKeySpec(passphrase.toCharArray(), salt, KDF_ITERATIONS, AES_KEY_BITS)
        return try {
            SecretKeySpec(
                SecretKeyFactory.getInstance(KDF_ALGORITHM).generateSecret(spec).encoded,
                "AES",
            )
        } finally {
            spec.clearPassword()
        }
    }

    private fun requireValidPassphrase(passphrase: String) {
        require(passphrase.length >= MIN_PASSPHRASE_LENGTH) {
            "バックアップ用パスフレーズは8文字以上にしてください。"
        }
    }

    private fun DataOutputStream.writeString(value: String) {
        val bytes = value.toByteArray(StandardCharsets.UTF_8)
        require(bytes.size <= MAX_FIELD_BYTES) { "バックアップ項目が長すぎます。" }
        writeInt(bytes.size)
        write(bytes)
    }

    private fun DataInputStream.readString(): String {
        val size = readInt()
        if (size !in 0..MAX_FIELD_BYTES || size > available()) throw IOException("バックアップ項目が不正です。")
        return String(ByteArray(size).also(::readFully), StandardCharsets.UTF_8)
    }

    private fun DataInputStream.readSecurity(): TransportSecurity =
        try {
            TransportSecurity.valueOf(readString())
        } catch (exception: IllegalArgumentException) {
            throw IOException("通信の暗号化設定が不正です。", exception)
        }

    private const val KDF_ALGORITHM = "PBKDF2WithHmacSHA256"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val AES_KEY_BITS = 256
    private const val GCM_TAG_BITS = 128
    private const val MIN_PASSPHRASE_LENGTH = 8
}
