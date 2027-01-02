package top.shotaro.keel.feature.settings

import android.content.Context
import android.content.ContextWrapper
import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Inbox
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.ui.Alignment
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.first
import top.shotaro.keel.R
import top.shotaro.keel.data.backup.AccountBackupCodec
import top.shotaro.keel.data.backup.BackedUpMailAccount
import top.shotaro.keel.data.dav.DavSyncRepository
import top.shotaro.keel.data.preferences.DavAccountSettingsStore
import top.shotaro.keel.data.preferences.CalendarSyncSettingsStore
import top.shotaro.keel.data.preferences.DavAccountSettings
import top.shotaro.keel.data.preferences.DavServiceType
import top.shotaro.keel.data.preferences.SecuritySettings
import top.shotaro.keel.data.preferences.SecuritySettingsStore
import top.shotaro.keel.data.preferences.AccountSettingsStore
import top.shotaro.keel.data.preferences.AccountLogo
import top.shotaro.keel.data.preferences.AppearanceSettings
import top.shotaro.keel.data.preferences.AppearanceSettingsStore
import top.shotaro.keel.data.preferences.MailBehaviorSettings
import top.shotaro.keel.data.preferences.MailBehaviorSettingsStore
import top.shotaro.keel.data.preferences.MailAccountSettings
import top.shotaro.keel.data.security.AndroidKeystoreCredentialStore
import top.shotaro.keel.data.security.OAuthCallbackActivity
import top.shotaro.keel.data.preferences.TransportSecurity
import top.shotaro.keel.feature.calendar.CalendarSettingsScreen
import java.io.IOException
import java.security.GeneralSecurityException
import java.util.UUID
import kotlin.math.atan2
import kotlin.math.PI

private enum class SettingsSection { HOME, ACCOUNT, DAV, APPEARANCE, RECEIVE, NOTIFICATIONS, SEND, SECURITY, CALENDAR, TOOLS, APP_INFO }
private val ACCOUNT_ICON_COLORS = listOf(0xFF546E7A, 0xFF1E88E5, 0xFF43A047, 0xFF8E24AA, 0xFFEF6C00).map(Long::toInt)

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@Composable
internal fun AccountSettingsScreen(
    viewModel: AccountSettingsViewModel,
    syncViewModel: MailSyncViewModel,
    accountSettingsStore: AccountSettingsStore,
    credentialStore: AndroidKeystoreCredentialStore,
    appearanceSettingsStore: AppearanceSettingsStore,
    appearanceSettings: AppearanceSettings,
    mailBehaviorSettingsStore: MailBehaviorSettingsStore,
    mailBehaviorSettings: MailBehaviorSettings,
    davAccountSettingsStore: DavAccountSettingsStore,
    calendarSyncSettingsStore: CalendarSyncSettingsStore,
    davSyncRepository: DavSyncRepository,
    initialOpenAddAccount: Boolean,
    onShowTutorial: () -> Unit,
    securitySettingsStore: SecuritySettingsStore,
    securitySettings: SecuritySettings,
    contentPadding: PaddingValues,
) {
    var accountAddRequest by rememberSaveable { mutableIntStateOf(if (initialOpenAddAccount) 1 else 0) }
    var selectedSection by rememberSaveable {
        mutableStateOf(if (initialOpenAddAccount) SettingsSection.ACCOUNT else SettingsSection.HOME)
    }
    var appVersionTapCount by rememberSaveable { mutableIntStateOf(0) }
    var developerSettingsVisible by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current
    val developerSettingsEnabledMessage = stringResource(R.string.settings_developer_options_enabled)
    BackHandler(enabled = selectedSection != SettingsSection.HOME) {
        selectedSection = SettingsSection.HOME
    }

    when (selectedSection) {
        SettingsSection.HOME -> SettingsCategoryList(
            contentPadding = contentPadding,
            developerSettingsVisible = developerSettingsVisible,
            onSelect = { selectedSection = it },
        )
        SettingsSection.ACCOUNT -> AccountSettingsContent(
            viewModel = viewModel,
            syncViewModel = syncViewModel,
            accountSettingsStore = accountSettingsStore,
            credentialStore = credentialStore,
            appearanceSettingsStore = appearanceSettingsStore,
            mailBehaviorSettingsStore = mailBehaviorSettingsStore,
            appearanceSettings = appearanceSettings,
            mailBehaviorSettings = mailBehaviorSettings,
            securitySettingsStore = securitySettingsStore,
            securitySettings = securitySettings,
            davAccountSettingsStore = davAccountSettingsStore,
            accountAddRequest = accountAddRequest,
            contentPadding = contentPadding,
            onBack = { selectedSection = SettingsSection.HOME },
        )
        SettingsSection.SECURITY -> SecuritySettingsScreen(
            store = securitySettingsStore,
            settings = securitySettings,
            contentPadding = contentPadding,
            onBack = { selectedSection = SettingsSection.HOME },
        )
        SettingsSection.DAV -> DavAccountSettingsScreen(
            store = davAccountSettingsStore,
            calendarSyncSettingsStore = calendarSyncSettingsStore,
            credentials = credentialStore,
            repository = davSyncRepository,
            contentPadding = contentPadding,
            onBack = { selectedSection = SettingsSection.HOME },
        )
        SettingsSection.CALENDAR -> CalendarSettingsScreen(
            davAccountSettingsStore = davAccountSettingsStore,
            davSyncRepository = davSyncRepository,
            contentPadding = contentPadding,
            onBack = { selectedSection = SettingsSection.HOME },
        )
        SettingsSection.APP_INFO -> AppInfoScreen(
            contentPadding = contentPadding,
            onBack = { selectedSection = SettingsSection.HOME },
            onVersionTap = {
                val tapResult = registerDeveloperSettingsTap(appVersionTapCount, developerSettingsVisible)
                appVersionTapCount = tapResult.tapCount
                if (tapResult.justEnabled) {
                    developerSettingsVisible = true
                    Toast.makeText(context, developerSettingsEnabledMessage, Toast.LENGTH_SHORT).show()
                }
            },
        )
        SettingsSection.TOOLS -> TestToolsSettingsScreen(
            contentPadding = contentPadding,
            onBack = { selectedSection = SettingsSection.HOME },
            onShowTutorial = onShowTutorial,
            onGoogleSignIn = {
                context.findActivity()?.let { OAuthCallbackActivity.begin(it, OAuthCallbackActivity.PROVIDER_GOOGLE) }
            },
            onStartAccountSetup = {
                accountAddRequest++
                selectedSection = SettingsSection.ACCOUNT
            },
        )
        SettingsSection.APPEARANCE -> AppearanceSettingsScreen(
            store = appearanceSettingsStore,
            settings = appearanceSettings,
            contentPadding = contentPadding,
            onBack = { selectedSection = SettingsSection.HOME },
        )
        SettingsSection.RECEIVE -> MailReceiveSettingsScreen(
            store = mailBehaviorSettingsStore,
            settings = mailBehaviorSettings,
            contentPadding = contentPadding,
            onBack = { selectedSection = SettingsSection.HOME },
        )
        SettingsSection.NOTIFICATIONS -> MailNotificationSettingsScreen(
            store = mailBehaviorSettingsStore,
            settings = mailBehaviorSettings,
            contentPadding = contentPadding,
            onBack = { selectedSection = SettingsSection.HOME },
        )
        SettingsSection.SEND -> MailSendSettingsScreen(
            store = mailBehaviorSettingsStore,
            settings = mailBehaviorSettings,
            contentPadding = contentPadding,
            onBack = { selectedSection = SettingsSection.HOME },
        )
    }
}

