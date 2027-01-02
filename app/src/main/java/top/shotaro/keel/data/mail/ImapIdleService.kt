package top.shotaro.keel.data.mail

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.shotaro.keel.MainActivity
import top.shotaro.keel.R
import top.shotaro.keel.data.local.KeelMailDatabase
import top.shotaro.keel.data.mail.imap.ImapAuthenticationException
import top.shotaro.keel.data.mail.imap.ImapWireSession
import top.shotaro.keel.data.preferences.AccountSettingsStore
import top.shotaro.keel.data.preferences.MailAccountSettings
import top.shotaro.keel.data.preferences.MailAuthType
import top.shotaro.keel.data.preferences.MailBehaviorSettingsStore
import top.shotaro.keel.data.security.AndroidKeystoreCredentialStore
import java.io.IOException
import java.net.SocketTimeoutException
import java.security.GeneralSecurityException
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.min

class ImapIdleService : Service() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val monitorJobs = ConcurrentHashMap<String, Pair<MailAccountSettings, Job>>()
    private val activeSessions = ConcurrentHashMap<String, ImapWireSession>()
    private var accountObserverJob: Job? = null
    private lateinit var accountSettingsStore: AccountSettingsStore
    private lateinit var mailBehaviorSettingsStore: MailBehaviorSettingsStore
    private lateinit var credentialStore: AndroidKeystoreCredentialStore
    private lateinit var syncRepository: ImapSyncRepository
    private val notificationManager by lazy { getSystemService(NotificationManager::class.java) }

    override fun onCreate() {
        super.onCreate()
        val database = KeelMailDatabase.getInstance(this)
        accountSettingsStore = AccountSettingsStore(this)
        mailBehaviorSettingsStore = MailBehaviorSettingsStore(this)
        credentialStore = AndroidKeystoreCredentialStore(this)
        syncRepository = ImapSyncRepository(database, accountSettingsStore, credentialStore, context = this)
        createNotificationChannels()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val notification = serviceNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                SERVICE_NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
            )
        } else {
            startForeground(SERVICE_NOTIFICATION_ID, notification)
        }
        if (accountObserverJob?.isActive != true) {
            accountObserverJob = serviceScope.launch {
                accountSettingsStore.accounts.collect { accounts ->
                    if (accounts.isEmpty()) {
                        stopAllMonitors()
                        stopSelf()
                        return@collect
                    }
                    val activeIds = accounts.map { it.id }.toSet()
                    monitorJobs.keys.filterNot(activeIds::contains).forEach { removedId ->
                        stopMonitor(removedId)
                    }
                    accounts.forEach { account ->
                        val existing = monitorJobs[account.id]
                        if (existing == null || existing.first != account || !existing.second.isActive) {
                            stopMonitor(account.id)
                            val job = serviceScope.launch { monitorAccount(account) }
                            monitorJobs[account.id] = account to job
                        }
                    }
                }
            }
        }
        return START_STICKY
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        stopAllMonitors()
        stopSelf(startId)
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        accountObserverJob?.cancel()
        val sessionsToClose = activeSessions.values.toList()
        activeSessions.clear()
        monitorJobs.values.forEach { (_, job) -> job.cancel() }
        monitorJobs.clear()
        if (sessionsToClose.isNotEmpty()) {
            Thread {
                sessionsToClose.forEach { session ->
                    try {
                        session.close()
                    } catch (_: IOException) {
                    }
                }
            }.apply {
                isDaemon = true
                name = "ImapIdleService-close"
                start()
            }
        }
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun stopMonitor(accountId: String) {
        monitorJobs.remove(accountId)?.second?.cancel()
        activeSessions.remove(accountId)?.let { session ->
            serviceScope.launch {
                try {
                    session.close()
                } catch (_: IOException) {
                }
            }
        }
    }

    private fun stopAllMonitors() {
        monitorJobs.keys.toList().forEach(::stopMonitor)
    }

    private suspend fun monitorAccount(account: MailAccountSettings) {
        var retryDelayMillis = INITIAL_RETRY_DELAY_MILLIS
        while (currentCoroutineContext().isActive) {
            try {
                awaitIdle(account)
                retryDelayMillis = INITIAL_RETRY_DELAY_MILLIS
            } catch (exception: ImapAuthenticationException) {
                MailConnectionDiagnostics.failed("IMAP-IDLE", account, "authentication", exception)
                val accountHint = when (account.authType) {
                    MailAuthType.GMAIL_OAUTH ->
                        "Gmail OAuth連携を再認証し、Gmailメールへのアクセスを許可してください。"
                    MailAuthType.OUTLOOK_OAUTH ->
                        "Outlookアカウントを再連携し、メールアクセスを許可してください。"
                    MailAuthType.PASSWORD -> "アカウント設定のユーザー名とパスワードを確認してください。"
                }
                val responseCode = exception.responseCode?.let { " ($it)" }.orEmpty() +
                    exception.googleOAuthStatus?.let { " (Google status $it)" }.orEmpty()
                updateServiceNotification(
                    "IMAP認証に失敗しました$responseCode。$accountHint",
                )
                delay(MAX_RETRY_DELAY_MILLIS)
            } catch (_: SocketTimeoutException) {
                // Normal periodic IDLE refresh after IDLE_WAIT_MILLIS.
                retryDelayMillis = INITIAL_RETRY_DELAY_MILLIS
            } catch (exception: IOException) {
                MailConnectionDiagnostics.failed("IMAP-IDLE", account, "connection", exception)
                updateServiceNotification("新着メール監視を再接続しています")
                delay(retryDelayMillis)
                retryDelayMillis = min(retryDelayMillis * 2, MAX_RETRY_DELAY_MILLIS)
            } catch (exception: GeneralSecurityException) {
                updateServiceNotification("認証情報を確認できません。設定を確認してください")
                delay(MAX_RETRY_DELAY_MILLIS)
            } catch (exception: IllegalStateException) {
                updateServiceNotification("アカウント認証情報を確認してください")
                delay(MAX_RETRY_DELAY_MILLIS)
            } catch (exception: IllegalArgumentException) {
                MailConnectionDiagnostics.failed("IMAP-IDLE", account, "configuration", exception)
                updateServiceNotification(exception.message ?: "アカウント設定を確認してください")
                delay(MAX_RETRY_DELAY_MILLIS)
            }
        }
    }

    private suspend fun awaitIdle(account: MailAccountSettings) {
        val storedPassword = if (account.authType == top.shotaro.keel.data.preferences.MailAuthType.PASSWORD) {
            credentialStore.password(account.id) ?: throw IllegalStateException("No saved credentials exist for mail account '${account.id}'")
        } else top.shotaro.keel.data.security.OAuthTokenProvider(credentialStore).accessToken(account)
        val password = if (account.authType == top.shotaro.keel.data.preferences.MailAuthType.PASSWORD) normalizeMailPassword(account, storedPassword) else storedPassword
        withContext(Dispatchers.IO) {
            MailConnectionDiagnostics.connecting("IMAP-IDLE", account)
            val session = try {
                ImapWireSession.connect(account, password)
            } catch (exception: IOException) {
                MailConnectionDiagnostics.failed("IMAP-IDLE", account, "connect", exception)
                throw exception
            }
            activeSessions[account.id] = session
            try {
                MailConnectionDiagnostics.connected("IMAP-IDLE", account)
                updateServiceNotification("新着メールを監視しています")
                try {
                    session.selectMailbox(INBOX)
                } catch (exception: IOException) {
                    MailConnectionDiagnostics.failed("IMAP-IDLE", account, "SELECT INBOX", exception)
                    throw exception
                }
                while (currentCoroutineContext().isActive) {
                    val hasNewMessages = try {
                        if (session.supportsIdle()) {
                            session.idle(IDLE_WAIT_MILLIS)
                        } else {
                            delay(IDLE_FALLBACK_POLL_MILLIS)
                            session.noop()
                        }
                    } catch (exception: IOException) {
                        if (exception !is SocketTimeoutException) {
                            MailConnectionDiagnostics.failed("IMAP-IDLE", account, "IDLE", exception)
                        }
                        throw exception
                    }
                    if (hasNewMessages) {
                        val settings = mailBehaviorSettingsStore.settings.first()
                        val wakeLock = if (settings.useWakeLockDuringSync) {
                            getSystemService(PowerManager::class.java)?.newWakeLock(
                                PowerManager.PARTIAL_WAKE_LOCK,
                                "$packageName:imap-sync",
                            )?.apply { acquire(SYNC_WAKE_LOCK_TIMEOUT_MILLIS) }
                        } else null
                        val newMessages = try {
                            syncRepository.syncAllMailboxesWithNewMessages(
                                account.id,
                                includeAllFolders = settings.syncAllFoldersInBackground,
                            )
                        } finally {
                            if (wakeLock?.isHeld == true) wakeLock.release()
                        }
                        if (newMessages.isNotEmpty() && settings.showNewMailNotifications) {
                            NewMailNotifier.notify(
                                this@ImapIdleService,
                                newMessages,
                                settings.newMailNotificationPrimaryField,
                                settings.newMailNotificationSecondaryField,
                            )
                        }
                    }
                }
            } finally {
                activeSessions.remove(account.id, session)
                session.close()
            }
        }
    }

    private fun serviceNotification(text: String = "新着メールを監視しています"): Notification =
        NotificationCompat.Builder(this, SERVICE_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_home)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(text)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setOngoing(true)
            .setContentIntent(mainActivityIntent())
            .build()

    private fun updateServiceNotification(text: String) {
        notificationManager.notify(SERVICE_NOTIFICATION_ID, serviceNotification(text))
    }


    private fun mainActivityIntent() = PendingIntent.getActivity(
        this,
        0,
        Intent(this, MainActivity::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun createNotificationChannels() {
        notificationManager.createNotificationChannel(
            NotificationChannel(
                SERVICE_CHANNEL_ID,
                "メール同期",
                NotificationManager.IMPORTANCE_LOW,
            ),
        )
    }

    companion object {
        private const val SERVICE_CHANNEL_ID = "mail_sync_service"
        private const val SERVICE_NOTIFICATION_ID = 1001
        private const val INBOX = "INBOX"
        private const val INITIAL_RETRY_DELAY_MILLIS = 1_000L
        private const val MAX_RETRY_DELAY_MILLIS = 60_000L
        private const val IDLE_WAIT_MILLIS = 25 * 60 * 1_000
        private const val IDLE_FALLBACK_POLL_MILLIS = 5 * 60 * 1_000L
        private const val SYNC_WAKE_LOCK_TIMEOUT_MILLIS = 10 * 60 * 1_000L

        fun start(context: Context) {
            val intent = Intent(context, ImapIdleService::class.java)
            androidx.core.content.ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, ImapIdleService::class.java))
        }
    }
}
