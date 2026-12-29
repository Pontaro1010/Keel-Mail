package top.shotaro.keel.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.Switch
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import top.shotaro.keel.R
import top.shotaro.keel.data.dav.DavSyncRepository
import top.shotaro.keel.data.preferences.DavAccountSettings
import top.shotaro.keel.data.preferences.DavAccountSettingsStore
import top.shotaro.keel.data.preferences.CalendarSyncSettings
import top.shotaro.keel.data.preferences.CalendarSyncSettingsStore
import top.shotaro.keel.data.preferences.DavServiceType
import top.shotaro.keel.data.preferences.validate
import top.shotaro.keel.data.security.AndroidKeystoreCredentialStore
import java.util.UUID

@Composable
internal fun DavAccountSettingsScreen(
    store: DavAccountSettingsStore,
    calendarSyncSettingsStore: CalendarSyncSettingsStore,
    credentials: AndroidKeystoreCredentialStore,
    repository: DavSyncRepository,
    contentPadding: PaddingValues,
    onBack: () -> Unit,
) {
    val accounts by store.accounts.collectAsState(initial = emptyList())
    val calendarSyncSettings by calendarSyncSettingsStore.settings.collectAsState(initial = CalendarSyncSettings())
    val contacts by remember(repository) { repository.observeContacts() }.collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    var adding by rememberSaveable { mutableStateOf(false) }
    var name by rememberSaveable { mutableStateOf("") }
    var url by rememberSaveable { mutableStateOf("") }
    var principalUrl by rememberSaveable { mutableStateOf("") }
    var username by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var type by rememberSaveable { mutableStateOf(DavServiceType.CALDAV_AND_CARDDAV) }
    var status by rememberSaveable { mutableStateOf<String?>(null) }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    var syncing by rememberSaveable { mutableStateOf(false) }

    Column(
        modifier = Modifier.fillMaxSize().padding(contentPadding).imePadding()
            .verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.settings_back))
            }
            Text(stringResource(R.string.dav_settings_title), style = MaterialTheme.typography.headlineSmall)
        }
        Text(stringResource(R.string.dav_settings_summary))
        Text(stringResource(R.string.calendar_background_sync), style = MaterialTheme.typography.titleMedium)
        Text(stringResource(R.string.calendar_background_sync_summary), style = MaterialTheme.typography.bodySmall)
        Row {
            Text(
                stringResource(R.string.calendar_background_sync_enabled),
                modifier = Modifier.weight(1f),
            )
            Switch(
                checked = calendarSyncSettings.backgroundSyncEnabled,
                onCheckedChange = { enabled ->
                    scope.launch {
                        calendarSyncSettingsStore.save(calendarSyncSettings.copy(backgroundSyncEnabled = enabled))
                    }
                },
            )
        }
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            CalendarSyncSettings.intervalsMinutes.forEach { interval ->
                FilterChip(
                    selected = calendarSyncSettings.intervalMinutes == interval,
                    onClick = {
                        scope.launch {
                            calendarSyncSettingsStore.save(calendarSyncSettings.copy(intervalMinutes = interval))
                        }
                    },
                    label = {
                        Text(
                            when (interval) {
                                60 -> stringResource(R.string.calendar_sync_interval_hour)
                                360 -> stringResource(R.string.calendar_sync_interval_six_hours)
                                1_440 -> stringResource(R.string.calendar_sync_interval_day)
                                else -> stringResource(R.string.calendar_sync_interval_minutes, interval)
                            },
                        )
                    },
                )
            }
        }
        accounts.forEach { account ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(account.displayName.ifBlank { account.username }, style = MaterialTheme.typography.titleMedium)
                    Text(account.serverUrl, style = MaterialTheme.typography.bodySmall)
                    Button(
                        enabled = !syncing,
                        onClick = {
                            syncing = true
                            error = null
                            status = null
                            scope.launch {
                                try {
                                    val syncResult = repository.synchronize(account)
                                    status = "同期しました: カレンダー ${syncResult.calendars.size} 件、予定 ${syncResult.events.size} 件、連絡先 ${syncResult.contacts.size} 件"
                                } catch (exception: Exception) {
                                    error = exception.message ?: "DAV 同期に失敗しました。"
                                } finally {
                                    syncing = false
                                }
                            }
                        },
                    ) { Text(if (syncing) "同期中…" else "今すぐ同期") }
                    TextButton(onClick = {
                        scope.launch {
                            store.remove(account.id)
                            credentials.removePassword(account.credentialKeyId())
                        }
                    }) { Text(stringResource(R.string.calendar_delete)) }
                }
            }
        }
        if (!adding) {
            Button(onClick = { adding = true }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.dav_add)) }
        } else {
            Text("DAV アカウントを追加", style = MaterialTheme.typography.titleLarge)
            OutlinedTextField(name, { name = it }, label = { Text(stringResource(R.string.dav_display_name)) }, modifier = Modifier.fillMaxWidth(), singleLine = true)
            OutlinedTextField(url, { url = it }, label = { Text(stringResource(R.string.dav_server_url)) }, modifier = Modifier.fillMaxWidth(), singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri))
            if (type == DavServiceType.CALDAV || type == DavServiceType.CALDAV_AND_CARDDAV) {
                OutlinedTextField(
                    principalUrl,
                    { principalUrl = it },
                    label = { Text(stringResource(R.string.dav_principal_url)) },
                    supportingText = { Text(stringResource(R.string.dav_principal_hint)) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                )
            }
            OutlinedTextField(username, { username = it }, label = { Text(stringResource(R.string.account_username)) }, modifier = Modifier.fillMaxWidth(), singleLine = true)
            OutlinedTextField(password, { password = it }, label = { Text(stringResource(R.string.account_password)) }, modifier = Modifier.fillMaxWidth(), singleLine = true, visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password))
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                DavServiceType.entries.forEach { service ->
                    FilterChip(
                        selected = type == service,
                        onClick = { type = service },
                        label = {
                            Text(when (service) {
                                DavServiceType.CALDAV_AND_CARDDAV -> "両方"
                                DavServiceType.CALDAV -> "CalDAV"
                                DavServiceType.CARDDAV -> "CardDAV"
                                DavServiceType.WEBDAV -> "WebDAV"
                            })
                        },
                    )
                }
            }
            Text("Server AddressとPrincipal URLは https:// で始めてください。Principal URLはPurelymailのアカウント設定に表示された値をそのまま使います。", style = MaterialTheme.typography.bodySmall)
            Button(
                enabled = url.isNotBlank() && username.isNotBlank() && password.isNotEmpty(),
                onClick = {
                    val account = DavAccountSettings(
                        id = UUID.randomUUID().toString(),
                        displayName = name.trim(),
                        serverUrl = url.trim(),
                        username = username.trim(),
                        serviceType = type,
                        principalUrl = principalUrl.trim().ifEmpty { null },
                    )
                    scope.launch {
                        try {
                            account.validate()
                            credentials.savePassword(account.credentialKeyId(), password)
                            store.save(account)
                            adding = false
                            password = ""
                            error = null
                            status = "DAV アカウントを保存しました。"
                        } catch (exception: Exception) {
                            error = exception.message ?: "DAV アカウントを保存できませんでした。"
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            ) { Text(stringResource(R.string.calendar_save_event)) }
            TextButton(onClick = { adding = false; password = "" }) { Text(stringResource(R.string.account_cancel)) }
        }
        if (contacts.isNotEmpty()) {
            Text(stringResource(R.string.dav_synced_contacts), style = MaterialTheme.typography.titleMedium)
            contacts.forEach { contact ->
                androidx.compose.material3.ListItem(
                    headlineContent = { Text(contact.displayName) },
                    supportingContent = { Text(listOf(contact.email, contact.phone, contact.organization).filter(String::isNotBlank).joinToString(" · ")) },
                )
            }
        }
        status?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    }
}
