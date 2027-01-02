package top.shotaro.keel.data.mail

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.flow.first
import top.shotaro.keel.data.local.KeelMailDatabase
import top.shotaro.keel.data.local.StoredEmail
import top.shotaro.keel.data.preferences.AccountSettingsStore
import top.shotaro.keel.data.preferences.MailBehaviorSettingsStore
import top.shotaro.keel.data.security.AndroidKeystoreCredentialStore
import java.util.concurrent.TimeUnit

class PeriodicMailSyncWorker(
    appContext: Context,
    workerParameters: WorkerParameters,
) : CoroutineWorker(appContext, workerParameters) {
    override suspend fun doWork(): Result {
        val behavior = MailBehaviorSettingsStore(applicationContext).settings.first()
        if (!behavior.idleNotificationsEnabled) return Result.success()
        val accounts = AccountSettingsStore(applicationContext).accounts.first()
        if (accounts.isEmpty()) return Result.success()
        val repository = ImapSyncRepository(
            database = KeelMailDatabase.getInstance(applicationContext),
            accountSettingsStore = AccountSettingsStore(applicationContext),
            credentialStore = AndroidKeystoreCredentialStore(applicationContext),
            context = applicationContext,
        )
        return try {
            val newMessages = mutableListOf<StoredEmail>()
            accounts.forEach { account ->
                newMessages += repository.syncAllMailboxesWithNewMessages(
                    account.id,
                    behavior.syncAllFoldersInBackground,
                )
            }
            if (behavior.showNewMailNotifications) {
                NewMailNotifier.notify(
                    applicationContext,
                    newMessages,
                    behavior.newMailNotificationPrimaryField,
                    behavior.newMailNotificationSecondaryField,
                )
            }
            Result.success()
        } catch (_: Exception) {
            if (runAttemptCount < MAX_RETRIES) Result.retry() else Result.failure()
        }
    }

    companion object {
        private const val WORK_NAME = "periodic-imap-sync"
        private const val MAX_RETRIES = 5
        private const val PERIOD_MINUTES = 15L

        fun updateSchedule(context: Context, enabled: Boolean) {
            val manager = WorkManager.getInstance(context.applicationContext)
            if (!enabled) {
                manager.cancelUniqueWork(WORK_NAME)
                return
            }
            val request = PeriodicWorkRequestBuilder<PeriodicMailSyncWorker>(PERIOD_MINUTES, TimeUnit.MINUTES)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setBackoffCriteria(androidx.work.BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                .build()
            manager.enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.UPDATE, request)
        }
    }
}
