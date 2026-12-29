package top.shotaro.keel.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import top.shotaro.keel.R
import top.shotaro.keel.data.preferences.SecuritySettings
import top.shotaro.keel.data.preferences.SecuritySettingsStore

@Composable
internal fun SecuritySettingsScreen(
    store: SecuritySettingsStore,
    settings: SecuritySettings,
    contentPadding: PaddingValues,
    onBack: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val deviceSecure = rememberDeviceSecure()
    val save: (SecuritySettings) -> Unit = { updated -> scope.launch { store.save(updated) } }
    Column(
        modifier = Modifier.fillMaxSize().padding(contentPadding).verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        androidx.compose.foundation.layout.Row {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.settings_back))
            }
            Text(stringResource(R.string.settings_security_category), style = MaterialTheme.typography.headlineSmall)
        }
        SecuritySwitch("アプリロック", "端末の生体認証または画面ロックでアプリを保護します。", settings.appLockEnabled) { enabled ->
            if (enabled && !deviceSecure) {
                context.startActivity(android.content.Intent(android.provider.Settings.ACTION_SECURITY_SETTINGS))
            } else {
                save(settings.copy(appLockEnabled = enabled))
            }
        }
        if (!deviceSecure) {
            Text(stringResource(R.string.security_device_lock_required), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(stringResource(R.string.security_lock_timeout, settings.appLockTimeoutSeconds))
        Slider(
            value = settings.appLockTimeoutSeconds.toFloat(),
            onValueChange = { save(settings.copy(appLockTimeoutSeconds = it.toInt())) },
            valueRange = 0f..900f,
            steps = 29,
            enabled = settings.appLockEnabled,
        )
        SecuritySwitch("スクリーンショットを禁止", "アプリ画面のキャプチャと最近使ったアプリのプレビューを抑止します。", settings.blockScreenshots) {
            save(settings.copy(blockScreenshots = it))
        }
        SecuritySwitch("ロック画面で通知内容を隠す", "件名や送信者を通知に表示しません。", settings.hideNotificationContentOnLockScreen) {
            save(settings.copy(hideNotificationContentOnLockScreen = it))
        }
        SecuritySwitch("外部リンクを開く前に確認", "メール本文のリンクを開く前に確認画面を表示します。", settings.confirmExternalLinks) {
            save(settings.copy(confirmExternalLinks = it))
        }
        SecuritySwitch("追跡用 URL パラメーターを除去", "既知のクリック追跡パラメーターを削除します。", settings.stripTrackingParams) {
            save(settings.copy(stripTrackingParams = it))
        }
        SecuritySwitch("HTTP リンクを警告", "暗号化されていないリンクを開く前に警告します。", settings.warnNonHttpsLinks) {
            save(settings.copy(warnNonHttpsLinks = it))
        }
        SecuritySwitch("類似ドメインを警告", "Punycode を含むドメインを開く前に警告します。", settings.warnPunycodeLinks) {
            save(settings.copy(warnPunycodeLinks = it))
        }
    }
}

@Composable
private fun SecuritySwitch(
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    androidx.compose.material3.ListItem(
        headlineContent = { Text(title) },
        supportingContent = { Text(description) },
        trailingContent = { Switch(checked = checked, onCheckedChange = onCheckedChange) },
        modifier = Modifier.fillMaxWidth(),
    )
}