@Composable
private fun SettingsCategoryList(
    contentPadding: PaddingValues,
    developerSettingsVisible: Boolean,
    onSelect: (SettingsSection) -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxSize().padding(contentPadding).verticalScroll(rememberScrollState()),
    ) {
        Text(
            stringResource(R.string.settings_title),
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
            style = MaterialTheme.typography.headlineSmall,
        )
        SettingsGroupLabel(stringResource(R.string.settings_mail_group))
        SettingsCategory(stringResource(R.string.settings_account_category), Icons.Filled.AccountCircle) { onSelect(SettingsSection.ACCOUNT) }
        SettingsCategory(stringResource(R.string.settings_notifications_category), Icons.Filled.Notifications) { onSelect(SettingsSection.NOTIFICATIONS) }
        SettingsCategory(stringResource(R.string.settings_receive_category), Icons.Filled.Inbox) { onSelect(SettingsSection.RECEIVE) }
        SettingsCategory(stringResource(R.string.settings_send_category), Icons.AutoMirrored.Filled.Send) { onSelect(SettingsSection.SEND) }
        SettingsGroupLabel(stringResource(R.string.settings_calendar_group))
        SettingsCategory(stringResource(R.string.calendar_settings), Icons.Filled.CalendarMonth) { onSelect(SettingsSection.CALENDAR) }
        SettingsCategory(stringResource(R.string.calendar_accounts_category), Icons.Filled.CalendarMonth) { onSelect(SettingsSection.DAV) }
        SettingsGroupLabel(stringResource(R.string.settings_app_group))
        SettingsCategory(stringResource(R.string.settings_appearance_category), Icons.Filled.Palette) { onSelect(SettingsSection.APPEARANCE) }
        SettingsCategory(stringResource(R.string.settings_security_category), Icons.Filled.Settings) { onSelect(SettingsSection.SECURITY) }
        SettingsCategory(stringResource(R.string.settings_app_info), Icons.Filled.Settings) { onSelect(SettingsSection.APP_INFO) }
        if (developerSettingsVisible) {
            SettingsCategory(
                stringResource(R.string.settings_developer_options),
                Icons.Filled.Settings,
            ) { onSelect(SettingsSection.TOOLS) }
        }
    }
}

