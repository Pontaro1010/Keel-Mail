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
import top.shotaro.keel.data.preferences.SecuritySettingsStore

internal object NewMailNotifier {
    private const val CHANNEL_ID = "new_mail_notifications"
    private const val NOTIFICATION_ID = 1002

    suspend fun notify(context: Context, count: Int) {
        if (count <= 0) return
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
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_home)
            .setContentTitle("新着メール")
            .setContentText("$count 件の新着メールを同期しました")
            .setVisibility(if (hideContent) NotificationCompat.VISIBILITY_SECRET else NotificationCompat.VISIBILITY_PRIVATE)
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