package top.shotaro.keel.feature.calendar

import android.Manifest
import android.content.ContentValues
import android.content.ContentUris
import android.os.Build
import android.provider.CalendarContract
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.shotaro.keel.R
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.time.temporal.WeekFields
import java.util.Locale
import kotlin.math.atan2
import kotlin.math.PI
import top.shotaro.keel.data.local.KeelMailDatabase
import top.shotaro.keel.data.local.StoredDavEvent
import top.shotaro.keel.data.dav.DavSyncRepository
import top.shotaro.keel.data.preferences.DavAccountSettings
import top.shotaro.keel.data.preferences.DavAccountSettingsStore
import top.shotaro.keel.widget.CalendarWidgetProvider

private data class DeviceCalendar(
    val id: Long,
    val name: String,
    val accountName: String,
    val color: Int,
    val davAccountId: String? = null,
    val davCalendarUrl: String? = null,
)
internal data class CalendarEvent(
    val id: Long,
    val key: String = "event:$id",
    val calendarId: Long,
    val title: String,
    val begin: Long,
    val end: Long,
    val location: String?,
    val allDay: Boolean,
    val davAccountId: String? = null,
    val davEventUrl: String? = null,
    val davCalendarUrl: String? = null,
    val isNew: Boolean = false,
)

internal enum class CalendarViewMode {
    YEAR,
    MONTH,
    DAY,
}

@Composable
internal fun CalendarSettingsScreen(
    davAccountSettingsStore: DavAccountSettingsStore,
    davSyncRepository: DavSyncRepository,
    contentPadding: PaddingValues,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val calendarErrorText = stringResource(R.string.calendar_error)
    val calendarNoAccessText = stringResource(R.string.calendar_no_access)
    val calendarDavAccountMissingText = stringResource(R.string.calendar_dav_account_missing)
    val preferences = remember(context.applicationContext) {
        context.applicationContext.getSharedPreferences("calendar_display_settings", android.content.Context.MODE_PRIVATE)
    }
    val database = remember(context.applicationContext) { KeelMailDatabase.getInstance(context.applicationContext) }
    val storedDavCalendars by remember(database) { database.davDao().observeCalendars() }
        .collectAsState(initial = emptyList())
    val davAccounts by remember(davAccountSettingsStore) { davAccountSettingsStore.accounts }
        .collectAsState(initial = emptyList())
    var hasPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR) ==
                android.content.pm.PackageManager.PERMISSION_GRANTED,
        )
    }
    var startViewPreference by rememberSaveable {
        mutableStateOf(preferences.getString("start_view", CalendarStartView.AUTO.name) ?: CalendarStartView.AUTO.name)
    }
    var weekStartPreference by rememberSaveable {
        mutableStateOf(preferences.getString("week_start", "AUTO") ?: "AUTO")
    }
    var monthYearOrderPreference by rememberSaveable {
        mutableStateOf(preferences.getString("month_year_order", CalendarMonthYearOrder.AUTO.name) ?: CalendarMonthYearOrder.AUTO.name)
    }
    var compactMonthView by rememberSaveable { mutableStateOf(preferences.getBoolean("compact_month", false)) }
    var showMonthEventNames by rememberSaveable { mutableStateOf(preferences.getBoolean("show_month_event_names", true)) }
    var selectedCalendarIds by remember(context.applicationContext) {
        mutableStateOf(loadVisibleCalendarIds(context.applicationContext))
    }
    var colorOverrides by remember(context.applicationContext) {
        mutableStateOf(loadCalendarColorOverrides(context.applicationContext))
    }
    var customColors by remember(context.applicationContext) {
        mutableStateOf(loadCustomCalendarPalette(context.applicationContext))
    }
    var customColorSelection by remember { mutableStateOf(Color.Red) }
    var showCustomColorPicker by remember { mutableStateOf(false) }
    var calendars by remember { mutableStateOf<List<DeviceCalendar>>(emptyList()) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var reloadToken by remember { mutableIntStateOf(0) }
    var calendarPendingDelete by remember { mutableStateOf<DeviceCalendar?>(null) }
    var calendarAwaitingWritePermission by remember { mutableStateOf<DeviceCalendar?>(null) }
    var newCalendarName by rememberSaveable { mutableStateOf("") }
    var showAddCalendarDialog by remember { mutableStateOf(false) }
    val coroutineScope = rememberCoroutineScope()
    fun createLocalCalendar(name: String) {
        coroutineScope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    val values = ContentValues().apply {
                        put(CalendarContract.Calendars.ACCOUNT_NAME, context.packageName)
                        put(CalendarContract.Calendars.ACCOUNT_TYPE, "LOCAL")
                        put(CalendarContract.Calendars.OWNER_ACCOUNT, context.packageName)
                        put(CalendarContract.Calendars.NAME, name)
                        put(CalendarContract.Calendars.CALENDAR_DISPLAY_NAME, name)
                        put(CalendarContract.Calendars.CALENDAR_COLOR, android.graphics.Color.BLUE)
                        put(CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL, CalendarContract.Calendars.CAL_ACCESS_CONTRIBUTOR)
                        put(CalendarContract.Calendars.VISIBLE, 1)
                        put(CalendarContract.Calendars.SYNC_EVENTS, 1)
                    }
                    val uri = CalendarContract.Calendars.CONTENT_URI.buildUpon()
                        .appendQueryParameter(CalendarContract.CALLER_IS_SYNCADAPTER, "true")
                        .appendQueryParameter(CalendarContract.Calendars.ACCOUNT_NAME, context.packageName)
                        .appendQueryParameter(CalendarContract.Calendars.ACCOUNT_TYPE, "LOCAL")
                        .build()
                    check(context.contentResolver.insert(uri, values) != null) { calendarErrorText }
                }
                reloadToken++
            }.onFailure { exception ->
                Toast.makeText(context, exception.message ?: calendarErrorText, Toast.LENGTH_LONG).show()
            }
        }
    }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasPermission = granted
        if (!granted) Toast.makeText(context, calendarNoAccessText, Toast.LENGTH_LONG).show()
    }
    val writePermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val calendar = calendarAwaitingWritePermission
        calendarAwaitingWritePermission = null
        if (granted && calendar != null) calendarPendingDelete = calendar
        else if (granted && newCalendarName.isNotBlank()) {
            val name = newCalendarName.trim()
            newCalendarName = ""
            createLocalCalendar(name)
        } else if (!granted) Toast.makeText(context, calendarNoAccessText, Toast.LENGTH_LONG).show()
    }
    LaunchedEffect(hasPermission, storedDavCalendars, reloadToken) {
        try {
            val devicePage = if (hasPermission) {
                withContext(Dispatchers.IO) { loadCalendarPage(context, calendarDateRange(LocalDate.now(), CalendarViewMode.DAY)) }
            } else {
                CalendarPageData()
            }
            val davRows = storedDavCalendars.map { stored ->
                val id = davCalendarId("${stored.accountId}:${stored.calendarUrl}")
                DeviceCalendar(
                    id = id,
                    name = stored.displayName.ifBlank { stored.calendarUrl.substringAfterLast('/') },
                    accountName = "DAV · ${stored.accountId}",
                    color = stored.colorHex?.let { runCatching { android.graphics.Color.parseColor(it) }.getOrNull() }
                        ?: paletteColor(id),
                    davAccountId = stored.accountId,
                    davCalendarUrl = stored.calendarUrl,
                )
            }
            calendars = devicePage.calendars + davRows
            loadError = null
        } catch (exception: Exception) {
            loadError = exception.message ?: calendarErrorText
        }
    }
    fun saveCustomPalette() {
        context.getSharedPreferences("calendar_colors", android.content.Context.MODE_PRIVATE).edit()
            .putStringSet("custom_palette", customColors.map { "#%08X".format(Locale.ROOT, it) }.toSet())
            .apply()
    }
    fun saveCalendarColor(calendar: DeviceCalendar, color: Int?) {
        colorOverrides = if (color == null) colorOverrides - calendar.id else colorOverrides + (calendar.id to color)
        context.getSharedPreferences("calendar_colors", android.content.Context.MODE_PRIVATE).edit().apply {
            if (color == null) remove(calendar.id.toString()) else putInt(calendar.id.toString(), color)
        }.apply()
        CalendarWidgetProvider.requestUpdate(context)
    }
    fun deleteCalendar(calendar: DeviceCalendar) {
        coroutineScope.launch {
            runCatching {
                val storedCalendar = storedDavCalendars.firstOrNull {
                    it.accountId == calendar.davAccountId && it.calendarUrl == calendar.davCalendarUrl
                }
                if (storedCalendar != null) {
                    val account = davAccounts.firstOrNull { it.id == storedCalendar.accountId }
                        ?: error(calendarDavAccountMissingText)
                    withContext(Dispatchers.IO) { davSyncRepository.deleteCalendar(account, storedCalendar) }
                } else {
                    val deleted = withContext(Dispatchers.IO) {
                        context.contentResolver.delete(
                            ContentUris.withAppendedId(CalendarContract.Calendars.CONTENT_URI, calendar.id),
                            null,
                            null,
                        )
                    }
                    check(deleted > 0) { context.getString(R.string.calendar_delete_error) }
                }
                selectedCalendarIds = selectedCalendarIds?.minus(calendar.id)
                saveVisibleCalendarIds(context.applicationContext, selectedCalendarIds)
                saveCalendarColor(calendar, null)
                reloadToken++
                Toast.makeText(context, context.getString(R.string.calendar_delete_success), Toast.LENGTH_SHORT).show()
            }.onFailure { exception ->
                Toast.makeText(context, exception.message ?: context.getString(R.string.calendar_delete_error), Toast.LENGTH_LONG).show()
            }
        }
    }
    val defaultPalette = (calendarPalette.map(Color::toArgb) + customColors).distinct()
    Column(
        modifier = Modifier.fillMaxSize().padding(contentPadding).verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.Filled.ChevronLeft, contentDescription = stringResource(R.string.settings_back))
            }
            Text(stringResource(R.string.calendar_settings), style = MaterialTheme.typography.headlineSmall)
        }
        Text(stringResource(R.string.calendar_start_view), style = MaterialTheme.typography.titleMedium)
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            CalendarStartView.entries.forEach { startView ->
                val label = when (startView) {
                    CalendarStartView.AUTO -> R.string.calendar_view_auto
                    CalendarStartView.YEAR -> R.string.calendar_view_year
                    CalendarStartView.MONTH -> R.string.calendar_view_month
                    CalendarStartView.DAY -> R.string.calendar_view_day
                }
                FilterChip(
                    selected = startViewPreference == startView.name,
                    onClick = {
                        startViewPreference = startView.name
                        preferences.edit().putString("start_view", startView.name).apply()
                    },
                    label = { Text(stringResource(label)) },
                )
            }
        }
        Text(stringResource(R.string.calendar_week_start), style = MaterialTheme.typography.titleMedium)
        Text(stringResource(R.string.calendar_month_year_order), style = MaterialTheme.typography.titleMedium)
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            CalendarMonthYearOrder.entries.forEach { order ->
                val label = when (order) {
                    CalendarMonthYearOrder.AUTO -> R.string.calendar_month_year_auto
                    CalendarMonthYearOrder.MONTH_YEAR -> R.string.calendar_month_year_month_first
                    CalendarMonthYearOrder.YEAR_MONTH -> R.string.calendar_month_year_year_first
                }
                FilterChip(
                    selected = monthYearOrderPreference == order.name,
                    onClick = {
                        monthYearOrderPreference = order.name
                        preferences.edit().putString("month_year_order", order.name).apply()
                    },
                    label = { Text(stringResource(label)) },
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            listOf(
                "AUTO" to R.string.calendar_week_start_system,
                "SUNDAY" to R.string.calendar_week_start_sunday,
                "MONDAY" to R.string.calendar_week_start_monday,
            ).forEach { (value, label) ->
                FilterChip(
                    selected = weekStartPreference == value,
                    onClick = {
                        weekStartPreference = value
                        preferences.edit().putString("week_start", value).apply()
                    },
                    label = { Text(stringResource(label)) },
                )
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.calendar_compact_month), modifier = Modifier.weight(1f))
            Switch(
                checked = compactMonthView,
                onCheckedChange = {
                    compactMonthView = it
                    preferences.edit().putBoolean("compact_month", it).apply()
                },
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.calendar_show_event_names), modifier = Modifier.weight(1f))
            Switch(
                checked = showMonthEventNames,
                onCheckedChange = {
                    showMonthEventNames = it
                    preferences.edit().putBoolean("show_month_event_names", it).apply()
                },
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.calendar_choose_calendars), modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            OutlinedButton(onClick = { newCalendarName = ""; showAddCalendarDialog = true }) {
                Text(stringResource(R.string.calendar_add_calendar))
            }
        }
        if (!hasPermission) {
            Text(stringResource(R.string.calendar_permission_body), color = MaterialTheme.colorScheme.onSurfaceVariant)
            OutlinedButton(onClick = { permissionLauncher.launch(Manifest.permission.READ_CALENDAR) }) {
                Text(stringResource(R.string.calendar_allow))
            }
        }
        loadError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(
                checked = selectedCalendarIds == null || selectedCalendarIds.orEmpty().containsAll(calendars.map(DeviceCalendar::id)),
                onCheckedChange = { checked ->
                    selectedCalendarIds = if (checked) null else emptySet()
                    saveVisibleCalendarIds(context.applicationContext, selectedCalendarIds)
                },
            )
            Text(stringResource(R.string.calendar_all))
        }
        calendars.forEach { calendar ->
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = selectedCalendarIds == null || calendar.id in selectedCalendarIds.orEmpty(),
                        onCheckedChange = { checked ->
                            selectedCalendarIds = when {
                                selectedCalendarIds == null && checked -> null
                                selectedCalendarIds == null -> calendars.map(DeviceCalendar::id).toSet() - calendar.id
                                checked -> selectedCalendarIds.orEmpty() + calendar.id
                                else -> selectedCalendarIds.orEmpty() - calendar.id
                            }
                            saveVisibleCalendarIds(context.applicationContext, selectedCalendarIds)
                        },
                    )
                    Column(Modifier.weight(1f)) {
                        Text(calendar.name)
                        Text(calendar.accountName, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IconButton(onClick = { calendarPendingDelete = calendar }) {
                        Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.calendar_delete))
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        modifier = Modifier.size(28.dp).border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                            .clickable { saveCalendarColor(calendar, null) },
                        shape = CircleShape,
                        color = Color(calendar.color),
                    ) {}
                    defaultPalette.forEach { color ->
                        Surface(
                            modifier = Modifier.size(28.dp)
                                .border(
                                    if (colorOverrides[calendar.id] == color) 3.dp else 1.dp,
                                    if (colorOverrides[calendar.id] == color) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline,
                                    CircleShape,
                                )
                                .clickable { saveCalendarColor(calendar, color) },
                            shape = CircleShape,
                            color = Color(color),
                        ) {}
                    }
                }
            }
        }
        if (showCustomColorPicker) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                RainbowColorPicker(
                    selectedColor = customColorSelection,
                    onColorSelected = { customColorSelection = it },
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { showCustomColorPicker = false }) { Text(stringResource(R.string.compose_cancel)) }
                    Button(
                        onClick = {
                            customColors = (customColors + customColorSelection.toArgb()).distinct()
                            saveCustomPalette()
                            showCustomColorPicker = false
                        },
                        enabled = customColorSelection.toArgb() !in customColors,
                    ) { Text(stringResource(R.string.calendar_add_custom_color)) }
                }
            }
        } else {
            TextButton(onClick = { showCustomColorPicker = true }) { Text(stringResource(R.string.calendar_add_custom_color)) }
        }
    }
    if (showAddCalendarDialog) {
        AlertDialog(
            onDismissRequest = { showAddCalendarDialog = false },
            title = { Text(stringResource(R.string.calendar_add_calendar)) },
            text = {
                OutlinedTextField(
                    value = newCalendarName,
                    onValueChange = { newCalendarName = it },
                    label = { Text(stringResource(R.string.calendar_new_calendar_name)) },
                    singleLine = true,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val name = newCalendarName.trim()
                    if (name.isNotEmpty()) {
                        showAddCalendarDialog = false
                        if (ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_CALENDAR) == android.content.pm.PackageManager.PERMISSION_GRANTED) {
                            newCalendarName = ""
                            createLocalCalendar(name)
                        } else {
                            newCalendarName = name
                            writePermissionLauncher.launch(Manifest.permission.WRITE_CALENDAR)
                        }
                    }
                }, enabled = newCalendarName.isNotBlank()) { Text(stringResource(R.string.calendar_create)) }
            },
            dismissButton = { TextButton(onClick = { showAddCalendarDialog = false }) { Text(stringResource(R.string.compose_cancel)) } },
        )
    }
    calendarPendingDelete?.let { calendar ->
        AlertDialog(
            onDismissRequest = { calendarPendingDelete = null },
            title = { Text(stringResource(R.string.calendar_delete_title)) },
            text = { Text(stringResource(R.string.calendar_delete_body, calendar.name)) },
            confirmButton = {
                TextButton(onClick = {
                    calendarPendingDelete = null
                    if (calendar.davAccountId != null || ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.WRITE_CALENDAR,
                        ) == android.content.pm.PackageManager.PERMISSION_GRANTED
                    ) {
                        deleteCalendar(calendar)
                    } else {
                        calendarAwaitingWritePermission = calendar
                        writePermissionLauncher.launch(Manifest.permission.WRITE_CALENDAR)
                    }
                }) { Text(stringResource(R.string.calendar_delete)) }
            },
            dismissButton = {
                TextButton(onClick = { calendarPendingDelete = null }) {
                    Text(stringResource(R.string.compose_cancel))
                }
            },
        )
    }
}

