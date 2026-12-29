package top.shotaro.keel.widget

import android.Manifest
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.CalendarContract
import android.view.View
import android.widget.RemoteViews
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.first
import top.shotaro.keel.MainActivity
import top.shotaro.keel.OPEN_CALENDAR_EXTRA
import top.shotaro.keel.R
import top.shotaro.keel.data.local.KeelMailDatabase
import top.shotaro.keel.data.preferences.AppearanceSettingsStore
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

class CalendarWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, appWidgetIds: IntArray) {
        updateWidgets(context, manager, appWidgetIds)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_REFRESH) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, CalendarWidgetProvider::class.java))
            updateWidgets(context, manager, ids)
        }
    }

    private fun updateWidgets(context: Context, manager: AppWidgetManager, ids: IntArray) {
        if (ids.isEmpty()) return
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val now = System.currentTimeMillis()
                val events = buildList {
                    addAll(
                        KeelMailDatabase.getInstance(context).davDao().getUpcomingEvents(now, MAX_EVENTS)
                            .map { event ->
                                WidgetEvent(
                                    begin = event.startEpochMillis,
                                    title = event.title,
                                    allDay = event.allDay,
                                )
                            },
                    )
                    addAll(loadDeviceEvents(context, now))
                }.sortedBy(WidgetEvent::begin).distinctBy { it.begin to it.title }.take(MAX_EVENTS)
                val appearance = AppearanceSettingsStore(context).settings.first()
                val dateFormatter = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.SHORT)
                    .withLocale(Locale.getDefault()).withZone(ZoneId.systemDefault())
                val views = RemoteViews(context.packageName, R.layout.calendar_widget).apply {
                    setTextViewText(R.id.calendar_widget_title, context.getString(R.string.calendar_widget_title))
                    val rows = listOf(
                        R.id.calendar_widget_row_one,
                        R.id.calendar_widget_row_two,
                        R.id.calendar_widget_row_three,
                    )
                    rows.forEachIndexed { index, viewId ->
                        val event = events.getOrNull(index)
                        val text = event?.let {
                            val whenText = if (it.allDay) {
                                Instant.ofEpochMilli(it.begin).atZone(ZoneOffset.UTC)
                                    .toLocalDate().format(DateTimeFormatter.ofLocalizedDate(FormatStyle.SHORT).withLocale(Locale.getDefault()))
                            } else {
                                dateFormatter.format(Instant.ofEpochMilli(it.begin))
                            }
                            "$whenText · ${it.title.ifBlank { context.getString(R.string.calendar_untitled) }}"
                        } ?: if (index == 0) context.getString(R.string.calendar_widget_empty) else ""
                        setTextViewText(viewId, text)
                        setViewVisibility(viewId, if (event != null || index == 0) View.VISIBLE else View.GONE)
                    }
                    val openIntent = PendingIntent.getActivity(
                        context,
                        20,
                        Intent(context, MainActivity::class.java).putExtra(OPEN_CALENDAR_EXTRA, true),
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                    )
                    setOnClickPendingIntent(R.id.calendar_widget_content, openIntent)
                    val refreshIntent = PendingIntent.getBroadcast(
                        context,
                        21,
                        Intent(context, CalendarWidgetProvider::class.java).setAction(ACTION_REFRESH),
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                    )
                    setOnClickPendingIntent(R.id.calendar_widget_refresh, refreshIntent)
                }
                views.applyWidgetAppearance(
                    context = context,
                    rootId = R.id.calendar_widget_content,
                    titleId = R.id.calendar_widget_title,
                    refreshId = R.id.calendar_widget_refresh,
                    rowIds = listOf(
                        R.id.calendar_widget_row_one,
                        R.id.calendar_widget_row_two,
                        R.id.calendar_widget_row_three,
                    ),
                    style = appearance.widgetStyle,
                    isDark = widgetIsDarkMode(appearance.themeMode, widgetIsSystemDark(context)),
                )
                manager.updateAppWidget(ids, views)
            } catch (_: Exception) {
                // Keep the last rendered event list if calendar data is temporarily unavailable.
            } finally {
                pendingResult.finish()
            }
        }
    }

    private fun loadDeviceEvents(context: Context, now: Long): List<WidgetEvent> {
        if (
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR) !=
            PackageManager.PERMISSION_GRANTED
        ) return emptyList()
        val end = now + TimeUnitMillis.THIRTY_DAYS
        val uri = CalendarContract.Instances.CONTENT_URI.buildUpon().also { builder ->
            ContentUris.appendId(builder, now)
            ContentUris.appendId(builder, end)
        }.build()
        return runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(CalendarContract.Instances.BEGIN, CalendarContract.Instances.TITLE, CalendarContract.Instances.ALL_DAY),
                null,
                null,
                CalendarContract.Instances.BEGIN + " ASC",
            )?.use { cursor ->
                val beginIndex = cursor.getColumnIndexOrThrow(CalendarContract.Instances.BEGIN)
                val titleIndex = cursor.getColumnIndexOrThrow(CalendarContract.Instances.TITLE)
                val allDayIndex = cursor.getColumnIndexOrThrow(CalendarContract.Instances.ALL_DAY)
                buildList {
                    while (cursor.moveToNext()) {
                        add(
                            WidgetEvent(
                                begin = cursor.getLong(beginIndex),
                                title = cursor.getString(titleIndex).orEmpty(),
                                allDay = cursor.getInt(allDayIndex) == 1,
                            ),
                        )
                    }
                }
            }.orEmpty()
        }.getOrDefault(emptyList())
    }

    companion object {
        private const val ACTION_REFRESH = "top.shotaro.keel.action.REFRESH_CALENDAR_WIDGET"
        private const val MAX_EVENTS = 3

        fun requestUpdate(context: Context) {
            context.sendBroadcast(
                Intent(context, CalendarWidgetProvider::class.java).setAction(ACTION_REFRESH),
            )
        }
    }
}

private data class WidgetEvent(val begin: Long, val title: String, val allDay: Boolean)

private object TimeUnitMillis {
    const val THIRTY_DAYS = 30L * 24 * 60 * 60 * 1_000
}