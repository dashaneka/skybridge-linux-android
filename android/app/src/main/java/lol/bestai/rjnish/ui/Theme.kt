package lol.bestai.rjnish.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import lol.bestai.rjnish.R

// Authentic Claude Duet Warm Cream (Light) & Warm Espresso-Obsidian (Dark) Palettes
data class DuetPalette(
    val isDark: Boolean,
    val canvas: Color,
    val sidebar: Color,
    val card: Color,
    val bubbleBot: Color,
    val bubbleUser: Color,
    val bubbleUserInk: Color,
    val onInk: Color,
    val surfaceMuted: Color,
    val codeBg: Color,
    val activePill: Color,
    val border: Color,
    val ink: Color,
    val inkSecondary: Color,
    val inkMuted: Color,
    val terracotta: Color,
    val sage: Color,
    val amber: Color,
    val danger: Color
)

private val LightDuetPalette = DuetPalette(
    isDark = false,
    canvas = Color(0xFFFCFCFF),
    sidebar = Color(0xFFF3F5FC),
    card = Color(0xFFFFFFFF),
    bubbleBot = Color(0xFFEEF1FB),
    bubbleUser = Color(0xFFEAF0FF),
    bubbleUserInk = Color(0xFF172443),
    onInk = Color(0xFFFFFFFF),
    surfaceMuted = Color(0xFFEEF1FB),
    codeBg = Color(0xFFF1F4FB),
    activePill = Color(0xFFE0E8FF),
    border = Color(0xFFE2E6F1),
    ink = Color(0xFF172443),
    inkSecondary = Color(0xFF4F5F79),
    inkMuted = Color(0xFF68758E),
    terracotta = Color(0xFF3858C8),
    sage = Color(0xFF197365),
    amber = Color(0xFFA25D14),
    danger = Color(0xFFC53642)
)

private val DarkDuetPalette = DuetPalette(
    isDark = true,
    canvas = Color(0xFF151E36),
    sidebar = Color(0xFF10182D),
    card = Color(0xFF202A46),
    bubbleBot = Color(0xFF242F4C),
    bubbleUser = Color(0xFF29395F),
    bubbleUserInk = Color(0xFFEDF1FF),
    onInk = Color(0xFF151E36),
    surfaceMuted = Color(0xFF242F4C),
    codeBg = Color(0xFF11192E),
    activePill = Color(0xFF314471),
    border = Color(0xFF354365),
    ink = Color(0xFFEDF1FF),
    inkSecondary = Color(0xFFC1CEEA),
    inkMuted = Color(0xFF9FAFD3),
    terracotta = Color(0xFFABBFFF),
    sage = Color(0xFF81DEC3),
    amber = Color(0xFFFFC181),
    danger = Color(0xFFFF9097)
)

private var activeDuetPalette by mutableStateOf(LightDuetPalette)
private var activeDotAccentOverride by mutableStateOf<Color?>(null)

fun setActiveDotAccent(color: Color?) {
    activeDotAccentOverride = color
}

val DuetIsDark: Boolean get() = activeDuetPalette.isDark
val DuetCanvas: Color get() = activeDuetPalette.canvas
val DuetSidebar: Color get() = activeDuetPalette.sidebar
val DuetCard: Color get() = activeDuetPalette.card
val DuetBubbleBot: Color get() = activeDuetPalette.bubbleBot
val DuetBubbleUser: Color get() = activeDuetPalette.bubbleUser
val DuetBubbleUserInk: Color get() = activeDuetPalette.bubbleUserInk
val DuetOnInk: Color get() = activeDuetPalette.onInk
val DuetSurfaceMuted: Color get() = activeDuetPalette.surfaceMuted
val DuetCodeBg: Color get() = activeDuetPalette.codeBg
val DuetActivePill: Color get() = activeDuetPalette.activePill
val DuetBorder: Color get() = activeDuetPalette.border
val DuetInk: Color get() = activeDuetPalette.ink
val DuetInkSecondary: Color get() = activeDuetPalette.inkSecondary
val DuetInkMuted: Color get() = activeDuetPalette.inkMuted
val DuetTerracotta: Color get() = activeDotAccentOverride ?: activeDuetPalette.terracotta
val DuetSage: Color get() = activeDuetPalette.sage
val DuetAmber: Color get() = activeDuetPalette.amber
val DuetDanger: Color get() = activeDuetPalette.danger

/**
 * Tactile 120Hz spring press-scale clickable modifier (zero jank, feels physically alive on phone).
 */
fun Modifier.bouncyClickable(
    enabled: Boolean = true,
    pressedScale: Float = 0.94f,
    onClick: () -> Unit
): Modifier = composed {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) pressedScale else 1f,
        animationSpec = spring(dampingRatio = 0.60f, stiffness = Spring.StiffnessMediumLow * 2.2f),
        label = "bouncy_scale"
    )
    this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .clickable(
            interactionSource = interaction,
            indication = null,
            enabled = enabled,
            onClick = onClick
        )
}

