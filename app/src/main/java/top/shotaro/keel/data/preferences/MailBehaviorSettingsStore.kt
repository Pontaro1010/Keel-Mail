package top.shotaro.keel.data.preferences

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.mailBehaviorSettingsDataStore by preferencesDataStore(name = "mail_behavior_settings")

enum class SwipeAction { NONE, MARK_READ_UNREAD, STAR, DELETE }
enum class ReplyBehavior { REPLY, REPLY_ALL }
enum class NewMailNotificationField { SENDER, SUBJECT, NEW_MAIL }

internal fun swipeGesturesEnabled(leftAction: SwipeAction, rightAction: SwipeAction): Boolean =
    leftAction != SwipeAction.NONE || rightAction != SwipeAction.NONE

internal fun swipeOffsetAfterDrag(
    currentOffset: Float,
    dragAmount: Float,
    leftAction: SwipeAction,
    rightAction: SwipeAction,
    dragLimit: Float,
): Float = (currentOffset + dragAmount).coerceIn(
    minimumValue = if (leftAction == SwipeAction.NONE) 0f else -dragLimit,
    maximumValue = if (rightAction == SwipeAction.NONE) 0f else dragLimit,
)

data class MailBehaviorSettings(
    val syncOnLaunch: Boolean = false,
    val idleNotificationsEnabled: Boolean = false,
    val syncAllFoldersInBackground: Boolean = true,
    val showNewMailNotifications: Boolean = true,
    val newMailNotificationPrimaryField: NewMailNotificationField = NewMailNotificationField.SENDER,
    val newMailNotificationSecondaryField: NewMailNotificationField = NewMailNotificationField.SUBJECT,
    val markReadOnOpen: Boolean = true,
    val autoLoadRemoteImages: Boolean = true,
    val useRecipientForReplyFrom: Boolean = true,
    val preferReplyToHeader: Boolean = true,
    val confirmBeforeSending: Boolean = false,
    val showComposeAccountColor: Boolean = true,
    val signature: String = "",
    val includeSignatureInReplies: Boolean = true,
    val defaultCc: String = "",
    val defaultBcc: String = "",
    val quoteOriginalInReplies: Boolean = false,
    val swipeLeftAction: SwipeAction = SwipeAction.DELETE,
    val swipeRightAction: SwipeAction = SwipeAction.NONE,
    val confirmBeforeDeleting: Boolean = true,
    val defaultReplyBehavior: ReplyBehavior = ReplyBehavior.REPLY,
    val keepAliveAutoStartOnBoot: Boolean = true,
    val keepAliveWatchdogEnabled: Boolean = true,
    val useWakeLockDuringSync: Boolean = true,
    val unifiedInboxDefault: Boolean = true,
) {
    fun toMap(): Map<String, String> = linkedMapOf(
        "syncOnLaunch" to syncOnLaunch.toString(),
        "idleNotificationsEnabled" to idleNotificationsEnabled.toString(),
        "syncAllFoldersInBackground" to syncAllFoldersInBackground.toString(),
        "showNewMailNotifications" to showNewMailNotifications.toString(),
        "newMailNotificationPrimaryField" to newMailNotificationPrimaryField.name,
        "newMailNotificationSecondaryField" to newMailNotificationSecondaryField.name,
        "markReadOnOpen" to markReadOnOpen.toString(),
        "autoLoadRemoteImages" to autoLoadRemoteImages.toString(),
        "useRecipientForReplyFrom" to useRecipientForReplyFrom.toString(),
        "preferReplyToHeader" to preferReplyToHeader.toString(),
        "confirmBeforeSending" to confirmBeforeSending.toString(),
        "showComposeAccountColor" to showComposeAccountColor.toString(),
        "signature" to signature,
        "includeSignatureInReplies" to includeSignatureInReplies.toString(),
        "defaultCc" to defaultCc,
        "defaultBcc" to defaultBcc,
        "quoteOriginalInReplies" to quoteOriginalInReplies.toString(),
        "swipeLeftAction" to swipeLeftAction.name,
        "swipeRightAction" to swipeRightAction.name,
        "confirmBeforeDeleting" to confirmBeforeDeleting.toString(),
        "defaultReplyBehavior" to defaultReplyBehavior.name,
        "keepAliveAutoStartOnBoot" to keepAliveAutoStartOnBoot.toString(),
        "keepAliveWatchdogEnabled" to keepAliveWatchdogEnabled.toString(),
        "useWakeLockDuringSync" to useWakeLockDuringSync.toString(),
        "unifiedInboxDefault" to unifiedInboxDefault.toString(),
    )

    companion object {
        fun fromMap(map: Map<String, String>): MailBehaviorSettings {
            val d = MailBehaviorSettings()
            return MailBehaviorSettings(
                syncOnLaunch = map["syncOnLaunch"]?.toBooleanStrictOrNull() ?: d.syncOnLaunch,
                idleNotificationsEnabled = map["idleNotificationsEnabled"]?.toBooleanStrictOrNull() ?: d.idleNotificationsEnabled,
                syncAllFoldersInBackground = map["syncAllFoldersInBackground"]?.toBooleanStrictOrNull() ?: d.syncAllFoldersInBackground,
                showNewMailNotifications = map["showNewMailNotifications"]?.toBooleanStrictOrNull() ?: d.showNewMailNotifications,
                newMailNotificationPrimaryField = enumOrDefault(map["newMailNotificationPrimaryField"], d.newMailNotificationPrimaryField),
                newMailNotificationSecondaryField = enumOrDefault(map["newMailNotificationSecondaryField"], d.newMailNotificationSecondaryField),
                markReadOnOpen = map["markReadOnOpen"]?.toBooleanStrictOrNull() ?: d.markReadOnOpen,
                autoLoadRemoteImages = map["autoLoadRemoteImages"]?.toBooleanStrictOrNull() ?: d.autoLoadRemoteImages,
                useRecipientForReplyFrom = map["useRecipientForReplyFrom"]?.toBooleanStrictOrNull() ?: d.useRecipientForReplyFrom,
                preferReplyToHeader = map["preferReplyToHeader"]?.toBooleanStrictOrNull() ?: d.preferReplyToHeader,
                confirmBeforeSending = map["confirmBeforeSending"]?.toBooleanStrictOrNull() ?: d.confirmBeforeSending,
                showComposeAccountColor = map["showComposeAccountColor"]?.toBooleanStrictOrNull() ?: d.showComposeAccountColor,
                signature = map["signature"] ?: d.signature,
                includeSignatureInReplies = map["includeSignatureInReplies"]?.toBooleanStrictOrNull() ?: d.includeSignatureInReplies,
                defaultCc = map["defaultCc"] ?: d.defaultCc,
                defaultBcc = map["defaultBcc"] ?: d.defaultBcc,
                quoteOriginalInReplies = map["quoteOriginalInReplies"]?.toBooleanStrictOrNull() ?: d.quoteOriginalInReplies,
                swipeLeftAction = enumOrDefault(map["swipeLeftAction"], d.swipeLeftAction),
                swipeRightAction = enumOrDefault(map["swipeRightAction"], d.swipeRightAction),
                confirmBeforeDeleting = map["confirmBeforeDeleting"]?.toBooleanStrictOrNull() ?: d.confirmBeforeDeleting,
                defaultReplyBehavior = enumOrDefault(map["defaultReplyBehavior"], d.defaultReplyBehavior),
                keepAliveAutoStartOnBoot = map["keepAliveAutoStartOnBoot"]?.toBooleanStrictOrNull() ?: d.keepAliveAutoStartOnBoot,
                keepAliveWatchdogEnabled = map["keepAliveWatchdogEnabled"]?.toBooleanStrictOrNull() ?: d.keepAliveWatchdogEnabled,
                useWakeLockDuringSync = map["useWakeLockDuringSync"]?.toBooleanStrictOrNull() ?: d.useWakeLockDuringSync,
                unifiedInboxDefault = map["unifiedInboxDefault"]?.toBooleanStrictOrNull() ?: d.unifiedInboxDefault,
            )
        }
    }
}

