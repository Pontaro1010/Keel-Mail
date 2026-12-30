package top.shotaro.keel.data.mail

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.first
import top.shotaro.keel.MainActivity
import top.shotaro.keel.R
import top.shotaro.keel.data.local.StoredEmail
import top.shotaro.keel.data.preferences.SecuritySettingsStore

internal object NewMailNotifier {
    private const val CHANNEL_ID = "new_mail_notifications"
    private const val NOTIFICATION_ID = 1002

    suspend fun notify(context: Context, messages: List<StoredEmail>) {
        if (messages.isEmpty()) return
        if (
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, android.Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        val manager = context.getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "新着メール通知", NotificationManager.IMPORTANCE_DEFAULT),
            )
        }
        val hideContent = runCatching {
            SecuritySettingsStore(context.applicationContext).settings.first().hideNotificationContentOnLockScreen
        }.getOrDefault(true)
        val count = messages.size
        val publicDisplay = newMailNotificationDisplay(count, hideContent = true, latestMessage = null)
        val display = newMailNotificationDisplay(
            count = count,
            hideContent = hideContent,
            latestMessage = messages.maxByOrNull(StoredEmail::receivedAtEpochMillis),
        )
        val publicVersion = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_home)
            .setContentTitle(publicDisplay.title)
            .setContentText(publicDisplay.text)
            .build()
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_home)
            .setContentTitle(display.title)
            .setContentText(display.text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(display.text))
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(publicVersion)
            .setAutoCancel(true)
            .setContentIntent(
                PendingIntent.getActivity(
                    context,
                    0,
                    Intent(context, MainActivity::class.java),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                ),
            )
            .build()
        runCatching { manager.notify(NOTIFICATION_ID, notification) }
    }
}