internal enum class CalendarStartView {
    AUTO,
    YEAR,
    MONTH,
    DAY,
}

internal enum class CalendarMonthYearOrder {
    AUTO,
    MONTH_YEAR,
    YEAR_MONTH,
}

internal fun calendarMonthTitle(date: LocalDate, locale: Locale, order: CalendarMonthYearOrder): String = when (order) {
    CalendarMonthYearOrder.AUTO -> {
        val pattern = android.text.format.DateFormat.getBestDateTimePattern(locale, "yMMMM")
        android.text.format.DateFormat.format(
            pattern,
            java.util.Date.from(date.withDayOfMonth(1).atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant()),
        ).toString()
    }
    CalendarMonthYearOrder.MONTH_YEAR -> DateTimeFormatter.ofPattern("MMMM yyyy", locale).format(date)
    CalendarMonthYearOrder.YEAR_MONTH -> DateTimeFormatter.ofPattern("yyyy MMMM", locale).format(date)
}


internal fun resolveCalendarStartView(startView: CalendarStartView, screenWidthDp: Int): CalendarViewMode = when (startView) {
    CalendarStartView.AUTO -> if (screenWidthDp >= 600) CalendarViewMode.YEAR else CalendarViewMode.MONTH
    CalendarStartView.YEAR -> CalendarViewMode.YEAR
    CalendarStartView.MONTH -> CalendarViewMode.MONTH
    CalendarStartView.DAY -> CalendarViewMode.DAY
}

internal fun calendarWeekStart(preference: String, locale: Locale): java.time.DayOfWeek = when (preference) {
    "SUNDAY" -> java.time.DayOfWeek.SUNDAY
    "MONDAY" -> java.time.DayOfWeek.MONDAY
    else -> WeekFields.of(locale).firstDayOfWeek
}

internal fun calendarLeadingDays(monthStart: LocalDate, weekStart: java.time.DayOfWeek): Int =
    Math.floorMod(monthStart.dayOfWeek.value - weekStart.value, 7)

internal data class CalendarDateRange(
    val startInclusive: LocalDate,
    val endExclusive: LocalDate,
)

