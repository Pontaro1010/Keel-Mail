package top.shotaro.keel.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import top.shotaro.keel.R
import top.shotaro.keel.data.preferences.AccentPalette
import top.shotaro.keel.data.preferences.AppLanguage
import top.shotaro.keel.data.preferences.AppThemeMode
import top.shotaro.keel.data.preferences.AppearanceSettings
import top.shotaro.keel.data.preferences.AppearanceSettingsStore
import top.shotaro.keel.data.preferences.ComposeTextColor
import top.shotaro.keel.data.preferences.ListDensity
import top.shotaro.keel.data.preferences.WidgetStyle
import top.shotaro.keel.data.preferences.MailBehaviorSettings
import top.shotaro.keel.data.preferences.MailBehaviorSettingsStore
import top.shotaro.keel.data.preferences.NewMailNotificationField
import top.shotaro.keel.data.preferences.SwipeAction
import top.shotaro.keel.widget.CalendarWidgetProvider
import top.shotaro.keel.widget.MailWidgetProvider
import java.io.IOException

@Composable
internal fun SettingsPageColumn(
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(contentPadding)
            .then(modifier)
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        content = content,
    )
}

@Composable
internal fun AppearanceSettingsScreen(
    store: AppearanceSettingsStore,
    settings: AppearanceSettings,
    contentPadding: PaddingValues,
    onBack: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current.applicationContext
    var saveError by remember { mutableStateOf<String?>(null) }
    var showAdvancedSettings by rememberSaveable { mutableStateOf(false) }
    val save: (AppearanceSettings) -> Unit = { updated ->
        scope.launch {
            try {
                store.save(updated)
                if (updated.themeMode != settings.themeMode || updated.widgetStyle != settings.widgetStyle) {
                    MailWidgetProvider.requestUpdate(context)
                    CalendarWidgetProvider.requestUpdate(context)
                }
                saveError = null
            } catch (exception: IOException) {
                saveError = exception.message ?: "外観設定を保存できませんでした。"
            }
        }
    }

    SettingsPageColumn(contentPadding) {
        SettingsPageHeader(stringResource(R.string.appearance_title), onBack)
        Text(stringResource(R.string.theme_label), style = MaterialTheme.typography.titleMedium)
        ChoiceRow {
            AppThemeMode.entries.forEach { mode ->
                FilterChip(
                    selected = settings.themeMode == mode,
                    onClick = { save(settings.copy(themeMode = mode)) },
                    label = { Text(stringResource(mode.labelRes())) },
                )
            }
        }
        Text(stringResource(R.string.accent_label), style = MaterialTheme.typography.titleMedium)
        ChoiceRow {
            AccentPalette.entries.forEach { palette ->
                FilterChip(
                    selected = settings.accentPalette == palette,
                    onClick = { save(settings.copy(accentPalette = palette)) },
                    label = { Text(stringResource(palette.labelRes())) },
                )
            }
        }
        Text(stringResource(R.string.language_label), style = MaterialTheme.typography.titleMedium)
        ChoiceRow {
            AppLanguage.entries.forEach { language ->
                FilterChip(
                    selected = settings.language == language,
                    onClick = { save(settings.copy(language = language)) },
                    label = { Text(stringResource(language.labelRes())) },
                )
            }
        }
        Text(stringResource(R.string.widget_style), style = MaterialTheme.typography.titleMedium)
        ChoiceRow {
            WidgetStyle.entries.forEach { style ->
                val label = when (style) {
                    WidgetStyle.CARDS -> R.string.widget_style_cards
                    WidgetStyle.MINIMAL -> R.string.widget_style_minimal
                    WidgetStyle.COMPACT -> R.string.widget_style_compact
                }
                FilterChip(
                    selected = settings.widgetStyle == style,
                    onClick = { save(settings.copy(widgetStyle = style)) },
                    label = { Text(stringResource(label)) },
                )
            }
        }
        Text(
            stringResource(R.string.widget_style_summary),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(stringResource(R.string.mail_list_density), style = MaterialTheme.typography.titleMedium)
        ChoiceRow {
            ListDensity.entries.forEach { density ->
                val preset = settings.withListDensityPreset(density)
                FilterChip(
                    selected = settings.listDensity == density &&
                        settings.listVerticalSpacingDp == preset.listVerticalSpacingDp &&
                        settings.listHorizontalPaddingDp == preset.listHorizontalPaddingDp &&
                        settings.senderAvatarSizeDp == preset.senderAvatarSizeDp,
                    onClick = { save(settings.withListDensityPreset(density)) },
                    label = {
                        Text(
                            when (density) {
                                ListDensity.COMPACT -> "コンパクト"
                                ListDensity.NORMAL -> "普通"
                                ListDensity.WIDE -> "ワイド"
                            },
                        )
                    },
                )
            }
        }
        Button(onClick = { showAdvancedSettings = !showAdvancedSettings }, modifier = Modifier.fillMaxWidth()) {
            Text(if (showAdvancedSettings) "詳細設定を閉じる" else "詳細設定")
        }
        if (showAdvancedSettings) {
        PreferenceSwitchRow(
            title = stringResource(R.string.dynamic_colors),
            description = stringResource(R.string.dynamic_colors_summary),
            checked = settings.dynamicColors,
            onCheckedChange = { save(settings.copy(dynamicColors = it)) },
        )
        PreferenceSwitchRow(
            title = stringResource(R.string.pure_black),
            description = stringResource(R.string.pure_black_summary),
            checked = settings.pureBlackBackground,
            onCheckedChange = { save(settings.copy(pureBlackBackground = it)) },
        )
        SettingSlider(stringResource(R.string.list_text_size), settings.listTextSizeSp, 12..22, "sp") {
            save(settings.copy(listTextSizeSp = it))
        }
        SettingSlider(stringResource(R.string.subject_text_size), settings.subjectTextSizeSp, 12..24, "sp") {
            save(settings.copy(subjectTextSizeSp = it))
        }
        SettingSlider(stringResource(R.string.snippet_text_size), settings.snippetTextSizeSp, 10..20, "sp") {
            save(settings.copy(snippetTextSizeSp = it))
        }
        SettingSlider(stringResource(R.string.timestamp_text_size), settings.timestampTextSizeSp, 9..16, "sp") {
            save(settings.copy(timestampTextSizeSp = it))
        }
        SettingSlider(stringResource(R.string.message_body_text_size), settings.messageBodyTextSizeSp, 14..28, "sp") {
            save(settings.copy(messageBodyTextSizeSp = it))
        }
        SettingSlider(stringResource(R.string.message_header_text_size), settings.messageHeaderTextSizeSp, 12..24, "sp") {
            save(settings.copy(messageHeaderTextSizeSp = it))
        }
        SettingSlider(stringResource(R.string.compose_text_size), settings.composeTextSizeSp, 12..28, "sp") {
            save(settings.copy(composeTextSizeSp = it))
        }
        SettingSlider(stringResource(R.string.compose_line_height), settings.composeLineHeightSp, 16..40, "sp") {
            save(settings.copy(composeLineHeightSp = it))
        }
        SettingSlider(stringResource(R.string.list_spacing), settings.listVerticalSpacingDp, 0..32, "dp") {
            save(settings.copy(listVerticalSpacingDp = it))
        }
        SettingSlider(stringResource(R.string.list_horizontal_padding), settings.listHorizontalPaddingDp, 0..32, "dp") {
            save(settings.copy(listHorizontalPaddingDp = it))
        }
        SettingSlider(stringResource(R.string.body_padding), settings.messageBodyPaddingDp, 0..40, "dp") {
            save(settings.copy(messageBodyPaddingDp = it))
        }
        SettingSlider(stringResource(R.string.avatar_size), settings.senderAvatarSizeDp, 28..64, "dp") {
            save(settings.copy(senderAvatarSizeDp = it))
        }
        PreferenceSwitchRow(
            title = stringResource(R.string.show_snippet),
            description = stringResource(R.string.show_snippet_summary),
            checked = settings.showMessageSnippet,
            onCheckedChange = { save(settings.copy(showMessageSnippet = it)) },
        )
        PreferenceSwitchRow(
            title = stringResource(R.string.show_avatar),
            description = stringResource(R.string.show_avatar_summary),
            checked = settings.showSenderAvatar,
            onCheckedChange = { save(settings.copy(showSenderAvatar = it)) },
        )
        PreferenceSwitchRow(
            title = stringResource(R.string.show_sender_email),
            description = stringResource(R.string.show_sender_email_summary),
            checked = settings.showSenderEmail,
            onCheckedChange = { save(settings.copy(showSenderEmail = it)) },
        )
        PreferenceSwitchRow(
            title = stringResource(R.string.show_received_date),
            description = stringResource(R.string.show_received_date_summary),
            checked = settings.showReceivedDate,
            onCheckedChange = { save(settings.copy(showReceivedDate = it)) },
        )
        PreferenceSwitchRow(
            title = stringResource(R.string.show_dividers),
            description = stringResource(R.string.show_dividers_summary),
            checked = settings.showListDividers,
            onCheckedChange = { save(settings.copy(showListDividers = it)) },
        )
        PreferenceSwitchRow(
            title = stringResource(R.string.newest_first),
            description = stringResource(R.string.newest_first_summary),
            checked = settings.newestFirst,
            onCheckedChange = { save(settings.copy(newestFirst = it)) },
        )
        Text(stringResource(R.string.compose_text_color), style = MaterialTheme.typography.titleMedium)
        ChoiceRow {
            ComposeTextColor.entries.forEach { color ->
                FilterChip(
                    selected = settings.composeTextColor == color,
                    onClick = { save(settings.copy(composeTextColor = color)) },
                    label = { Text(stringResource(color.labelRes())) },
                )
            }
        }
        }
        saveError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    }
}

@Composable
internal fun MailReceiveSettingsScreen(
    store: MailBehaviorSettingsStore,
    settings: MailBehaviorSettings,
    contentPadding: PaddingValues,
    onBack: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var saveError by remember { mutableStateOf<String?>(null) }
    var showAdvancedSettings by rememberSaveable { mutableStateOf(false) }
    val save: (MailBehaviorSettings) -> Unit = { updated ->
        saveMailSettings(scope, store, updated) { saveError = it }
    }
    SettingsPageColumn(contentPadding) {
        SettingsPageHeader(stringResource(R.string.mail_receive_title), onBack)
        Text(stringResource(R.string.mail_receive_section_sync), style = MaterialTheme.typography.titleMedium)
        PreferenceSwitchRow(
            title = stringResource(R.string.sync_on_launch),
            description = stringResource(R.string.sync_on_launch_summary),
            checked = settings.syncOnLaunch,
            onCheckedChange = { save(settings.copy(syncOnLaunch = it)) },
        )
        PreferenceSwitchRow(
            title = stringResource(R.string.idle_enabled),
            description = stringResource(R.string.idle_enabled_summary),
            checked = settings.idleNotificationsEnabled,
            onCheckedChange = { save(settings.copy(idleNotificationsEnabled = it)) },
        )
        BatteryOptimizationSettingsItem()
        Button(onClick = { showAdvancedSettings = !showAdvancedSettings }, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(if (showAdvancedSettings) R.string.settings_close_details else R.string.settings_advanced))
        }
        if (showAdvancedSettings) {
            Text(stringResource(R.string.settings_background_sync), style = MaterialTheme.typography.titleMedium)
            PreferenceSwitchRow(
                title = stringResource(R.string.keep_alive_boot),
                description = stringResource(R.string.keep_alive_boot_summary),
                checked = settings.keepAliveAutoStartOnBoot,
                onCheckedChange = { save(settings.copy(keepAliveAutoStartOnBoot = it)) },
            )
            PreferenceSwitchRow(
                title = stringResource(R.string.keep_alive_watchdog),
                description = stringResource(R.string.keep_alive_watchdog_summary),
                checked = settings.keepAliveWatchdogEnabled,
                onCheckedChange = { save(settings.copy(keepAliveWatchdogEnabled = it)) },
            )
            PreferenceSwitchRow(
                title = stringResource(R.string.sync_wake_lock),
                description = stringResource(R.string.sync_wake_lock_summary),
                checked = settings.useWakeLockDuringSync,
                onCheckedChange = { save(settings.copy(useWakeLockDuringSync = it)) },
            )
            PreferenceSwitchRow(
                title = stringResource(R.string.sync_all_folders),
                description = stringResource(R.string.sync_all_folders_summary),
                checked = settings.syncAllFoldersInBackground,
                onCheckedChange = { save(settings.copy(syncAllFoldersInBackground = it)) },
            )
            Text(stringResource(R.string.mail_receive_section_display), style = MaterialTheme.typography.titleMedium)
            PreferenceSwitchRow(
                title = stringResource(R.string.mark_read_on_open),
                description = stringResource(R.string.mark_read_on_open_summary),
                checked = settings.markReadOnOpen,
                onCheckedChange = { save(settings.copy(markReadOnOpen = it)) },
            )
            PreferenceSwitchRow(
                title = stringResource(R.string.auto_load_remote_images),
                description = stringResource(R.string.auto_load_remote_images_summary),
                checked = settings.autoLoadRemoteImages,
                onCheckedChange = { save(settings.copy(autoLoadRemoteImages = it)) },
            )
            Text(stringResource(R.string.swipe_left_action), style = MaterialTheme.typography.titleMedium)
            ChoiceRow {
                SwipeAction.entries.forEach { action ->
                    FilterChip(
                        selected = settings.swipeLeftAction == action,
                        onClick = { save(settings.copy(swipeLeftAction = action)) },
                        label = { Text(stringResource(action.labelRes())) },
                    )
                }
            }
            Text(stringResource(R.string.swipe_right_action), style = MaterialTheme.typography.titleMedium)
            ChoiceRow {
                SwipeAction.entries.forEach { action ->
                    FilterChip(
                        selected = settings.swipeRightAction == action,
                        onClick = { save(settings.copy(swipeRightAction = action)) },
                        label = { Text(stringResource(action.labelRes())) },
                    )
                }
            }
            Text(
                stringResource(R.string.swipe_right_drawer_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            PreferenceSwitchRow(
                title = stringResource(R.string.confirm_before_deleting),
                description = stringResource(R.string.confirm_before_deleting_summary),
                checked = settings.confirmBeforeDeleting,
                onCheckedChange = { save(settings.copy(confirmBeforeDeleting = it)) },
            )
        }
        saveError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    }
}

@Composable
internal fun MailNotificationSettingsScreen(
    store: MailBehaviorSettingsStore,
    settings: MailBehaviorSettings,
    contentPadding: PaddingValues,
    onBack: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var saveError by remember { mutableStateOf<String?>(null) }
    val save: (MailBehaviorSettings) -> Unit = { updated ->
        saveMailSettings(scope, store, updated) { saveError = it }
    }
    SettingsPageColumn(contentPadding) {
        SettingsPageHeader(stringResource(R.string.settings_notifications_category), onBack)
        PreferenceSwitchRow(
            title = stringResource(R.string.new_mail_notifications),
            description = stringResource(R.string.new_mail_notifications_summary),
            checked = settings.showNewMailNotifications,
            onCheckedChange = { save(settings.copy(showNewMailNotifications = it)) },
        )
        Text(stringResource(R.string.new_mail_notification_fields_summary), style = MaterialTheme.typography.bodySmall)
        Text(stringResource(R.string.new_mail_notification_primary), style = MaterialTheme.typography.titleSmall)
        ChoiceRow {
            NewMailNotificationField.entries.forEach { field ->
                FilterChip(
                    selected = settings.newMailNotificationPrimaryField == field,
                    onClick = { save(settings.copy(newMailNotificationPrimaryField = field)) },
                    label = { Text(stringResource(field.notificationLabelRes())) },
                )
            }
        }
        Text(stringResource(R.string.new_mail_notification_secondary), style = MaterialTheme.typography.titleSmall)
        ChoiceRow {
            NewMailNotificationField.entries.forEach { field ->
                FilterChip(
                    selected = settings.newMailNotificationSecondaryField == field,
                    onClick = { save(settings.copy(newMailNotificationSecondaryField = field)) },
                    label = { Text(stringResource(field.notificationLabelRes())) },
                )
            }
        }
        saveError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    }
}

private fun SwipeAction.labelRes() = when (this) {
    SwipeAction.NONE -> R.string.swipe_action_none
    SwipeAction.MARK_READ_UNREAD -> R.string.swipe_action_read
    SwipeAction.STAR -> R.string.swipe_action_star
    SwipeAction.DELETE -> R.string.swipe_action_delete
}

@Composable
internal fun MailSendSettingsScreen(
    store: MailBehaviorSettingsStore,
    settings: MailBehaviorSettings,
    contentPadding: PaddingValues,
    onBack: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var saveError by remember { mutableStateOf<String?>(null) }
    var signature by remember(settings.signature) { mutableStateOf(settings.signature) }
    var defaultCc by remember(settings.defaultCc) { mutableStateOf(settings.defaultCc) }
    var defaultBcc by remember(settings.defaultBcc) { mutableStateOf(settings.defaultBcc) }
    fun saveDraft(updated: MailBehaviorSettings = settings) {
        saveMailSettings(
            scope,
            store,
            updated.copy(signature = signature, defaultCc = defaultCc, defaultBcc = defaultBcc),
        ) { saveError = it }
    }
    SettingsPageColumn(contentPadding) {
        SettingsPageHeader(stringResource(R.string.mail_send_title), onBack)
        PreferenceSwitchRow(
            title = stringResource(R.string.reply_from_to),
            description = stringResource(R.string.reply_from_to_summary),
            checked = settings.useRecipientForReplyFrom,
            onCheckedChange = { saveDraft(settings.copy(useRecipientForReplyFrom = it)) },
        )
        PreferenceSwitchRow(
            title = stringResource(R.string.prefer_reply_to),
            description = stringResource(R.string.prefer_reply_to_summary),
            checked = settings.preferReplyToHeader,
            onCheckedChange = { saveDraft(settings.copy(preferReplyToHeader = it)) },
        )
        PreferenceSwitchRow(
            title = stringResource(R.string.confirm_send),
            description = stringResource(R.string.confirm_send_summary),
            checked = settings.confirmBeforeSending,
            onCheckedChange = { saveDraft(settings.copy(confirmBeforeSending = it)) },
        )
        PreferenceSwitchRow(
            title = stringResource(R.string.compose_account_color),
            description = stringResource(R.string.compose_account_color_summary),
            checked = settings.showComposeAccountColor,
            onCheckedChange = { saveDraft(settings.copy(showComposeAccountColor = it)) },
        )
        PreferenceSwitchRow(
            title = stringResource(R.string.include_signature_reply),
            description = stringResource(R.string.include_signature_reply_summary),
            checked = settings.includeSignatureInReplies,
            onCheckedChange = { saveDraft(settings.copy(includeSignatureInReplies = it)) },
        )
        PreferenceSwitchRow(
            title = stringResource(R.string.quote_original),
            description = stringResource(R.string.quote_original_summary),
            checked = settings.quoteOriginalInReplies,
            onCheckedChange = { saveDraft(settings.copy(quoteOriginalInReplies = it)) },
        )
        OutlinedTextField(
            value = defaultCc,
            onValueChange = { defaultCc = it },
            label = { Text(stringResource(R.string.default_cc)) },
            supportingText = { Text(stringResource(R.string.multiple_addresses_hint)) },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
        )
        OutlinedTextField(
            value = defaultBcc,
            onValueChange = { defaultBcc = it },
            label = { Text(stringResource(R.string.default_bcc)) },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
        )
        OutlinedTextField(
            value = signature,
            onValueChange = { signature = it },
            label = { Text(stringResource(R.string.signature_label)) },
            modifier = Modifier.fillMaxWidth(),
            minLines = 3,
        )
        Button(onClick = { saveDraft() }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.save_send_settings)) }
        saveError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    }
}

