package top.shotaro.keel.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.first
import top.shotaro.keel.MainActivity
import top.shotaro.keel.R
import top.shotaro.keel.data.local.KeelMailDatabase
import top.shotaro.keel.data.preferences.AppearanceSettingsStore

class MailWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, appWidgetIds: IntArray) {
        updateWidgets(context, manager, appWidgetIds)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_REFRESH) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, MailWidgetProvider::class.java))
            updateWidgets(context, manager, ids)
        }
    }

    private fun updateWidgets(context: Context, manager: AppWidgetManager, ids: IntArray) {
        if (ids.isEmpty()) return
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val messages = KeelMailDatabase.getInstance(context).emailDao().getLatestMessages(3)
                val appearance = AppearanceSettingsStore(context).settings.first()
                val views = RemoteViews(context.packageName, R.layout.mail_widget).apply {
                    setTextViewText(R.id.widget_title, context.getString(R.string.widget_title))
                    val rows = listOf(R.id.widget_row_one, R.id.widget_row_two, R.id.widget_row_three)
                    rows.forEachIndexed { index, viewId ->
                        val message = messages.getOrNull(index)
                        val text = message?.let {
                            val sender = it.senderName?.takeIf(String::isNotBlank) ?: it.senderAddress
                            "$sender · ${it.subject.ifBlank { context.getString(R.string.compose_subject) }}"
                        } ?: if (index == 0) context.getString(R.string.widget_no_messages) else ""
                        setTextViewText(viewId, text)
                        setViewVisibility(viewId, if (message != null || index == 0) View.VISIBLE else View.GONE)
                    }
                    val openIntent = PendingIntent.getActivity(
                        context,
                        0,
                        Intent(context, MainActivity::class.java),
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                    )
                    setOnClickPendingIntent(R.id.widget_content, openIntent)
                    val refreshIntent = PendingIntent.getBroadcast(
                        context,
                        1,
                        Intent(context, MailWidgetProvider::class.java).setAction(ACTION_REFRESH),
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                    )
                    setOnClickPendingIntent(R.id.widget_refresh, refreshIntent)
                }
                views.applyWidgetAppearance(
                    context = context,
                    rootId = R.id.widget_content,
                    titleId = R.id.widget_title,
                    refreshId = R.id.widget_refresh,
                    rowIds = listOf(R.id.widget_row_one, R.id.widget_row_two, R.id.widget_row_three),
                    style = appearance.widgetStyle,
                    isDark = widgetIsDarkMode(appearance.themeMode, widgetIsSystemDark(context)),
                )
                manager.updateAppWidget(ids, views)
            } catch (_: Exception) {
                // Keep previous widget content if database lookup fails transiently.
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        private const val ACTION_REFRESH = "top.shotaro.keel.action.REFRESH_MAIL_WIDGET"

        fun requestUpdate(context: Context) {
            context.sendBroadcast(
                Intent(context, MailWidgetProvider::class.java).setAction(ACTION_REFRESH),
            )
        }
    }
}