internal fun calendarDateRange(date: LocalDate, viewMode: CalendarViewMode): CalendarDateRange = when (viewMode) {
    CalendarViewMode.YEAR -> {
        CalendarDateRange(
            date.withDayOfYear(1).minusDays(1),
            date.withDayOfYear(1).plusYears(1).plusDays(1),
        )
    }
    CalendarViewMode.MONTH -> {
        CalendarDateRange(
            date.withDayOfMonth(1).minusDays(1),
            date.withDayOfMonth(1).plusMonths(1).plusDays(1),
        )
    }
    CalendarViewMode.DAY -> {
        CalendarDateRange(date.minusDays(1), date.plusDays(2))
    }
}

internal fun eventsForDate(events: List<CalendarEvent>, date: LocalDate): List<CalendarEvent> =
    events.filter { eventOccursOnDate(it, date) }.sortedBy(CalendarEvent::begin)

internal fun shiftCalendarDate(date: LocalDate, viewMode: CalendarViewMode, forward: Boolean): LocalDate {
    val amount = if (forward) 1L else -1L
    return when (viewMode) {
        CalendarViewMode.YEAR -> date.plusYears(amount).withDayOfYear(1)
        CalendarViewMode.MONTH -> date.plusMonths(amount).withDayOfMonth(1)
        CalendarViewMode.DAY -> date.plusDays(amount)
    }
}

private fun Modifier.calendarSwipeNavigation(
    viewMode: CalendarViewMode,
    currentDate: LocalDate,
    onSwipe: (forward: Boolean) -> Unit,
): Modifier = pointerInput(viewMode, currentDate) {
    var horizontalDistance = 0f
    var committed = false
    detectHorizontalDragGestures(
        onDragEnd = { horizontalDistance = 0f; committed = false },
        onDragCancel = { horizontalDistance = 0f; committed = false },
        onHorizontalDrag = { change, dragAmount ->
            if (!committed) {
                horizontalDistance += dragAmount
                if (kotlin.math.abs(horizontalDistance) > 64f) {
                    committed = true
                    onSwipe(horizontalDistance < 0f)
                }
            }
            change.consume()
        },
    )
}

private fun loadVisibleCalendarIds(context: android.content.Context): Set<Long>? =
    context.getSharedPreferences("calendar_visibility", android.content.Context.MODE_PRIVATE)
        .getStringSet("visible_ids", null)?.mapNotNull(String::toLongOrNull)?.toSet()

private fun saveVisibleCalendarIds(context: android.content.Context, ids: Set<Long>?) {
    val editor = context.getSharedPreferences("calendar_visibility", android.content.Context.MODE_PRIVATE).edit()
    if (ids == null) editor.remove("visible_ids")
    else editor.putStringSet("visible_ids", ids.map(Long::toString).toSet())
    editor.apply()
}

private fun paletteColor(id: Long): Int =
    calendarPalette[Math.floorMod(id, calendarPalette.size.toLong()).toInt()].toArgb()

private fun calendarColor(
    event: CalendarEvent,
    calendars: Map<Long, DeviceCalendar>,
    overrides: Map<Long, Int>,
): Int = calendars[event.calendarId]?.let { overrides[it.id] ?: it.color } ?: paletteColor(event.calendarId)

private fun loadCalendarColorOverrides(context: android.content.Context): Map<Long, Int> =
    context.getSharedPreferences("calendar_colors", android.content.Context.MODE_PRIVATE)
        .all.mapNotNull { (key, value) ->
            key.toLongOrNull()?.let { id -> (value as? Int)?.let { id to it } }
        }.toMap()

private fun parseUserCalendarColor(value: String): Int? {
    val hex = value.trim().removePrefix("#")
    if (hex.length !in 6..8 || hex.any { it.digitToIntOrNull(16) == null }) return null
    val argbHex = if (hex.length == 6) "FF$hex" else hex
    return runCatching { android.graphics.Color.parseColor("#$argbHex") }.getOrNull()
}

private fun loadCustomCalendarPalette(context: android.content.Context): List<Int> =
    context.getSharedPreferences("calendar_colors", android.content.Context.MODE_PRIVATE)
        .getStringSet("custom_palette", emptySet()).orEmpty()
        .mapNotNull(::parseUserCalendarColor)
        .distinct()

internal fun eventOccursOnDate(
    event: CalendarEvent,
    date: LocalDate,
    zoneId: ZoneId = ZoneId.systemDefault(),
): Boolean = if (event.allDay) {
    val startDate = Instant.ofEpochMilli(event.begin).atZone(ZoneOffset.UTC).toLocalDate()
    val endDate = if (event.end > event.begin) {
        Instant.ofEpochMilli(event.end).atZone(ZoneOffset.UTC).toLocalDate()
    } else {
        startDate.plusDays(1)
    }
    !date.isBefore(startDate) && date.isBefore(endDate)
} else {
    val startDate = Instant.ofEpochMilli(event.begin).atZone(zoneId).toLocalDate()
    val endZoned = Instant.ofEpochMilli(maxOf(event.end, event.begin)).atZone(zoneId)
    val endExclusiveDate = if (event.end > event.begin && endZoned.toLocalTime() == LocalTime.MIDNIGHT) {
        endZoned.toLocalDate()
    } else {
        endZoned.toLocalDate().plusDays(1)
    }
    !date.isBefore(startDate) && date.isBefore(endExclusiveDate)
}
private data class CalendarPageData(
    val calendars: List<DeviceCalendar> = emptyList(),
    val events: List<CalendarEvent> = emptyList(),
)

private data class CachedDeviceCalendarPage(
    val page: CalendarPageData,
    val cachedAtMillis: Long,
)

private data class CalendarPageCacheKey(
    val range: CalendarDateRange,
    val hasPermission: Boolean,
)

private object CalendarPageMemoryCache {
    private const val MAX_PAGES = 6
    private const val FRESH_FOR_MILLIS = 60_000L
    private val pages = LinkedHashMap<CalendarPageCacheKey, CachedDeviceCalendarPage>()

    @Synchronized
    fun get(key: CalendarPageCacheKey): CachedDeviceCalendarPage? =
        pages.remove(key)?.also { pages[key] = it }

    @Synchronized
    fun put(key: CalendarPageCacheKey, page: CalendarPageData) {
        pages.remove(key)
        pages[key] = CachedDeviceCalendarPage(page, android.os.SystemClock.elapsedRealtime())
        while (pages.size > MAX_PAGES) pages.remove(pages.keys.first())
    }

    fun isFresh(page: CachedDeviceCalendarPage): Boolean =
        android.os.SystemClock.elapsedRealtime() - page.cachedAtMillis < FRESH_FOR_MILLIS
}

private val calendarPalette = listOf(
    Color(0xFF4F6BED),
    Color(0xFFE53935),
    Color(0xFF00897B),
    Color(0xFF8E24AA),
    Color(0xFFEF6C00),
    Color(0xFF3949AB),
    Color(0xFF7CB342),
    Color(0xFF6D4C41),
)

