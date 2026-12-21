package lol.bestai.rjnish.ui
import androidx.compose.material.icons.outlined.Widgets

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowRight
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import lol.bestai.rjnish.data.*

@Composable
internal fun HubHeading(title: String, modifier: Modifier = Modifier, large: Boolean = false) {
    Text(title, modifier, fontFamily = RjnishEditorialDisplay, color = DuetInk,
        fontWeight = FontWeight.Bold,
        fontSize = if (large) (if (IsEditorialFont) 37.sp else 32.sp) else (if (IsEditorialFont) 26.sp else 21.sp))
}

@Composable
internal fun HubMenu(open: Boolean, close: () -> Unit, items: @Composable ColumnScope.() -> Unit) {
    DropdownMenu(expanded = open, onDismissRequest = close,
        modifier = Modifier.widthIn(min = 196.dp, max = 280.dp).heightIn(max = 380.dp),
        shape = RoundedCornerShape(18.dp), containerColor = lerp(DuetCard, DuetInk, .035f),
        border = BorderStroke(.75.dp, DuetInk.copy(alpha = .16f)), content = items)
}

@Composable
internal fun MenuChoice(label: String, chosen: Boolean, icon: ImageVector? = null, select: () -> Unit) {
    DropdownMenuItem(
        text = { Text(label, fontFamily = AnthropicSans, color = DuetInk, fontSize = 16.sp,
            maxLines = 2, overflow = TextOverflow.Ellipsis) },
        leadingIcon = if (icon == null) null else {{ Icon(icon, null, Modifier.size(21.dp), tint = DuetTerracotta) }},
        trailingIcon = { Box(Modifier.size(20.dp)) {
            if (chosen) Icon(Icons.Rounded.Check, "Selected", tint = DuetTerracotta)
        } }, onClick = select)
}

@Composable
internal fun NewDot(accent: Color) {
    Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            drawCircle(accent, radius = size.minDimension / 2 - 1.dp.toPx(),
                style = Stroke(1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx()))))
        }
        Icon(Icons.Outlined.Add, "New companion", tint = DuetInk)
    }
}

