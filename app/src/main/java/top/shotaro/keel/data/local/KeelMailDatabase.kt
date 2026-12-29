package top.shotaro.keel.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        StoredEmail::class,
        SyncCursor::class,
        StoredDavCalendar::class,
        StoredDavEvent::class,
        StoredDavContact::class,
    ],
    version = 9,
    exportSchema = false,
)
abstract class KeelMailDatabase : RoomDatabase() {
    abstract fun emailDao(): EmailDao
    abstract fun davDao(): DavDao

    companion object {
        @Volatile
        private var instance: KeelMailDatabase? = null

        fun getInstance(context: Context): KeelMailDatabase =
            instance ?: synchronized(this) {
                instance ?: createBuilder(context, "keel-mail.db")
                    .build()
                    .also { instance = it }
            }

        internal fun createBuilder(context: Context, databaseName: String) = Room.databaseBuilder(
            context.applicationContext,
            KeelMailDatabase::class.java,
            databaseName,
        )
            .addMigrations(
                MIGRATION_1_2,
                MIGRATION_2_3,
                MIGRATION_3_4,
                MIGRATION_4_5,
                MIGRATION_5_6,
                MIGRATION_6_7,
                MIGRATION_7_8,
                MIGRATION_8_9,
            )

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS sync_cursors (
                        accountId TEXT NOT NULL,
                        folder TEXT NOT NULL,
                        uidValidity INTEGER NOT NULL,
                        highestUid INTEGER NOT NULL,
                        PRIMARY KEY(accountId, folder)
                    )
                    """.trimIndent(),
                )
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE emails ADD COLUMN bodyText TEXT NOT NULL DEFAULT ''")
            }
        }

        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE emails ADD COLUMN replyToAddress TEXT")
            }
        }

        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE emails ADD COLUMN htmlBody TEXT")
            }
        }

        private val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE emails ADD COLUMN toHeader TEXT")
                db.execSQL("ALTER TABLE emails ADD COLUMN toAddress TEXT")
                db.execSQL(
                    "UPDATE emails SET toAddress = recipientAddress " +
                        "WHERE lower(recipientHeaderName) = 'to'",
                )
            }
        }

        private val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE emails ADD COLUMN isStarred INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE emails ADD COLUMN ccHeader TEXT")
                db.execSQL("ALTER TABLE emails ADD COLUMN rawHeaders TEXT")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS dav_calendars (
                        accountId TEXT NOT NULL,
                        calendarUrl TEXT NOT NULL,
                        displayName TEXT NOT NULL,
                        colorHex TEXT,
                        ctag TEXT,
                        PRIMARY KEY(accountId, calendarUrl)
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS dav_events (
                        accountId TEXT NOT NULL,
                        calendarUrl TEXT NOT NULL,
                        eventUrl TEXT NOT NULL,
                        uid TEXT NOT NULL,
                        title TEXT NOT NULL,
                        description TEXT NOT NULL,
                        location TEXT,
                        startEpochMillis INTEGER NOT NULL,
                        endEpochMillis INTEGER NOT NULL,
                        allDay INTEGER NOT NULL,
                        etag TEXT,
                        PRIMARY KEY(accountId, eventUrl)
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_dav_events_accountId_calendarUrl_startEpochMillis " +
                        "ON dav_events(accountId, calendarUrl, startEpochMillis)",
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS dav_contacts (
                        accountId TEXT NOT NULL,
                        addressBookUrl TEXT NOT NULL,
                        contactUrl TEXT NOT NULL,
                        uid TEXT NOT NULL,
                        displayName TEXT NOT NULL,
                        email TEXT NOT NULL,
                        phone TEXT NOT NULL,
                        organization TEXT NOT NULL,
                        etag TEXT,
                        PRIMARY KEY(accountId, contactUrl)
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_dav_contacts_accountId_displayName " +
                        "ON dav_contacts(accountId, displayName)",
                )
            }
        }

        private val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE dav_events ADD COLUMN icalData TEXT NOT NULL DEFAULT ''")
            }
        }

        private val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_dav_events_endEpochMillis " +
                        "ON dav_events(endEpochMillis)",
                )
            }
        }
    }
}
