package top.shotaro.keel.data.mail

import java.net.SocketTimeoutException
import java.net.UnknownHostException
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import top.shotaro.keel.data.mail.imap.ImapAuthenticationException
import top.shotaro.keel.data.preferences.MailAuthType

class MailAccountConnectionTesterTest {
    @Test
    fun explainsAuthenticationFailures() {
        val message = connectionFailureMessage("IMAP", IOExceptionForTest("IMAP server rejected authentication with status NO"))

        assertTrue(message.contains("認証に失敗"))
        assertTrue(message.contains("ユーザー名、パスワード"))
        assertFalse(message.contains("アプリパスワード"))
    }

    @Test
    fun explainsGmailOAuthRejectionSeparatelyFromAppPasswords() {
        val message = connectionFailureMessage(
            "IMAP",
            ImapAuthenticationException("NO", "Google XOAUTH2 Error: {\"status\":\"401\"}"),
            MailAuthType.GMAIL_OAUTH,
        )

        assertTrue(message.contains("Google status 401"))
        assertTrue(message.contains("テストユーザー登録に加え"))
        assertTrue(message.contains("Gmailでサインイン"))
        assertFalse(message.contains("アプリパスワード"))
    }

    @Test
    fun explainsDnsAndTimeoutFailures() {
        assertTrue(connectionFailureMessage("SMTP", UnknownHostException("smtp.gmail.com")).contains("サーバーが見つかりません"))
        assertTrue(connectionFailureMessage("IMAP", SocketTimeoutException()).contains("タイムアウト"))
    }

    private class IOExceptionForTest(message: String) : java.io.IOException(message)
}