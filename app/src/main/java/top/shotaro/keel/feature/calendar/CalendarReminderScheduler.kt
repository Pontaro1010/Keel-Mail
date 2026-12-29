package top.shotaro.keel.feature.calendar

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import top.shotaro.keel.MainActivity
import top.shotaro.keel.R
import java.security.MessageDigest
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.concurrent.TimeUnit

internal fun calendarReminderDelayMillis(eventBeginMillis: Long, nowMillis: Long): Long? {
    if (eventBeginMillis <= nowMillis) return null
    return maxOf(eventBeginMillis - nowMillis - REMINDER_LEAD_TIME_MILLIS, 0L)
}

internal fun calendarReminderTargetMillis(
    eventBeginMillis: Long,
    allDay: Boolean,
    zoneId: ZoneId = ZoneId.systemDefault(),
): Long = if (allDay) {
    Instant.ofEpochMilli(eventBeginMillis).atZone(ZoneOffset.UTC).toLocalDate()
        .atTime(LocalTime.of(9, 0)).atZone(zoneId).toInstant().toEpochMilli()
} else {
    eventBeginMillis
}

internal object CalendarReminderScheduler {
    private const val PREFERENCES_NAME = "calendar_reminders"
    private const val SCHEDULED_KEYS = "scheduled_keys"

    fun scheduledKeys(context: Context): Set<String> =
        context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)
            .getStringSet(SCHEDULED_KEYS, emptySet())?.toSet().orEmpty()

    fun schedule(context: Context, event: CalendarEvent): Boolean {
        val reminderTargetMillis = calendarReminderTargetMillis(event.begin, event.allDay)
        val delayMillis = calendarReminderDelayMillis(reminderTargetMillis, System.currentTimeMillis()) ?: return false
        val request = OneTimeWorkRequestBuilder<CalendarReminderWorker>()
            .setInitialDelay(delayMillis, TimeUnit.MILLISECONDS)
            .setInputData(
                Data.Builder()
                    .putString(CalendarReminderWorker.EVENT_KEY, event.key)
                    .putString(CalendarReminderWorker.EVENT_TITLE, event.title)
                    .build(),
            )
            .build()
        val keys = scheduledKeys(context) + event.key
        context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)
            .edit().putStringSet(SCHEDULED_KEYS, keys).apply()
        WorkManager.getInstance(context).enqueueUniqueWork(workName(event.key), ExistingWorkPolicy.REPLACE, request)
        return true
    }

    fun cancel(context: Context, eventKey: String) {
        WorkManager.getInstance(context).cancelUniqueWork(workName(eventKey))
        markDelivered(context, eventKey)
    }

    fun markDelivered(context: Context, eventKey: String) {
        val keys = scheduledKeys(context) - eventKey
        context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)
            .edit().putStringSet(SCHEDULED_KEYS, keys).apply()
    }

    private fun workName(eventKey: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(eventKey.toByteArray())
        return "calendar-reminder-${digest.joinToString("") { byte -> "%02x".format(byte.toInt() and 0xff) }}"
    }
}

class CalendarReminderWorker(context: Context, parameters: WorkerParameters) : Worker(context, parameters) {
    override fun doWork(): Result {
        if (
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(applicationContext, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            inputData.getString(EVENT_KEY)?.let { CalendarReminderScheduler.markDelivered(applicationContext, it) }
            return Result.success()
        }
        val eventKey = inputData.getString(EVENT_KEY) ?: return Result.failure()
        val title = inputData.getString(EVENT_TITLE).orEmpty().ifBlank {
            applicationContext.getString(R.string.calendar_untitled)
        }
        val manager = applicationContext.getSystemService(NotificationManager::class.java) ?: return Result.success()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID,
                    applicationContext.getString(R.string.calendar_reminder_channel),
                    NotificationManager.IMPORTANCE_DEFAULT,
                ),
            )
        }
        val pendingIntent = PendingIntent.getActivity(
            applicationContext,
            eventKey.hashCode(),
            Intent(applicationContext, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = Notification.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(title)
            .setContentText(applicationContext.getString(R.string.calendar_reminder_notification_text))
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .build()
        manager.notify(eventKey.hashCode(), notification)
        CalendarReminderScheduler.markDelivered(applicationContext, eventKey)
        return Result.success()
    }

    companion object {
        const val EVENT_KEY = "event_key"
        const val EVENT_TITLE = "event_title"
        private const val CHANNEL_ID = "calendar_reminders"
    }
}

private const val REMINDER_LEAD_TIME_MILLIS = 10 * 60_000L