private fun NewMailNotificationField.notificationLabelRes(): Int = when (this) {
    NewMailNotificationField.SENDER -> R.string.new_mail_notification_field_sender
    NewMailNotificationField.SUBJECT -> R.string.new_mail_notification_field_subject
    NewMailNotificationField.NEW_MAIL -> R.string.new_mail_notification_field_new_mail
}

@Composable
private fun ChoiceRow(content: @Composable () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) { content() }
}

@Composable
private fun SettingsPageHeader(title: String, onBack: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.settings_back))
        }
        Text(title, style = MaterialTheme.typography.headlineSmall)
    }
}

@Composable
private fun SettingSlider(
    label: String,
    value: Int,
    range: IntRange,
    unit: String,
    onValueChanged: (Int) -> Unit,
) {
    var draftValue by remember(value) { mutableIntStateOf(value) }
    Column {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.bodyLarge)
            Text("$draftValue $unit", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Slider(
            value = draftValue.toFloat(),
            onValueChange = { draftValue = it.toInt() },
            onValueChangeFinished = {
                if (draftValue != value) onValueChanged(draftValue)
            },
            valueRange = range.first.toFloat()..range.last.toFloat(),
            steps = range.last - range.first - 1,
        )
    }
}

@Composable
private fun PreferenceSwitchRow(
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

private fun saveMailSettings(
    scope: CoroutineScope,
    store: MailBehaviorSettingsStore,
    settings: MailBehaviorSettings,
    onError: (String?) -> Unit,
) {
    scope.launch {
        try {
            store.save(settings)
            onError(null)
        } catch (exception: IOException) {
            onError(exception.message ?: "メール設定を保存できませんでした。")
        } catch (exception: IllegalArgumentException) {
            onError(exception.message ?: "メール設定の内容を確認してください。")
        }
    }
}

private fun AppThemeMode.labelRes(): Int = when (this) {
    AppThemeMode.SYSTEM -> R.string.theme_system
    AppThemeMode.LIGHT -> R.string.theme_light
    AppThemeMode.DARK -> R.string.theme_dark
}

private fun AccentPalette.labelRes(): Int = when (this) {
    AccentPalette.BLUE -> R.string.accent_blue
    AccentPalette.GREEN -> R.string.accent_green
    AccentPalette.PURPLE -> R.string.accent_purple
    AccentPalette.AMBER -> R.string.accent_amber
}

private fun AppLanguage.labelRes(): Int = when (this) {
    AppLanguage.SYSTEM -> R.string.language_system
    AppLanguage.JAPANESE -> R.string.language_japanese
    AppLanguage.ENGLISH -> R.string.language_english
    AppLanguage.SIMPLIFIED_CHINESE -> R.string.language_chinese
    AppLanguage.KOREAN -> R.string.language_korean
    AppLanguage.SPANISH -> R.string.language_spanish
}

private fun ComposeTextColor.labelRes(): Int = when (this) {
    ComposeTextColor.DEFAULT -> R.string.text_default
    ComposeTextColor.BLUE -> R.string.text_blue
    ComposeTextColor.GREEN -> R.string.text_green
    ComposeTextColor.PURPLE -> R.string.text_purple
    ComposeTextColor.RED -> R.string.text_red
}