// 1. Editorial Duo Suite: Instrument Serif + Newsreader + Plus Jakarta Sans
val PlusJakartaSansFamily = FontFamily(
    Font(R.font.plus_jakarta_regular, FontWeight.Normal, FontStyle.Normal),
    Font(R.font.plus_jakarta_medium, FontWeight.Medium, FontStyle.Normal),
    Font(R.font.plus_jakarta_semibold, FontWeight.SemiBold, FontStyle.Normal),
    Font(R.font.plus_jakarta_bold, FontWeight.Bold, FontStyle.Normal),
    Font(R.font.plus_jakarta_extrabold, FontWeight.ExtraBold, FontStyle.Normal),
    Font(R.font.plus_jakarta_extrabold, FontWeight.Black, FontStyle.Normal)
)

val NewsreaderFamily = FontFamily(
    Font(R.font.newsreader_regular, FontWeight.Normal, FontStyle.Normal),
    Font(R.font.newsreader_medium, FontWeight.Medium, FontStyle.Normal),
    Font(R.font.newsreader_semibold, FontWeight.SemiBold, FontStyle.Normal),
    Font(R.font.newsreader_bold, FontWeight.Bold, FontStyle.Normal),
    Font(R.font.newsreader_bold, FontWeight.ExtraBold, FontStyle.Normal)
)

val InstrumentSerifFamily = FontFamily(
    Font(R.font.instrument_serif_regular, FontWeight.Normal, FontStyle.Normal),
    Font(R.font.instrument_serif_regular, FontWeight.Medium, FontStyle.Normal),
    Font(R.font.instrument_serif_regular, FontWeight.SemiBold, FontStyle.Normal),
    Font(R.font.instrument_serif_regular, FontWeight.Bold, FontStyle.Normal),
    Font(R.font.instrument_serif_regular, FontWeight.ExtraBold, FontStyle.Normal),
    Font(R.font.instrument_serif_regular, FontWeight.Black, FontStyle.Normal)
)

val SfProTextFamily = FontFamily.SansSerif
val SfProRoundedFamily = FontFamily.SansSerif
val NewYorkFamily = FontFamily.Serif
val SfMonoFamily = FontFamily.Monospace

// Live reactive typography preset ("editorial" | "sf_pro") — switches entire app in 1 tap!
var activeFontPreset by mutableStateOf("editorial")

val IsEditorialFont: Boolean get() = activeFontPreset != "sf_pro"
val AnthropicSans: FontFamily get() = if (activeFontPreset == "sf_pro") SfProTextFamily else PlusJakartaSansFamily
val RjnishDisplay: FontFamily get() = if (activeFontPreset == "sf_pro") SfProRoundedFamily else PlusJakartaSansFamily
private val skyHeading = FontFamily(Font(R.font.newsreader_bold, FontWeight.Bold))
private val skyRoundedHeading = FontFamily.SansSerif
val RjnishEditorialDisplay: FontFamily get() = if (activeFontPreset == "sf_pro") skyRoundedHeading else skyHeading
val RjnishAiBodyFont: FontFamily get() = if (activeFontPreset == "sf_pro") SfProTextFamily else PlusJakartaSansFamily
val AnthropicSerif: FontFamily get() = if (activeFontPreset == "sf_pro") NewYorkFamily else NewsreaderFamily
val AnthropicMono: FontFamily = SfMonoFamily

private val DuetLightScheme = lightColorScheme(
    primary = LightDuetPalette.terracotta,
    onPrimary = Color.White,
    secondary = LightDuetPalette.terracotta,
    onSecondary = Color.White,
    background = LightDuetPalette.canvas,
    onBackground = LightDuetPalette.ink,
    surface = LightDuetPalette.card,
    onSurface = LightDuetPalette.ink,
    surfaceVariant = LightDuetPalette.surfaceMuted,
    onSurfaceVariant = LightDuetPalette.inkSecondary,
    outline = LightDuetPalette.border,
    error = LightDuetPalette.danger
)

private val DuetDarkScheme = darkColorScheme(
    primary = DarkDuetPalette.terracotta,
    onPrimary = DarkDuetPalette.onInk,
    secondary = DarkDuetPalette.terracotta,
    onSecondary = Color.White,
    background = DarkDuetPalette.canvas,
    onBackground = DarkDuetPalette.ink,
    surface = DarkDuetPalette.card,
    onSurface = DarkDuetPalette.ink,
    surfaceVariant = DarkDuetPalette.surfaceMuted,
    onSurfaceVariant = DarkDuetPalette.inkSecondary,
    outline = DarkDuetPalette.border,
    error = DarkDuetPalette.danger
)

