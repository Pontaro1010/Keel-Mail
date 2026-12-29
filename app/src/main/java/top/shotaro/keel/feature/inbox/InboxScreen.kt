package top.shotaro.keel.feature.inbox

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.unit.IntOffset
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AllInbox
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Drafts
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Inbox
import androidx.compose.material.icons.filled.MailOutline
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Report
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import top.shotaro.keel.R
import top.shotaro.keel.data.preferences.AppearanceSettings
import top.shotaro.keel.data.preferences.ListDensity
import top.shotaro.keel.data.preferences.MailBehaviorSettings
import top.shotaro.keel.data.preferences.MailAccountSettings
import top.shotaro.keel.data.preferences.SwipeAction
import top.shotaro.keel.data.preferences.swipeGesturesEnabled
import top.shotaro.keel.data.preferences.swipeOffsetAfterDrag
import top.shotaro.keel.domain.mail.MailFolderRole
import top.shotaro.keel.domain.mail.MailMessage
import top.shotaro.keel.feature.settings.MailboxChoice
import top.shotaro.keel.feature.settings.BatteryOptimizationNotice
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val receivedAtFormatter = DateTimeFormatter.ofPattern("M/d HH:mm")
    .withZone(ZoneId.systemDefault())

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun InboxScreen(
    viewModel: InboxViewModel,
    folders: List<MailboxChoice>,
    isRefreshing: Boolean,
    syncStatus: String?,
    syncError: String?,
    onRefresh: () -> Unit,
    onFolderSelected: (MailboxChoice) -> Unit,
    contentPadding: PaddingValues,
    appearanceSettings: AppearanceSettings,
    accounts: List<MailAccountSettings>,
    mailBehaviorSettings: MailBehaviorSettings,
    onMessageAction: (MailMessage, SwipeAction) -> Unit,
    messageActionError: String?,
    onMessageClick: (MailMessage) -> Unit,
) {
    val state by viewModel.uiState.collectAsState()
    val noSubjectLabel = stringResource(R.string.inbox_no_subject)
    val visibleFolders = accountMailboxChoices(folders, state.selectedAccountId)
    val selectedFolder = visibleFolders.firstOrNull { it.key == state.selectedFolderKey }
        ?: visibleFolders.firstOrNull()
    val drawerState = androidx.compose.material3.rememberDrawerState(DrawerValue.Closed)
    val coroutineScope = rememberCoroutineScope()
    val drawerOpenDistancePx = with(androidx.compose.ui.platform.LocalDensity.current) { 72.dp.toPx() }
    BackHandler(enabled = drawerState.isOpen) {
        coroutineScope.launch { drawerState.close() }
    }
    var isSearchExpanded by rememberSaveable { mutableStateOf(false) }
    var pendingDeleteMessage by remember { mutableStateOf<MailMessage?>(null) }
    val displayMessages = if (appearanceSettings.newestFirst) state.messages else state.messages.reversed()

    ModalNavigationDrawer(
        modifier = Modifier.fillMaxSize().padding(contentPadding),
        drawerState = drawerState,
        gesturesEnabled = drawerState.isOpen,
        drawerContent = {
            ModalDrawerSheet {
                Row(modifier = Modifier.fillMaxHeight()) {
                    Column(
                        modifier = Modifier
                            .width(64.dp)
                            .fillMaxHeight()
                            .verticalScroll(rememberScrollState())
                            .padding(vertical = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        IconButton(
                            onClick = { coroutineScope.launch { drawerState.close() } },
                            modifier = Modifier.size(44.dp),
                        ) {
                            Icon(
                                Icons.Filled.Close,
                                contentDescription = stringResource(R.string.inbox_close_drawer),
                            )
                        }
                        AccountSwitcherIcon(
                            account = null,
                            label = stringResource(R.string.inbox_all_accounts),
                            isSelected = state.selectedAccountId == null && selectedFolder?.role == MailFolderRole.INBOX,
                            onClick = {
                                val targetFolder = accountMailboxChoices(folders, null)
                                    .firstOrNull { it.key == state.selectedFolderKey }
                                    ?: accountMailboxChoices(folders, null).firstOrNull { it.role == MailFolderRole.INBOX }
                                if (targetFolder != null) {
                                    viewModel.selectAccount(
                                        null,
                                        targetFolder.key,
                                        accountMailboxFolders(targetFolder, null),
                                    )
                                }
                                coroutineScope.launch { drawerState.close() }
                            },
                        )
                        accounts.forEach { account ->
                            AccountSwitcherIcon(
                                account = account,
                                label = account.emailAddress,
                                isSelected = state.selectedAccountId == account.id,
                                onClick = {
                                    val choices = accountMailboxChoices(folders, account.id)
                                    val targetFolder = choices.firstOrNull { it.key == state.selectedFolderKey }
                                        ?: choices.firstOrNull { it.role == MailFolderRole.INBOX }
                                    if (targetFolder != null) {
                                        viewModel.selectAccount(
                                            account.id,
                                            targetFolder.key,
                                            accountMailboxFolders(targetFolder, account.id),
                                        )
                                    }
                                    coroutineScope.launch { drawerState.close() }
                                },
                            )
                        }
                    }
                    VerticalDivider()
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .verticalScroll(rememberScrollState())
                            .padding(vertical = 8.dp),
                    ) {
                        Text(
                            stringResource(R.string.inbox_folder),
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                            style = MaterialTheme.typography.titleLarge,
                        )
                        visibleFolders.forEach { folder ->
                            NavigationDrawerItem(
                                label = { Text(folder.label) },
                                icon = { Icon(folderIcon(folder.role), contentDescription = null) },
                                selected = folder.key == state.selectedFolderKey,
                                onClick = {
                                    onFolderSelected(folder)
                                    coroutineScope.launch { drawerState.close() }
                                },
                                modifier = Modifier.padding(horizontal = 8.dp),
                            )
                        }
                    }
                }
            }
        },
    ) {
        Row(modifier = Modifier.fillMaxSize()) {
            Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clickable { coroutineScope.launch { drawerState.open() } }
                        .padding(vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(folderIcon(selectedFolder?.role ?: MailFolderRole.INBOX), contentDescription = stringResource(R.string.inbox_folder))
                    Text(selectedFolder?.label ?: stringResource(R.string.inbox_received), style = MaterialTheme.typography.titleLarge)
                }
                IconButton(
                    onClick = { isSearchExpanded = !isSearchExpanded },
                ) {
                    Icon(Icons.Filled.Search, contentDescription = stringResource(R.string.inbox_search))
                }
            }
            if (selectedFolder?.role == MailFolderRole.INBOX) BatteryOptimizationNotice()
            if (isSearchExpanded) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedTextField(
                        value = state.searchQuery,
                        onValueChange = viewModel::onSearchQueryChanged,
                        modifier = Modifier.weight(1f),
                        label = { Text(stringResource(R.string.inbox_search)) },
                        singleLine = true,
                    )
                    IconButton(
                        onClick = {
                            viewModel.onSearchQueryChanged("")
                            isSearchExpanded = false
                        },
                    ) {
                        Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.inbox_close_search))
                    }
                }
            }
            syncError?.let {
                Text(
                    it,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            syncStatus?.let {
                Text(
                    it,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            messageActionError?.let {
                Text(
                    it,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            PullToRefreshBox(
                isRefreshing = isRefreshing,
                onRefresh = onRefresh,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .pointerInput(drawerOpenDistancePx, mailBehaviorSettings.swipeRightAction) {
                        if (mailBehaviorSettings.swipeRightAction == SwipeAction.NONE) {
                            awaitEachGesture {
                                val down = awaitFirstDown(
                                    pass = PointerEventPass.Initial,
                                    requireUnconsumed = false,
                                )
                                var pointerDown = true
                                var drawerOpened = false
                                while (pointerDown) {
                                    val event = awaitPointerEvent(PointerEventPass.Initial)
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                    val movement = change.position - down.position
                                    if (
                                        !drawerOpened &&
                                        movement.x >= drawerOpenDistancePx &&
                                        kotlin.math.abs(movement.x) > kotlin.math.abs(movement.y) * 1.2f
                                    ) {
                                        drawerOpened = true
                                        change.consume()
                                        coroutineScope.launch { drawerState.open() }
                                    }
                                    if (drawerOpened) change.consume()
                                    if (!change.pressed) pointerDown = false
                                    if (
                                        !drawerOpened &&
                                        kotlin.math.abs(movement.y) > kotlin.math.abs(movement.x) * 1.2f
                                    ) {
                                        pointerDown = false
                                    }
                                }
                            }
                        }
                    },
            ) {
                when {
                    state.isLoading -> Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator()
                    }
                    state.messages.isEmpty() && state.searchQuery.isNotBlank() ->
                        NoSearchResults(modifier = Modifier.fillMaxSize())
                    state.messages.isEmpty() -> EmptyInbox(modifier = Modifier.fillMaxSize())
                    else -> LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            horizontal = appearanceSettings.listHorizontalPaddingDp.dp,
                            vertical = if (appearanceSettings.listDensity == ListDensity.COMPACT) 0.dp else 8.dp,
                        ),
                        verticalArrangement = Arrangement.spacedBy(appearanceSettings.listVerticalSpacingDp.dp),
                    ) {
                        items(displayMessages, key = MailMessage::localId) { message ->
                            SwipeableInboxMessageItem(
                                leftAction = mailBehaviorSettings.swipeLeftAction,
                                rightAction = mailBehaviorSettings.swipeRightAction,
                                onSwipe = { action ->
                                    if (action == SwipeAction.DELETE && mailBehaviorSettings.confirmBeforeDeleting) {
                                        pendingDeleteMessage = message
                                    } else {
                                        onMessageAction(message, action)
                                    }
                                },
                            ) {
                                if (appearanceSettings.listDensity == ListDensity.COMPACT) {
                                    CompactInboxMessageItem(
                                        message = message,
                                        appearanceSettings = appearanceSettings,
                                        noSubjectLabel = noSubjectLabel,
                                        onClick = { onMessageClick(message) },
                                    )
                                } else {
                                    ListItem(
                                        modifier = Modifier.clickable { onMessageClick(message) },
                                        leadingContent = if (appearanceSettings.showSenderAvatar) {
                                            {
                                                SenderAvatar(
                                                    message.senderName,
                                                    message.senderAddress,
                                                    size = appearanceSettings.senderAvatarSizeDp.dp,
                                                )
                                            }
                                        } else {
                                            null
                                        },
                                        headlineContent = {
                                            Text(
                                                message.senderName?.takeIf(String::isNotBlank) ?: message.senderAddress,
                                                style = MaterialTheme.typography.bodyLarge.copy(
                                                    fontSize = appearanceSettings.listTextSizeSp.sp,
                                                ),
                                                fontWeight = if (message.isUnread) FontWeight.SemiBold else FontWeight.Normal,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        },
                                        supportingContent = {
                                            Column {
                                                if (appearanceSettings.showSenderEmail &&
                                                    message.senderName?.isNotBlank() == true
                                                ) {
                                                    Text(
                                                        message.senderAddress,
                                                        style = MaterialTheme.typography.bodySmall.copy(
                                                            fontSize = appearanceSettings.snippetTextSizeSp.sp,
                                                        ),
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                }
                                                Text(
                                                    message.subject.ifBlank { noSubjectLabel },
                                                    style = MaterialTheme.typography.bodyMedium.copy(
                                                        fontSize = appearanceSettings.subjectTextSizeSp.sp,
                                                    ),
                                                    fontWeight = if (message.isUnread) FontWeight.SemiBold else FontWeight.Normal,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                if (appearanceSettings.showMessageSnippet) {
                                                    Text(
                                                        message.snippet,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        style = MaterialTheme.typography.bodySmall.copy(
                                                            fontSize = appearanceSettings.snippetTextSizeSp.sp,
                                                        ),
                                                    )
                                                }
                                            }
                                        },
                                        trailingContent = if (appearanceSettings.showReceivedDate) {
                                            {
                                                Text(
                                                    receivedAtFormatter.format(Instant.ofEpochMilli(message.receivedAtEpochMillis)),
                                                    style = MaterialTheme.typography.labelSmall.copy(
                                                        fontSize = appearanceSettings.timestampTextSizeSp.sp,
                                                    ),
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                            }
                                        } else {
                                            null
                                        },
                                    )
                                }
                                if (appearanceSettings.showListDividers) {
                                    HorizontalDivider(
                                        modifier = Modifier.padding(
                                            horizontal = if (appearanceSettings.listDensity == ListDensity.COMPACT) 4.dp else 16.dp,
                                        ),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        }
    }
    pendingDeleteMessage?.let { message ->
        AlertDialog(
            onDismissRequest = { pendingDeleteMessage = null },
            title = { Text(stringResource(R.string.message_delete_confirm_title)) },
            text = { Text(stringResource(R.string.message_delete_confirm_body)) },
            confirmButton = {
                androidx.compose.material3.TextButton(
                    onClick = {
                        pendingDeleteMessage = null
                        onMessageAction(message, SwipeAction.DELETE)
                    },
                ) { Text(stringResource(R.string.message_delete_action)) }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(onClick = { pendingDeleteMessage = null }) {
                    Text(stringResource(R.string.compose_cancel))
                }
            },
        )
    }
}

@Composable
private fun SwipeableInboxMessageItem(
    leftAction: SwipeAction,
    rightAction: SwipeAction,
    onSwipe: (SwipeAction) -> Unit,
    content: @Composable () -> Unit,
) {
    var horizontalOffset by remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    val scope = rememberCoroutineScope()
    val threshold = with(androidx.compose.ui.platform.LocalDensity.current) { 76.dp.toPx() }
    val dragLimit = with(androidx.compose.ui.platform.LocalDensity.current) { 164.dp.toPx() }
    val action = if (horizontalOffset < 0f) leftAction else rightAction
    val color = when {
        horizontalOffset == 0f -> MaterialTheme.colorScheme.surface
        action == SwipeAction.DELETE -> MaterialTheme.colorScheme.errorContainer
        action == SwipeAction.STAR -> MaterialTheme.colorScheme.tertiaryContainer
        action == SwipeAction.MARK_READ_UNREAD -> MaterialTheme.colorScheme.secondaryContainer
        else -> MaterialTheme.colorScheme.surface
    }
    val tint = when (action) {
        SwipeAction.DELETE -> MaterialTheme.colorScheme.onErrorContainer
        SwipeAction.STAR -> MaterialTheme.colorScheme.onTertiaryContainer
        SwipeAction.MARK_READ_UNREAD -> MaterialTheme.colorScheme.onSecondaryContainer
        SwipeAction.NONE -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val label = when (action) {
        SwipeAction.DELETE -> stringResource(R.string.swipe_action_delete)
        SwipeAction.STAR -> stringResource(R.string.swipe_action_star)
        SwipeAction.MARK_READ_UNREAD -> stringResource(R.string.swipe_action_read)
        SwipeAction.NONE -> stringResource(R.string.swipe_action_none)
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(CornerSize(16.dp)))
            .background(color)
            .then(
                if (swipeGesturesEnabled(leftAction, rightAction)) {
                    Modifier.pointerInput(leftAction, rightAction, threshold, dragLimit) {
                        detectHorizontalDragGestures(
                            onDragEnd = {
                                val selectedAction = when {
                                    horizontalOffset <= -threshold -> leftAction
                                    horizontalOffset >= threshold -> rightAction
                                    else -> SwipeAction.NONE
                                }
                                horizontalOffset = 0f
                                if (selectedAction != SwipeAction.NONE) scope.launch { onSwipe(selectedAction) }
                            },
                            onDragCancel = { horizontalOffset = 0f },
                            onHorizontalDrag = { change, dragAmount ->
                                change.consume()
                                horizontalOffset = swipeOffsetAfterDrag(
                                    horizontalOffset,
                                    dragAmount,
                                    leftAction,
                                    rightAction,
                                    dragLimit,
                                )
                            },
                        )
                    }
                } else Modifier,
            ),
    ) {
        if (horizontalOffset != 0f && action != SwipeAction.NONE) {
            Row(
                modifier = Modifier
                    .align(if (horizontalOffset < 0f) Alignment.CenterEnd else Alignment.CenterStart)
                    .padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (horizontalOffset >= 0f) SwipeActionIcon(action, tint)
                Text(label, color = tint, style = MaterialTheme.typography.labelLarge)
                if (horizontalOffset < 0f) SwipeActionIcon(action, tint)
            }
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .offset { IntOffset(horizontalOffset.toInt(), 0) }
                .background(MaterialTheme.colorScheme.surface),
        ) {
            content()
        }
    }
}

@Composable
private fun SwipeActionIcon(action: SwipeAction, tint: Color) {
    val icon = when (action) {
        SwipeAction.DELETE -> Icons.Filled.Delete
        SwipeAction.STAR -> Icons.Filled.Star
        SwipeAction.MARK_READ_UNREAD -> Icons.Filled.Drafts
        SwipeAction.NONE -> Icons.Filled.MailOutline
    }
    Icon(icon, contentDescription = null, tint = tint)
}

@Composable
private fun CompactInboxMessageItem(
    message: MailMessage,
    appearanceSettings: AppearanceSettings,
    noSubjectLabel: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (appearanceSettings.showSenderAvatar) {
            SenderAvatar(message.senderName, message.senderAddress, size = 28.dp)
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(0.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    message.senderName?.takeIf(String::isNotBlank) ?: message.senderAddress,
                    modifier = Modifier.weight(1f),
                    fontSize = minOf(appearanceSettings.listTextSizeSp, 14).sp,
                    lineHeight = 17.sp,
                    fontWeight = if (message.isUnread) FontWeight.SemiBold else FontWeight.Normal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (appearanceSettings.showReceivedDate) {
                    Text(
                        receivedAtFormatter.format(Instant.ofEpochMilli(message.receivedAtEpochMillis)),
                        modifier = Modifier.padding(start = 4.dp),
                        fontSize = minOf(appearanceSettings.timestampTextSizeSp, 10).sp,
                        lineHeight = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (appearanceSettings.showSenderEmail && message.senderName?.isNotBlank() == true) {
                Text(
                    message.senderAddress,
                    fontSize = minOf(appearanceSettings.snippetTextSizeSp, 11).sp,
                    lineHeight = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                message.subject.ifBlank { noSubjectLabel },
                fontSize = minOf(appearanceSettings.subjectTextSizeSp, 14).sp,
                lineHeight = 17.sp,
                fontWeight = if (message.isUnread) FontWeight.SemiBold else FontWeight.Normal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (appearanceSettings.showMessageSnippet) {
                Text(
                    message.snippet,
                    fontSize = minOf(appearanceSettings.snippetTextSizeSp, 11).sp,
                    lineHeight = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun AccountSwitcherIcon(
    account: MailAccountSettings?,
    label: String,
    isSelected: Boolean,
    onClick: () -> Unit,
) {
    val context = LocalContext.current
    val avatarImage by produceState<ImageBitmap?>(null, account?.iconImageUri) {
        value = account?.iconImageUri?.let { uri ->
            withContext(Dispatchers.IO) { loadAccountIcon(context, uri) }
        }
    }
    val avatarColor = account?.iconColorArgb?.let(::Color)
    val backgroundColor = avatarColor ?: if (isSelected) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceVariant
    }
    Surface(
        modifier = Modifier
            .size(44.dp)
            .then(if (isSelected) Modifier.border(2.dp, MaterialTheme.colorScheme.primary, CircleShape) else Modifier)
            .clickable(onClick = onClick)
            .semantics { contentDescription = label },
        shape = CircleShape,
        color = backgroundColor,
        contentColor = if (avatarColor != null) Color.White else if (isSelected) {
            MaterialTheme.colorScheme.onPrimaryContainer
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
    ) {
        Box(contentAlignment = Alignment.Center) {
            if (avatarImage != null) {
                Image(
                    bitmap = avatarImage!!,
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize().clip(CircleShape),
                    contentScale = ContentScale.Crop,
                )
            } else if (account == null) {
                Icon(Icons.Filled.AllInbox, contentDescription = label)
            } else {
                Text(label.firstOrNull()?.uppercase() ?: "?", style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

private fun loadAccountIcon(context: Context, imageUri: String): ImageBitmap? = runCatching {
    val uri = Uri.parse(imageUri)
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) } ?: return null
    val maxDimension = (48 * context.resources.displayMetrics.density).toInt().coerceAtLeast(1)
    var sampleSize = 1
    while (bounds.outWidth / sampleSize > maxDimension || bounds.outHeight / sampleSize > maxDimension) {
        sampleSize *= 2
    }
    val options = BitmapFactory.Options().apply { inSampleSize = sampleSize }
    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options)?.asImageBitmap() }
}.getOrNull()

private fun folderIcon(role: MailFolderRole) = when (role) {
    MailFolderRole.INBOX -> Icons.Filled.Inbox
    MailFolderRole.SENT -> Icons.AutoMirrored.Filled.Send
    MailFolderRole.ARCHIVE -> Icons.Filled.Archive
    MailFolderRole.SPAM -> Icons.Filled.Report
    MailFolderRole.TRASH -> Icons.Filled.Delete
    MailFolderRole.DRAFTS -> Icons.Filled.Drafts
    MailFolderRole.ALL_MAIL -> Icons.Filled.AllInbox
    MailFolderRole.OTHER -> Icons.Filled.Folder
}

@Composable
private fun EmptyInbox(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Column(
            horizontalAlignment = Alignment.Start,
            verticalArrangement = Arrangement.Center,
        ) {
            Icon(
                imageVector = Icons.Filled.MailOutline,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(48.dp),
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = stringResource(R.string.inbox_empty_title),
                style = MaterialTheme.typography.titleLarge,
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.inbox_empty_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun NoSearchResults(modifier: Modifier = Modifier) {
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(
            text = stringResource(R.string.inbox_no_results),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