private inline fun <reified T : Enum<T>> enumOrDefault(value: String?, default: T): T =
    if (value == null) default else enumValues<T>().firstOrNull { it.name == value } ?: default

class MailBehaviorSettingsStore(private val context: Context) {
    val settings: Flow<MailBehaviorSettings> = context.mailBehaviorSettingsDataStore.data.map { values ->
        val d = MailBehaviorSettings()
        MailBehaviorSettings(
            syncOnLaunch = values[SYNC_ON_LAUNCH] ?: d.syncOnLaunch,
            idleNotificationsEnabled = values[IDLE_NOTIFICATIONS] ?: d.idleNotificationsEnabled,
            syncAllFoldersInBackground = values[SYNC_ALL_FOLDERS] ?: d.syncAllFoldersInBackground,
            showNewMailNotifications = values[SHOW_NEW_MAIL_NOTIFICATIONS] ?: d.showNewMailNotifications,
            newMailNotificationPrimaryField = enumOrDefault(values[NEW_MAIL_NOTIFICATION_PRIMARY_FIELD], d.newMailNotificationPrimaryField),
            newMailNotificationSecondaryField = enumOrDefault(values[NEW_MAIL_NOTIFICATION_SECONDARY_FIELD], d.newMailNotificationSecondaryField),
            markReadOnOpen = values[MARK_READ_ON_OPEN] ?: d.markReadOnOpen,
            autoLoadRemoteImages = values[AUTO_LOAD_REMOTE_IMAGES] ?: d.autoLoadRemoteImages,
            useRecipientForReplyFrom = values[REPLY_FROM_RECIPIENT] ?: d.useRecipientForReplyFrom,
            preferReplyToHeader = values[PREFER_REPLY_TO] ?: d.preferReplyToHeader,
            confirmBeforeSending = values[CONFIRM_SEND] ?: d.confirmBeforeSending,
            showComposeAccountColor = values[SHOW_COMPOSE_ACCOUNT_COLOR] ?: d.showComposeAccountColor,
            signature = values[SIGNATURE].orEmpty(),
            includeSignatureInReplies = values[INCLUDE_SIGNATURE_IN_REPLIES] ?: d.includeSignatureInReplies,
            defaultCc = values[DEFAULT_CC].orEmpty(),
            defaultBcc = values[DEFAULT_BCC].orEmpty(),
            quoteOriginalInReplies = values[QUOTE_ORIGINAL] ?: d.quoteOriginalInReplies,
            swipeLeftAction = enumOrDefault(values[SWIPE_LEFT_ACTION], d.swipeLeftAction),
            swipeRightAction = enumOrDefault(values[SWIPE_RIGHT_ACTION], d.swipeRightAction),
            confirmBeforeDeleting = values[CONFIRM_DELETE] ?: d.confirmBeforeDeleting,
            defaultReplyBehavior = enumOrDefault(values[DEFAULT_REPLY_BEHAVIOR], d.defaultReplyBehavior),
            keepAliveAutoStartOnBoot = values[KEEP_ALIVE_BOOT] ?: d.keepAliveAutoStartOnBoot,
            keepAliveWatchdogEnabled = values[KEEP_ALIVE_WATCHDOG] ?: d.keepAliveWatchdogEnabled,
            useWakeLockDuringSync = values[USE_WAKE_LOCK] ?: d.useWakeLockDuringSync,
            unifiedInboxDefault = values[UNIFIED_INBOX_DEFAULT] ?: d.unifiedInboxDefault,
        )
    }

