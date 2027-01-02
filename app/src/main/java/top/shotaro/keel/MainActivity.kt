package top.shotaro.keel

import android.os.Bundle
import android.os.SystemClock
import android.Manifest
import android.content.ContextWrapper
import android.content.res.AssetManager
import android.content.res.Configuration
import android.content.res.Resources
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Inbox
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.map
import java.util.Locale
import androidx.core.content.ContextCompat
import androidx.room.withTransaction
import top.shotaro.keel.widget.MailWidgetProvider
import top.shotaro.keel.data.local.KeelMailDatabase
import top.shotaro.keel.data.mail.ImapIdleService
import top.shotaro.keel.data.mail.PeriodicMailSyncWorker
import top.shotaro.keel.data.mail.SmtpReplySender
import top.shotaro.keel.data.preferences.AccountSettingsStore
import top.shotaro.keel.data.preferences.LEGACY_DEMO_MAIL_ACCOUNT_ID
import top.shotaro.keel.data.preferences.AppearanceSettings
import top.shotaro.keel.data.preferences.AppearanceSettingsStore
import top.shotaro.keel.data.preferences.SecuritySettings
import top.shotaro.keel.data.preferences.SecuritySettingsStore
import top.shotaro.keel.data.preferences.MailBehaviorSettings
import top.shotaro.keel.data.preferences.MailBehaviorSettingsStore
import top.shotaro.keel.data.repository.RoomInboxRepository
import top.shotaro.keel.data.security.AndroidKeystoreCredentialStore
import top.shotaro.keel.data.mail.ImapSyncRepository
import top.shotaro.keel.data.dav.DavSyncRepository
import top.shotaro.keel.data.dav.DavCalendarSyncWorker
import top.shotaro.keel.data.preferences.DavAccountSettingsStore
import top.shotaro.keel.data.preferences.CalendarSyncSettings
import top.shotaro.keel.data.preferences.CalendarSyncSettingsStore
import top.shotaro.keel.data.preferences.SwipeAction
import top.shotaro.keel.domain.mail.MailFolderRole
import top.shotaro.keel.feature.inbox.InboxScreen
import top.shotaro.keel.feature.inbox.InboxViewModel
import top.shotaro.keel.feature.inbox.ComposeEmailScreen
import top.shotaro.keel.feature.inbox.MessageDetailScreen
import top.shotaro.keel.feature.calendar.CalendarScreen
import top.shotaro.keel.feature.settings.AccountSettingsScreen
import top.shotaro.keel.feature.settings.AccountSettingsViewModel
import top.shotaro.keel.feature.settings.MailSyncViewModel
import top.shotaro.keel.feature.settings.ReplyViewModel
import top.shotaro.keel.ui.theme.KeelMailTheme

internal const val OPEN_CALENDAR_EXTRA = "top.shotaro.keel.OPEN_CALENDAR"
internal const val OPEN_COMPOSE_EXTRA = "top.shotaro.keel.OPEN_COMPOSE"

