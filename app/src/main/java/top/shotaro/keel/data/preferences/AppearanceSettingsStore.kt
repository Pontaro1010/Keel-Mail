package top.shotaro.keel.data.preferences

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.appearanceSettingsDataStore by preferencesDataStore(name = "appearance_settings")

enum class AppThemeMode { SYSTEM, LIGHT, DARK }
enum class AccentPalette { BLUE, GREEN, PURPLE, AMBER }
enum class AppLanguage(val localeTag: String) {
    SYSTEM(""), JAPANESE("ja"), ENGLISH("en"), SIMPLIFIED_CHINESE("zh-CN"),
    KOREAN("ko"), SPANISH("es"),
}
enum class ComposeTextColor { DEFAULT, BLUE, GREEN, PURPLE, RED }
enum class DateFormatMode { RELATIVE, SHORT, FULL_24H, FULL_12H }
enum class ListDensity { COMPACT, NORMAL, WIDE }
enum class WidgetStyle { CARDS, MINIMAL, COMPACT }

data class AppearanceSettings(
    val themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    val accentPalette: AccentPalette = AccentPalette.BLUE,
    val language: AppLanguage = AppLanguage.SYSTEM,
    val dynamicColors: Boolean = true,
    val pureBlackBackground: Boolean = false,
    val listTextSizeSp: Int = 16,
    val subjectTextSizeSp: Int = 16,
    val snippetTextSizeSp: Int = 13,
    val timestampTextSizeSp: Int = 11,
    val messageBodyTextSizeSp: Int = 16,
    val messageHeaderTextSizeSp: Int = 16,
    val composeTextSizeSp: Int = 16,
    val composeLineHeightSp: Int = 24,
    val listVerticalSpacingDp: Int = 8,
    val listHorizontalPaddingDp: Int = 16,
    val messageBodyPaddingDp: Int = 20,
    val senderAvatarSizeDp: Int = 42,
    val showMessageSnippet: Boolean = true,
    val showSenderAvatar: Boolean = true,
    val showSenderEmail: Boolean = false,
    val showReceivedDate: Boolean = true,
    val showListDividers: Boolean = true,
    val newestFirst: Boolean = true,
    val composeTextColor: ComposeTextColor = ComposeTextColor.DEFAULT,
    val dateFormatMode: DateFormatMode = DateFormatMode.SHORT,
    val listDensity: ListDensity = ListDensity.NORMAL,
    val snippetMaxLines: Int = 1,
    val boldUnreadSubject: Boolean = true,
    val showAccountBadgeInUnified: Boolean = true,
    val useMonospaceInMessageBody: Boolean = false,
    val collapseQuotedText: Boolean = true,
    val widgetStyle: WidgetStyle = WidgetStyle.CARDS,
) {
    fun validate() {
        require(listTextSizeSp in 12..22)
        require(subjectTextSizeSp in 12..24)
        require(snippetTextSizeSp in 10..20)
        require(timestampTextSizeSp in 9..16)
        require(messageBodyTextSizeSp in 14..28)
        require(messageHeaderTextSizeSp in 12..24)
        require(composeTextSizeSp in 12..28)
        require(composeLineHeightSp in 16..40)
        require(listVerticalSpacingDp in 0..32)
        require(listHorizontalPaddingDp in 0..32)
        require(messageBodyPaddingDp in 0..40)
        require(senderAvatarSizeDp in 28..64)
        require(snippetMaxLines in 1..3)
    }

    fun withListDensityPreset(density: ListDensity): AppearanceSettings = when (density) {
        ListDensity.COMPACT -> copy(
            listDensity = density,
            listVerticalSpacingDp = 0,
            listHorizontalPaddingDp = 4,
            senderAvatarSizeDp = 28,
        )
        ListDensity.NORMAL -> copy(
            listDensity = density,
            listVerticalSpacingDp = 4,
            listHorizontalPaddingDp = 10,
            senderAvatarSizeDp = 36,
        )
        ListDensity.WIDE -> copy(
            listDensity = density,
            listVerticalSpacingDp = 8,
            listHorizontalPaddingDp = 14,
            senderAvatarSizeDp = 40,
        )
    }

    fun toMap(): Map<String, String> = linkedMapOf(
        "themeMode" to themeMode.name,
        "accentPalette" to accentPalette.name,
        "language" to language.name,
        "dynamicColors" to dynamicColors.toString(),
        "pureBlackBackground" to pureBlackBackground.toString(),
        "listTextSizeSp" to listTextSizeSp.toString(),
        "subjectTextSizeSp" to subjectTextSizeSp.toString(),
        "snippetTextSizeSp" to snippetTextSizeSp.toString(),
        "timestampTextSizeSp" to timestampTextSizeSp.toString(),
        "messageBodyTextSizeSp" to messageBodyTextSizeSp.toString(),
        "messageHeaderTextSizeSp" to messageHeaderTextSizeSp.toString(),
        "composeTextSizeSp" to composeTextSizeSp.toString(),
        "composeLineHeightSp" to composeLineHeightSp.toString(),
        "listVerticalSpacingDp" to listVerticalSpacingDp.toString(),
        "listHorizontalPaddingDp" to listHorizontalPaddingDp.toString(),
        "messageBodyPaddingDp" to messageBodyPaddingDp.toString(),
        "senderAvatarSizeDp" to senderAvatarSizeDp.toString(),
        "showMessageSnippet" to showMessageSnippet.toString(),
        "showSenderAvatar" to showSenderAvatar.toString(),
        "showSenderEmail" to showSenderEmail.toString(),
        "showReceivedDate" to showReceivedDate.toString(),
        "showListDividers" to showListDividers.toString(),
        "newestFirst" to newestFirst.toString(),
        "composeTextColor" to composeTextColor.name,
        "dateFormatMode" to dateFormatMode.name,
        "listDensity" to listDensity.name,
        "snippetMaxLines" to snippetMaxLines.toString(),
        "boldUnreadSubject" to boldUnreadSubject.toString(),
        "showAccountBadgeInUnified" to showAccountBadgeInUnified.toString(),
        "useMonospaceInMessageBody" to useMonospaceInMessageBody.toString(),
        "collapseQuotedText" to collapseQuotedText.toString(),
        "widgetStyle" to widgetStyle.name,
    )

    companion object {
        fun fromMap(map: Map<String, String>): AppearanceSettings {
            val d = AppearanceSettings()
            return AppearanceSettings(
                themeMode = enumOrDefault(map["themeMode"], d.themeMode),
                accentPalette = enumOrDefault(map["accentPalette"], d.accentPalette),
                language = enumOrDefault(map["language"], d.language),
                dynamicColors = map["dynamicColors"]?.toBooleanStrictOrNull() ?: d.dynamicColors,
                pureBlackBackground = map["pureBlackBackground"]?.toBooleanStrictOrNull() ?: d.pureBlackBackground,
                listTextSizeSp = map["listTextSizeSp"]?.toIntOrNull()?.coerceIn(12, 22) ?: d.listTextSizeSp,
                subjectTextSizeSp = map["subjectTextSizeSp"]?.toIntOrNull()?.coerceIn(12, 24) ?: d.subjectTextSizeSp,
                snippetTextSizeSp = map["snippetTextSizeSp"]?.toIntOrNull()?.coerceIn(10, 20) ?: d.snippetTextSizeSp,
                timestampTextSizeSp = map["timestampTextSizeSp"]?.toIntOrNull()?.coerceIn(9, 16) ?: d.timestampTextSizeSp,
                messageBodyTextSizeSp = map["messageBodyTextSizeSp"]?.toIntOrNull()?.coerceIn(14, 28) ?: d.messageBodyTextSizeSp,
                messageHeaderTextSizeSp = map["messageHeaderTextSizeSp"]?.toIntOrNull()?.coerceIn(12, 24) ?: d.messageHeaderTextSizeSp,
                composeTextSizeSp = map["composeTextSizeSp"]?.toIntOrNull()?.coerceIn(12, 28) ?: d.composeTextSizeSp,
                composeLineHeightSp = map["composeLineHeightSp"]?.toIntOrNull()?.coerceIn(16, 40) ?: d.composeLineHeightSp,
                listVerticalSpacingDp = map["listVerticalSpacingDp"]?.toIntOrNull()?.coerceIn(0, 32) ?: d.listVerticalSpacingDp,
                listHorizontalPaddingDp = map["listHorizontalPaddingDp"]?.toIntOrNull()?.coerceIn(0, 32) ?: d.listHorizontalPaddingDp,
                messageBodyPaddingDp = map["messageBodyPaddingDp"]?.toIntOrNull()?.coerceIn(0, 40) ?: d.messageBodyPaddingDp,
                senderAvatarSizeDp = map["senderAvatarSizeDp"]?.toIntOrNull()?.coerceIn(28, 64) ?: d.senderAvatarSizeDp,
                showMessageSnippet = map["showMessageSnippet"]?.toBooleanStrictOrNull() ?: d.showMessageSnippet,
                showSenderAvatar = map["showSenderAvatar"]?.toBooleanStrictOrNull() ?: d.showSenderAvatar,
                showSenderEmail = map["showSenderEmail"]?.toBooleanStrictOrNull() ?: d.showSenderEmail,
                showReceivedDate = map["showReceivedDate"]?.toBooleanStrictOrNull() ?: d.showReceivedDate,
                showListDividers = map["showListDividers"]?.toBooleanStrictOrNull() ?: d.showListDividers,
                newestFirst = map["newestFirst"]?.toBooleanStrictOrNull() ?: d.newestFirst,
                composeTextColor = enumOrDefault(map["composeTextColor"], d.composeTextColor),
                dateFormatMode = enumOrDefault(map["dateFormatMode"], d.dateFormatMode),
                listDensity = listDensityOrDefault(map["listDensity"], d.listDensity),
                snippetMaxLines = map["snippetMaxLines"]?.toIntOrNull()?.coerceIn(1, 3) ?: d.snippetMaxLines,
                boldUnreadSubject = map["boldUnreadSubject"]?.toBooleanStrictOrNull() ?: d.boldUnreadSubject,
                showAccountBadgeInUnified = map["showAccountBadgeInUnified"]?.toBooleanStrictOrNull() ?: d.showAccountBadgeInUnified,
                useMonospaceInMessageBody = map["useMonospaceInMessageBody"]?.toBooleanStrictOrNull() ?: d.useMonospaceInMessageBody,
                collapseQuotedText = map["collapseQuotedText"]?.toBooleanStrictOrNull() ?: d.collapseQuotedText,
                widgetStyle = enumOrDefault(map["widgetStyle"], d.widgetStyle),
            )
        }
    }
}

