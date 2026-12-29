package top.shotaro.keel.data.local

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface DavDao {
    @Query("SELECT * FROM dav_calendars ORDER BY displayName COLLATE NOCASE ASC")
    fun observeCalendars(): Flow<List<StoredDavCalendar>>

    @Query(
        "SELECT * FROM dav_events " +
            "WHERE endEpochMillis >= :rangeStartMillis AND startEpochMillis < :rangeEndMillis " +
            "ORDER BY startEpochMillis ASC",
    )
    fun observeEventsInRange(
        rangeStartMillis: Long,
        rangeEndMillis: Long,
    ): Flow<List<StoredDavEvent>>

    @Query("SELECT * FROM dav_events WHERE endEpochMillis >= :nowMillis ORDER BY startEpochMillis ASC LIMIT :limit")
    suspend fun getUpcomingEvents(nowMillis: Long, limit: Int): List<StoredDavEvent>

    @Query("SELECT * FROM dav_contacts ORDER BY displayName COLLATE NOCASE ASC")
    fun observeContacts(): Flow<List<StoredDavContact>>

    @Upsert
    suspend fun upsertCalendars(calendars: List<StoredDavCalendar>)

    @Upsert
    suspend fun upsertEvents(events: List<StoredDavEvent>)

    @Upsert
    suspend fun upsertContacts(contacts: List<StoredDavContact>)

    @Query("DELETE FROM dav_calendars WHERE accountId = :accountId")
    suspend fun deleteCalendarsForAccount(accountId: String)

    @Query("DELETE FROM dav_events WHERE accountId = :accountId AND calendarUrl = :calendarUrl")
    suspend fun deleteEventsForCalendar(accountId: String, calendarUrl: String)

    @Query("DELETE FROM dav_calendars WHERE accountId = :accountId AND calendarUrl = :calendarUrl")
    suspend fun deleteCalendar(accountId: String, calendarUrl: String)

    @Query("DELETE FROM dav_events WHERE accountId = :accountId")
    suspend fun deleteEventsForAccount(accountId: String)

    @Query("DELETE FROM dav_events WHERE accountId = :accountId AND eventUrl = :eventUrl")
    suspend fun deleteEvent(accountId: String, eventUrl: String)

    @Query("DELETE FROM dav_contacts WHERE accountId = :accountId")
    suspend fun deleteContactsForAccount(accountId: String)

    @Query("DELETE FROM dav_calendars")
    suspend fun deleteAllCalendars()

    @Query("DELETE FROM dav_events")
    suspend fun deleteAllEvents()

    @Query("DELETE FROM dav_contacts")
    suspend fun deleteAllContacts()
}