@Composable
private fun AppInfoScreen(contentPadding: PaddingValues, onBack: () -> Unit, onVersionTap: () -> Unit) {
    val context = LocalContext.current
    val version = runCatching {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()
    }.getOrDefault("")
    SettingsPageColumn(contentPadding) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.settings_back)) }
            Text(stringResource(R.string.settings_app_info), style = MaterialTheme.typography.headlineSmall)
        }
        ListItem(
            headlineContent = { Text(stringResource(R.string.app_info_version)) },
            supportingContent = { Text(version) },
            modifier = Modifier.clickable(onClick = onVersionTap),
        )
        ListItem(headlineContent = { Text(stringResource(R.string.app_info_developer)) }, supportingContent = { Text("Pontaro") })
    }
}

@Composable
private fun AccountRainbowColorPicker(selectedColor: Color, onColorSelected: (Color) -> Unit) {
    val colors = listOf(Color.Red, Color.Yellow, Color.Green, Color.Cyan, Color.Blue, Color.Magenta, Color.Red)
    val surfaceColor = MaterialTheme.colorScheme.surface
    Box(modifier = Modifier.size(208.dp), contentAlignment = Alignment.Center) {
        Canvas(
            modifier = Modifier.fillMaxSize().pointerInput(onColorSelected) {
                detectTapGestures { position ->
                    val centerX = size.width / 2f
                    val centerY = size.height / 2f
                    val angle = (atan2(position.y - centerY, position.x - centerX) * 180f / PI.toFloat() + 360f) % 360f
                    onColorSelected(Color.hsv(angle, saturation = 1f, value = 1f))
                }
            },
        ) {
            drawCircle(Brush.sweepGradient(colors, center = Offset(size.width / 2f, size.height / 2f)))
            drawCircle(surfaceColor, radius = size.minDimension * 0.30f)
        }
        Box(
            modifier = Modifier.size(44.dp).clip(CircleShape).background(selectedColor)
                .border(2.dp, MaterialTheme.colorScheme.outline, CircleShape),
        )
    }
}

@Composable
private fun SettingsGroupLabel(text: String) {
    Text(
        text = text,
        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 4.dp),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        style = MaterialTheme.typography.labelLarge,
    )
}

@Composable
private fun SettingsCategory(title: String, icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
    Column {
        ListItem(
            headlineContent = { Text(title) },
            leadingContent = { Icon(icon, contentDescription = null) },
            trailingContent = { Icon(Icons.Filled.ChevronRight, contentDescription = null) },
            modifier = Modifier.clickable(onClick = onClick),
        )
        HorizontalDivider(modifier = Modifier.padding(start = 72.dp, end = 16.dp))
    }
}