class MainActivity : ComponentActivity() {
    private var appLockEnabled = false
    private var appLockTimeoutSeconds = 0
    private var lastPausedAtMillis: Long? = null
    private var credentialPromptPending = false
    private var authenticatedForCurrentForeground = false
    private var hasBeenResumed = false
    private var screenshotBlockingEnabled = true
    private val appLockLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        credentialPromptPending = false
        lastPausedAtMillis = null
        authenticatedForCurrentForeground = result.resultCode == RESULT_OK
        if (!authenticatedForCurrentForeground) finish()
    }
    private val notificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) {
                ImapIdleService.start(this)
            } else {
                Toast.makeText(this, "新着メール通知には通知権限が必要です。", Toast.LENGTH_LONG).show()
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
        setContent {
            val applicationContext = LocalContext.current.applicationContext
            val appearanceSettingsStore = remember(applicationContext) { AppearanceSettingsStore(applicationContext) }
            val appearanceSettings by appearanceSettingsStore.settings.collectAsState(initial = AppearanceSettings())
            val mailBehaviorSettingsStore = remember(applicationContext) {
                MailBehaviorSettingsStore(applicationContext)
            }
            val mailBehaviorSettings by mailBehaviorSettingsStore.settings.collectAsState(initial = MailBehaviorSettings())
            val securitySettingsStore = remember(applicationContext) { SecuritySettingsStore(applicationContext) }
            val securitySettingsState by remember(securitySettingsStore) {
                securitySettingsStore.settings.map { it to true }
            }.collectAsState(initial = SecuritySettings() to false)
            val securitySettings = securitySettingsState.first
            val securitySettingsLoaded = securitySettingsState.second
            androidx.compose.runtime.SideEffect {
                screenshotBlockingEnabled = !securitySettingsLoaded || securitySettings.blockScreenshots
                applyScreenshotProtection()
                if (securitySettingsLoaded) {
                    appLockEnabled = securitySettings.appLockEnabled
                    appLockTimeoutSeconds = securitySettings.appLockTimeoutSeconds
                    if (!appLockEnabled) authenticatedForCurrentForeground = true
                    else if (hasBeenResumed && !authenticatedForCurrentForeground && !credentialPromptPending) {
                        requestAppLockCredential()
                    }
                }
            }
            val appLocaleTag = appearanceSettings.language.localeTag
            val baseContext = LocalContext.current
            val baseConfiguration = LocalConfiguration.current
            val localizedConfiguration = remember(baseConfiguration, appLocaleTag) {
                Configuration(baseConfiguration).apply {
                    if (appLocaleTag.isNotBlank()) setLocale(Locale.forLanguageTag(appLocaleTag))
                }
            }
            val localizedContext = remember(baseContext, localizedConfiguration, appLocaleTag) {
                if (appLocaleTag.isBlank()) {
                    baseContext
                } else {
                    val configContext = baseContext.createConfigurationContext(localizedConfiguration)
                    object : ContextWrapper(baseContext) {
                        override fun getResources(): Resources = configContext.resources
                        override fun getAssets(): AssetManager = configContext.assets
                    }
                }
            }
            CompositionLocalProvider(
                LocalContext provides localizedContext,
                LocalConfiguration provides localizedConfiguration,
                LocalActivityResultRegistryOwner provides this@MainActivity,
                LocalOnBackPressedDispatcherOwner provides this@MainActivity,
            ) {
                KeelMailTheme(appearanceSettings) {
                    KeelMailApp(
                        initialOpenCalendar = intent.getBooleanExtra(OPEN_CALENDAR_EXTRA, false),
                        initialOpenCompose = intent.getBooleanExtra(OPEN_COMPOSE_EXTRA, false),
                        appearanceSettingsStore = appearanceSettingsStore,
                        appearanceSettings = appearanceSettings,
                        mailBehaviorSettingsStore = mailBehaviorSettingsStore,
                        mailBehaviorSettings = mailBehaviorSettings,
                        securitySettingsStore = securitySettingsStore,
                        securitySettings = securitySettings,
                        onStartLiveSync = ::startLiveSync,
                        onStopLiveSync = ::stopLiveSync,
                    )
                }
            }
        }
    }

    override fun onPause() {
        lastPausedAtMillis = SystemClock.elapsedRealtime()
        super.onPause()
    }

    override fun onResume() {
        super.onResume()
        applyScreenshotProtection()
        hasBeenResumed = true
        val pausedAt = lastPausedAtMillis
        if (pausedAt != null && appLockEnabled) {
            val timeoutMillis = appLockTimeoutSeconds * 1_000L
            if (SystemClock.elapsedRealtime() - pausedAt >= timeoutMillis) {
                authenticatedForCurrentForeground = false
            }
        }
        lastPausedAtMillis = null
        if (appLockEnabled && !authenticatedForCurrentForeground && !credentialPromptPending) {
            requestAppLockCredential()
        }
    }

    private fun applyScreenshotProtection() {
        if (screenshotBlockingEnabled) {
            window.addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
        } else {
            window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
        }
    }

    private fun requestAppLockCredential() {
        val keyguard = getSystemService(android.app.KeyguardManager::class.java)
        if (keyguard?.isDeviceSecure != true) {
            authenticatedForCurrentForeground = true
            Toast.makeText(this, "アプリロックを使うには、先に端末の画面ロックを設定してください。", Toast.LENGTH_LONG).show()
            return
        }
        val credentialIntent = keyguard.createConfirmDeviceCredentialIntent(
            getString(R.string.app_name),
            "Keel Mail を開くには端末の認証が必要です。",
        )
        if (credentialIntent == null) {
            Toast.makeText(this, "端末ロックを設定するとアプリロックを使用できます。", Toast.LENGTH_LONG).show()
            authenticatedForCurrentForeground = true
        } else {
            credentialPromptPending = true
            appLockLauncher.launch(credentialIntent)
        }
    }

    private fun startLiveSync() {
        if (
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            ImapIdleService.start(this)
        }
    }

    private fun stopLiveSync() {
        ImapIdleService.stop(this)
    }
}

