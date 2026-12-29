package top.shotaro.keel.feature.inbox

import androidx.compose.ui.graphics.Color
import top.shotaro.keel.data.preferences.ComposeTextColor

internal fun composeTextColor(color: ComposeTextColor): Color = when (color) {
    ComposeTextColor.DEFAULT -> Color.Unspecified
    ComposeTextColor.BLUE -> Color(0xFF1565C0)
    ComposeTextColor.GREEN -> Color(0xFF2E7D32)
    ComposeTextColor.PURPLE -> Color(0xFF6A1B9A)
    ComposeTextColor.RED -> Color(0xFFC62828)
}
