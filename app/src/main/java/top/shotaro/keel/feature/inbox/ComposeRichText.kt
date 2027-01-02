package top.shotaro.keel.feature.inbox

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp

internal fun TextFieldValue.applyStyleToSelection(style: SpanStyle): TextFieldValue {
    if (selection.collapsed) return this
    val builder = AnnotatedString.Builder(annotatedString)
    builder.addStyle(style, selection.min, selection.max)
    return copy(annotatedString = builder.toAnnotatedString())
}

internal fun TextFieldValue.withTypingStyle(
    previousText: String,
    isBold: Boolean,
    fontSizeSp: Int,
    defaultFontSizeSp: Int,
    isItalic: Boolean = false,
    isUnderlined: Boolean = false,
    textColor: Color? = null,
): TextFieldValue {
    if (text == previousText) return this
    val prefixLength = previousText.commonPrefixWith(text).length
    val suffixLength = previousText.drop(prefixLength).commonSuffixWith(text.drop(prefixLength)).length
    val insertedStart = prefixLength
    val insertedEnd = text.length - suffixLength
    if (insertedStart >= insertedEnd) return this

    val builder = AnnotatedString.Builder(annotatedString)
    if (isBold) builder.addStyle(SpanStyle(fontWeight = FontWeight.Bold), insertedStart, insertedEnd)
    if (fontSizeSp != defaultFontSizeSp) {
        builder.addStyle(SpanStyle(fontSize = fontSizeSp.sp), insertedStart, insertedEnd)
    }
    if (isItalic) builder.addStyle(SpanStyle(fontStyle = FontStyle.Italic), insertedStart, insertedEnd)
    if (isUnderlined) {
        builder.addStyle(SpanStyle(textDecoration = TextDecoration.Underline), insertedStart, insertedEnd)
    }
    textColor?.let { builder.addStyle(SpanStyle(color = it), insertedStart, insertedEnd) }
    return copy(annotatedString = builder.toAnnotatedString())
}

internal fun TextFieldValue.isSelectionBold(): Boolean = selectionHasStyle(
    hasAttribute = { it.fontWeight != null },
    hasStyle = { style -> style.fontWeight?.weight?.let { it >= FontWeight.SemiBold.weight } == true },
)

internal fun TextFieldValue.isSelectionItalic(): Boolean = selectionHasStyle(
    hasAttribute = { it.fontStyle != null },
    hasStyle = { it.fontStyle == FontStyle.Italic },
)

internal fun TextFieldValue.isSelectionUnderlined(): Boolean = selectionHasStyle(
    hasAttribute = { it.textDecoration != null },
    hasStyle = { it.textDecoration?.contains(TextDecoration.Underline) == true },
)

private inline fun TextFieldValue.selectionHasStyle(
    crossinline hasAttribute: (SpanStyle) -> Boolean,
    crossinline hasStyle: (SpanStyle) -> Boolean,
): Boolean {
    if (selection.collapsed) return false
    val start = selection.min
    val end = selection.max
    val spans = annotatedString.spanStyles
    val boundaries = buildList {
        add(start)
        add(end)
        spans.forEach { span ->
            if (span.start in (start + 1) until end) add(span.start)
            if (span.end in (start + 1) until end) add(span.end)
        }
    }.distinct().sorted()
    return boundaries.zipWithNext().all { (segmentStart, segmentEnd) ->
        val style = spans.lastOrNull {
            it.start <= segmentStart && it.end >= segmentEnd && hasAttribute(it.item)
        }?.item ?: return@all false
        hasStyle(style)
    }
}

internal fun AnnotatedString.toHtmlBody(): String? {
    if (isEmpty()) return null
    val formattingSpans = spanStyles.filter {
        it.item.fontWeight != null || it.item.fontStyle != null ||
            it.item.textDecoration != null || it.item.fontSize != TextUnit.Unspecified ||
            it.item.color != Color.Unspecified
    }
    val boundaries = buildList {
        add(0)
        add(length)
        formattingSpans.forEach {
            add(it.start)
            add(it.end)
        }
    }.distinct().sorted()

    var hasFormatting = false
    val html = buildString {
        append("<html><body><div style=\"white-space:pre-wrap\">")
        boundaries.zipWithNext().forEach { (start, end) ->
            if (start == end) return@forEach
            val activeSpans = formattingSpans.filter {
                it.start <= start && it.end >= end
            }
            val bold = activeSpans.lastOrNull { it.item.fontWeight != null }
                ?.item?.fontWeight?.weight?.let { it >= FontWeight.SemiBold.weight } == true
            val italic = activeSpans.lastOrNull { it.item.fontStyle != null }
                ?.item?.fontStyle == FontStyle.Italic
            val underlined = activeSpans.lastOrNull { it.item.textDecoration != null }
                ?.item?.textDecoration?.contains(TextDecoration.Underline) == true
            val fontSize = activeSpans.lastOrNull { it.item.fontSize != TextUnit.Unspecified }
                ?.item?.fontSize?.value
            val color = activeSpans.lastOrNull { it.item.color != Color.Unspecified }
                ?.item?.color
            val css = buildList {
                fontSize?.let { add("font-size:${it}px") }
                color?.let { add("color:#${(it.toArgb() and 0xFFFFFF).toString(16).padStart(6, '0')}") }
                if (underlined) add("text-decoration:underline")
            }.joinToString(";")
            if (bold || italic || css.isNotEmpty()) hasFormatting = true
            if (bold) append("<strong>")
            if (italic) append("<em>")
            if (css.isNotEmpty()) append("<span style=\"$css\">")
            append(escapeHtmlText(text.substring(start, end)))
            if (css.isNotEmpty()) append("</span>")
            if (italic) append("</em>")
            if (bold) append("</strong>")
        }
        append("</div></body></html>")
    }
    return html.takeIf { hasFormatting }
}

private fun escapeHtmlText(text: String): String = buildString(text.length) {
    text.forEach { character ->
        append(
            when (character) {
                '&' -> "&amp;"
                '<' -> "&lt;"
                '>' -> "&gt;"
                '"' -> "&quot;"
                '\'' -> "&#39;"
                else -> character.toString()
            },
        )
    }
}
