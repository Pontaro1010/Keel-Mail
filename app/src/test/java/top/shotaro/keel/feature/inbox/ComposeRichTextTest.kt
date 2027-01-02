package top.shotaro.keel.feature.inbox

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.sp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ComposeRichTextTest {
    @Test
    fun serializesSelectedBoldTextAsEscapedHtml() {
        val selected = TextFieldValue(
            annotatedString = AnnotatedString("hello <mail>"),
            selection = TextRange(0, 5),
        ).applyStyleToSelection(SpanStyle(fontWeight = FontWeight.Bold))

        assertEquals(
            "<html><body><div style=\"white-space:pre-wrap\"><strong>hello</strong> &lt;mail&gt;</div></body></html>",
            selected.annotatedString.toHtmlBody(),
        )
    }

    @Test
    fun appliesTypingStyleOnlyToNewlyInsertedText() {
        val typed = TextFieldValue("abXc", selection = TextRange(3))
            .withTypingStyle(
                previousText = "abc",
                isBold = true,
                fontSizeSp = 16,
                defaultFontSizeSp = 16,
            )

        assertEquals(
            "<html><body><div style=\"white-space:pre-wrap\">ab<strong>X</strong>c</div></body></html>",
            typed.annotatedString.toHtmlBody(),
        )
    }

    @Test
    fun keepsInputCompositionWhileStylingTypedText() {
        val composing = TextFieldValue(
            text = "abXc",
            selection = TextRange(3),
            composition = TextRange(2, 3),
        ).withTypingStyle(
            previousText = "abc",
            isBold = true,
            fontSizeSp = 16,
            defaultFontSizeSp = 16,
        )

        assertEquals(TextRange(2, 3), composing.composition)
        assertTrue(composing.annotatedString.toHtmlBody().orEmpty().contains("<strong>X</strong>"))
    }

    @Test
    fun serializesSelectedFontSize() {
        val selected = TextFieldValue(
            annotatedString = AnnotatedString("large"),
            selection = TextRange(0, 5),
        ).applyStyleToSelection(SpanStyle(fontSize = 24.sp))

        assertTrue(selected.annotatedString.toHtmlBody().orEmpty().contains("font-size:24.0px"))
    }

    @Test
    fun serializesItalicUnderlineAndColorFormatting() {
        val builder = AnnotatedString.Builder("format")
        builder.addStyle(
            SpanStyle(
                fontStyle = FontStyle.Italic,
                textDecoration = TextDecoration.Underline,
                color = Color.Red,
            ),
            0,
            6,
        )

        val html = builder.toAnnotatedString().toHtmlBody().orEmpty()
        assertTrue(html.contains("<em><span style=\"color:#ff0000;text-decoration:underline\">format</span></em>"))
    }

    @Test
    fun detectsSelectionItalicAndUnderlineIndependently() {
        val selected = TextFieldValue(
            annotatedString = AnnotatedString("format"),
            selection = TextRange(0, 6),
        ).applyStyleToSelection(
            SpanStyle(fontStyle = FontStyle.Italic, textDecoration = TextDecoration.Underline),
        )

        assertTrue(selected.isSelectionItalic())
        assertTrue(selected.isSelectionUnderlined())
        assertTrue(!selected.isSelectionBold())
    }

    @Test
    fun returnsPlainTextWhenNoFormattingIsApplied() {
        assertNull(AnnotatedString("plain text").toHtmlBody())
    }
}