@Composable
internal fun CalendarScreen(
    contentPadding: PaddingValues,
    davAccounts: List<DavAccountSettings>,
    davSyncRepository: DavSyncRepository,
    createEventRequest: Int = 0,
) {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val locale = configuration.locales[0] ?: Locale.getDefault()
    val systemLocale = remember(context.applicationContext) {
        android.os.LocaleList.getDefault()[0] ?: Locale.getDefault()
    }
    val calendarPreferences = remember(context.applicationContext) {
        context.applicationContext.getSharedPreferences("calendar_display_settings", android.content.Context.MODE_PRIVATE)
    }
    val database = remember(context.applicationContext) { KeelMailDatabase.getInstance(context.applicationContext) }
    val storedDavCalendars by remember(database) { database.davDao().observeCalendars() }
        .collectAsState(initial = emptyList())
    val davLogs by remember(davSyncRepository) { davSyncRepository.observeDiagnosticLogs() }
        .collectAsState(initial = emptyList())
    var hasPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR) ==
                android.content.pm.PackageManager.PERMISSION_GRANTED,
        )
    }
    var selectedDate by rememberSaveable { mutableStateOf(LocalDate.now()) }
    var startViewPreference by rememberSaveable {
        mutableStateOf(calendarPreferences.getString("start_view", CalendarStartView.AUTO.name) ?: CalendarStartView.AUTO.name)
    }
    var viewModeName by rememberSaveable {
        mutableStateOf(
            resolveCalendarStartView(
                CalendarStartView.entries.firstOrNull { it.name == startViewPreference } ?: CalendarStartView.AUTO,
                configuration.screenWidthDp,
            ).name,
        )
    }
    val viewMode = CalendarViewMode.valueOf(viewModeName)
    val dateRange = calendarDateRange(selectedDate, viewMode)
    val rangeStartMillis = remember(dateRange) {
        dateRange.startInclusive.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
    }
    val rangeEndMillis = remember(dateRange) {
        dateRange.endExclusive.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
    }
    val storedDavEvents by remember(database, rangeStartMillis, rangeEndMillis) {
        database.davDao().observeEventsInRange(rangeStartMillis, rangeEndMillis)
    }.collectAsState(initial = emptyList())
    var weekStartPreference by rememberSaveable {
        mutableStateOf(calendarPreferences.getString("week_start", "AUTO") ?: "AUTO")
    }
    var monthYearOrderPreference by rememberSaveable {
        mutableStateOf(
            calendarPreferences.getString("month_year_order", CalendarMonthYearOrder.AUTO.name)
                ?: CalendarMonthYearOrder.AUTO.name,
        )
    }
    var compactMonthView by rememberSaveable {
        mutableStateOf(calendarPreferences.getBoolean("compact_month", false))
    }
    var showMonthEventNames by rememberSaveable {
        mutableStateOf(calendarPreferences.getBoolean("show_month_event_names", true))
    }
    val weekStart = calendarWeekStart(weekStartPreference, locale)
    var selectedCalendarIds by remember(context.applicationContext) {
        mutableStateOf(loadVisibleCalendarIds(context.applicationContext))
    }
    val calendarPageCacheKey = remember(dateRange, hasPermission) {
        CalendarPageCacheKey(dateRange, hasPermission)
    }
    val cachedDevicePage = remember(calendarPageCacheKey) {
        if (hasPermission) CalendarPageMemoryCache.get(calendarPageCacheKey)?.page else null
    }
    var devicePage by remember(calendarPageCacheKey) {
        mutableStateOf(cachedDevicePage ?: CalendarPageData())
    }
    var pageData by remember(calendarPageCacheKey) {
        mutableStateOf(cachedDevicePage ?: CalendarPageData())
    }
    var loadError by remember { mutableStateOf<String?>(null) }
    var davSyncError by remember { mutableStateOf<String?>(null) }
    var davSyncing by remember { mutableStateOf(false) }
    var refreshToken by remember { mutableIntStateOf(0) }
    val calendarErrorMessage = stringResource(R.string.calendar_error)
    val calendarAllDayLabel = stringResource(R.string.calendar_all_day)
    val calendarUntitledLabel = stringResource(R.string.calendar_untitled)
    var showCalendarSelection by remember { mutableStateOf(false) }
    var showEventCalendarPicker by remember { mutableStateOf(false) }
    var calendarToDelete by remember { mutableStateOf<DeviceCalendar?>(null) }
    var editingEvent by remember { mutableStateOf<CalendarEvent?>(null) }
    var eventEditSaving by remember { mutableStateOf(false) }
    var eventEditError by remember { mutableStateOf<String?>(null) }
    var pendingCalendarWriteAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    var pendingCreateAfterReadPermission by remember { mutableStateOf(false) }
    var showCalendarColors by remember { mutableStateOf(false) }
    var colorOverrides by remember(context.applicationContext) {
        mutableStateOf(loadCalendarColorOverrides(context.applicationContext))
    }
    var customColors by remember(context.applicationContext) {
        mutableStateOf(loadCustomCalendarPalette(context.applicationContext))
    }
    var customColorSelection by remember { mutableStateOf(Color.Red) }
    var showCustomColorPicker by remember { mutableStateOf(false) }
    var reminderKeys by remember(context.applicationContext) {
        mutableStateOf(CalendarReminderScheduler.scheduledKeys(context.applicationContext))
    }
    var pendingReminderEvent by remember { mutableStateOf<CalendarEvent?>(null) }
    val coroutineScope = rememberCoroutineScope()
    fun clearDeletedCalendar(calendar: DeviceCalendar) {
        selectedCalendarIds = selectedCalendarIds?.minus(calendar.id)
        saveVisibleCalendarIds(context.applicationContext, selectedCalendarIds)
        colorOverrides = colorOverrides - calendar.id
        context.getSharedPreferences("calendar_colors", android.content.Context.MODE_PRIVATE)
            .edit().remove(calendar.id.toString()).apply()
        refreshToken++
    }
    suspend fun performCalendarDelete(calendar: DeviceCalendar) {
        val storedCalendar = storedDavCalendars.firstOrNull {
            it.accountId == calendar.davAccountId && it.calendarUrl == calendar.davCalendarUrl
        }
        if (storedCalendar != null) {
            val account = davAccounts.firstOrNull { it.id == storedCalendar.accountId }
                ?: error("DAVアカウントが見つかりません。")
            withContext(Dispatchers.IO) { davSyncRepository.deleteCalendar(account, storedCalendar) }
        } else {
            val deleted = withContext(Dispatchers.IO) {
                context.contentResolver.delete(
                    ContentUris.withAppendedId(CalendarContract.Calendars.CONTENT_URI, calendar.id),
                    null,
                    null,
                )
            }
            check(deleted > 0) { "カレンダーを削除できませんでした。" }
        }
        clearDeletedCalendar(calendar)
        CalendarWidgetProvider.requestUpdate(context)
        Toast.makeText(context, context.getString(R.string.calendar_delete_success), Toast.LENGTH_SHORT).show()
    }
    var showPermissionRationale by remember { mutableStateOf(false) }
    var showDavLogs by rememberSaveable { mutableStateOf(false) }
    var showCalendarFetchLogs by rememberSaveable {
        mutableStateOf(calendarPreferences.getBoolean("show_calendar_fetch_logs", false))
    }
    DisposableEffect(calendarPreferences) {
        val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { preferences, key ->
            if (key == "show_calendar_fetch_logs") {
                showCalendarFetchLogs = preferences.getBoolean("show_calendar_fetch_logs", false)
                if (!showCalendarFetchLogs) showDavLogs = false
            }
        }
        calendarPreferences.registerOnSharedPreferenceChangeListener(listener)
        onDispose { calendarPreferences.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasPermission = granted
        if (granted && pendingCreateAfterReadPermission) showEventCalendarPicker = true
        pendingCreateAfterReadPermission = false
        if (!granted) showPermissionRationale = true
    }
    LaunchedEffect(createEventRequest) {
        if (createEventRequest > 0) {
            if (!hasPermission && pageData.calendars.none { it.davAccountId != null }) {
                pendingCreateAfterReadPermission = true
                permissionLauncher.launch(Manifest.permission.READ_CALENDAR)
            } else {
                showEventCalendarPicker = true
            }
        }
    }
    val writeCalendarPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val action = pendingCalendarWriteAction
        pendingCalendarWriteAction = null
        if (granted) {
            action?.invoke()
        } else if (!granted) {
            Toast.makeText(context, context.getString(R.string.calendar_no_access), Toast.LENGTH_LONG).show()
        }
    }
    fun withWriteCalendarPermission(action: () -> Unit) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_CALENDAR) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            action()
        } else {
            pendingCalendarWriteAction = action
            writeCalendarPermissionLauncher.launch(Manifest.permission.WRITE_CALENDAR)
        }
    }
    fun navigateCalendarBySwipe(forward: Boolean) {
        selectedDate = shiftCalendarDate(selectedDate, viewMode, forward)
    }
    fun selectCalendarDate(date: LocalDate) {
        selectedDate = date
    }
    fun openEventEditor(event: CalendarEvent) {
        val open = {
            eventEditError = null
            editingEvent = event
        }
        if (event.davAccountId == null) withWriteCalendarPermission(open) else open()
    }
    fun openNewEventEditor(calendar: DeviceCalendar) {
        val start = selectedDate.atTime(LocalTime.of(10, 0)).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val end = selectedDate.atTime(LocalTime.of(11, 0)).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val event = CalendarEvent(
            id = 0,
            key = "new:${calendar.id}:${System.currentTimeMillis()}",
            calendarId = calendar.id,
            title = "",
            begin = start,
            end = end,
            location = null,
            allDay = false,
            davAccountId = calendar.davAccountId,
            davCalendarUrl = calendar.davCalendarUrl,
            isNew = true,
        )
        val open = {
            eventEditError = null
            editingEvent = event
        }
        if (calendar.davAccountId == null) withWriteCalendarPermission(open) else open()
    }
    val reminderPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val event = pendingReminderEvent
        pendingReminderEvent = null
        if (granted && event != null) {
            if (CalendarReminderScheduler.schedule(context, event)) {
                reminderKeys = CalendarReminderScheduler.scheduledKeys(context)
            }
        } else if (!granted) {
            Toast.makeText(context, context.getString(R.string.calendar_reminder_permission), Toast.LENGTH_LONG).show()
        }
    }
    suspend fun syncDavAccounts() {
        val enabledAccounts = davAccounts.filter(DavAccountSettings::enabled)
        if (enabledAccounts.isEmpty() || davSyncing) return
        davSyncing = true
        try {
            withContext(Dispatchers.IO) {
                enabledAccounts.forEach { account -> davSyncRepository.synchronize(account) }
            }
            davSyncError = null
            refreshToken++
            CalendarWidgetProvider.requestUpdate(context)
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: Exception) {
            davSyncError = exception.message ?: "DAV同期に失敗しました。"
        } finally {
            davSyncing = false
        }
    }
    LaunchedEffect(startViewPreference, configuration.screenWidthDp) {
        val startView = CalendarStartView.entries.firstOrNull { it.name == startViewPreference } ?: CalendarStartView.AUTO
        viewModeName = resolveCalendarStartView(startView, configuration.screenWidthDp).name
    }
    LaunchedEffect(hasPermission, dateRange, refreshToken) {
        if (!hasPermission) {
            devicePage = CalendarPageData()
            loadError = null
            return@LaunchedEffect
        }
        val cached = CalendarPageMemoryCache.get(calendarPageCacheKey)
        if (cached != null) {
            devicePage = cached.page
            if (refreshToken == 0 && CalendarPageMemoryCache.isFresh(cached)) {
                return@LaunchedEffect
            }
        }
        try {
            val loadedPage = withContext(Dispatchers.IO) { loadCalendarPage(context, dateRange) }
            CalendarPageMemoryCache.put(calendarPageCacheKey, loadedPage)
            devicePage = loadedPage
            loadError = null
        } catch (exception: SecurityException) {
            loadError = exception.message ?: calendarErrorMessage
        } catch (exception: IllegalArgumentException) {
            loadError = exception.message ?: calendarErrorMessage
        }
    }
    LaunchedEffect(devicePage, storedDavEvents, storedDavCalendars, dateRange, hasPermission) {
        val davCalendarIds = storedDavCalendars.associate { calendar ->
            (calendar.accountId to calendar.calendarUrl) to davCalendarId("${calendar.accountId}:${calendar.calendarUrl}")
        }
        val davCalendars = storedDavCalendars.map { calendar ->
            val id = davCalendarIds.getValue(calendar.accountId to calendar.calendarUrl)
            DeviceCalendar(
                id = id,
                name = calendar.displayName.ifBlank { calendar.calendarUrl.substringAfterLast('/') },
                accountName = "DAV · ${calendar.accountId}",
                color = calendar.colorHex?.let { runCatching { android.graphics.Color.parseColor(it) }.getOrNull() }
                    ?: paletteColor(id),
                davAccountId = calendar.accountId,
                davCalendarUrl = calendar.calendarUrl,
            )
        }
        val davEvents = storedDavEvents.map { event ->
            CalendarEvent(
                key = "dav:${event.accountId}:${event.eventUrl}:${event.startEpochMillis}",
                id = event.eventUrl.hashCode().toLong(),
                calendarId = davCalendarIds[event.accountId to event.calendarUrl] ?:
                    davCalendarId("${event.accountId}:${event.calendarUrl}"),
                title = event.title,
                begin = event.startEpochMillis,
                end = event.endEpochMillis,
                location = event.location,
                allDay = event.allDay,
                davAccountId = event.accountId,
                davEventUrl = event.eventUrl,
                davCalendarUrl = event.calendarUrl,
            )
        }
        pageData = CalendarPageData(devicePage.calendars + davCalendars, devicePage.events + davEvents)
        loadError = null
    }
    val calendarNames = pageData.calendars.associateBy(DeviceCalendar::id)
    val calendarFilteredEvents = remember(pageData.events, selectedCalendarIds) {
        pageData.events.filter { event ->
            selectedCalendarIds == null || event.calendarId in selectedCalendarIds.orEmpty()
        }
    }
    Box(Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.fillMaxSize().padding(contentPadding).padding(horizontal = 16.dp, vertical = 8.dp)
                .padding(bottom = 72.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.nav_calendar),
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.weight(1f),
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = {
                    navigateCalendarBySwipe(forward = false)
                }) {
                    Icon(Icons.Filled.ChevronLeft, contentDescription = stringResource(R.string.calendar_previous_month))
                }
                Text(
                    text = when (viewMode) {
                        CalendarViewMode.YEAR -> selectedDate.year.toString()
                        CalendarViewMode.MONTH -> calendarMonthTitle(
                            selectedDate,
                            if (monthYearOrderPreference == CalendarMonthYearOrder.AUTO.name) systemLocale else locale,
                            CalendarMonthYearOrder.entries.firstOrNull { it.name == monthYearOrderPreference }
                                ?: CalendarMonthYearOrder.AUTO,
                        )
                        CalendarViewMode.DAY -> selectedDate.format(
                            DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(locale),
                        )
                    },
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Medium,
                )
                if (selectedDate != LocalDate.now()) {
                    TextButton(onClick = { selectCalendarDate(LocalDate.now()) }) {
                        Text(stringResource(R.string.calendar_today))
                    }
                }
                IconButton(onClick = {
                    navigateCalendarBySwipe(forward = true)
                }) {
                    Icon(Icons.Filled.ChevronRight, contentDescription = stringResource(R.string.calendar_next_month))
                }
                IconButton(
                    onClick = {
                        refreshToken++
                        coroutineScope.launch { syncDavAccounts() }
                    },
                    enabled = !davSyncing,
                ) {
                    Icon(Icons.Filled.Refresh, contentDescription = stringResource(R.string.calendar_refresh))
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf(
                    CalendarViewMode.YEAR to R.string.calendar_view_year,
                    CalendarViewMode.MONTH to R.string.calendar_view_month,
                    CalendarViewMode.DAY to R.string.calendar_view_day,
                ).forEach { (mode, label) ->
                    FilterChip(
                        selected = viewMode == mode,
                        onClick = { viewModeName = mode.name },
                        label = { Text(stringResource(label)) },
                    )
                }
            }
            if (viewMode == CalendarViewMode.MONTH) {
                Row(modifier = Modifier.fillMaxWidth()) {
                    (0..6).map { weekStart.plus(it.toLong()) }
                        .map { it.getDisplayName(TextStyle.SHORT, locale) }
                        .forEach { day ->
                            Text(day, modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                }
            }
            when (viewMode) {
                CalendarViewMode.MONTH -> CalendarMonthGrid(
                        displayedDate = selectedDate,
                        events = calendarFilteredEvents,
                        calendars = calendarNames,
                        colorOverrides = colorOverrides,
                        weekStart = weekStart,
                        compact = compactMonthView,
                        showEventNames = showMonthEventNames,
                        untitledLabel = calendarUntitledLabel,
                        onDateSelected = ::selectCalendarDate,
                        onSwipe = ::navigateCalendarBySwipe,
                    )
                CalendarViewMode.YEAR -> CalendarYearGrid(
                        displayedDate = selectedDate,
                        events = calendarFilteredEvents,
                        locale = locale,
                        onMonthSelected = {
                            selectCalendarDate(it)
                            viewModeName = CalendarViewMode.MONTH.name
                        },
                        onSwipe = ::navigateCalendarBySwipe,
                    )
                CalendarViewMode.DAY -> Box(Modifier.height(0.dp))
            }
            if (!hasPermission) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.calendar_permission_body), color = MaterialTheme.colorScheme.onSurfaceVariant)
                Button(onClick = { permissionLauncher.launch(Manifest.permission.READ_CALENDAR) }) {
                    Text(stringResource(R.string.calendar_allow))
                }
            }
            }
            loadError?.let { Text("${stringResource(R.string.calendar_error)}: $it", color = MaterialTheme.colorScheme.error) }
            Row(verticalAlignment = Alignment.CenterVertically) {
                when {
                    davSyncing -> Text(stringResource(R.string.calendar_syncing), color = MaterialTheme.colorScheme.primary)
                    davSyncError != null -> Text(
                        "DAV同期に失敗しました: $davSyncError",
                        modifier = Modifier.weight(1f),
                        color = MaterialTheme.colorScheme.error,
                    )
                    else -> Box(Modifier.weight(1f))
                }
                if (showCalendarFetchLogs) {
                    TextButton(onClick = { showDavLogs = true }) { Text(stringResource(R.string.calendar_fetch_logs)) }
                }
            }
            if (pageData.calendars.isEmpty()) {
                Text(stringResource(R.string.calendar_no_calendars), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Box(
                modifier = Modifier.weight(1f).calendarSwipeNavigation(viewMode, selectedDate, ::navigateCalendarBySwipe),
            ) {
                val visibleEvents = remember(calendarFilteredEvents, selectedDate) {
                    eventsForDate(calendarFilteredEvents, selectedDate)
                }
                if (viewMode == CalendarViewMode.DAY) {
                    CalendarDaySchedule(
                        date = selectedDate,
                        events = visibleEvents,
                        calendars = calendarNames,
                        colorOverrides = colorOverrides,
                        allDayLabel = calendarAllDayLabel,
                        untitledLabel = calendarUntitledLabel,
                    )
                } else if (visibleEvents.isEmpty()) {
                    Text(
                        stringResource(R.string.calendar_no_events),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    LazyColumn {
                        items(items = visibleEvents, key = CalendarEvent::key, contentType = { "event" }) { event ->
                    val calendar = calendarNames[event.calendarId]
                    val eventTime = if (event.allDay) {
                        calendarAllDayLabel
                    } else {
                        val formatter = DateTimeFormatter.ofPattern("HH:mm")
                        "${Instant.ofEpochMilli(event.begin).atZone(ZoneId.systemDefault()).format(formatter)} – " +
                            Instant.ofEpochMilli(event.end).atZone(ZoneId.systemDefault()).format(formatter)
                    }
                    val isReminderSet = event.key in reminderKeys
                    ListItem(
                        leadingContent = {
                            Box(
                                Modifier.size(12.dp).background(
                                    Color(calendarColor(event, calendarNames, colorOverrides)),
                                    CircleShape,
                                ),
                            )
                        },
                        headlineContent = {
                            Text(event.title.ifBlank { calendarUntitledLabel })
                        },
                        supportingContent = {
                            Column {
                                Text(eventTime)
                                Text(calendar?.name.orEmpty(), color = MaterialTheme.colorScheme.onSurfaceVariant)
                                event.location?.takeIf(String::isNotBlank)?.let { Text(it) }
                            }
                        },
                        trailingContent = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = {
                                        openEventEditor(event)
                                    }
                                ) {
                                    Icon(Icons.Filled.Edit, contentDescription = stringResource(R.string.calendar_edit_event))
                                }
                                TextButton(
                                    onClick = {
                                        if (isReminderSet) {
                                            CalendarReminderScheduler.cancel(context, event.key)
                                            reminderKeys = CalendarReminderScheduler.scheduledKeys(context)
                                        } else if (
                                            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
                                            android.content.pm.PackageManager.PERMISSION_GRANTED
                                        ) {
                                            pendingReminderEvent = event
                                            reminderPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                        } else if (CalendarReminderScheduler.schedule(context, event)) {
                                            reminderKeys = CalendarReminderScheduler.scheduledKeys(context)
                                        } else {
                                            Toast.makeText(
                                                context,
                                                context.getString(R.string.calendar_reminder_past),
                                                Toast.LENGTH_SHORT,
                                            ).show()
                                        }
                                    },
                                ) {
                                    Icon(
                                        if (isReminderSet) Icons.Filled.NotificationsActive else Icons.Filled.Notifications,
                                        contentDescription = null,
                                    )
                                    Text(
                                        stringResource(
                                            if (isReminderSet) R.string.calendar_reminder_cancel
                                            else R.string.calendar_remind,
                                        ),
                                    )
                                }
                            }
                        },
                    )
                        }
                    }
                }
            }
        }
    }
    editingEvent?.let { event ->
        EventEditDialog(
            event = event,
            isNew = event.isNew,
            saving = eventEditSaving,
            error = eventEditError,
            onDismiss = { if (!eventEditSaving) editingEvent = null },
            onSave = { title, location, start, end, allDay ->
                coroutineScope.launch {
                    eventEditSaving = true
                    eventEditError = null
                    try {
                        if (event.davAccountId != null) {
                            val account = davAccounts.firstOrNull { it.id == event.davAccountId }
                                ?: error("DAVアカウントが見つかりません。")
                            if (event.isNew) {
                                val calendarUrl = event.davCalendarUrl ?: error("保存先のDAVカレンダーが見つかりません。")
                                val storedCalendar = storedDavCalendars.firstOrNull {
                                    it.accountId == event.davAccountId && it.calendarUrl == calendarUrl
                                } ?: error("保存先のDAVカレンダーが見つかりません。再同期してください。")
                                withContext(Dispatchers.IO) {
                                    davSyncRepository.createEvent(
                                        account, storedCalendar, title, location, start, end, allDay,
                                    )
                                }
                            } else {
                                val storedEvent = storedDavEvents.firstOrNull {
                                    it.accountId == event.davAccountId &&
                                        it.eventUrl == event.davEventUrl &&
                                        it.startEpochMillis == event.begin
                                } ?: error("編集対象の予定が見つかりません。カレンダーを再同期してください。")
                                withContext(Dispatchers.IO) {
                                    davSyncRepository.updateEvent(account, storedEvent, title, location, start, end, allDay)
                                }
                            }
                        } else {
                            withContext(Dispatchers.IO) {
                                saveDeviceCalendarEvent(context, event, title, location, start, end, allDay)
                            }
                        }
                        if (event.key in reminderKeys) {
                            CalendarReminderScheduler.cancel(context, event.key)
                            reminderKeys = CalendarReminderScheduler.scheduledKeys(context)
                        }
                        editingEvent = null
                        refreshToken++
                        CalendarWidgetProvider.requestUpdate(context)
                    } catch (exception: Exception) {
                        eventEditError = context.getString(
                            R.string.calendar_event_save_error,
                            exception.message.orEmpty(),
                        )
                    } finally {
                        eventEditSaving = false
                    }
                }
            },
        )
    }
    if (showEventCalendarPicker) {
        AlertDialog(
            onDismissRequest = { showEventCalendarPicker = false },
            title = { Text(stringResource(R.string.calendar_choose_event_calendar)) },
            text = {
                if (pageData.calendars.isEmpty()) {
                    Text(stringResource(R.string.calendar_no_calendars))
                } else {
                    Column(
                        modifier = Modifier.heightIn(max = 440.dp).verticalScroll(rememberScrollState()),
                    ) {
                        pageData.calendars.forEach { calendar ->
                            TextButton(
                                onClick = {
                                    showEventCalendarPicker = false
                                    openNewEventEditor(calendar)
                                },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(Modifier.fillMaxWidth()) {
                                    Text(calendar.name)
                                    Text(calendar.accountName, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showEventCalendarPicker = false }) {
                    Text(stringResource(R.string.compose_cancel))
                }
            },
        )
    }
    if (showCalendarSelection) {
        val allCalendarIds = pageData.calendars.map(DeviceCalendar::id).toSet()
        AlertDialog(
            onDismissRequest = { showCalendarSelection = false },
            title = { Text(stringResource(R.string.calendar_choose_calendars)) },
            text = {
                Column(
                    modifier = Modifier.heightIn(max = 440.dp).verticalScroll(rememberScrollState()),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = selectedCalendarIds == null || selectedCalendarIds.orEmpty().containsAll(allCalendarIds),
                            onCheckedChange = { checked ->
                                selectedCalendarIds = if (checked) null else emptySet()
                                saveVisibleCalendarIds(context.applicationContext, selectedCalendarIds)
                            },
                        )
                        Text(stringResource(R.string.calendar_all))
                    }
                    pageData.calendars.forEach { calendar ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = selectedCalendarIds == null || calendar.id in selectedCalendarIds.orEmpty(),
                                onCheckedChange = { checked ->
                                    selectedCalendarIds = when {
                                        selectedCalendarIds == null && checked -> null
                                        selectedCalendarIds == null -> allCalendarIds - calendar.id
                                        checked -> selectedCalendarIds.orEmpty() + calendar.id
                                        else -> selectedCalendarIds.orEmpty() - calendar.id
                                    }
                                    saveVisibleCalendarIds(context.applicationContext, selectedCalendarIds)
                                },
                            )
                            Column(Modifier.weight(1f)) {
                                Text(calendar.name)
                                Text(calendar.accountName, style = MaterialTheme.typography.bodySmall)
                            }
                            IconButton(onClick = {
                                showCalendarSelection = false
                                calendarToDelete = calendar
                            }) {
                                Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.calendar_delete))
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showCalendarSelection = false }) { Text(stringResource(R.string.compose_cancel)) }
            },
        )
    }
    calendarToDelete?.let { calendar ->
        AlertDialog(
            onDismissRequest = { calendarToDelete = null },
            title = { Text(stringResource(R.string.calendar_delete_title)) },
            text = { Text(stringResource(R.string.calendar_delete_body, calendar.name)) },
            confirmButton = {
                TextButton(onClick = {
                    calendarToDelete = null
                    val isDavCalendar = calendar.davAccountId != null
                    val delete: () -> Unit = {
                        coroutineScope.launch {
                            runCatching { performCalendarDelete(calendar) }
                                .onFailure { Toast.makeText(context, it.message.orEmpty(), Toast.LENGTH_LONG).show() }
                        }
                        Unit
                    }
                    if (isDavCalendar) delete() else withWriteCalendarPermission(delete)
                }) { Text(stringResource(R.string.calendar_delete)) }
            },
            dismissButton = {
                TextButton(onClick = { calendarToDelete = null }) { Text(stringResource(R.string.compose_cancel)) }
            },
        )
    }
    if (showCalendarColors) {
        AlertDialog(
            onDismissRequest = { showCalendarColors = false },
            title = { Text(stringResource(R.string.calendar_colors)) },
            text = {
                Column(
                    modifier = Modifier.heightIn(max = 440.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (showCustomColorPicker) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            RainbowColorPicker(
                                selectedColor = customColorSelection,
                                onColorSelected = { customColorSelection = it },
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TextButton(onClick = { showCustomColorPicker = false }) {
                                    Text(stringResource(R.string.compose_cancel))
                                }
                                Button(
                                    onClick = {
                                        customColors = (customColors + customColorSelection.toArgb()).distinct()
                                        context.getSharedPreferences("calendar_colors", android.content.Context.MODE_PRIVATE)
                                            .edit().putStringSet(
                                                "custom_palette",
                                                customColors.map { "#%08X".format(Locale.ROOT, it) }.toSet(),
                                            ).apply()
                                        showCustomColorPicker = false
                                    },
                                    enabled = customColorSelection.toArgb() !in customColors,
                                ) {
                                    Text(stringResource(R.string.calendar_add_custom_color))
                                }
                            }
                        }
                    } else {
                        TextButton(onClick = { showCustomColorPicker = true }) { Text(stringResource(R.string.calendar_add_custom_color)) }
                    }
                    val paletteArgb = (calendarPalette.map { it.toArgb() } + customColors).distinct()
                    pageData.calendars.forEach { calendar ->
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("${calendar.name} · ${calendar.accountName}")
                            paletteArgb.chunked(4).forEach { paletteRow ->
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    paletteRow.forEach { colorArgb ->
                                        val isSelectedColor =
                                            (colorOverrides[calendar.id] ?: calendar.color) == colorArgb
                                        IconButton(
                                            onClick = {
                                                colorOverrides = colorOverrides + (calendar.id to colorArgb)
                                                context.getSharedPreferences("calendar_colors", android.content.Context.MODE_PRIVATE)
                                                    .edit().putInt(calendar.id.toString(), colorArgb).apply()
                                            },
                                            modifier = Modifier.size(36.dp),
                                        ) {
                                            Box(
                                                Modifier.size(22.dp).background(Color(colorArgb), CircleShape).border(
                                                    width = if (isSelectedColor) 2.dp else 0.dp,
                                                    color = if (isSelectedColor) MaterialTheme.colorScheme.onSurface
                                                    else Color.Transparent,
                                                    shape = CircleShape,
                                                ),
                                            )
                                        }
                                    }
                                }
                            }
                            TextButton(
                                onClick = {
                                    colorOverrides = colorOverrides - calendar.id
                                    context.getSharedPreferences("calendar_colors", android.content.Context.MODE_PRIVATE)
                                        .edit().remove(calendar.id.toString()).apply()
                                },
                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                            ) {
                                Text(stringResource(R.string.calendar_color_default))
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showCalendarColors = false }) { Text(stringResource(R.string.compose_cancel)) }
            },
        )
    }
    if (showPermissionRationale) {
        AlertDialog(
            onDismissRequest = { showPermissionRationale = false },
            title = { Text(stringResource(R.string.calendar_permission_title)) },
            text = { Text(stringResource(R.string.calendar_permission_body)) },
            confirmButton = {
                TextButton(onClick = {
                    showPermissionRationale = false
                    permissionLauncher.launch(Manifest.permission.READ_CALENDAR)
                }) { Text(stringResource(R.string.calendar_allow)) }
            },
            dismissButton = {
                TextButton(onClick = { showPermissionRationale = false }) { Text(stringResource(R.string.compose_cancel)) }
            },
        )
    }
    if (showDavLogs && showCalendarFetchLogs) {
        AlertDialog(
            onDismissRequest = { showDavLogs = false },
            title = { Text(stringResource(R.string.calendar_logs_title)) },
            text = {
                Column(
                    modifier = Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        "このログは端末内の一時記録です。応答抜粋にサーバー情報が含まれる場合があります。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (davLogs.isEmpty()) {
                        Text(stringResource(R.string.calendar_logs_empty))
                    } else {
                        SelectionContainer {
                            Text(davLogs.joinToString("\n"), style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showDavLogs = false }) { Text(stringResource(R.string.common_close)) }
            },
            dismissButton = {
                TextButton(
                    onClick = { davSyncRepository.clearDiagnosticLogs() },
                    enabled = davLogs.isNotEmpty(),
                ) { Text(stringResource(R.string.common_clear)) }
            },
        )
    }
}

