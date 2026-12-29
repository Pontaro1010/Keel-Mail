package top.shotaro.keel.data.mail

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import top.shotaro.keel.data.preferences.AccountSettingsStore
import top.shotaro.keel.data.preferences.MailBehaviorSettingsStore

class KeepAliveBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action !in setOf(Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED)) return
        val pendingResult = goAsync()
        val appContext = context.applicationContext
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val behavior = MailBehaviorSettingsStore(appContext).settings.first()
                val accounts = AccountSettingsStore(appContext).accounts.first()
                PeriodicMailSyncWorker.updateSchedule(
                    appContext,
                    enabled = behavior.keepAliveAutoStartOnBoot && behavior.idleNotificationsEnabled && accounts.isNotEmpty(),
                )
            } finally {
                pendingResult.finish()
            }
        }
    }
}