private inline fun <reified T : Enum<T>> enumOrDefault(value: String?, default: T): T =
    if (value == null) default else enumValues<T>().firstOrNull { it.name == value } ?: default

private fun listDensityOrDefault(value: String?, default: ListDensity): ListDensity = when (value) {
    "COMPACT" -> ListDensity.COMPACT
    "NORMAL" -> ListDensity.NORMAL
    "WIDE", "COMFORTABLE" -> ListDensity.WIDE
    else -> default
}

class AppearanceSettingsStore(private val context: Context) {
    val settings: Flow<AppearanceSettings> = context.appearanceSettingsDataStore.data.map { values ->
        val defaults = AppearanceSettings()
        AppearanceSettings(
            themeMode = enumOrDefault(values[THEME_MODE], defaults.themeMode),
            accentPalette = enumOrDefault(values[ACCENT_PALETTE], defaults.accentPalette),
            language = enumOrDefault(values[LANGUAGE], defaults.language),
            dynamicColors = values[DYNAMIC_COLORS] ?: defaults.dynamicColors,
            pureBlackBackground = values[PURE_BLACK] ?: defaults.pureBlackBackground,
            listTextSizeSp = values[LIST_TEXT_SIZE] ?: defaults.listTextSizeSp,
            subjectTextSizeSp = values[SUBJECT_TEXT_SIZE] ?: defaults.subjectTextSizeSp,
            snippetTextSizeSp = values[SNIPPET_TEXT_SIZE] ?: defaults.snippetTextSizeSp,
            timestampTextSizeSp = values[TIMESTAMP_TEXT_SIZE] ?: defaults.timestampTextSizeSp,
            messageBodyTextSizeSp = values[BODY_TEXT_SIZE] ?: defaults.messageBodyTextSizeSp,
            messageHeaderTextSizeSp = values[HEADER_TEXT_SIZE] ?: defaults.messageHeaderTextSizeSp,
            composeTextSizeSp = values[COMPOSE_TEXT_SIZE] ?: defaults.composeTextSizeSp,
            composeLineHeightSp = values[COMPOSE_LINE_HEIGHT] ?: defaults.composeLineHeightSp,
            listVerticalSpacingDp = values[LIST_SPACING] ?: defaults.listVerticalSpacingDp,
            listHorizontalPaddingDp = values[LIST_HORIZONTAL_PADDING] ?: defaults.listHorizontalPaddingDp,
            messageBodyPaddingDp = values[BODY_PADDING] ?: defaults.messageBodyPaddingDp,
            senderAvatarSizeDp = values[AVATAR_SIZE] ?: defaults.senderAvatarSizeDp,
            showMessageSnippet = values[SHOW_SNIPPET] ?: defaults.showMessageSnippet,
            showSenderAvatar = values[SHOW_AVATAR] ?: defaults.showSenderAvatar,
            showSenderEmail = values[SHOW_SENDER_EMAIL] ?: defaults.showSenderEmail,
            showReceivedDate = values[SHOW_DATE] ?: defaults.showReceivedDate,
            showListDividers = values[SHOW_DIVIDERS] ?: defaults.showListDividers,
            newestFirst = values[NEWEST_FIRST] ?: defaults.newestFirst,
            composeTextColor = enumOrDefault(values[COMPOSE_TEXT_COLOR], defaults.composeTextColor),
            dateFormatMode = enumOrDefault(values[DATE_FORMAT_MODE], defaults.dateFormatMode),
            listDensity = listDensityOrDefault(values[LIST_DENSITY], defaults.listDensity),
            snippetMaxLines = (values[SNIPPET_MAX_LINES] ?: defaults.snippetMaxLines).coerceIn(1, 3),
            boldUnreadSubject = values[BOLD_UNREAD_SUBJECT] ?: defaults.boldUnreadSubject,
            showAccountBadgeInUnified = values[SHOW_ACCOUNT_BADGE] ?: defaults.showAccountBadgeInUnified,
            useMonospaceInMessageBody = values[MONOSPACE_BODY] ?: defaults.useMonospaceInMessageBody,
            collapseQuotedText = values[COLLAPSE_QUOTED_TEXT] ?: defaults.collapseQuotedText,
            widgetStyle = enumOrDefault(values[WIDGET_STYLE], defaults.widgetStyle),
        )
    }

