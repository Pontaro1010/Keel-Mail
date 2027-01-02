package top.shotaro.keel.feature.inbox

import android.Manifest
import android.net.Uri
import android.provider.ContactsContract
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FormatBold
import androidx.compose.material.icons.filled.FormatColorText
import androidx.compose.material.icons.filled.FormatItalic
import androidx.compose.material.icons.filled.FormatSize
import androidx.compose.material.icons.filled.FormatUnderlined
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ListItem
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.shotaro.keel.R
import top.shotaro.keel.data.mail.MailAttachment
import top.shotaro.keel.data.dav.DavSyncRepository
import top.shotaro.keel.data.preferences.DavAccountSettings
import top.shotaro.keel.data.preferences.AppearanceSettings
import top.shotaro.keel.data.preferences.MailAccountSettings
import top.shotaro.keel.data.preferences.MailBehaviorSettings
import top.shotaro.keel.feature.settings.ReplyViewModel
import java.io.ByteArrayOutputStream
import java.io.IOException
import android.content.pm.PackageManager
private data class EmailContact(val key: String, val name: String, val email: String)

@Composable
internal fun ComposeEmailScreen(
    accounts: List<MailAccountSettings>,
    davAccounts: List<DavAccountSettings>,
    davSyncRepository: DavSyncRepository,
    viewModel: ReplyViewModel,
    appearanceSettings: AppearanceSettings,
    mailBehaviorSettings: MailBehaviorSettings,
    contentPadding: PaddingValues,
    onBack: () -> Unit,
    onSent: () -> Unit,
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val state by viewModel.uiState.collectAsState()
    val attachmentAccessError = androidx.compose.ui.res.stringResource(R.string.compose_attachment_permission_error)
    val attachmentReadError = androidx.compose.ui.res.stringResource(R.string.compose_attachment_read_error)
    val scope = rememberCoroutineScope()
    val selectedUris = remember { mutableStateListOf<Uri>() }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) {
            selectedUris.clear()
            selectedUris.addAll(uris)
        }
    }
    var selectedAccountId by rememberSaveable { mutableStateOf("") }
    var lastAccountId by rememberSaveable { mutableStateOf("") }
    var accountMenuExpanded by remember { mutableStateOf(false) }
    var showContactPicker by remember { mutableStateOf(false) }
    var contactsSyncing by remember { mutableStateOf(false) }
    var contactsSyncError by remember { mutableStateOf<String?>(null) }
    val contacts by remember(davSyncRepository) { davSyncRepository.observeContacts() }.collectAsState(initial = emptyList())
    var hasContactsPermission by remember(context) {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED)
    }
    var deviceContacts by remember { mutableStateOf<List<EmailContact>>(emptyList()) }
    val contactsPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasContactsPermission = granted
    }
    LaunchedEffect(hasContactsPermission, context) {
        if (hasContactsPermission) {
            deviceContacts = withContext(Dispatchers.IO) { loadDeviceEmailContacts(context) }
        }
    }
    LaunchedEffect(davAccounts, davSyncRepository) {
        val contactAccounts = davAccounts.filter { it.enabled && it.serviceType != top.shotaro.keel.data.preferences.DavServiceType.CALDAV }
        if (contactAccounts.isNotEmpty()) {
            contactsSyncing = true
            contactsSyncError = null
            try {
                contactAccounts.forEach { account ->
                    try {
                        davSyncRepository.synchronize(account)
                    } catch (cancellation: CancellationException) {
                        throw cancellation
                    } catch (exception: Exception) {
                        if (contactsSyncError == null) contactsSyncError = exception.message
                    }
                }
            } finally {
                contactsSyncing = false
            }
        }
    }
    var showOptionalRecipients by rememberSaveable { mutableStateOf(false) }
    var fromAddress by rememberSaveable { mutableStateOf("") }
    var to by rememberSaveable { mutableStateOf("") }
    var cc by rememberSaveable { mutableStateOf("") }
    var bcc by rememberSaveable { mutableStateOf("") }
    var subject by rememberSaveable { mutableStateOf("") }
    var body by rememberSaveable(stateSaver = TextFieldValue.Saver) {
        mutableStateOf(TextFieldValue(""))
    }
    var boldForTyping by rememberSaveable { mutableStateOf(false) }
    var italicForTyping by rememberSaveable { mutableStateOf(false) }
    var underlineForTyping by rememberSaveable { mutableStateOf(false) }
    var typingTextColorArgb by rememberSaveable { mutableStateOf<Int?>(null) }
    var bodyHasFocus by rememberSaveable { mutableStateOf(false) }
    var composeFieldsExpanded by rememberSaveable { mutableStateOf(false) }
    var typingFontSize by rememberSaveable {
        mutableStateOf(appearanceSettings.composeTextSizeSp)
    }
    var fontSizeMenuExpanded by remember { mutableStateOf(false) }
    var textColorMenuExpanded by remember { mutableStateOf(false) }
    var attachmentError by remember { mutableStateOf<String?>(null) }
    var isPreparingSend by remember { mutableStateOf(false) }
    var confirmSend by rememberSaveable { mutableStateOf(false) }
    var defaultsApplied by rememberSaveable { mutableStateOf(false) }

    val selectedAccount = accounts.firstOrNull { it.id == selectedAccountId }
        ?: accounts.firstOrNull()
    LaunchedEffect(accounts) {
        if (accounts.none { it.id == selectedAccountId }) {
            selectedAccountId = accounts.firstOrNull()?.id.orEmpty()
        }
    }
    LaunchedEffect(selectedAccount?.id) {
        val currentId = selectedAccount?.id.orEmpty()
        if (currentId != lastAccountId) {
            fromAddress = selectedAccount?.emailAddress.orEmpty()
            lastAccountId = currentId
        }
    }
    LaunchedEffect(mailBehaviorSettings, defaultsApplied) {
        if (!defaultsApplied) {
            cc = mailBehaviorSettings.defaultCc
            bcc = mailBehaviorSettings.defaultBcc
            body = TextFieldValue(mailBehaviorSettings.signature)
            showOptionalRecipients = cc.isNotBlank() || bcc.isNotBlank()
            defaultsApplied = true
        }
    }
    LaunchedEffect(Unit) { viewModel.reset() }
    LaunchedEffect(state.isSent) {
        if (state.isSent) onSent()
    }
    LaunchedEffect(state.isSending, state.isSent, state.errorMessage) {
        if (state.isSending || state.isSent || state.errorMessage != null) isPreparingSend = false
    }

    fun prepareAndSend() {
        attachmentError = null
        val account = selectedAccount ?: return
        isPreparingSend = true
        val urisSnapshot = selectedUris.toList()
        scope.launch {
            try {
                val attachments = withContext(Dispatchers.IO) {
                    readAttachments(context, urisSnapshot)
                }
                viewModel.sendMessage(
                    accountId = account.id,
                    fromAddress = fromAddress.trim(),
                    toAddresses = parseAddressList(to),
                    ccAddresses = parseAddressList(cc),
                    bccAddresses = parseAddressList(bcc),
                    subject = subject,
                    body = body.text,
                    attachments = attachments,
                    htmlBody = body.annotatedString.toHtmlBody(),
                )
            } catch (exception: IOException) {
                attachmentError = exception.message ?: attachmentReadError
                isPreparingSend = false
            } catch (_: SecurityException) {
                attachmentError = attachmentAccessError
                isPreparingSend = false
            }
        }
    }

    val composeColor = composeTextColor(appearanceSettings.composeTextColor)
    val activeTypingColor = typingTextColorArgb?.let(::Color)
    val textColorOptions = listOf<Pair<Int?, Int>>(
        null to R.string.compose_color_default,
        android.graphics.Color.BLACK to R.string.compose_color_black,
        android.graphics.Color.RED to R.string.compose_color_red,
        android.graphics.Color.BLUE to R.string.compose_color_blue,
        android.graphics.Color.GREEN to R.string.compose_color_green,
        android.graphics.Color.MAGENTA to R.string.compose_color_purple,
    )
    val imeVisible = WindowInsets.ime.getBottom(androidx.compose.ui.platform.LocalDensity.current) > 0
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(contentPadding)
            .imePadding()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)) {
                Text(androidx.compose.ui.res.stringResource(R.string.compose_cancel))
            }
            Text(androidx.compose.ui.res.stringResource(R.string.compose_title), style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            Button(
                enabled = !state.isSending && !isPreparingSend && selectedAccount != null && to.isNotBlank(),
                onClick = {
                    if (mailBehaviorSettings.confirmBeforeSending) confirmSend = true else prepareAndSend()
                },
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            ) {
                Text(
                    androidx.compose.ui.res.stringResource(
                        when {
                            state.isSending -> R.string.compose_sending
                            isPreparingSend -> R.string.compose_preparing
                            else -> R.string.compose_send
                        },
                    ),
                )
            }
        }
        if (accounts.isEmpty()) {
            Text(androidx.compose.ui.res.stringResource(R.string.compose_no_account))
        } else {
            if (bodyHasFocus && imeVisible && !composeFieldsExpanded) {
                OutlinedButton(
                    onClick = { composeFieldsExpanded = true },
                    modifier = Modifier.fillMaxWidth().focusProperties { canFocus = false },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                ) {
                    Text(
                        androidx.compose.ui.res.stringResource(
                            R.string.compose_fields_compact_summary,
                            selectedAccount?.emailAddress.orEmpty(),
                            fromAddress,
                            to,
                            subject,
                        ),
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    )
                }
            } else {
                Box {
                    OutlinedButton(
                        onClick = { accountMenuExpanded = true },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    ) {
                        Text(androidx.compose.ui.res.stringResource(R.string.compose_account, selectedAccount?.emailAddress.orEmpty()))
                    }
                    DropdownMenu(expanded = accountMenuExpanded, onDismissRequest = { accountMenuExpanded = false }) {
                        accounts.forEach { account ->
                            DropdownMenuItem(
                                text = { Text(account.emailAddress) },
                                onClick = {
                                    selectedAccountId = account.id
                                    accountMenuExpanded = false
                                },
                            )
                        }
                    }
                }
                CompactEmailField(androidx.compose.ui.res.stringResource(R.string.compose_from), fromAddress, { fromAddress = it }, KeyboardType.Email)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) {
                        CompactEmailField(androidx.compose.ui.res.stringResource(R.string.compose_to), to, { to = it }, KeyboardType.Email)
                    }
                    TextButton(onClick = {
                        showContactPicker = true
                        if (!hasContactsPermission && contacts.none { it.email.isNotBlank() }) {
                            contactsPermissionLauncher.launch(Manifest.permission.READ_CONTACTS)
                        }
                    }) {
                        Text(androidx.compose.ui.res.stringResource(R.string.compose_choose_contact))
                    }
                }
                if (showOptionalRecipients) {
                    CompactEmailField(androidx.compose.ui.res.stringResource(R.string.compose_cc), cc, { cc = it }, KeyboardType.Email)
                    CompactEmailField(androidx.compose.ui.res.stringResource(R.string.compose_bcc), bcc, { bcc = it }, KeyboardType.Email)
                } else {
                    TextButton(
                        onClick = { showOptionalRecipients = true },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                    ) { Text(androidx.compose.ui.res.stringResource(R.string.compose_add_cc_bcc)) }
                }
                CompactEmailField(androidx.compose.ui.res.stringResource(R.string.compose_subject), subject, { subject = it }, KeyboardType.Text)
            }
            Column(modifier = Modifier.fillMaxWidth().weight(1f)) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(
                        modifier = Modifier.focusProperties { canFocus = false },
                        onClick = {
                            if (body.selection.collapsed) {
                                boldForTyping = !boldForTyping
                            } else {
                                val selected = body.isSelectionBold()
                                boldForTyping = !selected
                                body = body.applyStyleToSelection(
                                    SpanStyle(fontWeight = if (selected) FontWeight.Normal else FontWeight.Bold),
                                )
                            }
                        },
                    ) {
                        Icon(
                            Icons.Filled.FormatBold,
                            contentDescription = androidx.compose.ui.res.stringResource(R.string.compose_bold),
                            tint = if (
                                if (body.selection.collapsed) boldForTyping else body.isSelectionBold()
                            ) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(
                        modifier = Modifier.focusProperties { canFocus = false },
                        onClick = {
                            if (body.selection.collapsed) {
                                italicForTyping = !italicForTyping
                            } else {
                                val selected = body.isSelectionItalic()
                                italicForTyping = !selected
                                body = body.applyStyleToSelection(
                                    SpanStyle(fontStyle = if (selected) FontStyle.Normal else FontStyle.Italic),
                                )
                            }
                        },
                    ) {
                        Icon(
                            Icons.Filled.FormatItalic,
                            contentDescription = androidx.compose.ui.res.stringResource(R.string.compose_italic),
                            tint = if (
                                if (body.selection.collapsed) italicForTyping else body.isSelectionItalic()
                            ) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(
                        modifier = Modifier.focusProperties { canFocus = false },
                        onClick = {
                            if (body.selection.collapsed) {
                                underlineForTyping = !underlineForTyping
                            } else {
                                val selected = body.isSelectionUnderlined()
                                underlineForTyping = !selected
                                body = body.applyStyleToSelection(
                                    SpanStyle(textDecoration = if (selected) TextDecoration.None else TextDecoration.Underline),
                                )
                            }
                        },
                    ) {
                        Icon(
                            Icons.Filled.FormatUnderlined,
                            contentDescription = androidx.compose.ui.res.stringResource(R.string.compose_underline),
                            tint = if (
                                if (body.selection.collapsed) underlineForTyping else body.isSelectionUnderlined()
                            ) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Box {
                        OutlinedButton(
                            modifier = Modifier.focusProperties { canFocus = false },
                            onClick = { fontSizeMenuExpanded = true },
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                        ) {
                            Icon(
                                Icons.Filled.FormatSize,
                                contentDescription = androidx.compose.ui.res.stringResource(R.string.compose_font_size),
                            )
                            Text("$typingFontSize")
                        }
                        DropdownMenu(
                            expanded = fontSizeMenuExpanded,
                            onDismissRequest = { fontSizeMenuExpanded = false },
                        ) {
                            listOf(12, 14, 16, 18, 20, 24, 28, 32).forEach { fontSize ->
                                DropdownMenuItem(
                                    text = { Text("$fontSize sp") },
                                    onClick = {
                                        typingFontSize = fontSize
                                        if (!body.selection.collapsed) {
                                            body = body.applyStyleToSelection(SpanStyle(fontSize = fontSize.sp))
                                        }
                                        fontSizeMenuExpanded = false
                                    },
                                )
                            }
                        }
                    }
                    Box {
                        OutlinedButton(
                            modifier = Modifier.focusProperties { canFocus = false },
                            onClick = { textColorMenuExpanded = true },
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                        ) {
                            Icon(
                                Icons.Filled.FormatColorText,
                                contentDescription = androidx.compose.ui.res.stringResource(R.string.compose_text_color),
                                tint = activeTypingColor ?: composeColor,
                            )
                        }
                        DropdownMenu(
                            expanded = textColorMenuExpanded,
                            onDismissRequest = { textColorMenuExpanded = false },
                        ) {
                            textColorOptions.forEach { (argb, labelRes) ->
                                DropdownMenuItem(
                                    text = { Text(androidx.compose.ui.res.stringResource(labelRes)) },
                                    onClick = {
                                        typingTextColorArgb = argb
                                        if (!body.selection.collapsed) {
                                            body = body.applyStyleToSelection(
                                                SpanStyle(color = argb?.let(::Color) ?: composeColor),
                                            )
                                        }
                                        textColorMenuExpanded = false
                                    },
                                )
                            }
                        }
                    }
                }
                OutlinedTextField(
                    value = body,
                    onValueChange = { updated ->
                        body = updated.withTypingStyle(
                            previousText = body.text,
                            isBold = boldForTyping,
                            fontSizeSp = typingFontSize,
                            defaultFontSizeSp = appearanceSettings.composeTextSizeSp,
                            isItalic = italicForTyping,
                            isUnderlined = underlineForTyping,
                            textColor = activeTypingColor,
                        )
                    },
                    label = { Text(androidx.compose.ui.res.stringResource(R.string.compose_body)) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .onFocusChanged { focusState ->
                            bodyHasFocus = focusState.isFocused
                            if (focusState.isFocused) composeFieldsExpanded = false
                        },
                    textStyle = TextStyle(
                        color = composeColor,
                        fontSize = appearanceSettings.composeTextSizeSp.sp,
                        lineHeight = appearanceSettings.composeLineHeightSp.sp,
                    ),
                    colors = if (mailBehaviorSettings.showComposeAccountColor) {
                        val accountColor = selectedAccount?.iconColorArgb?.let(::Color)
                            ?: MaterialTheme.colorScheme.primary
                        OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = accountColor,
                            unfocusedBorderColor = accountColor,
                            disabledBorderColor = accountColor,
                        )
                    } else {
                        OutlinedTextFieldDefaults.colors()
                    },
                    minLines = 5,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedButton(
                    onClick = { launcher.launch(arrayOf("*/*")) },
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                ) { Text(androidx.compose.ui.res.stringResource(R.string.compose_attachment)) }
                Text(androidx.compose.ui.res.stringResource(R.string.compose_attachment_count, selectedUris.size), style = MaterialTheme.typography.bodySmall)
            }
            attachmentError?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            state.errorMessage?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
        }
    }

    if (showContactPicker) {
        val emailContacts = remember(contacts, deviceContacts) {
            (contacts.filter { it.email.isNotBlank() }.map {
                EmailContact("dav:${it.accountId}:${it.contactUrl}", it.displayName, it.email)
            } + deviceContacts).distinctBy { it.email.trim().lowercase() }
        }
        AlertDialog(
            onDismissRequest = { showContactPicker = false },
            title = { Text(androidx.compose.ui.res.stringResource(R.string.compose_choose_contact)) },
            text = {
                Column {
                    if (contactsSyncing) {
                        Text(androidx.compose.ui.res.stringResource(R.string.compose_contacts_syncing))
                    }
                    if (emailContacts.isEmpty()) {
                        Text(contactsSyncError ?: androidx.compose.ui.res.stringResource(R.string.compose_contacts_empty))
                    } else {
                        LazyColumn(modifier = Modifier.height(320.dp)) {
                            items(emailContacts, key = EmailContact::key) { contact ->
                                ListItem(
                                    headlineContent = { Text(contact.name.ifBlank { contact.email }) },
                                    supportingContent = { Text(contact.email) },
                                    modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable {
                                        to = listOf(to.trim().trimEnd(','), contact.email).filter(String::isNotBlank).joinToString(", ")
                                        showContactPicker = false
                                    },
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Row {
                    if (!hasContactsPermission) {
                        TextButton(onClick = { contactsPermissionLauncher.launch(Manifest.permission.READ_CONTACTS) }) {
                            Text(androidx.compose.ui.res.stringResource(R.string.compose_contacts_permission))
                        }
                    }
                    TextButton(onClick = { showContactPicker = false }) {
                        Text(androidx.compose.ui.res.stringResource(R.string.compose_cancel))
                    }
                }
            },
        )
    }
    if (confirmSend) {
        AlertDialog(
            onDismissRequest = { confirmSend = false },
            title = { Text(androidx.compose.ui.res.stringResource(R.string.compose_confirmation_title)) },
            text = { Text(androidx.compose.ui.res.stringResource(R.string.compose_confirmation_body)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmSend = false
                    prepareAndSend()
                }) { Text(androidx.compose.ui.res.stringResource(R.string.compose_send)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmSend = false }) {
                    Text(androidx.compose.ui.res.stringResource(R.string.compose_cancel))
                }
            },
        )
    }
}

@Composable
private fun CompactEmailField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    keyboardType: KeyboardType,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(42.dp)
            .clip(RoundedCornerShape(10.dp))
            .border(BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant), RoundedCornerShape(10.dp))
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier.weight(1f),
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
            textStyle = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
            decorationBox = { innerTextField ->
                Box {
                    if (value.isEmpty()) {
                        Text(
                            androidx.compose.ui.res.stringResource(R.string.compose_input_hint),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.outline,
                        )
                    }
                    innerTextField()
                }
            },
        )
    }
}

private fun parseAddressList(value: String): List<String> =
    value.split(',', ';', '\n').map(String::trim).filter(String::isNotEmpty)

private fun loadDeviceEmailContacts(context: android.content.Context): List<EmailContact> = runCatching {
    val projection = arrayOf(
        ContactsContract.CommonDataKinds.Email.CONTACT_ID,
        ContactsContract.CommonDataKinds.Email.DISPLAY_NAME,
        ContactsContract.CommonDataKinds.Email.ADDRESS,
    )
    context.contentResolver.query(
        ContactsContract.CommonDataKinds.Email.CONTENT_URI,
        projection,
        null,
        null,
        "${ContactsContract.CommonDataKinds.Email.DISPLAY_NAME} COLLATE NOCASE ASC",
    )?.use { cursor ->
        val idColumn = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Email.CONTACT_ID)
        val nameColumn = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Email.DISPLAY_NAME)
        val emailColumn = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Email.ADDRESS)
        buildList {
            while (cursor.moveToNext()) {
                val email = cursor.getString(emailColumn)?.trim().orEmpty()
                if (email.isNotBlank()) {
                    add(
                        EmailContact(
                            key = "device:${cursor.getLong(idColumn)}:$email",
                            name = cursor.getString(nameColumn).orEmpty(),
                            email = email,
                        ),
                    )
                }
            }
        }.distinctBy { it.email.lowercase() }
    }.orEmpty()
}.getOrDefault(emptyList())

