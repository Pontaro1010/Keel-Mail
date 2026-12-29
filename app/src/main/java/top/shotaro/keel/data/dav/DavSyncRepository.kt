package top.shotaro.keel.data.dav

import androidx.room.withTransaction
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import top.shotaro.keel.data.local.KeelMailDatabase
import top.shotaro.keel.data.local.StoredDavCalendar
import top.shotaro.keel.data.local.StoredDavContact
import top.shotaro.keel.data.local.StoredDavEvent
import top.shotaro.keel.data.preferences.DavAccountSettings
import top.shotaro.keel.data.security.AndroidKeystoreCredentialStore

class DavSyncRepository(
    private val database: KeelMailDatabase,
    private val credentials: AndroidKeystoreCredentialStore,
    private val client: DavClient = DavClient(),
) {
    fun observeContacts(): Flow<List<StoredDavContact>> = database.davDao().observeContacts()

    fun observeDiagnosticLogs() = client.diagnosticLogs

    fun clearDiagnosticLogs() = client.clearDiagnosticLogs()

    suspend fun synchronize(account: DavAccountSettings): DavSyncResult {
        val result = try {
            val password = credentials.password(account.credentialKeyId())
                ?: throw IllegalStateException("DAVアカウントのパスワードが保存されていません。")
            client.synchronize(account, password)
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: Exception) {
            client.recordSyncFailure(exception)
            throw exception
        }
        database.withTransaction {
            val dao = database.davDao()
            dao.deleteEventsForAccount(account.id)
            dao.deleteContactsForAccount(account.id)
            dao.deleteCalendarsForAccount(account.id)
            dao.upsertCalendars(result.calendars)
            dao.upsertEvents(result.events)
            dao.upsertContacts(result.contacts)
        }
        return result
    }

    suspend fun updateEvent(
        account: DavAccountSettings,
        event: StoredDavEvent,
        title: String,
        location: String?,
        startEpochMillis: Long,
        endEpochMillis: Long,
        allDay: Boolean,
    ): StoredDavEvent {
        val password = credentials.password(account.credentialKeyId())
            ?: throw IllegalStateException("DAVアカウントのパスワードが保存されていません。")
        try {
            client.updateEvent(
                account,
                password,
                event,
                title,
                location,
                startEpochMillis,
                endEpochMillis,
                allDay,
            )
            val synced = synchronize(account)
            return synced.events.firstOrNull { it.eventUrl == event.eventUrl && it.uid == event.uid }
                ?: throw IllegalStateException("更新した予定をDAVサーバーから再取得できませんでした。")
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: Exception) {
            client.recordSyncFailure(exception)
            throw exception
        }
    }

    suspend fun createEvent(
        account: DavAccountSettings,
        calendar: StoredDavCalendar,
        title: String,
        location: String?,
        startEpochMillis: Long,
        endEpochMillis: Long,
        allDay: Boolean,
    ): StoredDavEvent {
        val password = credentials.password(account.credentialKeyId())
            ?: throw IllegalStateException("DAVアカウントのパスワードが保存されていません。")
        val uid = "${java.util.UUID.randomUUID()}@keelmail"
        try {
            client.createEvent(
                account,
                password,
                calendar,
                uid,
                title,
                location,
                startEpochMillis,
                endEpochMillis,
                allDay,
            )
            val synced = synchronize(account)
            return synced.events.firstOrNull { it.uid == uid }
                ?: throw IllegalStateException("追加した予定をDAVサーバーから再取得できませんでした。")
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: Exception) {
            client.recordSyncFailure(exception)
            throw exception
        }
    }

    suspend fun deleteCalendar(account: DavAccountSettings, calendar: StoredDavCalendar) {
        val password = credentials.password(account.credentialKeyId())
            ?: throw IllegalStateException("DAVアカウントのパスワードが保存されていません。")
        try {
            client.deleteCalendar(account, password, calendar)
            database.withTransaction {
                database.davDao().deleteEventsForCalendar(account.id, calendar.calendarUrl)
                database.davDao().deleteCalendar(account.id, calendar.calendarUrl)
            }
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: Exception) {
            client.recordSyncFailure(exception)
            throw exception
        }
    }
}