    suspend fun save(settings: AppearanceSettings) {
        settings.validate()
        context.appearanceSettingsDataStore.edit { values ->
            values[THEME_MODE] = settings.themeMode.name
            values[ACCENT_PALETTE] = settings.accentPalette.name
            values[LANGUAGE] = settings.language.name
            values[DYNAMIC_COLORS] = settings.dynamicColors
            values[PURE_BLACK] = settings.pureBlackBackground
            values[LIST_TEXT_SIZE] = settings.listTextSizeSp
            values[SUBJECT_TEXT_SIZE] = settings.subjectTextSizeSp
            values[SNIPPET_TEXT_SIZE] = settings.snippetTextSizeSp
            values[TIMESTAMP_TEXT_SIZE] = settings.timestampTextSizeSp
            values[BODY_TEXT_SIZE] = settings.messageBodyTextSizeSp
            values[HEADER_TEXT_SIZE] = settings.messageHeaderTextSizeSp
            values[COMPOSE_TEXT_SIZE] = settings.composeTextSizeSp
            values[COMPOSE_LINE_HEIGHT] = settings.composeLineHeightSp
            values[LIST_SPACING] = settings.listVerticalSpacingDp
            values[LIST_HORIZONTAL_PADDING] = settings.listHorizontalPaddingDp
            values[BODY_PADDING] = settings.messageBodyPaddingDp
            values[AVATAR_SIZE] = settings.senderAvatarSizeDp
            values[SHOW_SNIPPET] = settings.showMessageSnippet
            values[SHOW_AVATAR] = settings.showSenderAvatar
            values[SHOW_SENDER_EMAIL] = settings.showSenderEmail
            values[SHOW_DATE] = settings.showReceivedDate
            values[SHOW_DIVIDERS] = settings.showListDividers
            values[NEWEST_FIRST] = settings.newestFirst
            values[COMPOSE_TEXT_COLOR] = settings.composeTextColor.name
            values[DATE_FORMAT_MODE] = settings.dateFormatMode.name
            values[LIST_DENSITY] = settings.listDensity.name
            values[SNIPPET_MAX_LINES] = settings.snippetMaxLines
            values[BOLD_UNREAD_SUBJECT] = settings.boldUnreadSubject
            values[SHOW_ACCOUNT_BADGE] = settings.showAccountBadgeInUnified
            values[MONOSPACE_BODY] = settings.useMonospaceInMessageBody
            values[COLLAPSE_QUOTED_TEXT] = settings.collapseQuotedText
            values[WIDGET_STYLE] = settings.widgetStyle.name
        }
    }