    suspend fun save(settings: MailBehaviorSettings) {
        require(settings.signature.length <= 8_000) { "署名は8,000文字以内で入力してください。" }
        require(settings.defaultCc.none { it == '\r' || it == '\n' }) { "既定Ccに改行は使えません。" }
        require(settings.defaultBcc.none { it == '\r' || it == '\n' }) { "既定Bccに改行は使えません。" }
        context.mailBehaviorSettingsDataStore.edit { values ->
            values[SYNC_ON_LAUNCH] = settings.syncOnLaunch
            values[IDLE_NOTIFICATIONS] = settings.idleNotificationsEnabled
            values[SYNC_ALL_FOLDERS] = settings.syncAllFoldersInBackground
            values[SHOW_NEW_MAIL_NOTIFICATIONS] = settings.showNewMailNotifications
            values[NEW_MAIL_NOTIFICATION_PRIMARY_FIELD] = settings.newMailNotificationPrimaryField.name
            values[NEW_MAIL_NOTIFICATION_SECONDARY_FIELD] = settings.newMailNotificationSecondaryField.name
            values[MARK_READ_ON_OPEN] = settings.markReadOnOpen
            values[AUTO_LOAD_REMOTE_IMAGES] = settings.autoLoadRemoteImages
            values[REPLY_FROM_RECIPIENT] = settings.useRecipientForReplyFrom
            values[PREFER_REPLY_TO] = settings.preferReplyToHeader
            values[CONFIRM_SEND] = settings.confirmBeforeSending
            values[SHOW_COMPOSE_ACCOUNT_COLOR] = settings.showComposeAccountColor
            values[SIGNATURE] = settings.signature
            values[INCLUDE_SIGNATURE_IN_REPLIES] = settings.includeSignatureInReplies
            values[DEFAULT_CC] = settings.defaultCc
            values[DEFAULT_BCC] = settings.defaultBcc
            values[QUOTE_ORIGINAL] = settings.quoteOriginalInReplies
            values[SWIPE_LEFT_ACTION] = settings.swipeLeftAction.name
            values[SWIPE_RIGHT_ACTION] = settings.swipeRightAction.name
            values[CONFIRM_DELETE] = settings.confirmBeforeDeleting
            values[DEFAULT_REPLY_BEHAVIOR] = settings.defaultReplyBehavior.name
            values[KEEP_ALIVE_BOOT] = settings.keepAliveAutoStartOnBoot
            values[KEEP_ALIVE_WATCHDOG] = settings.keepAliveWatchdogEnabled
            values[USE_WAKE_LOCK] = settings.useWakeLockDuringSync
            values[UNIFIED_INBOX_DEFAULT] = settings.unifiedInboxDefault
        }
    }

