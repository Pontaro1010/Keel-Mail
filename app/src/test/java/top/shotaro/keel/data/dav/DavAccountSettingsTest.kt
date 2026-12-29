package top.shotaro.keel.data.dav

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import top.shotaro.keel.data.preferences.DavAccountSettings
import top.shotaro.keel.data.preferences.DavServiceType
import top.shotaro.keel.data.preferences.validate

class DavAccountSettingsTest {
    @Test
    fun acceptsHttpsAndKeepsServiceType() {
        val account = DavAccountSettings(
            id = "dav-1",
            displayName = "Personal",
            serverUrl = "https://dav.example.test/",
            username = "user@example.test",
            serviceType = DavServiceType.CALDAV,
        )
        account.validate()
        assertEquals(DavServiceType.CALDAV, account.serviceType)
    }

    @Test
    fun acceptsExplicitPrincipalUrlOnlyOnConfiguredHttpsOrigin() {
        DavAccountSettings(
            id = "dav-1",
            displayName = "Purelymail",
            serverUrl = "https://purelymail.com",
            username = "user@example.test",
            serviceType = DavServiceType.CALDAV,
            principalUrl = "https://purelymail.com/webdav/user/specific-principal",
        ).validate()

        assertThrows(IllegalArgumentException::class.java) {
            DavAccountSettings(
                id = "dav-1",
                displayName = "Purelymail",
                serverUrl = "https://purelymail.com",
                username = "user@example.test",
                principalUrl = "https://attacker.example/principal",
            ).validate()
        }
    }

    @Test
    fun rejectsHttpCredentialsEndpoint() {
        val account = DavAccountSettings(
            id = "dav-1",
            displayName = "Personal",
            serverUrl = "http://dav.example.test/",
            username = "user@example.test",
        )
        assertThrows(IllegalArgumentException::class.java) { account.validate() }
    }
}
