package lol.bestai.rjnish.ui

import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.semantics.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.unit.dp

// Keep navigation and links legible even with a near-black companion accent.
internal val GlassAction get() = if (DuetIsDark) Color(0xFFB7C9FF) else Color(0xFF3252B8)

// Opaque controls keep text readable while a reply scrolls underneath.
internal fun Modifier.liquidGlass(shape: Shape): Modifier =
    clip(shape).background(DuetCard).border(1.dp, DuetBorder, shape)

@Composable
internal fun GlassDivider() {
    Box(Modifier.width(1.dp).height(18.dp).background(DuetInk.copy(alpha = .20f)))
}

/** Single open path and pencil on a transparent canvas, including in light mode. */
@Composable
internal fun ComposeChatButton(enabled: Boolean, modifier: Modifier = Modifier, click: () -> Unit) {
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    val ink = if (enabled) DuetInk else DuetInkMuted
    Box(modifier.size(42.dp).liquidGlass(androidx.compose.foundation.shape.CircleShape)
        .semantics { contentDescription = "New chat"; role = Role.Button }
        .bouncyClickable(enabled = enabled, pressedScale = .90f) {
            haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
            click()
        }, contentAlignment = androidx.compose.ui.Alignment.Center) {
        androidx.compose.foundation.Canvas(Modifier.size(21.dp)) {
            val unit = size.width / 24f
            val icon = Path().apply {
                moveTo(13f,5f); lineTo(6f,5f); quadraticTo(3f,5f,3f,8f)
                lineTo(3f,18f); quadraticTo(3f,21f,6f,21f)
                lineTo(16f,21f); quadraticTo(19f,21f,19f,18f); lineTo(19f,11f)
                moveTo(10f,14f); lineTo(11f,10f); lineTo(19f,2f)
                lineTo(22f,5f); lineTo(14f,13f); close()
                moveTo(17f,4f); lineTo(20f,7f)
            }
            scale(unit, unit, Offset.Zero) {
                drawPath(icon, ink, style = androidx.compose.ui.graphics.drawscope.Stroke(
                    width = 1.8f, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
        }
    }
}
