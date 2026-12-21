package lol.bestai.rjnish.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import lol.bestai.rjnish.data.BotItem
import kotlin.math.abs

data class DotColorPreset(
    val name: String,
    val hex: String,
    val color: Color
)

data class RjnishCharacterPreset(
    val id: String,
    val label: String,
    val defaultHex: String
)

// All 7 rjnish characters: Organic 3D Plush + all 6 iconic geometric blob buddies!
val RJNISH_CHARACTERS = listOf(
    RjnishCharacterPreset("✦", "Organic", "#D6684E"),
    RjnishCharacterPreset("c:drop", "Drop", "#767676"),
    RjnishCharacterPreset("c:tri", "Peak", "#0A7BFF"),
    RjnishCharacterPreset("c:cld", "Cloud", "#FF6A00"),
    RjnishCharacterPreset("c:orb", "Orb", "#1A1A1A"),
    RjnishCharacterPreset("c:pil", "Bean", "#00C16A"),
    RjnishCharacterPreset("c:clv", "Puff", "#8B613E")
)

val RJNISH_CHARACTER_IDS = RJNISH_CHARACTERS.map { it.id }.toSet()

val DOT_COLOR_PRESETS = listOf(
    DotColorPreset("Sky", "#3858C8", Color(0xFF3858C8)),
    DotColorPreset("Terracotta", "#D6684E", Color(0xFFD6684E)),
    DotColorPreset("Electric", "#0A7BFF", Color(0xFF0A7BFF)),
    DotColorPreset("Emerald", "#00C16A", Color(0xFF00C16A)),
    DotColorPreset("Flame", "#FF6A00", Color(0xFFFF6A00)),
    DotColorPreset("Lime", "#96C437", Color(0xFF96C437)),
    DotColorPreset("Lavender", "#8462E8", Color(0xFF8462E8)),
    DotColorPreset("Rose", "#DE5683", Color(0xFFDE5683)),
    DotColorPreset("Ocean", "#1D938A", Color(0xFF1D938A)),
    DotColorPreset("Cocoa", "#8B613E", Color(0xFF8B613E)),
    DotColorPreset("Slate", "#767676", Color(0xFF767676)),
    DotColorPreset("Obsidian", "#1A1A1A", Color(0xFF1A1A1A))
)

val DOT_EMOJI_PRESETS = listOf(
    "🐸", "🐳", "🦊", "🌿", "🔮", "🌸", "⚡",
    "🌊", "🐼", "🤖", "✨", "🔥", "🍋", "💎", "🧠", "🎯"
)

fun suggestColorHexForEmoji(emoji: String): String {
    val e = emoji.trim()
    RJNISH_CHARACTERS.firstOrNull { it.id == e }?.let { return it.defaultHex }
    return when {
        e in setOf("🐸", "🍏", "🥝", "🦖", "🐊", "🍀", "🥑", "🧩") -> "#96C437"
        e in setOf("🌿", "🌱", "🌲", "🌵", "🐢", "🦚") -> "#00C16A"
        e in setOf("🐳", "💙", "🫐", "🦋", "🧊", "🌀", "🧢", "🤖", "🐟") -> "#0A7BFF"
        e in setOf("🌊", "💎", "🐬", "🫧", "🩵") -> "#1D938A"
        e in setOf("🔮", "👾", "🍇", "🦄", "💜", "🪐", "🐙") -> "#8462E8"
        e in setOf("🌸", "🩷", "🌺", "🍓", "🧠", "🎀", "🌷", "❤️", "🎯") -> "#DE5683"
        e in setOf("🍋", "⚡", "🌻", "⭐", "✨", "🌙", "🐝", "🍯", "☀️") -> "#FF6A00"
        e in setOf("🐼", "🖤", "🕶️", "🎱", "🦍", "🐧", "🪨") -> "#1A1A1A"
        e in setOf("🦊", "🔥", "✦", "🧡", "🍊", "☄️", "🌅") -> "#D6684E"
        e.isEmpty() -> "#D6684E"
        else -> DOT_COLOR_PRESETS[abs(e.hashCode()) % DOT_COLOR_PRESETS.size].hex
    }
}

