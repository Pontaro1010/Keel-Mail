package top.shotaro.keel.data.mail

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationCompat.InboxStyle
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.first
import top.shotaro.keel.MainActivity
import top.shotaro.keel.R
import top.shotaro.keel.data.local.StoredEmail
import top.shotaro.keel.data.preferences.NewMailNotificationField
import top.shotaro.keel.data.preferences.SecuritySettingsStore

internal object NewMailNotifier {
    private const val CHANNEL_ID = "new_mail_notifications"
    private const val NOTIFICATION_ID = 1002
    private const val GROUP_KEY = "top.shotaro.keel.NEW_MAIL"

    suspend fun notify(
        context: Context,
        messages: List<StoredEmail>,
        primaryField: NewMailNotificationField = NewMailNotificationField.SENDER,
        secondaryField: NewMailNotificationField = NewMailNotificationField.SUBJECT,
    ) {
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
        fun buildNotification(
            display: NewMailNotificationDisplay,
            isGroupSummary: Boolean = false,
            groupCount: Int = messages.size,
            groupLines: List<String> = emptyList(),
        ) = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_home)
            .setContentTitle(display.title)
            .setContentText(display.text)
            .setStyle(
                if (isGroupSummary && !hideContent) {
                    InboxStyle()
                        .setBigContentTitle(display.title)
                        .setSummaryText(display.text)
                        .also { style -> groupLines.forEach(style::addLine) }
                } else {
                    NotificationCompat.BigTextStyle().bigText(display.text)
                },
            )
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(
                newMailNotificationDisplay(
                    count = if (isGroupSummary) groupCount else 1,
                    hideContent = true,
                    latestMessage = null,
                ).let { publicDisplay ->
                    NotificationCompat.Builder(context, CHANNEL_ID)
                        .setSmallIcon(R.drawable.ic_home)
                        .setContentTitle(publicDisplay.title)
                        .setContentText(publicDisplay.text)
                        .build()
                },
            )
            .setGroup(GROUP_KEY)
            .setGroupSummary(isGroupSummary)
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

        messages.forEach { message ->
            val display = newMailNotificationDisplay(
                count = 1,
                hideContent = hideContent,
                latestMessage = message,
                primaryField = primaryField,
                secondaryField = secondaryField,
            )
            runCatching {
                manager.notify(newMailNotificationTag(message), 0, buildNotification(display))
            }
        }
        val activeMessages = manager.activeNotifications
            .asSequence()
            .filter {
                it.notification.group == GROUP_KEY &&
                    it.notification.flags and Notification.FLAG_GROUP_SUMMARY == 0
            }
            .sortedByDescending { it.postTime }
            .toList()
        if (activeMessages.size > 1) {
            val summary = newMailNotificationDisplay(
                count = activeMessages.size,
                hideContent = hideContent,
                latestMessage = messages.firstOrNull(),
                primaryField = primaryField,
                secondaryField = secondaryField,
            )
            val lines = if (hideContent) emptyList() else activeMessages.take(5).map { active ->
                val title = active.notification.extras?.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
                val text = active.notification.extras?.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
                "$title · $text"
            }
            runCatching {
                manager.notify(
                    NOTIFICATION_ID,
                    buildNotification(summary, isGroupSummary = true, groupCount = activeMessages.size, groupLines = lines),
                )
            }
        } else {
            manager.cancel(NOTIFICATION_ID)
        }
    }
}

internal fun newMailNotificationTag(message: StoredEmail): String =
    "new-mail:${message.accountId}:${message.folder}:${message.uidValidity}:${message.uid}"