private fun displayName(context: android.content.Context, uri: Uri): String {
    val raw = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
        if (cursor.moveToFirst()) cursor.getString(0) else null
    } ?: uri.lastPathSegment?.substringAfterLast('/') ?: context.getString(R.string.compose_attachment)
    return raw.replace(Regex("[/\\\\\\r\\n]+"), "_").ifBlank { "attachment" }
}

private fun readAttachments(context: android.content.Context, uris: List<Uri>): List<MailAttachment> {
    val resolver = context.contentResolver
    var totalBytes = 0L
    return uris.map { uri ->
        val name = displayName(context, uri)
        val contentType = resolver.getType(uri) ?: "application/octet-stream"
        var fileBytes = 0L
        val bytes = resolver.openInputStream(uri)?.use { input ->
            val output = ByteArrayOutputStream()
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                fileBytes += count
                totalBytes += count
                if (fileBytes > MAX_ATTACHMENT_BYTES || totalBytes > MAX_TOTAL_ATTACHMENT_BYTES) {
                    throw IOException(context.getString(R.string.compose_attachment_size_error))
                }
                output.write(buffer, 0, count)
            }
            output.toByteArray()
        } ?: throw IOException(context.getString(R.string.compose_attachment_open_error, name))
        MailAttachment(name, contentType, bytes)
    }
}

private const val MAX_ATTACHMENT_BYTES = 10L * 1024 * 1024
private const val MAX_TOTAL_ATTACHMENT_BYTES = 20L * 1024 * 1024