fun dotContrastInk(bg: Color): Color {
    val lum = 0.2126f * bg.red + 0.7152f * bg.green + 0.0722f * bg.blue
    return if (lum > 0.56f) Color(0xFF171A12) else Color.White
}

fun resolveDotAccentColor(
    accentHex: String?,
    emoji: String?,
    isDark: Boolean = DuetIsDark
): Color {
    val cleanHex = accentHex?.trim().orEmpty()
    if (cleanHex.equals("#D6684E", true) && emoji == "✦") return Color(0xFF3858C8)
    val raw = when {
        cleanHex.isNotEmpty() -> parseHexColor(cleanHex, Color(0xFFD6684E))
        !emoji.isNullOrBlank() -> parseHexColor(suggestColorHexForEmoji(emoji), Color(0xFFD6684E))
        else -> Color(0xFFD6684E)
    }
    val lum = 0.2126f * raw.red + 0.7152f * raw.green + 0.0722f * raw.blue
    return if (isDark && lum < 0.14f) lerp(raw, Color.White, 0.22f) else raw
}

fun resolveBotDotAccent(bot: BotItem, overrideHex: String? = null, overrideEmoji: String? = null): Color {
    val effEmoji = overrideEmoji?.takeIf { it.isNotBlank() } ?: bot.avatar
    val effHex = overrideHex?.takeIf { it.isNotBlank() }
        ?: bot.accentColor.takeIf { it.isNotBlank() }
        ?: suggestColorHexForEmoji(effEmoji)
    return resolveDotAccentColor(effHex, effEmoji, DuetIsDark)
}

/**
 * rjnish Character Renderer:
 * Supports our original 3D Organic plush character ("✦"), all 6 iconic geometric blob characters
 * ("c:drop", "c:tri", "c:cld", "c:orb", "c:pil", "c:clv"), OR any user-chosen emoji!
 * Dynamically adopts any chosen color theme!
 */
