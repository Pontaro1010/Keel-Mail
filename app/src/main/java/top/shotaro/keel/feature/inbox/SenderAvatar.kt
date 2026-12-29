package top.shotaro.keel.feature.inbox

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import java.util.Locale

internal fun senderAvatarHue(address: String): Float =
    Math.floorMod(address.trim().lowercase(Locale.ROOT).hashCode(), 360).toFloat()

@Composable
internal fun SenderAvatar(
    name: String?,
    address: String,
    modifier: Modifier = Modifier,
    size: Dp = 42.dp,
) {
    val initial = name?.trim()?.firstOrNull()
        ?: address.substringBefore('@').trim().firstOrNull()
        ?: '?'
    val hue = senderAvatarHue(address.ifBlank { initial.toString() })
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(Color.hsv(hue, 0.30f, 0.94f)),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            initial.uppercase(),
            color = Color.hsv(hue, 0.72f, 0.32f),
        )
    }
}