private enum class AppDestination {
    INBOX,
    CALENDAR,
    SETTINGS,
}

@Composable
fun KeelMailApp(
    initialOpenCalendar: Boolean,
    initialOpenCompose: Boolean,
    appearanceSettingsStore: AppearanceSettingsStore,
    appearanceSettings: AppearanceSettings,
    mailBehaviorSettingsStore: MailBehaviorSettingsStore,
    mailBehaviorSettings: MailBehaviorSettings,
    securitySettingsStore: SecuritySettingsStore,
    securitySettings: SecuritySettings,
    onStartLiveSync: () -> Unit,
    onStopLiveSync: () -> Unit,
) {
    val applicationContext = LocalContext.current.applicationContext
    val onboardingPreferences = remember(applicationContext) {
        applicationContext.getSharedPreferences("onboarding", android.content.Context.MODE_PRIVATE)
    }
    var showOnboarding by rememberSaveable {
        mutableStateOf(onboardingPreferences.getBoolean("show_tutorial", true))
    }
    val database = remember(applicationContext) { KeelMailDatabase.getInstance(applicationContext) }
    val accountSettingsStore = remember(applicationContext) { AccountSettingsStore(applicationContext) }
    val davAccountSettingsStore = remember(applicationContext) { DavAccountSettingsStore(applicationContext) }
    val davAccounts by davAccountSettingsStore.accounts.collectAsState(initial = emptyList())
    val calendarSyncSettingsStore = remember(applicationContext) { CalendarSyncSettingsStore(applicationContext) }
    val calendarSyncSettings by calendarSyncSettingsStore.settings.collectAsState(initial = CalendarSyncSettings())
    val credentialStore = remember(applicationContext) { AndroidKeystoreCredentialStore(applicationContext) }
    val legacyDataPreferences = remember(applicationContext) {
        applicationContext.getSharedPreferences("legacy_migrations", android.content.Context.MODE_PRIVATE)
    }
    LaunchedEffect(accountSettingsStore) {
        if (!legacyDataPreferences.getBoolean("demo_account_removed", false)) {
            withContext(Dispatchers.IO) {
                accountSettingsStore.removeLegacyDemoAccount()
                credentialStore.removePassword(LEGACY_DEMO_MAIL_ACCOUNT_ID)
                database.withTransaction {
                    database.emailDao().deleteAccountEmails(LEGACY_DEMO_MAIL_ACCOUNT_ID)
                    database.emailDao().deleteAccountCursors(LEGACY_DEMO_MAIL_ACCOUNT_ID)
                }
            }
            legacyDataPreferences.edit().putBoolean("demo_account_removed", true).apply()
            MailWidgetProvider.requestUpdate(applicationContext)
        }
    }
    val davSyncRepository = remember(database, credentialStore) { DavSyncRepository(database, credentialStore) }
    val inboxViewModelFactory = remember(database) {
        InboxViewModel.factory(RoomInboxRepository(database.emailDao()))
    }
    val inboxViewModel: InboxViewModel = viewModel(factory = inboxViewModelFactory)
    val settingsViewModelFactory = remember(applicationContext, database) {
        AccountSettingsViewModel.factory(
            accountSettingsStore,
            credentialStore,
            onAccountRemoved = { accountId ->
                withContext(Dispatchers.IO) {
                    database.withTransaction {
                        database.emailDao().deleteAccountEmails(accountId)
                        database.emailDao().deleteAccountCursors(accountId)
                    }
                    MailWidgetProvider.requestUpdate(applicationContext)
                }
            },
        )
    }
    val settingsViewModel: AccountSettingsViewModel = viewModel(factory = settingsViewModelFactory)
    val settingsState by settingsViewModel.uiState.collectAsState()
    val syncRepository = remember(database, accountSettingsStore, credentialStore) {
        ImapSyncRepository(database, accountSettingsStore, credentialStore, context = applicationContext)
    }
    val syncViewModelFactory = remember(syncRepository) { MailSyncViewModel.factory(syncRepository) }
    val syncViewModel: MailSyncViewModel = viewModel(factory = syncViewModelFactory)
    val syncState by syncViewModel.uiState.collectAsState()
    val replySender = remember(credentialStore) { SmtpReplySender(credentialStore) }
    val replyViewModelFactory = remember(accountSettingsStore, replySender) {
        ReplyViewModel.factory(accountSettingsStore, replySender)
    }
    val replyViewModel: ReplyViewModel = viewModel(factory = replyViewModelFactory)
    val inboxState by inboxViewModel.uiState.collectAsState()
    val accounts = settingsState.accounts
    val accountIds = accounts.map { it.id }
    var knownAccountIds by remember { mutableStateOf<Set<String>?>(null) }
    LaunchedEffect(accountIds, settingsState.hasLoadedAccounts, mailBehaviorSettings.syncOnLaunch) {
        if (!settingsState.hasLoadedAccounts) return@LaunchedEffect
        val currentAccountIds = accountIds.toSet()
        val newAccountIds = knownAccountIds?.let { currentAccountIds - it }.orEmpty()
        knownAccountIds = currentAccountIds
        syncViewModel.retainAccounts(currentAccountIds)
        accounts.forEach { account ->
            syncViewModel.discoverMailboxes(account.id)
            if (account.id in newAccountIds) {
                syncViewModel.syncForBackground(account.id, includeAllFolders = true)
            } else if (mailBehaviorSettings.syncOnLaunch) {
                syncViewModel.syncForBackground(account.id, mailBehaviorSettings.syncAllFoldersInBackground)
            }
        }
    }
    LaunchedEffect(
        accountIds,
        mailBehaviorSettings.idleNotificationsEnabled,
        mailBehaviorSettings.keepAliveAutoStartOnBoot,
        mailBehaviorSettings.keepAliveWatchdogEnabled,
    ) {
        PeriodicMailSyncWorker.updateSchedule(
            applicationContext,
            enabled = mailBehaviorSettings.idleNotificationsEnabled && accountIds.isNotEmpty(),
        )
        if (mailBehaviorSettings.idleNotificationsEnabled && accountIds.isNotEmpty()) {
            onStartLiveSync()
        } else {
            onStopLiveSync()
        }
    }
    LaunchedEffect(calendarSyncSettings, davAccounts) {
        DavCalendarSyncWorker.updateSchedule(
            applicationContext,
            calendarSyncSettings,
            hasEnabledAccounts = davAccounts.any { it.enabled },
        )
    }
    var currentDestination by rememberSaveable {
        mutableStateOf(
            if (initialOpenCalendar) AppDestination.CALENDAR
            else if (showOnboarding) AppDestination.SETTINGS
            else AppDestination.INBOX,
        )
    }
    var selectedMessageId by rememberSaveable { mutableStateOf<String?>(null) }
    var isComposing by rememberSaveable { mutableStateOf(initialOpenCompose) }
    var calendarAddRequest by rememberSaveable { mutableStateOf(0) }
    LaunchedEffect(selectedMessageId, inboxState.messages, inboxState.isLoading) {
        if (
            selectedMessageId != null &&
            !inboxState.isLoading &&
            inboxState.messages.none { it.localId == selectedMessageId }
        ) {
            selectedMessageId = null
        }
    }
    BackHandler(
        enabled = isComposing || selectedMessageId != null || currentDestination != AppDestination.INBOX,
    ) {
        when {
            isComposing -> isComposing = false
            selectedMessageId != null -> selectedMessageId = null
            currentDestination != AppDestination.INBOX -> currentDestination = AppDestination.INBOX
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        floatingActionButton = {
            if (!isComposing && selectedMessageId == null && currentDestination in setOf(AppDestination.INBOX, AppDestination.CALENDAR)) {
                FloatingActionButton(onClick = {
                    if (currentDestination == AppDestination.INBOX) isComposing = true else calendarAddRequest++
                }) {
                    Icon(
                        if (currentDestination == AppDestination.INBOX) Icons.Filled.EditNote else Icons.Filled.Add,
                        contentDescription = if (currentDestination == AppDestination.INBOX) "メールを作成" else "予定を追加",
                    )
                }
            }
        },
        bottomBar = {
            if (!isComposing && selectedMessageId == null) {
                NavigationBar {
                    AppDestination.entries.forEach { destination ->
                        NavigationBarItem(
                            selected = currentDestination == destination,
                            onClick = {
                                currentDestination = destination
                                isComposing = false
                                if (destination != AppDestination.INBOX) selectedMessageId = null
                            },
                            icon = {
                                Icon(
                                    imageVector = when (destination) {
                                        AppDestination.INBOX -> Icons.Filled.Inbox
                                        AppDestination.CALENDAR -> Icons.Filled.CalendarMonth
                                        AppDestination.SETTINGS -> Icons.Filled.Settings
                                    },
                                    contentDescription = null,
                                )
                            },
                            label = {
                                Text(
                                    stringResource(
                                        when (destination) {
                                            AppDestination.INBOX -> R.string.nav_inbox
                                            AppDestination.CALENDAR -> R.string.nav_calendar
                                            AppDestination.SETTINGS -> R.string.nav_settings
                                        },
                                    ),
                                )
                            },
                        )
                    }
                }
            }
        },
    ) { contentPadding ->
        if (isComposing) {
            ComposeEmailScreen(
                accounts = settingsState.accounts,
                davAccounts = davAccounts,
                davSyncRepository = davSyncRepository,
                viewModel = replyViewModel,
                appearanceSettings = appearanceSettings,
                mailBehaviorSettings = mailBehaviorSettings,
                contentPadding = contentPadding,
                onBack = { isComposing = false },
                onSent = {
                    isComposing = false
                    currentDestination = AppDestination.INBOX
                },
            )
        } else when (currentDestination) {
            AppDestination.INBOX -> {
                val selectedMessage = inboxState.messages.firstOrNull {
                    it.localId == selectedMessageId
                }
                if (selectedMessage == null) {
                    InboxScreen(
                        viewModel = inboxViewModel,
                        folders = syncState.mailboxChoices,
                        isRefreshing = syncState.syncingAccountIds.isNotEmpty(),
                        syncError = syncState.errorMessage,
                        onRefresh = {
                            val folder = syncState.mailboxChoices.firstOrNull {
                                it.key == inboxState.selectedFolderKey
                            }
                            settingsState.accounts
                                .filter { inboxState.selectedAccountId == null || it.id == inboxState.selectedAccountId }
                                .forEach { account ->
                                if (folder == null || folder.role == MailFolderRole.INBOX) {
                                    syncViewModel.syncInbox(account.id)
                                } else {
                                    syncViewModel.syncFolders(
                                        account.id,
                                        folder.mailboxNamesByAccount[account.id].orEmpty(),
                                    )
                                }
                            }
                        },
                        onFolderSelected = { folder ->
                            val accountId = inboxState.selectedAccountId
                            val folderNames = if (accountId == null) {
                                folder.mailboxNamesByAccount.values.flatten().distinct()
                            } else {
                                folder.mailboxNamesByAccount[accountId].orEmpty()
                            }
                            inboxViewModel.selectFolder(
                                folder.key,
                                folderNames,
                            )
                        },
                        contentPadding = contentPadding,
                        appearanceSettings = appearanceSettings,
                        accounts = settingsState.accounts,
                        mailBehaviorSettings = mailBehaviorSettings,
                        onMessageAction = { message, action ->
                            when (action) {
                                SwipeAction.NONE -> Unit
                                SwipeAction.MARK_READ_UNREAD -> syncViewModel.setUnread(message, !message.isUnread)
                                SwipeAction.STAR -> syncViewModel.setStarred(message, !message.isStarred)
                                SwipeAction.DELETE -> syncViewModel.deleteMessage(message)
                            }
                        },
                        onMessagesAction = syncViewModel::performMessageActions,
                        messageActionError = syncState.messageActionError,
                        optimisticMessageOverrides = syncState.optimisticMessageOverrides,
                        onMessageClick = {
                            selectedMessageId = it.localId
                            currentDestination = AppDestination.INBOX
                        },
                    )
                } else {
                    MessageDetailScreen(
                        message = selectedMessage,
                        account = settingsState.accounts.firstOrNull { it.id == selectedMessage.accountId },
                        replyViewModel = replyViewModel,
                        syncViewModel = syncViewModel,
                        appearanceSettings = appearanceSettings,
                        mailBehaviorSettings = mailBehaviorSettings,
                        securitySettings = securitySettings,
                        contentPadding = contentPadding,
                        onBack = { selectedMessageId = null },
                    )
                }
            }
            AppDestination.CALENDAR -> CalendarScreen(
                contentPadding = contentPadding,
                davAccounts = davAccounts,
                davSyncRepository = davSyncRepository,
                createEventRequest = calendarAddRequest,
            )
            AppDestination.SETTINGS -> AccountSettingsScreen(
                viewModel = settingsViewModel,
                syncViewModel = syncViewModel,
                accountSettingsStore = accountSettingsStore,
                credentialStore = credentialStore,
                appearanceSettingsStore = appearanceSettingsStore,
                appearanceSettings = appearanceSettings,
                mailBehaviorSettingsStore = mailBehaviorSettingsStore,
                mailBehaviorSettings = mailBehaviorSettings,
                securitySettingsStore = securitySettingsStore,
                securitySettings = securitySettings,
                davAccountSettingsStore = davAccountSettingsStore,
                calendarSyncSettingsStore = calendarSyncSettingsStore,
                davSyncRepository = davSyncRepository,
                initialOpenAddAccount = showOnboarding,
                onShowTutorial = { showOnboarding = true },
                contentPadding = contentPadding,
            )
        }
        if (showOnboarding) {
            OnboardingDialog(
                onComplete = {
                    onboardingPreferences.edit().putBoolean("show_tutorial", false).apply()
                    showOnboarding = false
                    currentDestination = AppDestination.SETTINGS
                },
            )
        }
    }
}

@Composable
private fun OnboardingDialog(onComplete: () -> Unit) {
    var page by rememberSaveable { mutableStateOf(0) }
    val title = when (page) {
        0 -> stringResource(R.string.onboarding_mail_title)
        1 -> stringResource(R.string.onboarding_calendar_title)
        else -> stringResource(R.string.onboarding_privacy_title)
    }
    val description = when (page) {
        0 -> stringResource(R.string.onboarding_mail_body)
        1 -> stringResource(R.string.onboarding_calendar_body)
        else -> stringResource(R.string.onboarding_privacy_body)
    }
    AlertDialog(
        onDismissRequest = onComplete,
        title = { Text(title) },
        text = {
            androidx.compose.foundation.layout.Column {
                Text(description)
                Text(
                    stringResource(R.string.onboarding_page, page + 1, 3),
                    modifier = Modifier.padding(top = 20.dp),
                    style = androidx.compose.material3.MaterialTheme.typography.labelMedium,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { if (page == 2) onComplete() else page++ }) {
                Text(stringResource(if (page == 2) R.string.onboarding_add_account else R.string.onboarding_next))
            }
        },
        dismissButton = {
            if (page > 0) {
                TextButton(onClick = { page-- }) {
                    Text(stringResource(R.string.onboarding_back))
                }
            }
        },
    )
}