@Composable
fun DotPlushMascot(
    accent: Color,
    emoji: String = "",
    size: Dp = 46.dp,
    breathing: Boolean = false,
    modifier: Modifier = Modifier
) {
    if (emoji.isBlank() || emoji == "✦") {
        SkyBloom(accent, modifier.size(size))
        return
    }
    var breathScale = 1f
    var floatY = 0f
    if (breathing) {
        val transition = rememberInfiniteTransition(label = "rjnish_char_breath")
        breathScale = transition.animateFloat(
            initialValue = 0.96f,
            targetValue = 1.05f,
            animationSpec = infiniteRepeatable(
                animation = tween(1200, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "char_scale"
        ).value
        floatY = transition.animateFloat(
            initialValue = -1.5f,
            targetValue = 1.5f,
            animationSpec = infiniteRepeatable(
                animation = tween(1500, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "char_float"
        ).value
    }

    val token = emoji.trim()
    val isBuiltInChar = token.isEmpty() || token == "✦" || token.startsWith("c:")
    val highlight = remember(accent) { lerp(accent, Color.White, 0.40f) }
    val shadowTone = remember(accent) { lerp(accent, Color.Black, 0.34f) }
    val eyeInkOnFlat = remember(accent) {
        val lum = 0.2126f * accent.red + 0.7152f * accent.green + 0.0722f * accent.blue
        if (lum > 0.78f) Color(0xFF171513) else Color.White
    }

    Box(
        modifier = modifier
            .size(size)
            .graphicsLayer {
                if (breathing) {
                    scaleX = breathScale
                    scaleY = breathScale
                    translationY = floatY
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = this.size.width
            val h = this.size.height

            when (token) {
                // #1 Teardrop Buddy (rounded teardrop + 2 tall white pill eyes tilted gently left)
                "c:drop" -> {
                    val drop = Path().apply {
                        moveTo(w * 0.56f, h * 0.08f)
                        cubicTo(w * 0.72f, h * 0.16f, w * 0.90f, h * 0.44f, w * 0.89f, h * 0.64f)
                        cubicTo(w * 0.88f, h * 0.86f, w * 0.70f, h * 0.94f, w * 0.48f, h * 0.93f)
                        cubicTo(w * 0.24f, h * 0.92f, w * 0.10f, h * 0.78f, w * 0.11f, h * 0.57f)
                        cubicTo(w * 0.12f, h * 0.36f, w * 0.36f, h * 0.05f, w * 0.56f, h * 0.08f)
                        close()
                    }
                    drawPath(drop, color = accent)
                    rotate(degrees = 7f, pivot = Offset(w * 0.40f, h * 0.52f)) {
                        drawRoundRect(
                            color = eyeInkOnFlat,
                            topLeft = Offset(w * 0.23f, h * 0.34f),
                            size = Size(w * 0.14f, h * 0.28f),
                            cornerRadius = CornerRadius(w * 0.07f, w * 0.07f)
                        )
                        drawRoundRect(
                            color = eyeInkOnFlat,
                            topLeft = Offset(w * 0.44f, h * 0.36f),
                            size = Size(w * 0.15f, h * 0.29f),
                            cornerRadius = CornerRadius(w * 0.075f, w * 0.075f)
                        )
                    }
                }

                // #2 Peak / Rounded Triangle Buddy (soft triangle + 2 crisp vertical white pill eyes)
                "c:tri" -> {
                    val tri = Path().apply {
                        moveTo(w * 0.50f, h * 0.12f)
                        cubicTo(w * 0.58f, h * 0.12f, w * 0.64f, h * 0.20f, w * 0.76f, h * 0.44f)
                        cubicTo(w * 0.88f, h * 0.68f, w * 0.93f, h * 0.78f, w * 0.89f, h * 0.85f)
                        cubicTo(w * 0.85f, h * 0.91f, w * 0.74f, h * 0.91f, w * 0.50f, h * 0.91f)
                        cubicTo(w * 0.26f, h * 0.91f, w * 0.15f, h * 0.91f, w * 0.11f, h * 0.85f)
                        cubicTo(w * 0.07f, h * 0.78f, w * 0.12f, h * 0.68f, w * 0.24f, h * 0.44f)
                        cubicTo(w * 0.36f, h * 0.20f, w * 0.42f, h * 0.12f, w * 0.50f, h * 0.12f)
                        close()
                    }
                    drawPath(tri, color = accent)
                    drawRoundRect(
                        color = eyeInkOnFlat,
                        topLeft = Offset(w * 0.37f, h * 0.49f),
                        size = Size(w * 0.095f, h * 0.21f),
                        cornerRadius = CornerRadius(w * 0.05f, w * 0.05f)
                    )
                    drawRoundRect(
                        color = eyeInkOnFlat,
                        topLeft = Offset(w * 0.535f, h * 0.49f),
                        size = Size(w * 0.095f, h * 0.21f),
                        cornerRadius = CornerRadius(w * 0.05f, w * 0.05f)
                    )
                }

                // #3 Fluffy Cloud Buddy (tilted multi-lobe cloud + chill horizontal slit eyes!)
                "c:cld" -> {
                    rotate(degrees = 14f, pivot = Offset(w * 0.5f, h * 0.52f)) {
                        drawCircle(color = accent, radius = w * 0.25f, center = Offset(w * 0.28f, h * 0.56f))
                        drawCircle(color = accent, radius = w * 0.28f, center = Offset(w * 0.46f, h * 0.38f))
                        drawCircle(color = accent, radius = w * 0.25f, center = Offset(w * 0.72f, h * 0.48f))
                        drawCircle(color = accent, radius = w * 0.24f, center = Offset(w * 0.65f, h * 0.66f))
                        drawCircle(color = accent, radius = w * 0.25f, center = Offset(w * 0.43f, h * 0.68f))

                        // Chill tilted horizontal pill eyes
                        drawRoundRect(
                            color = eyeInkOnFlat,
                            topLeft = Offset(w * 0.38f, h * 0.35f),
                            size = Size(w * 0.19f, h * 0.085f),
                            cornerRadius = CornerRadius(w * 0.045f, w * 0.045f)
                        )
                        drawRoundRect(
                            color = eyeInkOnFlat,
                            topLeft = Offset(w * 0.61f, h * 0.36f),
                            size = Size(w * 0.19f, h * 0.085f),
                            cornerRadius = CornerRadius(w * 0.045f, w * 0.045f)
                        )
                    }
                }

                // #4 Round Orb Buddy (crisp circle + angled white pill eyes looking up-left!)
                "c:orb" -> {
                    drawCircle(color = accent, radius = w * 0.42f, center = Offset(w * 0.5f, h * 0.5f))
                    rotate(degrees = 20f, pivot = Offset(w * 0.36f, h * 0.42f)) {
                        drawRoundRect(
                            color = eyeInkOnFlat,
                            topLeft = Offset(w * 0.21f, h * 0.28f),
                            size = Size(w * 0.11f, h * 0.22f),
                            cornerRadius = CornerRadius(w * 0.055f, w * 0.055f)
                        )
                        drawRoundRect(
                            color = eyeInkOnFlat,
                            topLeft = Offset(w * 0.42f, h * 0.30f),
                            size = Size(w * 0.12f, h * 0.24f),
                            cornerRadius = CornerRadius(w * 0.06f, w * 0.06f)
                        )
                    }
                }

                // #5 Chubby Pill / Bean Buddy (wide rounded capsule + 2 bold vertical white pill eyes!)
                "c:pil" -> {
                    drawRoundRect(
                        color = accent,
                        topLeft = Offset(w * 0.06f, h * 0.18f),
                        size = Size(w * 0.88f, h * 0.64f),
                        cornerRadius = CornerRadius(h * 0.32f, h * 0.32f)
                    )
                    drawRoundRect(
                        color = eyeInkOnFlat,
                        topLeft = Offset(w * 0.32f, h * 0.25f),
                        size = Size(w * 0.145f, h * 0.30f),
                        cornerRadius = CornerRadius(w * 0.072f, w * 0.072f)
                    )
                    drawRoundRect(
                        color = eyeInkOnFlat,
                        topLeft = Offset(w * 0.56f, h * 0.25f),
                        size = Size(w * 0.145f, h * 0.30f),
                        cornerRadius = CornerRadius(w * 0.072f, w * 0.072f)
                    )
                }

                // #6 Clover Puff Buddy (tilted 4-lobe organic puff + tilted white pill eyes!)
                "c:clv" -> {
                    rotate(degrees = -22f, pivot = Offset(w * 0.5f, h * 0.5f)) {
                        drawCircle(color = accent, radius = w * 0.24f, center = Offset(w * 0.37f, h * 0.32f))
                        drawCircle(color = accent, radius = w * 0.24f, center = Offset(w * 0.63f, h * 0.34f))
                        drawCircle(color = accent, radius = w * 0.24f, center = Offset(w * 0.36f, h * 0.66f))
                        drawCircle(color = accent, radius = w * 0.24f, center = Offset(w * 0.64f, h * 0.66f))
                        drawCircle(color = accent, radius = w * 0.24f, center = Offset(w * 0.50f, h * 0.50f))

                        drawRoundRect(
                            color = eyeInkOnFlat,
                            topLeft = Offset(w * 0.43f, h * 0.39f),
                            size = Size(w * 0.085f, h * 0.21f),
                            cornerRadius = CornerRadius(w * 0.045f, w * 0.045f)
                        )
                        drawRoundRect(
                            color = eyeInkOnFlat,
                            topLeft = Offset(w * 0.58f, h * 0.37f),
                            size = Size(w * 0.085f, h * 0.21f),
                            cornerRadius = CornerRadius(w * 0.045f, w * 0.045f)
                        )
                    }
                }

                // Original Organic 3D Plush Character ("✦" or emoji backdrop!)
                else -> {
                    val cloud = Path().apply {
                        moveTo(w * 0.50f, h * 0.07f)
                        cubicTo(w * 0.69f, h * 0.07f, w * 0.82f, h * 0.14f, w * 0.87f, h * 0.28f)
                        cubicTo(w * 0.96f, h * 0.38f, w * 0.94f, h * 0.60f, w * 0.83f, h * 0.72f)
                        cubicTo(w * 0.78f, h * 0.86f, w * 0.65f, h * 0.93f, w * 0.50f, h * 0.91f)
                        cubicTo(w * 0.35f, h * 0.93f, w * 0.22f, h * 0.86f, w * 0.17f, h * 0.72f)
                        cubicTo(w * 0.06f, h * 0.60f, w * 0.04f, h * 0.38f, w * 0.13f, h * 0.28f)
                        cubicTo(w * 0.18f, h * 0.14f, w * 0.31f, h * 0.07f, w * 0.50f, h * 0.07f)
                        close()
                    }
                    drawPath(
                        path = cloud,
                        brush = Brush.radialGradient(
                            colorStops = arrayOf(
                                0.0f to highlight,
                                0.54f to accent,
                                1.0f to shadowTone
                            ),
                            center = Offset(w * 0.34f, h * 0.26f),
                            radius = w * 0.78f
                        )
                    )
                    drawOval(
                        color = Color.White.copy(alpha = 0.22f),
                        topLeft = Offset(w * 0.24f, h * 0.14f),
                        size = Size(w * 0.28f, h * 0.14f)
                    )
                    if (isBuiltInChar) {
                        val eyeW = w * 0.095f
                        val eyeH = h * 0.155f
                        val eyeY = h * 0.40f
                        val leftX = w * 0.35f
                        val rightX = w * 0.555f
                        val eyeColor = Color(0xFF171513)

                        drawOval(color = eyeColor, topLeft = Offset(leftX, eyeY), size = Size(eyeW, eyeH))
                        drawOval(color = eyeColor, topLeft = Offset(rightX, eyeY), size = Size(eyeW, eyeH))
                        drawCircle(color = Color.White, radius = w * 0.020f, center = Offset(leftX + eyeW * 0.34f, eyeY + eyeH * 0.28f))
                        drawCircle(color = Color.White, radius = w * 0.020f, center = Offset(rightX + eyeW * 0.34f, eyeY + eyeH * 0.28f))
                    }
                }
            }
        }

        if (!isBuiltInChar) {
            Text(
                text = token,
                fontSize = (size.value * 0.44f).sp
            )
        }
    }
}

/**
 * Live rjnish Character & Color Customizer:
 * Choose from all 7 built-in rjnish characters (Organic 3D + 6 geometric blob characters),
 * OR pick any emoji, AND pair with any of 11 live theme colors!
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DotCustomizerDialog(
    dotName: String,
    currentEmoji: String,
    currentColorHex: String,
    onDismiss: () -> Unit,
    onSave: (emoji: String, colorHex: String) -> Unit
) {
    val haptic = LocalHapticFeedback.current
    var emoji by remember(currentEmoji) { mutableStateOf(currentEmoji.ifBlank { "✦" }) }
    var colorHex by remember(currentColorHex, currentEmoji) {
        mutableStateOf(
            currentColorHex.takeIf { it.isNotBlank() } ?: suggestColorHexForEmoji(currentEmoji)
        )
    }
    val previewColor = remember(colorHex, emoji, DuetIsDark) {
        resolveDotAccentColor(colorHex, emoji, DuetIsDark)
    }
    val previewInk = remember(previewColor) { dotContrastInk(previewColor) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            color = DuetCard,
            border = BorderStroke(0.8.dp, DuetBorder),
            shape = RoundedCornerShape(26.dp),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 640.dp)
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "Customize $dotName",
                    fontFamily = AnthropicSans,
                    fontWeight = FontWeight.Bold,
                    color = DuetInk,
                    fontSize = 18.sp
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = "Pick a rjnish character, emoji & live theme color",
                    fontFamily = AnthropicSans,
                    color = DuetInkSecondary,
                    fontSize = 12.5.sp
                )

                Spacer(Modifier.height(14.dp))

                // Live Preview: Character + Sample Bubble
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(DuetCanvas)
                        .padding(vertical = 14.dp, horizontal = 14.dp)
                ) {
                    DotPlushMascot(
                        accent = previewColor,
                        emoji = emoji,
                        size = 58.dp,
                        breathing = true
                    )
                    Spacer(Modifier.height(10.dp))
                    Surface(
                        color = previewColor,
                        shape = RoundedCornerShape(20.dp)
                    ) {
                        Text(
                            text = "Hey $dotName, let's build something cool!",
                            fontFamily = AnthropicSans,
                            color = previewInk,
                            fontSize = 13.5.sp,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                        )
                    }
                }

                Spacer(Modifier.height(16.dp))

                // 1. All 7 rjnish Characters (Organic + 6 iconic geometric buddies!)
                Row(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "RJNISH CHARACTERS",
                        fontFamily = AnthropicSans,
                        fontWeight = FontWeight.SemiBold,
                        color = DuetInkMuted,
                        fontSize = 11.sp
                    )
                }
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    RJNISH_CHARACTERS.forEach { preset ->
                        val selected = emoji.trim() == preset.id
                        val charColor = resolveDotAccentColor(preset.defaultHex, preset.id, DuetIsDark)
                        Surface(
                            color = if (selected) previewColor.copy(alpha = 0.14f) else DuetSurfaceMuted,
                            border = if (selected) BorderStroke(1.4.dp, previewColor) else BorderStroke(0.6.dp, DuetBorder),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(16.dp))
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    emoji = preset.id
                                    colorHex = preset.defaultHex
                                }
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                            ) {
                                DotPlushMascot(
                                    accent = if (selected) previewColor else charColor,
                                    emoji = preset.id,
                                    size = 34.dp
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = preset.label,
                                    fontFamily = AnthropicSans,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (selected) DuetInk else DuetInkSecondary,
                                    fontSize = 10.5.sp
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))

                // 2. Or Pick Any Emoji
                Row(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "OR EMOJI",
                        fontFamily = AnthropicSans,
                        fontWeight = FontWeight.SemiBold,
                        color = DuetInkMuted,
                        fontSize = 11.sp
                    )
                }
                Spacer(Modifier.height(8.dp))
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    DOT_EMOJI_PRESETS.forEach { presetEmoji ->
                        val selected = emoji.trim() == presetEmoji
                        Surface(
                            color = if (selected) previewColor.copy(alpha = 0.18f) else DuetSurfaceMuted,
                            border = if (selected) BorderStroke(1.4.dp, previewColor) else null,
                            shape = CircleShape,
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    emoji = presetEmoji
                                    colorHex = suggestColorHexForEmoji(presetEmoji)
                                }
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(presetEmoji, fontSize = 17.sp)
                            }
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = if (emoji in RJNISH_CHARACTER_IDS) "" else emoji,
                    onValueChange = { next ->
                        val clean = next.trim().take(4)
                        emoji = clean.ifBlank { "✦" }
                        if (clean.isNotBlank()) {
                            colorHex = suggestColorHexForEmoji(clean)
                        }
                    },
                    placeholder = { Text("Or type any emoji from keyboard…", fontFamily = AnthropicSans, fontSize = 13.sp, color = DuetInkMuted) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(Modifier.height(14.dp))

                // 3. Theme Color Swatches (works with ANY character or emoji!)
                Row(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "THEME COLOR",
                        fontFamily = AnthropicSans,
                        fontWeight = FontWeight.SemiBold,
                        color = DuetInkMuted,
                        fontSize = 11.sp
                    )
                }
                Spacer(Modifier.height(8.dp))
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(9.dp),
                    verticalArrangement = Arrangement.spacedBy(9.dp)
                ) {
                    DOT_COLOR_PRESETS.forEach { swatch ->
                        val selected = colorHex.equals(swatch.hex, ignoreCase = true)
                        Surface(
                            color = swatch.color,
                            shape = CircleShape,
                            border = if (selected) BorderStroke(2.2.dp, DuetInk) else null,
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    colorHex = swatch.hex
                                }
                        ) {
                            if (selected) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        Icons.Rounded.Check,
                                        contentDescription = swatch.name,
                                        tint = dotContrastInk(swatch.color),
                                        modifier = Modifier.size(15.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(18.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("Cancel", fontFamily = AnthropicSans, color = DuetInkSecondary)
                    }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSave(emoji.ifBlank { "✦" }, colorHex)
                        },
                        shape = RoundedCornerShape(50),
                        colors = ButtonDefaults.buttonColors(containerColor = previewColor, contentColor = previewInk)
                    ) {
                        Text("Apply", fontFamily = AnthropicSans, fontWeight = FontWeight.SemiBold, color = previewInk)
                    }
                }
            }
        }
    }
}