@Composable
private fun CalendarMonthGrid(
    displayedDate: LocalDate,
    events: List<CalendarEvent>,
    calendars: Map<Long, DeviceCalendar>,
    colorOverrides: Map<Long, Int>,
    weekStart: java.time.DayOfWeek,
    compact: Boolean,
    showEventNames: Boolean,
    untitledLabel: String,
    onDateSelected: (LocalDate) -> Unit,
    onSwipe: (Boolean) -> Unit,
) {
    val month = YearMonth.from(displayedDate)
    val firstDay = month.atDay(1)
    val days = buildList<LocalDate?> {
        repeat(calendarLeadingDays(firstDay, weekStart)) { add(null) }
        for (day in 1..month.lengthOfMonth()) add(month.atDay(day))
        while (size % 7 != 0) add(null)
    }
    val rowHeight = if (compact) 44 else 56
    val eventsByDate = remember(events, days) {
        days.filterNotNull().associateWith { date -> eventsForDate(events, date) }
    }
    LazyVerticalGrid(
        columns = GridCells.Fixed(7),
        modifier = Modifier.fillMaxWidth().height(((rowHeight + 2) * (days.size / 7)).dp)
            .calendarSwipeNavigation(CalendarViewMode.MONTH, displayedDate, onSwipe),
        userScrollEnabled = false,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
        contentPadding = PaddingValues(0.dp),
    ) {
        itemsIndexed(
            items = days,
            key = { index, date -> date?.toEpochDay() ?: (Long.MIN_VALUE + index) },
            contentType = { _, date -> if (date == null) "empty_day" else "calendar_day" },
        ) { _, date ->
            if (date == null) {
                Box(Modifier.height(rowHeight.dp))
            } else {
                val dayEvents = eventsByDate[date].orEmpty()
                Column(
                    modifier = Modifier.fillMaxWidth().height(rowHeight.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(
                            if (date == displayedDate) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surface,
                        )
                        .clickable { onDateSelected(date) }
                        .padding(horizontal = 3.dp, vertical = 2.dp),
                    verticalArrangement = Arrangement.spacedBy(1.dp),
                ) {
                    Text(
                        date.dayOfMonth.toString(),
                        color = if (date == displayedDate) MaterialTheme.colorScheme.onPrimaryContainer
                        else MaterialTheme.colorScheme.onSurface,
                        fontWeight = if (date == displayedDate) FontWeight.Bold else FontWeight.Normal,
                        style = MaterialTheme.typography.labelMedium,
                    )
                    if (compact || !showEventNames) {
                        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            dayEvents.take(5).forEach { event ->
                                Box(
                                    Modifier.size(5.dp).background(
                                        Color(calendarColor(event, calendars, colorOverrides)),
                                        CircleShape,
                                    ),
                                )
                            }
                        }
                    } else {
                        dayEvents.take(2).forEach { event ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    Modifier.padding(end = 2.dp).size(5.dp).background(
                                        Color(calendarColor(event, calendars, colorOverrides)),
                                        CircleShape,
                                    ),
                                )
                                Text(
                                    event.title.ifBlank { untitledLabel },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CalendarYearGrid(
    displayedDate: LocalDate,
    events: List<CalendarEvent>,
    locale: Locale,
    onMonthSelected: (LocalDate) -> Unit,
    onSwipe: (Boolean) -> Unit,
) {
    val eventsByMonth = remember(events, displayedDate.year) {
        (1..12).associateWith { monthNumber ->
            val yearMonth = YearMonth.of(displayedDate.year, monthNumber)
            events.filter { event ->
                (1..yearMonth.lengthOfMonth()).any { day -> eventOccursOnDate(event, yearMonth.atDay(day)) }
            }
        }
    }
    LazyVerticalGrid(
        columns = GridCells.Fixed(3),
        modifier = Modifier.fillMaxWidth().height(300.dp)
            .calendarSwipeNavigation(CalendarViewMode.YEAR, displayedDate, onSwipe),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        userScrollEnabled = false,
    ) {
        items(items = (1..12).toList(), key = { it }, contentType = { "calendar_month" }) { monthNumber ->
            val yearMonth = YearMonth.of(displayedDate.year, monthNumber)
            val monthEvents = eventsByMonth[monthNumber].orEmpty()
            OutlinedButton(
                onClick = { onMonthSelected(yearMonth.atDay(1)) },
                modifier = Modifier.height(68.dp),
                contentPadding = PaddingValues(4.dp),
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(yearMonth.month.getDisplayName(TextStyle.SHORT, locale))
                    if (monthEvents.isNotEmpty()) {
                        Text(
                            stringResource(R.string.calendar_event_count, monthEvents.size),
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RainbowColorPicker(
    selectedColor: Color,
    onColorSelected: (Color) -> Unit,
) {
    val rainbow = listOf(
        Color.Red,
        Color.Magenta,
        Color.Blue,
        Color.Cyan,
        Color.Green,
        Color.Yellow,
        Color.Red,
    )
    val surfaceColor = MaterialTheme.colorScheme.surface
    Box(modifier = Modifier.size(176.dp), contentAlignment = Alignment.Center) {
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
            drawCircle(
                brush = Brush.sweepGradient(rainbow, center = Offset(size.width / 2f, size.height / 2f)),
                radius = size.minDimension / 2f,
            )
            drawCircle(
                color = surfaceColor,
                radius = size.minDimension * 0.30f,
            )
        }
        Box(
            modifier = Modifier.size(42.dp)
                .clip(CircleShape)
                .background(selectedColor)
                .border(2.dp, MaterialTheme.colorScheme.outline, CircleShape),
        )
    }
}

@Composable
private fun CalendarDaySchedule(
    date: LocalDate,
    events: List<CalendarEvent>,
    calendars: Map<Long, DeviceCalendar>,
    colorOverrides: Map<Long, Int>,
    allDayLabel: String,
    untitledLabel: String,
) {
    val zone = ZoneId.systemDefault()
    val dayStart = date.atStartOfDay(zone).toInstant().toEpochMilli()
    val allDayEvents = events.filter(CalendarEvent::allDay)
    val timedEvents = events.filterNot(CalendarEvent::allDay)
    val eventsByHour = remember(timedEvents, date, dayStart) {
        buildMap<Int, MutableList<CalendarEvent>> {
            timedEvents.forEach { event ->
                val hour = if (event.begin < dayStart) 0 else Instant.ofEpochMilli(event.begin).atZone(zone).hour
                getOrPut(hour) { mutableListOf() }.add(event)
            }
        }
    }
    val today = LocalDate.now(zone)
    val centerHour = if (date == today) LocalTime.now(zone).hour else 12
    val listState = rememberLazyListState()
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val hourRowsAboveCenter = (maxHeight / 56.dp).toInt() / 2
        LaunchedEffect(date, allDayEvents.size, hourRowsAboveCenter) {
            val firstVisibleHour = (centerHour - hourRowsAboveCenter).coerceAtLeast(0)
            listState.scrollToItem(firstVisibleHour + if (allDayEvents.isNotEmpty()) 1 else 0)
        }
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(2.dp),
        contentPadding = PaddingValues(bottom = 16.dp),
    ) {
        if (allDayEvents.isNotEmpty()) {
            item(key = "all_day", contentType = "all_day") {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(allDayLabel, style = MaterialTheme.typography.labelLarge)
                    allDayEvents.forEach { event ->
                        DayScheduleEvent(event, calendars, colorOverrides, untitledLabel, allDayLabel)
                    }
                }
            }
        }
        items(count = 24, key = { it }, contentType = { "hour" }) { hour ->
            val slotEvents = eventsByHour[hour].orEmpty()
            Row(modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Text(
                    text = "%02d:00".format(Locale.ROOT, hour),
                    modifier = Modifier.width(58.dp).padding(top = 8.dp),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (slotEvents.isEmpty()) {
                        Box(
                            Modifier.fillMaxWidth().padding(top = 12.dp).height(1.dp)
                                .background(MaterialTheme.colorScheme.outlineVariant),
                        )
                    } else {
                        slotEvents.forEach { event ->
                            DayScheduleEvent(event, calendars, colorOverrides, untitledLabel, null)
                        }
                    }
                }
            }
        }
    }
    }
}

@Composable
private fun DayScheduleEvent(
    event: CalendarEvent,
    calendars: Map<Long, DeviceCalendar>,
    colorOverrides: Map<Long, Int>,
    untitledLabel: String,
    allDayLabel: String?,
) {
    val formatter = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT)
    val eventTime = if (event.allDay) {
        allDayLabel.orEmpty()
    } else {
        val start = Instant.ofEpochMilli(event.begin).atZone(ZoneId.systemDefault()).format(formatter)
        val end = Instant.ofEpochMilli(event.end).atZone(ZoneId.systemDefault()).format(formatter)
        "$start – $end"
    }
    Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 7.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(8.dp).background(Color(calendarColor(event, calendars, colorOverrides)), CircleShape))
            Column {
                Text(event.title.ifBlank { untitledLabel }, style = MaterialTheme.typography.bodyMedium)
                Text(eventTime, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun EventEditDialog(
    event: CalendarEvent,
    isNew: Boolean,
    saving: Boolean,
    error: String?,
    onDismiss: () -> Unit,
    onSave: (title: String, location: String?, startMillis: Long, endMillis: Long, allDay: Boolean) -> Unit,
) {
    var title by rememberSaveable(event.key) { mutableStateOf(event.title) }
    var location by rememberSaveable(event.key) { mutableStateOf(event.location.orEmpty()) }
    var allDay by rememberSaveable(event.key) { mutableStateOf(event.allDay) }
    var startDate by rememberSaveable(event.key) {
        mutableStateOf(eventEditorDate(event.begin, event.allDay).filter(Char::isDigit))
    }
    var endDate by rememberSaveable(event.key) {
        mutableStateOf(eventEditorDate(if (event.allDay) event.end - 1 else event.end, event.allDay).filter(Char::isDigit))
    }
    var startTime by rememberSaveable(event.key) { mutableStateOf(eventEditorTime(event.begin).filter(Char::isDigit)) }
    var endTime by rememberSaveable(event.key) { mutableStateOf(eventEditorTime(event.end).filter(Char::isDigit)) }
    var validationError by remember(event.key) { mutableStateOf<String?>(null) }
    val invalidTimeMessage = stringResource(R.string.calendar_event_invalid_time)
    val titleRequiredMessage = stringResource(R.string.calendar_event_title_required)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(stringResource(if (isNew) R.string.calendar_add_event else R.string.calendar_edit_event))
        },
        text = {
            Column(
                modifier = Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text(stringResource(R.string.calendar_event_title)) },
                    singleLine = true,
                )
                OutlinedTextField(
                    value = location,
                    onValueChange = { location = it },
                    label = { Text(stringResource(R.string.calendar_event_location)) },
                    singleLine = true,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.calendar_all_day), modifier = Modifier.weight(1f))
                    Switch(checked = allDay, onCheckedChange = { allDay = it })
                }
                OutlinedTextField(
                    value = startDate,
                    onValueChange = { startDate = it.filter(Char::isDigit).take(8) },
                    label = { Text(stringResource(R.string.calendar_event_start_date)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    visualTransformation = NumericSeparatorTransformation(listOf(4, 6), '-'),
                )
                OutlinedTextField(
                    value = endDate,
                    onValueChange = { endDate = it.filter(Char::isDigit).take(8) },
                    label = { Text(stringResource(R.string.calendar_event_end_date)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    visualTransformation = NumericSeparatorTransformation(listOf(4, 6), '-'),
                )
                if (!allDay) {
                    OutlinedTextField(
                        value = startTime,
                        onValueChange = { startTime = it.filter(Char::isDigit).take(4) },
                        label = { Text(stringResource(R.string.calendar_event_start_time)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        visualTransformation = NumericSeparatorTransformation(listOf(2), ':'),
                    )
                    OutlinedTextField(
                        value = endTime,
                        onValueChange = { endTime = it.filter(Char::isDigit).take(4) },
                        label = { Text(stringResource(R.string.calendar_event_end_time)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        visualTransformation = NumericSeparatorTransformation(listOf(2), ':'),
                    )
                }
                (validationError ?: error)?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !saving,
                onClick = {
                    try {
                        if (title.isBlank()) {
                            validationError = titleRequiredMessage
                            return@TextButton
                        }
                        val firstDate = LocalDate.parse(startDate, DateTimeFormatter.BASIC_ISO_DATE)
                        val lastDate = LocalDate.parse(endDate, DateTimeFormatter.BASIC_ISO_DATE)
                        val zone = ZoneId.systemDefault()
                        val startMillis = if (allDay) {
                            firstDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
                        } else {
                            firstDate.atTime(LocalTime.parse(startTime, DateTimeFormatter.ofPattern("HHmm")))
                                .atZone(zone).toInstant().toEpochMilli()
                        }
                        val endMillis = if (allDay) {
                            lastDate.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
                        } else {
                            lastDate.atTime(LocalTime.parse(endTime, DateTimeFormatter.ofPattern("HHmm")))
                                .atZone(zone).toInstant().toEpochMilli()
                        }
                        require(endMillis > startMillis)
                        validationError = null
                        onSave(title, location.takeIf(String::isNotBlank), startMillis, endMillis, allDay)
                    } catch (_: Exception) {
                        validationError = invalidTimeMessage
                    }
                },
            ) {
                Text(
                    stringResource(
                        when {
                            saving -> R.string.compose_sending
                            isNew -> R.string.calendar_create_event
                            else -> R.string.calendar_save_event
                        },
                    ),
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !saving) { Text(stringResource(R.string.compose_cancel)) }
        },
    )
}

private fun eventEditorDate(epochMillis: Long, allDay: Boolean): String =
    Instant.ofEpochMilli(epochMillis).atZone(if (allDay) ZoneOffset.UTC else ZoneId.systemDefault())
        .toLocalDate().toString()

private fun eventEditorTime(epochMillis: Long): String =
    Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("HHmm"))

private class NumericSeparatorTransformation(
    private val separatorAfterDigits: List<Int>,
    private val separator: Char,
) : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val source = text.text
        val transformed = buildString {
            source.forEachIndexed { index, character ->
                if (index in separatorAfterDigits) append(separator)
                append(character)
            }
        }
        val separatorPositions = separatorAfterDigits.mapIndexed { index, position -> position + index }
        val offsetMapping = object : OffsetMapping {
            override fun originalToTransformed(offset: Int): Int {
                val safeOffset = offset.coerceIn(0, source.length)
                return safeOffset + separatorAfterDigits.count { it <= safeOffset && it < source.length }
            }

            override fun transformedToOriginal(offset: Int): Int {
                val safeOffset = offset.coerceIn(0, transformed.length)
                return (safeOffset - separatorPositions.count { safeOffset > it }).coerceIn(0, source.length)
            }
        }
        return TransformedText(AnnotatedString(transformed), offsetMapping)
    }
}

private fun saveDeviceCalendarEvent(
    context: android.content.Context,
    event: CalendarEvent,
    title: String,
    location: String?,
    startEpochMillis: Long,
    endEpochMillis: Long,
    allDay: Boolean,
) {
    require(title.isNotBlank()) { "予定のタイトルを入力してください。" }
    require(endEpochMillis > startEpochMillis) { "終了時刻は開始時刻より後にしてください。" }
    val timezone = if (allDay) "UTC" else ZoneId.systemDefault().id
    val values = ContentValues().apply {
        put(CalendarContract.Events.CALENDAR_ID, event.calendarId)
        put(CalendarContract.Events.TITLE, title)
        put(CalendarContract.Events.EVENT_LOCATION, location)
        put(CalendarContract.Events.DTSTART, startEpochMillis)
        put(CalendarContract.Events.DTEND, endEpochMillis)
        put(CalendarContract.Events.EVENT_TIMEZONE, timezone)
        put(CalendarContract.Events.EVENT_END_TIMEZONE, timezone)
        put(CalendarContract.Events.ALL_DAY, if (allDay) 1 else 0)
    }
    if (event.isNew) {
        val insertedUri = context.contentResolver.insert(CalendarContract.Events.CONTENT_URI, values)
            ?: error("予定を追加できませんでした。")
        check(ContentUris.parseId(insertedUri) >= 0) { "予定を追加できませんでした。" }
    } else {
        values.remove(CalendarContract.Events.CALENDAR_ID)
        val updatedRows = context.contentResolver.update(
            ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, event.id),
            values,
            null,
            null,
        )
        check(updatedRows > 0) { "予定を更新できませんでした。" }
    }
}

private fun loadCalendarPage(context: android.content.Context, range: CalendarDateRange): CalendarPageData {
    val resolver = context.contentResolver
    val calendars = mutableListOf<DeviceCalendar>()
    resolver.query(
        CalendarContract.Calendars.CONTENT_URI,
        arrayOf(
            CalendarContract.Calendars._ID,
            CalendarContract.Calendars.CALENDAR_DISPLAY_NAME,
            CalendarContract.Calendars.ACCOUNT_NAME,
            CalendarContract.Calendars.CALENDAR_COLOR,
        ),
        "${CalendarContract.Calendars.VISIBLE} = 1",
        null,
        CalendarContract.Calendars.CALENDAR_DISPLAY_NAME + " COLLATE NOCASE ASC",
    )?.use { cursor ->
        val idIndex = cursor.getColumnIndexOrThrow(CalendarContract.Calendars._ID)
        val nameIndex = cursor.getColumnIndexOrThrow(CalendarContract.Calendars.CALENDAR_DISPLAY_NAME)
        val accountIndex = cursor.getColumnIndexOrThrow(CalendarContract.Calendars.ACCOUNT_NAME)
        val colorIndex = cursor.getColumnIndexOrThrow(CalendarContract.Calendars.CALENDAR_COLOR)
        while (cursor.moveToNext()) {
            calendars += DeviceCalendar(
                id = cursor.getLong(idIndex),
                name = cursor.getString(nameIndex).orEmpty(),
                accountName = cursor.getString(accountIndex).orEmpty(),
                color = if (cursor.isNull(colorIndex)) paletteColor(cursor.getLong(idIndex))
                else cursor.getInt(colorIndex),
            )
        }
    }
    val start = range.startInclusive.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
    val end = range.endExclusive.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
    val instancesUri = CalendarContract.Instances.CONTENT_URI.buildUpon().also { builder ->
        ContentUris.appendId(builder, start)
        ContentUris.appendId(builder, end)
    }.build()
    val events = mutableListOf<CalendarEvent>()
    resolver.query(
        instancesUri,
        arrayOf(
            CalendarContract.Instances.EVENT_ID,
            CalendarContract.Instances.CALENDAR_ID,
            CalendarContract.Instances.TITLE,
            CalendarContract.Instances.BEGIN,
            CalendarContract.Instances.END,
            CalendarContract.Instances.EVENT_LOCATION,
            CalendarContract.Instances.ALL_DAY,
        ),
        null,
        null,
        CalendarContract.Instances.BEGIN + " ASC",
    )?.use { cursor ->
        val eventIdIndex = cursor.getColumnIndexOrThrow(CalendarContract.Instances.EVENT_ID)
        val calendarIdIndex = cursor.getColumnIndexOrThrow(CalendarContract.Instances.CALENDAR_ID)
        val titleIndex = cursor.getColumnIndexOrThrow(CalendarContract.Instances.TITLE)
        val beginIndex = cursor.getColumnIndexOrThrow(CalendarContract.Instances.BEGIN)
        val endIndex = cursor.getColumnIndexOrThrow(CalendarContract.Instances.END)
        val locationIndex = cursor.getColumnIndexOrThrow(CalendarContract.Instances.EVENT_LOCATION)
        val allDayIndex = cursor.getColumnIndexOrThrow(CalendarContract.Instances.ALL_DAY)
        while (cursor.moveToNext()) {
            val eventId = cursor.getLong(eventIdIndex)
            events += CalendarEvent(
                key = "device:$eventId:${cursor.getLong(beginIndex)}",
                id = eventId,
                calendarId = cursor.getLong(calendarIdIndex),
                title = cursor.getString(titleIndex).orEmpty(),
                begin = cursor.getLong(beginIndex),
                end = cursor.getLong(endIndex),
                location = cursor.getString(locationIndex),
                allDay = cursor.getInt(allDayIndex) == 1,
            )
        }
    }
    return CalendarPageData(calendars, events)
}

