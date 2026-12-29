package top.shotaro.keel.widget

import android.content.Context
import android.content.res.Configuration
import android.util.TypedValue
import android.widget.RemoteViews
import top.shotaro.keel.R
import top.shotaro.keel.data.preferences.AppThemeMode
import top.shotaro.keel.data.preferences.WidgetStyle

internal fun widgetIsDarkMode(themeMode: AppThemeMode, systemIsDark: Boolean): Boolean = when (themeMode) {
    AppThemeMode.SYSTEM -> systemIsDark
    AppThemeMode.LIGHT -> false
    AppThemeMode.DARK -> true
}

internal fun widgetIsSystemDark(context: Context): Boolean =
    context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES

internal fun RemoteViews.applyWidgetAppearance(
    context: Context,
    rootId: Int,
    titleId: Int,
    refreshId: Int,
    rowIds: List<Int>,
    style: WidgetStyle,
    isDark: Boolean,
) {
    val transparent = style == WidgetStyle.MINIMAL
    setInt(
        rootId,
        "setBackgroundResource",
        when {
            transparent -> android.R.color.transparent
            isDark -> R.drawable.widget_background_dark
            else -> R.drawable.mail_widget_background
        },
    )
    val primaryText = if (isDark) 0xFFE7EDF3.toInt() else 0xFF14344A.toInt()
    setTextColor(titleId, primaryText)
    setInt(
        refreshId,
        "setBackgroundResource",
        when {
            transparent -> android.R.color.transparent
            isDark -> R.drawable.widget_refresh_background_dark
            else -> R.drawable.widget_refresh_background
        },
    )
    setInt(refreshId, "setColorFilter", if (isDark) 0xFFD4E3EC.toInt() else 0xFF22536B.toInt())
    val rowBackground = when {
        transparent -> android.R.color.transparent
        isDark -> R.drawable.widget_row_background_dark
        else -> R.drawable.widget_row_background
    }
    val textSize = if (style == WidgetStyle.COMPACT) 11f else 13f
    val horizontalPadding = context.dp(if (style == WidgetStyle.COMPACT) 6 else 10)
    val verticalPadding = context.dp(if (style == WidgetStyle.COMPACT) 3 else 6)
    rowIds.forEach { rowId ->
        setInt(rowId, "setBackgroundResource", rowBackground)
        setTextColor(rowId, primaryText)
        setTextViewTextSize(rowId, TypedValue.COMPLEX_UNIT_SP, textSize)
        setViewPadding(rowId, horizontalPadding, verticalPadding, horizontalPadding, verticalPadding)
    }
}

private fun Context.dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()