@Composable
internal fun AssistantArea(
    accent: Color, emoji: String, provider: String, label: String, option: ModelOption?,
    effort: String, fast: Boolean, usage: List<QuotaItem>, busy: Boolean, online: Boolean,
    style: () -> Unit, selectModel: () -> Unit, change: (String, Boolean) -> Unit,
    usageDetails: () -> Unit, newChat: () -> Unit
) {
    var choosing by remember(option?.id) { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 20.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(106.dp).clickable(onClickLabel = "Character and color", onClick = style),
                contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxSize()) {
                    drawOval(brush = Brush.radialGradient(listOf(accent.copy(alpha = .2f), Color.Transparent),
                        center = Offset(size.width * .5f, size.height * .88f), radius = size.width * .46f),
                        topLeft = Offset(size.width * .07f,size.height * .77f),
                        size = androidx.compose.ui.geometry.Size(size.width * .86f,size.height * .22f))
                    fun tick(x: Float, y: Float, dx: Float, dy: Float) {
                        drawLine(accent, Offset(size.width*x,size.height*y), Offset(size.width*dx,size.height*dy),
                            1.8.dp.toPx(), StrokeCap.Round)
                    }
                    tick(.77f,.12f,.81f,.035f)
                    tick(.84f,.17f,.925f,.10f)
                    tick(.89f,.24f,.97f,.215f)
                }
                DotPlushMascot(accent, emoji, 83.dp, breathing = true)
            }
            Spacer(Modifier.width(13.dp))
            Column(Modifier.weight(1f)) {
                Column(Modifier.fillMaxWidth().clickable(onClick = selectModel)) {
                    Text(provider, fontFamily = AnthropicSans, color = DuetInkSecondary, fontSize = 14.sp)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(label.replace("-Astra", " Astra"), Modifier.weight(1f, fill = false),
                            fontFamily = RjnishDisplay, fontSize = 20.sp, fontWeight = FontWeight.Bold,
                            maxLines = 2, overflow = TextOverflow.Ellipsis, color = DuetInk)
                        Icon(Icons.Rounded.KeyboardArrowDown, "Choose model", Modifier.size(22.dp), tint = DuetInk)
                    }
                }
                if (option != null && provider == "Codex" && option.efforts.isNotEmpty()) {
                    fun title(e: String) = if (e == "xhigh") "Extra high" else e.replaceFirstChar { it.titlecase() }
                    BoxWithConstraints(Modifier.fillMaxWidth()) {
                        val wrap = maxWidth < 188.dp || androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.1f
                        @Composable fun effortPicker() {
                            Box {
                                Row(Modifier.heightIn(min = 44.dp).clickable { choosing = true },
                                    verticalAlignment = Alignment.CenterVertically) {
                                    Text(title(effort), color = DuetInkSecondary, fontFamily = AnthropicSans, fontSize = 14.sp)
                                    Icon(Icons.Rounded.KeyboardArrowDown, "Thinking effort", Modifier.size(19.dp), tint = DuetInkSecondary)
                                }
                                HubMenu(choosing, { choosing = false }) {
                                    option.efforts.forEach { e ->
                                        MenuChoice(title(e), effort == e) { choosing = false; change(e, fast) }
                                    }
                                }
                            }
                        }
                        @Composable fun speed() {
                            if (option.fastAvailable) Row(Modifier.heightIn(min = 44.dp)
                                .toggleable(fast, role = Role.Switch) { change(effort, it) }, verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Outlined.Bolt, null, Modifier.size(19.dp), tint = accent)
                                Text("Fast", color = DuetInkSecondary, fontFamily = AnthropicSans, fontSize = 14.sp)
                                Spacer(Modifier.width(4.dp))
                                Box(Modifier.size(36.dp, 21.dp).background(
                                    if (fast) accent else DuetInk.copy(alpha = .19f), CircleShape).padding(3.dp),
                                    contentAlignment = if (fast) Alignment.CenterEnd else Alignment.CenterStart) {
                                    Box(Modifier.size(15.dp).background(if (fast) dotContrastInk(accent) else DuetInkSecondary, CircleShape))
                                }
                            }
                        }
                        if (wrap && option.fastAvailable) Column { effortPicker(); speed() }
                        else Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            effortPicker(); speed()
                        }
                    }
                } else {
                    Text("Usage & models ›", Modifier.clickable(onClick = usageDetails).padding(vertical = 10.dp),
                        color = DuetInkSecondary, fontFamily = AnthropicSans, fontSize = 14.sp)
                }
            }
        }
        if (online && usage.isNotEmpty()) {
            Row(Modifier.fillMaxWidth().clickable(onClick = usageDetails).padding(horizontal = 7.dp, vertical = 15.dp),
                horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                usage.forEach { q ->
                    val pct = q.remainingPct.coerceIn(0, 100)
                    Column(Modifier.weight(1f)) {
                        Text("${q.window} · $pct% left", fontSize = 14.sp,
                            fontFamily = AnthropicSans, color = DuetInk)
                        Spacer(Modifier.height(6.dp))
                        Box(Modifier.fillMaxWidth().height(4.dp).clip(CircleShape).background(DuetInk.copy(alpha = .16f))) {
                            Box(Modifier.fillMaxWidth(pct / 100f).height(4.dp).clip(CircleShape)
                                .background(if (pct <= 10) DuetAmber else accent))
                        }
                    }
                }
            }
        } else Spacer(Modifier.height(13.dp))
        Row(Modifier.fillMaxWidth().padding(top = 6.dp).clip(CircleShape).background(accent)
            .clickable(enabled = !busy, onClick = newChat).heightIn(min = 55.dp),
            horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.Edit, null, Modifier.size(20.dp), tint = dotContrastInk(accent))
            Spacer(Modifier.width(9.dp))
            Text(if (busy) "Opening…" else "New chat", color = dotContrastInk(accent),
                fontFamily = AnthropicSans, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
        }
    }
}