    private companion object {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val ACCENT_PALETTE = stringPreferencesKey("accent_palette")
        val LANGUAGE = stringPreferencesKey("language")
        val DYNAMIC_COLORS = booleanPreferencesKey("dynamic_colors")
        val PURE_BLACK = booleanPreferencesKey("pure_black_background")
        val LIST_TEXT_SIZE = intPreferencesKey("list_text_size_sp")
        val SUBJECT_TEXT_SIZE = intPreferencesKey("subject_text_size_sp")
        val SNIPPET_TEXT_SIZE = intPreferencesKey("snippet_text_size_sp")
        val TIMESTAMP_TEXT_SIZE = intPreferencesKey("timestamp_text_size_sp")
        val BODY_TEXT_SIZE = intPreferencesKey("body_text_size_sp")
        val HEADER_TEXT_SIZE = intPreferencesKey("header_text_size_sp")
        val COMPOSE_TEXT_SIZE = intPreferencesKey("compose_text_size_sp")
        val COMPOSE_LINE_HEIGHT = intPreferencesKey("compose_line_height_sp")
        val LIST_SPACING = intPreferencesKey("list_vertical_spacing_dp")
        val LIST_HORIZONTAL_PADDING = intPreferencesKey("list_horizontal_padding_dp")
        val BODY_PADDING = intPreferencesKey("body_padding_dp")
        val AVATAR_SIZE = intPreferencesKey("avatar_size_dp")
        val SHOW_SNIPPET = booleanPreferencesKey("show_message_snippet")
        val SHOW_AVATAR = booleanPreferencesKey("show_sender_avatar")
        val SHOW_SENDER_EMAIL = booleanPreferencesKey("show_sender_email")
        val SHOW_DATE = booleanPreferencesKey("show_received_date")
        val SHOW_DIVIDERS = booleanPreferencesKey("show_list_dividers")
        val NEWEST_FIRST = booleanPreferencesKey("newest_first")
        val COMPOSE_TEXT_COLOR = stringPreferencesKey("compose_text_color")
        val DATE_FORMAT_MODE = stringPreferencesKey("date_format_mode")
        val LIST_DENSITY = stringPreferencesKey("list_density")
        val SNIPPET_MAX_LINES = intPreferencesKey("snippet_max_lines")
        val BOLD_UNREAD_SUBJECT = booleanPreferencesKey("bold_unread_subject")
        val SHOW_ACCOUNT_BADGE = booleanPreferencesKey("show_account_badge_in_unified")
        val MONOSPACE_BODY = booleanPreferencesKey("use_monospace_in_message_body")
        val COLLAPSE_QUOTED_TEXT = booleanPreferencesKey("collapse_quoted_text")
        val WIDGET_STYLE = stringPreferencesKey("widget_style")
    }
}
