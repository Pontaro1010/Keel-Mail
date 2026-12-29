package top.shotaro.keel.feature.settings

import android.content.Context
import android.content.ContextWrapper
import android.os.PowerManager
import android.provider.Settings
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import top.shotaro.keel.R

@Composable
private fun rememberBatteryOptimizationIgnored(): Boolean {
    val context = LocalContext.current
    fun readStatus(): Boolean {
        val powerManager = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        return powerManager.isIgnoringBatteryOptimizations(context.packageName)
    }
    var ignored by remember(context) { mutableStateOf(readStatus()) }
    val lifecycleOwner = remember(context) { context.findLifecycleOwner() }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) ignored = readStatus()
        }
        lifecycleOwner?.lifecycle?.addObserver(observer)
        onDispose { lifecycleOwner?.lifecycle?.removeObserver(observer) }
    }
    return ignored
}

@Composable
internal fun rememberDeviceSecure(): Boolean {
    val context = LocalContext.current
    fun readStatus(): Boolean =
        context.getSystemService(android.app.KeyguardManager::class.java)?.isDeviceSecure == true
    var secure by remember(context) { mutableStateOf(readStatus()) }
    val lifecycleOwner = remember(context) { context.findLifecycleOwner() }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) secure = readStatus()
        }
        lifecycleOwner?.lifecycle?.addObserver(observer)
        onDispose { lifecycleOwner?.lifecycle?.removeObserver(observer) }
    }
    return secure
}

@Composable
internal fun BatteryOptimizationSettingsItem() {
    val context = LocalContext.current
    val ignored = rememberBatteryOptimizationIgnored()
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.app_info_battery), style = MaterialTheme.typography.titleMedium)
        Text(stringResource(R.string.app_info_battery_body), color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (ignored) {
            Text(stringResource(R.string.app_info_battery_unrestricted), color = MaterialTheme.colorScheme.primary)
        } else {
            OutlinedButton(
                onClick = {
                    context.startActivity(
                        android.content.Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                            data = Uri.parse("package:${context.packageName}")
                        },
                    )
                },
            ) { Text(stringResource(R.string.app_info_battery_action)) }
        }
    }
}

@Composable
internal fun BatteryOptimizationNotice() {
    val context = LocalContext.current
    if (rememberBatteryOptimizationIgnored()) return
    Card(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(stringResource(R.string.app_info_battery), style = MaterialTheme.typography.titleSmall)
            Text(stringResource(R.string.app_info_battery_body), style = MaterialTheme.typography.bodySmall)
            Button(
                onClick = {
                    context.startActivity(
                        android.content.Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                            data = Uri.parse("package:${context.packageName}")
                        },
                    )
                },
            ) { Text(stringResource(R.string.app_info_battery_action)) }
        }
    }
}

private fun Context.findLifecycleOwner(): LifecycleOwner? {
    var current: Context = this
    while (current is ContextWrapper) {
        if (current is LifecycleOwner) return current
        current = current.baseContext
    }
    return current as? LifecycleOwner
}