@Composable
private fun ToolLine(
    icon: ImageVector?, title: String, value: String = "", divider: Boolean = true, tap: () -> Unit
) {
    Row(Modifier.fillMaxWidth().clickable(onClick = tap).heightIn(min = 55.dp).padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(36.dp), contentAlignment = Alignment.Center) {
            if (icon != null) Icon(icon, null, Modifier.size(21.dp), tint = GlassAction)
            else Text("Aa", fontFamily = RjnishEditorialDisplay, color = DuetTerracotta, fontSize = 22.sp)
        }
        Spacer(Modifier.width(10.dp))
        Text(title, Modifier.weight(1f), fontFamily = AnthropicSans, color = DuetInk,
            fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
        if (value.isNotBlank()) {
            Text(value, Modifier.widthIn(max = 108.dp), fontFamily = AnthropicSans,
                fontSize = 13.sp, color = DuetInkSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Icon(Icons.Rounded.KeyboardArrowRight, null, Modifier.size(20.dp), tint = DuetInkSecondary)
    }
    if (divider) HorizontalDivider(Modifier.padding(start = 46.dp), thickness = .5.dp, color = DuetInk.copy(alpha = .14f))
}

@Composable
private fun ChoiceLine(icon: ImageVector?, label: String, current: String, choices: Map<String, String>, select: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        ToolLine(icon, label, choices[current] ?: choices.values.first()) { open = true }
        HubMenu(open, { open = false }) {
            choices.forEach { (key, text) ->
                MenuChoice(text, current == key) { open = false; select(key) }
            }
        }
    }
}

@Composable
internal fun ToolIndex(
    engine: EngineStatus, accent: Color, emoji: String, hex: String, provider: String,
    theme: String, font: String, changeTheme: (String) -> Unit, changeFont: (String) -> Unit,
    style: () -> Unit, usage: () -> Unit, memory: () -> Unit, create: () -> Unit,
    companions: () -> Unit, team: () -> Unit, routines: () -> Unit,
    projects: () -> Unit, desktop: () -> Unit, settings: () -> Unit, cloud: () -> Unit
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        HubHeading("Tools", Modifier.weight(1f), large = true)
        Box(Modifier.size(8.dp).background(if (engine.online) DuetSage else DuetInkMuted, CircleShape))
        Spacer(Modifier.width(7.dp))
        Text(if (engine.online) "Connected" else if (engine.checking) "Connecting…" else "Offline",
            fontFamily = AnthropicSans, fontSize = 13.sp, color = DuetInkSecondary)
    }
    Spacer(Modifier.height(15.dp))
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp))
        .background(DuetSurfaceMuted).clickable(onClick = style).padding(13.dp),
        verticalAlignment = Alignment.CenterVertically) {
        DotPlushMascot(accent, emoji, 54.dp)
        Spacer(Modifier.width(11.dp))
        Column(Modifier.weight(1f)) {
            Text("Make it yours", fontFamily = RjnishEditorialDisplay, color = DuetInk, fontSize = 24.sp)
            val colorName = DOT_COLOR_PRESETS.find { it.hex.equals(hex, true) || it.color == accent }?.name ?: "Custom"
            Text("Character & color · $colorName", fontFamily = AnthropicSans, color = DuetInkSecondary, fontSize = 13.sp)
        }
        Row(horizontalArrangement = Arrangement.spacedBy((-6).dp)) {
            listOf(accent, lerp(accent, DuetInk, .52f), DuetInk).forEach {
                Box(Modifier.size(19.dp).background(it, CircleShape))
            }
        }
        Icon(Icons.Rounded.KeyboardArrowRight, null, tint = accent)
    }
    val widgetContext = androidx.compose.ui.platform.LocalContext.current
    Spacer(Modifier.height(12.dp))
    SkyGroup {
        ToolLine(Icons.Outlined.PeopleOutline, "Companions", tap = companions)
        ToolLine(Icons.Outlined.AutoAwesome, "Team setup", tap = team)
        ToolLine(Icons.Outlined.Psychology, "Memory", tap = memory)
        ToolLine(Icons.Outlined.Schedule, "Routines", tap = routines)
        ToolLine(Icons.Outlined.BarChart, "Usage & models", provider, divider=false, tap = usage)
    }
    HubHeading("Workspace", Modifier.padding(top = 18.dp, bottom = 9.dp))
    SkyGroup {
        ToolLine(Icons.Outlined.Widgets, "Widget Studio") {
            widgetContext.startActivity(android.content.Intent(widgetContext, lol.bestai.rjnish.widgets.WidgetStudio::class.java))
        }
        ToolLine(Icons.Outlined.Folder, "Projects", tap = projects)
        ToolLine(Icons.Outlined.LaptopMac, "Desktop chats", tap = desktop)
        ToolLine(Icons.Outlined.Cloud, "Antigravity Cloud", tap = cloud)
        ToolLine(Icons.Outlined.Settings, "Settings", divider=false, tap = settings)
    }
    HubHeading("Appearance", Modifier.padding(top = 18.dp, bottom = 9.dp))
    SkyGroup {
        ChoiceLine(Icons.Outlined.DarkMode, "Theme", theme,
            linkedMapOf("system" to "Auto", "light" to "Light", "dark" to "Dark"), changeTheme)
        ChoiceLine(null, "Typography", font,
            linkedMapOf("editorial" to "Sky", "sf_pro" to "System"), changeFont)
    }
}

@Composable
internal fun SkyGroup(content: @Composable ColumnScope.() -> Unit) {
    Surface(color = DuetCard, shape = RoundedCornerShape(22.dp), border = BorderStroke(1.dp,DuetBorder)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),content=content)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MemorySheet(chat: ChatItem, client: RjnishClient, engine: EngineStatus, token: String,
    dismiss: () -> Unit, openChat: (String) -> Unit) {
    ModalBottomSheet(onDismissRequest = dismiss, containerColor = DuetCanvas,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)
            .navigationBarsPadding().padding(bottom = 22.dp)) {
            HubHeading("Memory & context")
            Text(chat.title, Modifier.padding(vertical = 10.dp), color = DuetInkSecondary,
                fontFamily = AnthropicSans, fontSize = 14.sp)
            ControlPanel(chat, client, engine.activeBaseUrl, token, initiallyExpanded = true, onOpen = openChat)
        }
    }
}
