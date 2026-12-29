package top.shotaro.keel.data.dav

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import top.shotaro.keel.data.local.KeelMailDatabase
import top.shotaro.keel.data.preferences.CalendarSyncSettings
import top.shotaro.keel.data.preferences.DavAccountSettingsStore
import top.shotaro.keel.data.security.AndroidKeystoreCredentialStore
import top.shotaro.keel.widget.CalendarWidgetProvider
import java.util.concurrent.TimeUnit

class DavCalendarSyncWorker(
    appContext: Context,
    workerParameters: WorkerParameters,
) : CoroutineWorker(appContext, workerParameters) {
    override suspend fun doWork(): Result {
        val accounts = DavAccountSettingsStore(applicationContext).accounts.first()
            .filter { it.enabled }
        if (accounts.isEmpty()) return Result.success()
        val repository = DavSyncRepository(
            database = KeelMailDatabase.getInstance(applicationContext),
            credentials = AndroidKeystoreCredentialStore(applicationContext),
        )
        return try {
            accounts.forEach { account -> repository.synchronize(account) }
            CalendarWidgetProvider.requestUpdate(applicationContext)
            Result.success()
        } catch (exception: CancellationException) {
            throw exception
        } catch (_: Exception) {
            if (runAttemptCount < MAX_RETRIES) Result.retry() else Result.failure()
        }
    }

    companion object {
        private const val WORK_NAME = "periodic-dav-calendar-sync"
        private const val MAX_RETRIES = 5

        fun updateSchedule(context: Context, settings: CalendarSyncSettings, hasEnabledAccounts: Boolean) {
            val manager = WorkManager.getInstance(context.applicationContext)
            if (!settings.backgroundSyncEnabled || !hasEnabledAccounts) {
                manager.cancelUniqueWork(WORK_NAME)
                return
            }
            val request = PeriodicWorkRequestBuilder<DavCalendarSyncWorker>(
                settings.intervalMinutes.toLong(),
                TimeUnit.MINUTES,
            ).setConstraints(
                Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build(),
            ).setBackoffCriteria(androidx.work.BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS).build()
            manager.enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.UPDATE, request)
        }
    }
}