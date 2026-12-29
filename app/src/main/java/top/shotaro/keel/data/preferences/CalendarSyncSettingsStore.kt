package top.shotaro.keel.data.preferences

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.calendarSyncDataStore by preferencesDataStore(name = "calendar_sync_settings")

data class CalendarSyncSettings(
    val backgroundSyncEnabled: Boolean = true,
    val intervalMinutes: Int = 15,
) {
    fun validate() {
        require(intervalMinutes in CALENDAR_SYNC_INTERVALS_MINUTES)
    }

    companion object {
        val intervalsMinutes = listOf(15, 30, 60, 360, 1_440)
        private val CALENDAR_SYNC_INTERVALS_MINUTES = intervalsMinutes
    }
}

class CalendarSyncSettingsStore(context: Context) {
    private val dataStore = context.applicationContext.calendarSyncDataStore

    val settings: Flow<CalendarSyncSettings> = dataStore.data.map { preferences ->
        CalendarSyncSettings(
            backgroundSyncEnabled = preferences[BACKGROUND_SYNC_ENABLED] ?: true,
            intervalMinutes = preferences[INTERVAL_MINUTES]?.takeIf {
                it in CalendarSyncSettings.intervalsMinutes
            } ?: 15,
        )
    }

    suspend fun save(settings: CalendarSyncSettings) {
        settings.validate()
        dataStore.edit { preferences ->
            preferences[BACKGROUND_SYNC_ENABLED] = settings.backgroundSyncEnabled
            preferences[INTERVAL_MINUTES] = settings.intervalMinutes
        }
    }

    private companion object {
        val BACKGROUND_SYNC_ENABLED = booleanPreferencesKey("background_sync_enabled")
        val INTERVAL_MINUTES = intPreferencesKey("interval_minutes")
    }
}