@Composable
private fun AccountSettingsContent(
    viewModel: AccountSettingsViewModel,
    syncViewModel: MailSyncViewModel,
    accountSettingsStore: AccountSettingsStore,
    credentialStore: AndroidKeystoreCredentialStore,
    appearanceSettingsStore: AppearanceSettingsStore,
    mailBehaviorSettingsStore: MailBehaviorSettingsStore,
    appearanceSettings: AppearanceSettings,
    mailBehaviorSettings: MailBehaviorSettings,
    securitySettingsStore: SecuritySettingsStore,
    securitySettings: SecuritySettings,
    davAccountSettingsStore: DavAccountSettingsStore,
    accountAddRequest: Int,
    contentPadding: PaddingValues,
    onBack: () -> Unit,
) {
    val state by viewModel.uiState.collectAsState()
    val syncState by syncViewModel.uiState.collectAsState()
    var emailAddress by rememberSaveable { mutableStateOf("") }
    var displayName by rememberSaveable { mutableStateOf("") }
    var drawerName by rememberSaveable { mutableStateOf("") }
    var username by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var imapHost by rememberSaveable { mutableStateOf("") }
    var imapPort by rememberSaveable { mutableStateOf("") }
    var imapSecurity by rememberSaveable { mutableStateOf(TransportSecurity.SSL_TLS) }
    var smtpHost by rememberSaveable { mutableStateOf("") }
    var smtpPort by rememberSaveable { mutableStateOf("") }
    var smtpSecurity by rememberSaveable { mutableStateOf(TransportSecurity.SSL_TLS) }
    var formError by rememberSaveable { mutableStateOf<String?>(null) }
    var isAddingAccount by rememberSaveable(accountAddRequest) { mutableStateOf(accountAddRequest > 0) }
    var backupOperation by rememberSaveable { mutableStateOf<BackupOperation?>(null) }
    var showBackupOptions by rememberSaveable { mutableStateOf(false) }
    var backupPassphrase by remember { mutableStateOf("") }
    var backupDialogError by rememberSaveable { mutableStateOf<String?>(null) }
    var backupStatus by rememberSaveable { mutableStateOf<String?>(null) }
    var backupError by rememberSaveable { mutableStateOf<String?>(null) }
    var avatarPickerAccountId by rememberSaveable { mutableStateOf<String?>(null) }
    var rainbowPickerAccountId by rememberSaveable { mutableStateOf<String?>(null) }
    var rainbowAccountColor by remember { mutableStateOf(Color.Red) }
    var avatarSettingsError by rememberSaveable { mutableStateOf<String?>(null) }
    var editingAccount by remember { mutableStateOf<MailAccountSettings?>(null) }
    var expandedAccountId by rememberSaveable { mutableStateOf<String?>(null) }
    var editEmailAddress by remember { mutableStateOf("") }
    var editDisplayName by remember { mutableStateOf("") }
    var editDrawerName by remember { mutableStateOf("") }
    var editUsername by remember { mutableStateOf("") }
    val context = LocalContext.current
    val backupExportErrorText = stringResource(R.string.account_backup_export_error)
    val backupCreatedText = stringResource(R.string.account_backup_created)
    val backupSecurityErrorTemplate = stringResource(R.string.account_backup_security_error)
    val backupInvalidErrorText = stringResource(R.string.account_backup_invalid_error)
    val backupAccessErrorText = stringResource(R.string.account_backup_access_error)
    val backupImportErrorText = stringResource(R.string.account_backup_import_error)
    val backupBadPassphraseText = stringResource(R.string.account_backup_bad_passphrase)
    val backupImportedTemplate = stringResource(R.string.account_backup_imported)
    val invalidPortsText = stringResource(R.string.account_invalid_ports)
    val shortPassphraseText = stringResource(R.string.account_passphrase_short)
    val scope = rememberCoroutineScope()
    val avatarImagePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val account = state.accounts.firstOrNull { it.id == avatarPickerAccountId }
        if (uri != null && account != null) {
            try {
                context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                avatarSettingsError = null
                scope.launch { accountSettingsStore.save(account.copy(iconImageUri = uri.toString())) }
            } catch (_: SecurityException) {
                avatarSettingsError = "画像へのアクセスを保存できませんでした。別の画像を選択してください。"
            }
        }
        avatarPickerAccountId = null
    }
    fun updateAvatar(
        account: MailAccountSettings,
        colorArgb: Int? = account.iconColorArgb,
        imageUri: String? = account.iconImageUri,
        icon: AccountLogo? = account.icon,
    ) {
        scope.launch {
            accountSettingsStore.save(
                account.copy(iconColorArgb = colorArgb, iconImageUri = imageUri, icon = icon),
            )
        }
    }
    val exportBackupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream"),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                backupError = null
                try {
                    val backupAccounts = state.accounts.map { account ->
                        BackedUpMailAccount(account, credentialStore.password(account.id))
                    }
                    val appSettings = linkedMapOf<String, String>()
                    appearanceSettings.toMap().forEach { (key, value) -> appSettings["appearance.$key"] = value }
                    mailBehaviorSettings.toMap().forEach { (key, value) -> appSettings["behavior.$key"] = value }
                    securitySettings.toMap().forEach { (key, value) -> appSettings["security.$key"] = value }
                    val davAccounts = davAccountSettingsStore.accounts.first()
                    appSettings["dav.count"] = davAccounts.size.toString()
                    davAccounts.forEachIndexed { index, account ->
                        val prefix = "dav.$index."
                        appSettings[prefix + "id"] = account.id
                        appSettings[prefix + "name"] = account.displayName
                        appSettings[prefix + "url"] = account.serverUrl
                        appSettings[prefix + "username"] = account.username
                        appSettings[prefix + "type"] = account.serviceType.name
                        appSettings[prefix + "enabled"] = account.enabled.toString()
                        credentialStore.password(account.credentialKeyId())?.let { appSettings[prefix + "password"] = it }
                    }
                    val bytes = withContext(Dispatchers.IO) {
                        AccountBackupCodec.encode(backupAccounts, backupPassphrase, appSettings)
                    }
                    withContext(Dispatchers.IO) {
                        val output = context.contentResolver.openOutputStream(uri, "wt")
                            ?: throw IOException(backupExportErrorText)
                        output.use { it.write(bytes) }
                    }
                    backupStatus = backupCreatedText
                } catch (exception: IOException) {
                    backupError = exception.message ?: backupExportErrorText
                } catch (exception: GeneralSecurityException) {
                    backupError = String.format(backupSecurityErrorTemplate, exception.message.orEmpty())
                } catch (exception: IllegalArgumentException) {
                    backupError = exception.message ?: backupInvalidErrorText
                } catch (_: SecurityException) {
                    backupError = backupAccessErrorText
                } finally {
                    backupPassphrase = ""
                }
            }
        } else {
            backupPassphrase = ""
        }
    }
    val importBackupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                backupError = null
                try {
                    val decodedBackup = withContext(Dispatchers.IO) {
                        val bytes = readBackupBytes(context, uri)
                        AccountBackupCodec.decodePackage(bytes, backupPassphrase)
                    }
                    val backupAccounts = decodedBackup.accounts
                    backupAccounts.forEach { backedUp ->
                        backedUp.password?.let { credentialStore.savePassword(backedUp.settings.id, it) }
                        accountSettingsStore.save(backedUp.settings)
                    }
                    val importedSettings = decodedBackup.appSettings
                    fun prefixedSettings(prefix: String) = importedSettings.filterKeys { it.startsWith(prefix) }
                        .mapKeys { (key, _) -> key.removePrefix(prefix) }
                    if (prefixedSettings("appearance.").isNotEmpty()) {
                        appearanceSettingsStore.save(AppearanceSettings.fromMap(prefixedSettings("appearance.")))
                    }
                    if (prefixedSettings("behavior.").isNotEmpty()) {
                        mailBehaviorSettingsStore.save(MailBehaviorSettings.fromMap(prefixedSettings("behavior.")))
                    }
                    if (prefixedSettings("security.").isNotEmpty()) {
                        securitySettingsStore.save(SecuritySettings.fromMap(prefixedSettings("security.")))
                    }
                    val davCount = importedSettings["dav.count"]?.toIntOrNull()?.coerceIn(0, 100) ?: 0
                    repeat(davCount) { index ->
                        val prefix = "dav.$index."
                        val id = importedSettings[prefix + "id"] ?: return@repeat
                        val dav = DavAccountSettings(
                            id = id,
                            displayName = importedSettings[prefix + "name"].orEmpty(),
                            serverUrl = importedSettings[prefix + "url"].orEmpty(),
                            username = importedSettings[prefix + "username"].orEmpty(),
                            serviceType = DavServiceType.entries.firstOrNull { it.name == importedSettings[prefix + "type"] }
                                ?: DavServiceType.CALDAV_AND_CARDDAV,
                            enabled = importedSettings[prefix + "enabled"]?.toBooleanStrictOrNull() ?: true,
                        )
                        davAccountSettingsStore.save(dav)
                        importedSettings[prefix + "password"]?.let { credentialStore.savePassword(dav.credentialKeyId(), it) }
                    }
                    backupStatus = String.format(backupImportedTemplate, backupAccounts.size)
                } catch (exception: IOException) {
                    backupError = exception.message ?: backupImportErrorText
                } catch (exception: GeneralSecurityException) {
                    backupError = backupBadPassphraseText
                } catch (exception: IllegalArgumentException) {
                    backupError = exception.message ?: backupInvalidErrorText
                } catch (_: SecurityException) {
                    backupError = backupAccessErrorText
                } finally {
                    backupPassphrase = ""
                }
            }
        } else {
            backupPassphrase = ""
        }
    }

    LaunchedEffect(state.lastSavedAccountId) {
        val savedAccountId = state.lastSavedAccountId
        if (savedAccountId != null) {
            password = ""
            isAddingAccount = false
            emailAddress = ""
            displayName = ""
            drawerName = ""
            username = ""
            imapHost = ""
            imapPort = ""
            smtpHost = ""
            smtpPort = ""
        }
    }

    SettingsPageColumn(contentPadding, modifier = Modifier.imePadding()) {
        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.settings_back))
            }
            Text(stringResource(R.string.settings_account_category), style = MaterialTheme.typography.headlineSmall)
        }
        syncState.statusMessage?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
        syncState.errorMessage?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        TextButton(onClick = { showBackupOptions = !showBackupOptions }) {
            Text(stringResource(R.string.account_backup_title))
        }
        if (showBackupOptions) {
            Text(
                stringResource(R.string.account_backup_description),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = {
                        backupStatus = null
                        backupError = null
                        backupDialogError = null
                        backupOperation = BackupOperation.EXPORT
                    },
                ) { Text(stringResource(R.string.account_export)) }
                OutlinedButton(
                    onClick = {
                        backupStatus = null
                        backupError = null
                        backupDialogError = null
                        backupOperation = BackupOperation.IMPORT
                    },
                ) { Text(stringResource(R.string.account_import)) }
            }
        }
        backupStatus?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
        backupError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        avatarSettingsError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        Text(stringResource(R.string.account_registered_title), style = MaterialTheme.typography.titleMedium)
        state.accounts.forEach { account ->
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(account.drawerName.ifBlank { account.emailAddress }, style = MaterialTheme.typography.titleMedium)
                    if (account.drawerName.isNotBlank()) {
                        Text(account.emailAddress, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Button(
                            onClick = { syncViewModel.syncInbox(account.id) },
                            enabled = account.id !in syncState.syncingAccountIds,
                        ) {
                            Text(stringResource(if (account.id in syncState.syncingAccountIds) R.string.account_syncing else R.string.account_sync_all))
                        }
                        TextButton(onClick = {
                            expandedAccountId = if (expandedAccountId == account.id) null else account.id
                        }) {
                            Text(stringResource(if (expandedAccountId == account.id) R.string.settings_close_details else R.string.settings_show_details))
                        }
                    }
                    if (expandedAccountId == account.id) {
                        Text("IMAP ${account.imapHost}:${account.imapPort} · SMTP ${account.smtpHost}:${account.smtpPort}", style = MaterialTheme.typography.bodySmall)
                        if (account.username.isNotBlank() && !account.username.equals(account.emailAddress, ignoreCase = true)) {
                            Text("ログインID: ${account.username}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text(stringResource(R.string.account_icon_color), style = MaterialTheme.typography.labelLarge)
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                            ACCOUNT_ICON_COLORS.forEach { colorArgb ->
                                Surface(
                                    modifier = Modifier.size(32.dp).clickable { updateAvatar(account, colorArgb) },
                                    shape = CircleShape,
                                    color = Color(colorArgb),
                                    content = {
                                        if (account.iconColorArgb == colorArgb) {
                                            androidx.compose.foundation.layout.Box(contentAlignment = androidx.compose.ui.Alignment.Center) {
                                                Text("✓", color = Color.White)
                                            }
                                        }
                                    },
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(Brush.sweepGradient(listOf(Color.Red, Color.Yellow, Color.Green, Color.Cyan, Color.Blue, Color.Magenta, Color.Red)))
                                    .border(
                                        if (account.iconColorArgb != null && account.iconColorArgb !in ACCOUNT_ICON_COLORS) 3.dp else 1.dp,
                                        MaterialTheme.colorScheme.outline,
                                        CircleShape,
                                    )
                                    .clickable {
                                        rainbowAccountColor = account.iconColorArgb?.let(::Color) ?: Color.Red
                                        rainbowPickerAccountId = account.id
                                    },
                            )
                            TextButton(onClick = { updateAvatar(account, null) }) { Text(stringResource(R.string.account_icon_color_default)) }
                        }
                        Text(stringResource(R.string.account_logo_icons), style = MaterialTheme.typography.labelLarge)
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            AccountLogo.entries.forEachIndexed { index, logo ->
                                val logoOptionDescription = stringResource(R.string.account_logo_option, index + 1)
                                val logoColor = account.iconColorArgb?.let(::Color)
                                    ?: MaterialTheme.colorScheme.surfaceVariant
                                Surface(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .border(
                                            if (account.icon == logo && account.iconImageUri == null) 2.dp else 1.dp,
                                            if (account.icon == logo && account.iconImageUri == null) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.outlineVariant
                                            },
                                            CircleShape,
                                        )
                                        .clickable {
                                            updateAvatar(account, imageUri = null, icon = logo)
                                        },
                                    shape = CircleShape,
                                    color = logoColor,
                                    contentColor = if (account.iconColorArgb != null) {
                                        Color.White
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier.semantics {
                                            contentDescription = logoOptionDescription
                                        },
                                    ) {
                                        AccountLogoIcon(logo)
                                    }
                                }
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = {
                                    avatarPickerAccountId = account.id
                                    avatarImagePicker.launch(arrayOf("image/*"))
                                },
                            ) { Text(stringResource(R.string.account_avatar_select_image)) }
                            if (account.iconImageUri != null) {
                                TextButton(onClick = { updateAvatar(account, imageUri = null) }) { Text(stringResource(R.string.account_avatar_remove_image)) }
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            OutlinedButton(
                                onClick = {
                                    editEmailAddress = account.emailAddress
                                    editDisplayName = account.displayName
                                    editDrawerName = account.drawerName
                                    editUsername = account.username
                                    editingAccount = account
                                },
                            ) { Text("編集") }
                            TextButton(onClick = { viewModel.removeAccount(account.id) }) {
                                Text(stringResource(R.string.account_delete))
                            }
                        }
                    }
                }
            }
        }

        rainbowPickerAccountId?.let { accountId ->
            val account = state.accounts.firstOrNull { it.id == accountId }
            AlertDialog(
                onDismissRequest = { rainbowPickerAccountId = null },
                title = { Text(stringResource(R.string.account_icon_color_custom)) },
                text = {
                    AccountRainbowColorPicker(
                        selectedColor = rainbowAccountColor,
                        onColorSelected = { rainbowAccountColor = it },
                    )
                },
                confirmButton = {
                    TextButton(onClick = {
                        if (account != null) updateAvatar(account, rainbowAccountColor.toArgb())
                        rainbowPickerAccountId = null
                    }) { Text(stringResource(R.string.calendar_create)) }
                },
                dismissButton = {
                    TextButton(onClick = { rainbowPickerAccountId = null }) {
                        Text(stringResource(R.string.account_cancel))
                    }
                },
            )
        }

        editingAccount?.let { account ->
            AlertDialog(
                onDismissRequest = { editingAccount = null },
                title = { Text("アカウント情報の編集") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = editEmailAddress,
                            onValueChange = { editEmailAddress = it },
                            label = { Text("送信元メールアドレス") },
                            supportingText = { Text("メール送信・返信時に差出人(From)として使用されます。") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        OutlinedTextField(
                            value = editDisplayName,
                            onValueChange = { editDisplayName = it },
                            label = { Text("表示名") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        OutlinedTextField(
                            value = editDrawerName,
                            onValueChange = { editDrawerName = it.take(40) },
                            label = { Text(stringResource(R.string.account_drawer_name)) },
                            supportingText = { Text(stringResource(R.string.account_drawer_name_hint)) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        OutlinedTextField(
                            value = editUsername,
                            onValueChange = { editUsername = it },
                            label = { Text("ログインユーザー名 (ID)") },
                            supportingText = { Text("サーバー認証時のログインIDです。") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        val updated = account.copy(
                            emailAddress = editEmailAddress.trim(),
                            displayName = editDisplayName.trim(),
                            drawerName = editDrawerName.trim(),
                            username = editUsername.trim().ifBlank { editEmailAddress.trim() },
                        )
                        scope.launch {
                            accountSettingsStore.save(updated)
                            editingAccount = null
                        }
                    }) { Text("保存") }
                },
                dismissButton = {
                    TextButton(onClick = { editingAccount = null }) {
                        Text(stringResource(R.string.account_cancel))
                    }
                },
            )
        }

        if (!isAddingAccount) {
            Button(onClick = { isAddingAccount = true }, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.account_add))
            }
        }
        if (isAddingAccount) {
            OutlinedButton(
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    context.findActivity()?.let { OAuthCallbackActivity.begin(it, OAuthCallbackActivity.PROVIDER_MICROSOFT) }
                },
            ) { Text(stringResource(R.string.account_sign_in_outlook)) }
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Text(stringResource(R.string.account_add), modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                TextButton(onClick = { isAddingAccount = false }) { Text(stringResource(R.string.account_cancel)) }
            }
            OutlinedTextField(
                emailAddress,
                { emailAddress = it },
                label = { Text(stringResource(R.string.account_email)) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
            )
            OutlinedTextField(
                displayName,
                { displayName = it },
                label = { Text(stringResource(R.string.account_display_name)) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
            )
            OutlinedTextField(
                drawerName,
                { drawerName = it.take(40) },
                label = { Text(stringResource(R.string.account_drawer_name)) },
                supportingText = { Text(stringResource(R.string.account_drawer_name_hint)) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
            )
            OutlinedTextField(
                username,
                { username = it },
                label = { Text(stringResource(R.string.account_username)) },
                supportingText = { Text(stringResource(R.string.account_username_hint)) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
            )
            OutlinedTextField(
                password,
                { password = it },
                label = { Text(stringResource(R.string.account_password)) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            )
            Text(stringResource(R.string.account_imap_receive), style = MaterialTheme.typography.titleMedium)
            OutlinedTextField(
                imapHost,
                { imapHost = it },
                label = { Text(stringResource(R.string.account_imap_host)) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
            )
            OutlinedTextField(
                imapPort,
                { imapPort = it },
                label = { Text(stringResource(R.string.account_imap_port)) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            )
            SecuritySelector(imapSecurity, { imapSecurity = it })
            Text(stringResource(R.string.account_smtp_send), style = MaterialTheme.typography.titleMedium)
            OutlinedTextField(
                smtpHost,
                { smtpHost = it },
                label = { Text(stringResource(R.string.account_smtp_host)) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
            )
            OutlinedTextField(
                smtpPort,
                { smtpPort = it },
                label = { Text(stringResource(R.string.account_smtp_port)) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            )
            SecuritySelector(smtpSecurity, { smtpSecurity = it })
            Text(
                stringResource(R.string.account_encryption_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            formError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            state.errorMessage?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            Button(
                enabled = !state.isSaving,
                onClick = {
                    val parsedImapPort = imapPort.toIntOrNull()
                    val parsedSmtpPort = smtpPort.toIntOrNull()
                    if (parsedImapPort == null || parsedSmtpPort == null) {
                        formError = invalidPortsText
                        return@Button
                    }
                    formError = null
                    viewModel.saveAccount(
                        MailAccountSettings(
                            id = UUID.randomUUID().toString(),
                            emailAddress = emailAddress.trim(),
                            displayName = displayName.trim(),
                            drawerName = drawerName.trim(),
                            username = username.trim().ifBlank { emailAddress.trim() },
                            imapHost = imapHost.trim(),
                            imapPort = parsedImapPort,
                            imapSecurity = imapSecurity,
                            smtpHost = smtpHost.trim(),
                            smtpPort = parsedSmtpPort,
                            smtpSecurity = smtpSecurity,
                        ),
                        password,
                    )
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(if (state.isSaving) R.string.account_testing_connection else R.string.account_test_and_save))
            }
        }
    }

    backupOperation?.let { operation ->
        AlertDialog(
            onDismissRequest = {
                backupOperation = null
                backupPassphrase = ""
                backupDialogError = null
            },
            title = {
                Text(stringResource(if (operation == BackupOperation.EXPORT) R.string.account_backup_export_title else R.string.account_backup_import_title))
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.account_passphrase_help))
                    OutlinedTextField(
                        value = backupPassphrase,
                        onValueChange = { backupPassphrase = it },
                        label = { Text(stringResource(R.string.account_passphrase)) },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    )
                    backupDialogError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (backupPassphrase.length < 8) {
                        backupDialogError = shortPassphraseText
                    } else {
                        backupDialogError = null
                        backupOperation = null
                        if (operation == BackupOperation.EXPORT) {
                            exportBackupLauncher.launch("KeelMail-accounts.keelbackup")
                        } else {
                            importBackupLauncher.launch(arrayOf("application/octet-stream", "*/*"))
                        }
                    }
                }) {
                    Text(stringResource(if (operation == BackupOperation.EXPORT) R.string.account_choose_export else R.string.account_choose_import))
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    backupOperation = null
                    backupPassphrase = ""
                    backupDialogError = null
                }) { Text(stringResource(R.string.account_cancel)) }
            },
        )
    }
}

private enum class BackupOperation { EXPORT, IMPORT }

private fun readBackupBytes(context: Context, uri: Uri): ByteArray {
    val input = context.contentResolver.openInputStream(uri)
        ?: throw IOException(context.getString(R.string.account_backup_open_error))
    return input.use { stream ->
        val output = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        var total = 0
        while (true) {
            val count = stream.read(buffer)
            if (count < 0) break
            total += count
            if (total > 5 * 1024 * 1024) throw IOException(context.getString(R.string.account_backup_too_large))
            output.write(buffer, 0, count)
        }
        output.toByteArray()
    }
}

@Composable
private fun SecuritySelector(
    selected: TransportSecurity,
    onSelect: (TransportSecurity) -> Unit,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        TransportSecurity.entries.forEach { security ->
            FilterChip(
                selected = selected == security,
                onClick = { onSelect(security) },
                label = { Text(if (security == TransportSecurity.SSL_TLS) "SSL/TLS" else "STARTTLS") },
            )
        }
    }
}

@Composable
private fun TestToolsSettingsScreen(
    contentPadding: PaddingValues,
    onBack: () -> Unit,
    onShowTutorial: () -> Unit,
    onGoogleSignIn: () -> Unit,
    onStartAccountSetup: () -> Unit,
) {
    val context = LocalContext.current
    val calendarPreferences = remember(context) {
        context.applicationContext.getSharedPreferences("calendar_display_settings", Context.MODE_PRIVATE)
    }
    var showCalendarFetchLogs by rememberSaveable {
        mutableStateOf(calendarPreferences.getBoolean("show_calendar_fetch_logs", false))
    }
    SettingsPageColumn(contentPadding) {
        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.settings_back))
            }
            Text(stringResource(R.string.settings_developer_options), style = MaterialTheme.typography.headlineSmall)
        }
        Text(stringResource(R.string.settings_developer_options_summary), style = MaterialTheme.typography.bodyMedium)
        Text(stringResource(R.string.settings_developer_options), style = MaterialTheme.typography.titleMedium)
        OutlinedButton(onClick = onGoogleSignIn, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.account_sign_in_gmail_test))
        }
        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.calendar_fetch_logs))
                Text(
                    stringResource(R.string.calendar_fetch_logs_summary),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(
                checked = showCalendarFetchLogs,
                onCheckedChange = { enabled ->
                    showCalendarFetchLogs = enabled
                    calendarPreferences.edit().putBoolean("show_calendar_fetch_logs", enabled).apply()
                },
            )
        }
        Button(onClick = onShowTutorial, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.onboarding_replay))
        }
        OutlinedButton(onClick = onStartAccountSetup, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.onboarding_account_setup))
        }
    }
}