// Do NOT hardcode `color` inside Typography — let Material 3 LocalContentColor handle dark/light button contrast!
private fun buildDuetTypography(): Typography = Typography(
    headlineMedium = TextStyle(
        fontFamily = RjnishEditorialDisplay,
        fontWeight = FontWeight.Normal,
        fontSize = 32.sp,
        lineHeight = 38.sp
    ),
    titleLarge = TextStyle(
        fontFamily = AnthropicSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 23.sp,
        lineHeight = 29.sp
    ),
    titleMedium = TextStyle(
        fontFamily = AnthropicSans,
        fontWeight = FontWeight.SemiBold,
        fontSize = 17.sp,
        lineHeight = 23.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = RjnishAiBodyFont,
        fontWeight = FontWeight.Normal,
        fontSize = 17.sp,
        lineHeight = 26.5.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = AnthropicSans,
        fontWeight = FontWeight.Normal,
        fontSize = 15.5.sp,
        lineHeight = 22.sp
    ),
    labelMedium = TextStyle(
        fontFamily = AnthropicSans,
        fontWeight = FontWeight.Medium,
        fontSize = 13.5.sp,
        lineHeight = 18.sp
    ),
    labelSmall = TextStyle(
        fontFamily = AnthropicSans,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp
    )
)

@Composable
fun RjnishTheme(
    themeMode: String = "system",
    fontPreset: String = "editorial",
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val useDark = when (themeMode) {
        "dark" -> true
        "light" -> false
        else -> systemDark
    }
    activeDuetPalette = if (useDark) DarkDuetPalette else LightDuetPalette
    activeFontPreset = fontPreset
    MaterialTheme(
        colorScheme = if (useDark) DuetDarkScheme else DuetLightScheme,
        typography = buildDuetTypography(),
        content = content
    )
}

fun parseHexColor(hex: String, fallback: Color = DuetTerracotta): Color {
    return try {
        Color(android.graphics.Color.parseColor(hex))
    } catch (_: Exception) {
        fallback
    }
}

/**
 * Concept B: Standalone Duet Sun Wave mark — rendered directly on canvas with zero clunky white disc.
 * Supports optional subtle `breathing` animation while the agent is actively thinking or running tools.
 */
@Composable
fun RjnishMark(
    size: Dp = 56.dp,
    accent: Color = DuetTerracotta,
    emojiOverride: String? = null,
    breathing: Boolean = false
) {
    val sunScale: Float
    val waveShift: Float
    if (breathing) {
        val transition = rememberInfiniteTransition(label = "sun_wave_breath")
        val s by transition.animateFloat(
            initialValue = 0.88f,
            targetValue = 1.09f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1200, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "sun_scale"
        )
        val w by transition.animateFloat(
            initialValue = -2.6f,
            targetValue = 2.6f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1200, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "wave_shift"
        )
        sunScale = s
        waveShift = w
    } else {
        sunScale = 1f
        waveShift = 0f
    }

    if (!emojiOverride.isNullOrBlank() && emojiOverride != "✦") {
        Box(
            modifier = Modifier
                .size(size)
                .clip(CircleShape)
                .background(accent.copy(alpha = if (breathing) 0.22f else 0.14f)),
            contentAlignment = Alignment.Center
        ) {
            Text(emojiOverride, fontSize = (size.value * 0.46f).sp)
        }
    } else {
        Canvas(modifier = Modifier.size(size)) {
            val sx = this.size.width / 120f
            val sy = this.size.height / 120f

            // Subtle halo ring while breathing
            if (breathing) {
                drawCircle(
                    color = accent.copy(alpha = 0.16f),
                    radius = (38f * sunScale) * sx,
                    center = Offset(60f * sx, 58f * sy)
                )
            }

            // Warm Terracotta Sun Orb
            drawCircle(
                color = accent,
                radius = (30f * sunScale) * sx,
                center = Offset(60f * sx, 58f * sy)
            )

            // Fluid Editorial Charcoal Horizon Wave
            val wave = Path().apply {
                moveTo(16f * sx, (62f + waveShift) * sy)
                cubicTo(
                    34f * sx, (38f - waveShift) * sy,
                    48f * sx, (82f + waveShift) * sy,
                    70f * sx, (58f - waveShift * 0.5f) * sy
                )
                cubicTo(
                    82f * sx, (45f + waveShift * 0.5f) * sy,
                    93f * sx, (52f - waveShift * 0.3f) * sy,
                    104f * sx, (56f + waveShift * 0.4f) * sy
                )
            }
            drawPath(
                path = wave,
                color = DuetInk,
                style = Stroke(width = 10f * sx, cap = StrokeCap.Round)
            )
        }
    }
}

@Composable
fun RjnishMedallion(
    size: Dp = 44.dp,
    accent: Color = DuetTerracotta,
    emojiOverride: String? = null,
    statusDotColor: Color? = null
) {
    RjnishMark(size = size, accent = accent, emojiOverride = emojiOverride)
}