    private companion object {
        val SYNC_ON_LAUNCH = booleanPreferencesKey("sync_on_launch")
        val IDLE_NOTIFICATIONS = booleanPreferencesKey("idle_notifications_enabled")
        val SYNC_ALL_FOLDERS = booleanPreferencesKey("sync_all_folders_in_background")
        val SHOW_NEW_MAIL_NOTIFICATIONS = booleanPreferencesKey("show_new_mail_notifications")
        val NEW_MAIL_NOTIFICATION_PRIMARY_FIELD = stringPreferencesKey("new_mail_notification_primary_field")
        val NEW_MAIL_NOTIFICATION_SECONDARY_FIELD = stringPreferencesKey("new_mail_notification_secondary_field")
        val MARK_READ_ON_OPEN = booleanPreferencesKey("mark_read_on_open")
        val AUTO_LOAD_REMOTE_IMAGES = booleanPreferencesKey("auto_load_remote_images")
        val REPLY_FROM_RECIPIENT = booleanPreferencesKey("use_recipient_for_reply_from")
        val PREFER_REPLY_TO = booleanPreferencesKey("prefer_reply_to_header")
        val CONFIRM_SEND = booleanPreferencesKey("confirm_before_sending")
        val SHOW_COMPOSE_ACCOUNT_COLOR = booleanPreferencesKey("show_compose_account_color")
        val SIGNATURE = stringPreferencesKey("signature")
        val INCLUDE_SIGNATURE_IN_REPLIES = booleanPreferencesKey("include_signature_in_replies")
        val DEFAULT_CC = stringPreferencesKey("default_cc")
        val DEFAULT_BCC = stringPreferencesKey("default_bcc")
        val QUOTE_ORIGINAL = booleanPreferencesKey("quote_original_in_replies")
        val SWIPE_LEFT_ACTION = stringPreferencesKey("swipe_left_action")
        val SWIPE_RIGHT_ACTION = stringPreferencesKey("swipe_right_action")
        val CONFIRM_DELETE = booleanPreferencesKey("confirm_before_deleting")
        val DEFAULT_REPLY_BEHAVIOR = stringPreferencesKey("default_reply_behavior")
        val KEEP_ALIVE_BOOT = booleanPreferencesKey("keep_alive_auto_start_on_boot")
        val KEEP_ALIVE_WATCHDOG = booleanPreferencesKey("keep_alive_watchdog_enabled")
        val USE_WAKE_LOCK = booleanPreferencesKey("use_wake_lock_during_sync")
        val UNIFIED_INBOX_DEFAULT = booleanPreferencesKey("unified_inbox_default")
    }
}
