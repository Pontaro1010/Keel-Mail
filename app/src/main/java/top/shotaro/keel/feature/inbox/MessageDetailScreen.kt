package top.shotaro.keel.feature.inbox

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MarkEmailRead
import androidx.compose.material.icons.filled.MarkEmailUnread
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.res.stringResource
import top.shotaro.keel.R
import top.shotaro.keel.data.preferences.AppearanceSettings
import top.shotaro.keel.data.preferences.MailAccountSettings
import top.shotaro.keel.data.preferences.MailBehaviorSettings
import top.shotaro.keel.data.preferences.SecuritySettings
import top.shotaro.keel.domain.mail.MailMessage
import top.shotaro.keel.domain.mail.ReplyFromAddressResolver
import top.shotaro.keel.feature.settings.MailSyncViewModel
import top.shotaro.keel.feature.settings.ReplyViewModel
import top.shotaro.keel.feature.settings.recipientRefreshActionId

@Composable
internal fun MessageDetailScreen(
    message: MailMessage,
    account: MailAccountSettings?,
    replyViewModel: ReplyViewModel,
    syncViewModel: MailSyncViewModel,
    appearanceSettings: AppearanceSettings,
    mailBehaviorSettings: MailBehaviorSettings,
    securitySettings: SecuritySettings,
    contentPadding: PaddingValues,
    onBack: () -> Unit,
) {
    val replyState by replyViewModel.uiState.collectAsState()
    val syncState by syncViewModel.uiState.collectAsState()
    val noSubjectLabel = stringResource(R.string.inbox_no_subject)
    val quotedMessageHeader = stringResource(R.string.reply_original_header)
    val fromDecision = account?.let {
        ReplyFromAddressResolver().resolve(
            primaryAddress = it.emailAddress,
            message = message,
            useRecipientAddress = mailBehaviorSettings.useRecipientForReplyFrom,
        )
    }
    val isRefreshingRecipient = recipientRefreshActionId(message.localId) in syncState.updatingMessageIds
    val displayedTo = message.toAddress?.takeIf(String::isNotBlank)
        ?: message.toHeader?.takeIf(String::isNotBlank)
        ?: message.recipientAddress?.takeIf {
            message.recipientHeaderName.equals("to", ignoreCase = true) && it.isNotBlank()
        }
        ?: if (isRefreshingRecipient) stringResource(R.string.message_refreshing_recipient) else stringResource(R.string.message_unknown)
    val htmlBody = message.htmlBody
    val hasTrackingImages = remember(htmlBody) { htmlBody?.let(::hasTrackingMailImages) == true }
    val hasRemoteImages = remember(htmlBody) { htmlBody?.let(::hasRemoteMailImages) == true }
    var fromAddress by rememberSaveable(message.localId, account?.id) {
        mutableStateOf(fromDecision?.suggestedAddress.orEmpty())
    }
    var replyBody by rememberSaveable(message.localId) { mutableStateOf("") }
    var isReplying by rememberSaveable(message.localId) { mutableStateOf(false) }
    var confirmDelete by rememberSaveable(message.localId) { mutableStateOf(false) }
    var allowTrackingImages by rememberSaveable(message.localId) { mutableStateOf(false) }
    var allowRemoteImagesAfterPrompt by rememberSaveable(message.localId) { mutableStateOf(false) }
    var confirmTrackingImages by rememberSaveable(message.localId) { mutableStateOf(false) }
    var confirmRemoteImages by rememberSaveable(message.localId) { mutableStateOf(false) }
    var confirmReplySend by rememberSaveable(message.localId) { mutableStateOf(false) }
    BackHandler(enabled = isReplying) { isReplying = false }

    LaunchedEffect(message.localId) {
        replyViewModel.reset()
        syncViewModel.clearMessageActionFeedback()
        if (message.isUnread && mailBehaviorSettings.markReadOnOpen) {
            syncViewModel.setUnread(message, isUnread = false)
        }
    }
    LaunchedEffect(replyState.isSent) {
        if (replyState.isSent) {
            isReplying = false
            replyBody = ""
            replyViewModel.reset()
        }
    }
    LaunchedEffect(message.localId, message.toHeader, message.toAddress) {
        syncViewModel.refreshRecipientHeaders(message)
    }
    LaunchedEffect(fromDecision?.suggestedAddress) {
        if (fromDecision != null) fromAddress = fromDecision.suggestedAddress
    }

    Column(modifier = Modifier.fillMaxSize().padding(contentPadding)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.message_back))
            }
            Text(
                text = stringResource(R.string.message_title),
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.titleLarge,
            )
            IconButton(
                enabled = message.localId !in syncState.updatingMessageIds,
                onClick = { syncViewModel.setUnread(message, !message.isUnread) },
            ) {
                Icon(
                    imageVector = if (message.isUnread) Icons.Filled.MarkEmailRead else Icons.Filled.MarkEmailUnread,
                    contentDescription = stringResource(if (message.isUnread) R.string.message_mark_read else R.string.message_mark_unread),
                )
            }
            IconButton(
                enabled = message.localId !in syncState.updatingMessageIds,
                onClick = { confirmDelete = true },
            ) {
                Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.message_delete))
            }
        }
        HorizontalDivider()

        if (isReplying) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .imePadding()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(stringResource(R.string.message_reply_title), style = MaterialTheme.typography.headlineSmall)
                if (account == null) {
                    Text(stringResource(R.string.message_account_missing))
                } else {
                    Text(
                        stringResource(
                            R.string.message_to,
                            if (mailBehaviorSettings.preferReplyToHeader) message.replyToAddress?.takeIf(String::isNotBlank) ?: message.senderAddress else message.senderAddress,
                        ),
                    )
                    OutlinedTextField(
                        value = fromAddress,
                        onValueChange = { fromAddress = it },
                        label = { Text(stringResource(R.string.compose_from)) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    )
                    OutlinedTextField(
                        value = replyBody,
                        onValueChange = { replyBody = it },
                        label = { Text(stringResource(R.string.compose_body)) },
                        modifier = Modifier.fillMaxWidth(),
                        textStyle = TextStyle(
                            color = composeTextColor(appearanceSettings.composeTextColor),
                            fontSize = appearanceSettings.composeTextSizeSp.sp,
                            lineHeight = appearanceSettings.composeLineHeightSp.sp,
                        ),
                        minLines = 5,
                    )
                    replyState.errorMessage?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                    if (replyState.isSent) {
                        Text(stringResource(R.string.message_reply_sent), color = MaterialTheme.colorScheme.primary)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            enabled = !replyState.isSending && fromAddress.isNotBlank() && replyBody.isNotBlank(),
                            onClick = {
                                if (mailBehaviorSettings.confirmBeforeSending) {
                                    confirmReplySend = true
                                } else {
                                    replyViewModel.sendReply(
                                        message,
                                        fromAddress.trim(),
                                        replyBody,
                                        mailBehaviorSettings.preferReplyToHeader,
                                    )
                                }
                            },
                        ) {
                            Text(stringResource(if (replyState.isSending) R.string.compose_sending else R.string.compose_send))
                        }
                        TextButton(onClick = { isReplying = false }) { Text(stringResource(R.string.compose_cancel)) }
                    }
                }
            }
        } else {
            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
                Text(
                    message.subject.ifBlank { noSubjectLabel },
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontSize = appearanceSettings.messageHeaderTextSizeSp.sp,
                    ),
                )
                AddressSummaryRow(
                    headline = message.senderName?.takeIf(String::isNotBlank) ?: message.senderAddress,
                    supporting = message.senderName?.takeIf(String::isNotBlank)?.let { message.senderAddress },
                    avatarAddress = message.senderAddress,
                    appearanceSettings = appearanceSettings,
                    modifier = Modifier.padding(top = 12.dp),
                )
                Text(
                    text = stringResource(R.string.message_to, displayedTo),
                    modifier = Modifier.padding(
                        start = appearanceSettings.senderAvatarSizeDp.dp + 12.dp,
                        top = 2.dp,
                    ),
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontSize = (appearanceSettings.messageHeaderTextSizeSp - 2).coerceAtLeast(10).sp,
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                )
                syncState.messageActionError?.let {
                    Text(it, modifier = Modifier.padding(top = 8.dp), color = MaterialTheme.colorScheme.error)
                }
                syncState.messageActionStatus?.let {
                    Text(it, modifier = Modifier.padding(top = 8.dp), color = MaterialTheme.colorScheme.primary)
                }
            }

            if (htmlBody.isNullOrBlank()) {
                Text(
                    text = message.bodyText.ifBlank { message.snippet },
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(
                            horizontal = appearanceSettings.messageBodyPaddingDp.dp,
                            vertical = 12.dp,
                        ),
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontSize = appearanceSettings.messageBodyTextSizeSp.sp,
                    ),
                )
            } else {
                if (hasRemoteImages && !mailBehaviorSettings.autoLoadRemoteImages && !allowRemoteImagesAfterPrompt) {
                    TextButton(
                        modifier = Modifier.align(Alignment.End),
                        onClick = { confirmRemoteImages = true },
                    ) {
                        Text(stringResource(R.string.message_show_external_images))
                    }
                }
                if (hasTrackingImages && !allowTrackingImages) {
                    TextButton(
                        modifier = Modifier.align(Alignment.End),
                        onClick = { confirmTrackingImages = true },
                    ) {
                        Text(stringResource(R.string.message_show_tracker_images))
                    }
                }
                Card(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = appearanceSettings.messageBodyPaddingDp.dp, vertical = 4.dp),
                ) {
                    HtmlMailBody(
                        html = htmlBody,
                        allowTrackingImages = allowTrackingImages,
                        textSizeSp = appearanceSettings.messageBodyTextSizeSp,
                        allowRemoteImages = mailBehaviorSettings.autoLoadRemoteImages || allowRemoteImagesAfterPrompt,
                securitySettings = securitySettings,
                        modifier = Modifier.fillMaxSize().padding(8.dp),
                    )
                }
            }

            Button(
                enabled = account != null &&
                    message.localId !in syncState.updatingMessageIds && !isRefreshingRecipient,
                onClick = {
                    replyViewModel.reset()
                    replyBody = replyDraft(message, mailBehaviorSettings, quotedMessageHeader)
                    isReplying = true
                },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            ) {
                Icon(Icons.AutoMirrored.Filled.Reply, contentDescription = null)
                Text(
                    if (isRefreshingRecipient) {
                        stringResource(R.string.message_refreshing_recipient)
                    } else {
                        stringResource(R.string.message_reply_action)
                    },
                )
            }
        }
    }

    if (confirmReplySend) {
        AlertDialog(
            onDismissRequest = { confirmReplySend = false },
            title = { Text(stringResource(R.string.message_reply_confirm_title)) },
            text = { Text(stringResource(R.string.message_reply_confirm_body)) },
            confirmButton = {
                TextButton(
                    enabled = !replyState.isSending,
                    onClick = {
                        confirmReplySend = false
                        replyViewModel.sendReply(
                            message,
                            fromAddress.trim(),
                            replyBody,
                            mailBehaviorSettings.preferReplyToHeader,
                        )
                    },
                ) { Text(stringResource(R.string.compose_send)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmReplySend = false }) { Text(stringResource(R.string.compose_cancel)) }
            },
        )
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.message_delete_confirm_title)) },
            text = { Text(stringResource(R.string.message_delete_confirm_body)) },
            confirmButton = {
                TextButton(
                    enabled = message.localId !in syncState.updatingMessageIds,
                    onClick = {
                        confirmDelete = false
                        syncViewModel.deleteMessage(message)
                    },
                ) { Text(stringResource(R.string.message_delete_action)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.compose_cancel)) }
            },
        )
    }
    if (confirmRemoteImages) {
        AlertDialog(
            onDismissRequest = { confirmRemoteImages = false },
            title = { Text(stringResource(R.string.message_external_images_title)) },
            text = { Text(stringResource(R.string.message_external_images_body)) },
            confirmButton = {
                TextButton(onClick = {
                    allowRemoteImagesAfterPrompt = true
                    confirmRemoteImages = false
                }) { Text(stringResource(R.string.message_load_images)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmRemoteImages = false }) { Text(stringResource(R.string.compose_cancel)) }
            },
        )
    }
    if (confirmTrackingImages) {
        AlertDialog(
            onDismissRequest = { confirmTrackingImages = false },
            title = { Text(stringResource(R.string.message_tracker_images_title)) },
            text = { Text(stringResource(R.string.message_tracker_images_body)) },
            confirmButton = {
                TextButton(onClick = {
                    allowTrackingImages = true
                    confirmTrackingImages = false
                }) {
                    Text(stringResource(R.string.message_load_images))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmTrackingImages = false }) {
                    Text(stringResource(R.string.compose_cancel))
                }
            },
        )
    }
}

internal fun replyDraft(
    message: MailMessage,
    settings: MailBehaviorSettings,
    originalMessageHeader: String = "--- Original message ---",
): String = buildString {
    if (settings.includeSignatureInReplies && settings.signature.isNotBlank()) {
        append(settings.signature.trimEnd())
    }
    if (settings.quoteOriginalInReplies) {
        val original = message.bodyText.ifBlank { message.snippet }
        if (original.isNotBlank()) {
            append("\n\n").append(originalMessageHeader).append('\n')
            original.lineSequence().forEach { line -> append("> ").append(line).append('\n') }
        }
    }
}

@Composable
private fun AddressSummaryRow(
    headline: String,
    supporting: String?,
    avatarAddress: String,
    appearanceSettings: AppearanceSettings,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SenderAvatar(
            name = null,
            address = avatarAddress,
            size = appearanceSettings.senderAvatarSizeDp.dp,
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(stringResource(R.string.compose_from), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                headline,
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = appearanceSettings.messageHeaderTextSizeSp.sp),
            )
            supporting?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
