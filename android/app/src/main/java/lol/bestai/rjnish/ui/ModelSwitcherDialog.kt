package lol.bestai.rjnish.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.ui.text.input.KeyboardType
import lol.bestai.rjnish.data.CursorCapConfig
import lol.bestai.rjnish.data.EngineStatus
import lol.bestai.rjnish.data.LocalLlmStatus
import lol.bestai.rjnish.data.ModelOption
import lol.bestai.rjnish.data.QuotaItem

/**
 * Clean macOS/Claude-style sidebar toggle icon.
 */
@Composable
fun SidebarGlyph(
    tint: Color = DuetInk,
    modifier: Modifier = Modifier.size(20.dp)
) {
    Canvas(modifier = modifier) {
        val stroke = 1.7.dp.toPx()
        val pad = stroke / 2f
        val w = size.width - stroke
        val h = size.height - stroke
        drawRoundRect(
            color = tint,
            topLeft = Offset(pad, pad),
            size = Size(w, h),
            cornerRadius = CornerRadius(3.5.dp.toPx(), 3.5.dp.toPx()),
            style = Stroke(width = stroke)
        )
        val dividerX = pad + w * 0.34f
        drawLine(
            color = tint,
            start = Offset(dividerX, pad),
            end = Offset(dividerX, pad + h),
            strokeWidth = stroke
        )
    }
}

fun shortModelLabel(modelId: String, models: List<ModelOption>, defaultModel: String): String {
    if (modelId == "local/qwen3.5-4b") return "Local · Qwen3.5 4B"
    if (modelId == "auto/smart") return "Auto · Smart"
    val raw = if (modelId.isBlank()) {
        models.firstOrNull { it.id == defaultModel || it.label == defaultModel }?.label
            ?: defaultModel.ifBlank { "Auto" }
    } else {
        models.firstOrNull { it.id == modelId }?.label ?: modelId
    }
    return raw
        .replace("Local — ", "Local · ")
        .replace("Auto — ", "Auto · ")
        .replace("(OpenCode Free)", "· Free")
        .replace("(Cursor)", "· Cursor")
        .replace("(Medium)", "· Med")
        .replace("(High)", "· High")
        .replace("(XHigh)", "· XHigh")
        .replace("(Low)", "· Low")
        .replace("  ", " ")
        .trim()
}

internal data class ParsedModelLabel(
    val displayName: String,
    val tierBadge: String?,
    val family: String
)

internal fun parseModelDisplay(id: String, label: String, badge: String = ""): ParsedModelLabel {
    val parenMatch = Regex("""^(.*?)\s*\(([^)]+)\)\s*$""").matchEntire(label.trim())
    val base = parenMatch?.groupValues?.get(1)?.trim() ?: label.trim()
    val rawTier = parenMatch?.groupValues?.get(2)?.trim()
    val lower = label.lowercase()
    val isLocal = id.startsWith("local/")
    val isSmartAuto = id.startsWith("auto/")
    val isOpenCodeFree = id.startsWith("opencode/") || "opencode free" in lower
    val isCursor = id.startsWith("cursor/") || "(cursor)" in lower
    val family = when {
        isLocal -> "Local AI"
        isSmartAuto -> "Smart Routing"
        id.startsWith("codex/") -> "Codex"
        isCursor -> "Cursor"
        isOpenCodeFree -> "OpenCode Free"
        "claude" in lower -> "Claude"
        "gemini" in lower || "neon" in lower || "carbon" in lower || "argon" in lower || "hydrogen" in lower -> "Gemini"
        else -> "Other"
    }
    val tier = when {
        badge.isNotBlank() -> badge
        isOpenCodeFree -> "Free"
        isCursor -> null
        else -> rawTier
    }
    return ParsedModelLabel(displayName = base, tierBadge = tier, family = family)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ModelUsageSheet(
    engine: EngineStatus,
    quotas: List<QuotaItem>,
    loadingQuota: Boolean,
    activeModelLabel: String = "",
    forNewChats: Boolean = false,
    cursorCap: CursorCapConfig? = null,
    savingCursorCap: Boolean = false,
    onSaveCursorCap: (enabled: Boolean, maxTurns: Int, maxTokens: Int, period: String) -> Unit = { _, _, _, _ -> },
    localStatus: LocalLlmStatus? = null,
    busyLocal: Boolean = false,
    onWarmupLocal: () -> Unit = {},
    onUnloadLocal: () -> Unit = {},
    onUpdateLocalSettings: (privacyMode: String?, idleUnloadSeconds: Int?) -> Unit = { _, _ -> },
    onOpenModelPicker: () -> Unit = {},
    onRefreshQuota: () -> Unit,
    onDismiss: () -> Unit,
    dashboard: @Composable () -> Unit = {}
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val haptic = LocalHapticFeedback.current

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = DuetCanvas,
        dragHandle = { BottomSheetDefaults.DragHandle(color = DuetBorder) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 26.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Usage & models", fontFamily = RjnishEditorialDisplay, color = DuetInk, fontSize = 29.sp)
                    Text(
                        if (!engine.online) "Offline" else if (forNewChats) "Live quota & model for new chats" else "Live quota & active model",
                        fontFamily = AnthropicSans,
                        color = DuetInkSecondary,
                        fontSize = 13.sp
                    )
                }
                IconButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onRefreshQuota()
                    },
                    enabled = engine.online && !loadingQuota,
                    modifier = Modifier.size(38.dp)
                ) {
                    if (loadingQuota) {
                        CircularProgressIndicator(modifier = Modifier.size(17.dp), strokeWidth = 2.dp, color = DuetTerracotta)
                    } else {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Refresh usage", tint = DuetInkSecondary, modifier = Modifier.size(20.dp))
                    }
                }
            }

            if (activeModelLabel.isNotBlank() && engine.online) {
                Surface(
                    color = DuetCard,
                    border = BorderStroke(0.75.dp, DuetBorder),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onDismiss()
                            onOpenModelPicker()
                        }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 13.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = DuetTerracotta, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Active Model", fontFamily = AnthropicSans, color = DuetInkMuted, fontSize = 11.5.sp)
                            Text(activeModelLabel, fontFamily = AnthropicSans, fontWeight = FontWeight.SemiBold, color = DuetInk, fontSize = 14.5.sp)
                        }
                        Text("Switch", fontFamily = AnthropicSans, fontWeight = FontWeight.Medium, color = DuetTerracotta, fontSize = 13.sp)
                    }
                }
            }

            dashboard()
            if (engine.online && localStatus != null) {
                LocalLlmCard(
                    status = localStatus,
                    busy = busyLocal,
                    onWarmup = onWarmupLocal,
                    onUnload = onUnloadLocal,
                    onUpdateSettings = onUpdateLocalSettings
                )
            }
            if (engine.online && cursorCap != null) {
                CursorUsageCapCard(
                    cap = cursorCap,
                    saving = savingCursorCap,
                    onSave = onSaveCursorCap
                )
            }
            if (quotas.isNotEmpty()) {
                UsageQuotaStrip(quotas = quotas)
            } else {
                Surface(
                    color = DuetCard,
                    border = BorderStroke(0.8.dp, DuetBorder),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        if (loadingQuota) "Fetching live quota…"
                        else if (!engine.online) "Connect to view model usage."
                        else "Tap refresh to load model usage.",
                        fontFamily = AnthropicSans,
                        color = DuetInkSecondary,
                        fontSize = 14.sp,
                        modifier = Modifier.padding(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun UsageQuotaStrip(quotas: List<QuotaItem>) {
    val byFamily = remember(quotas) { quotas.groupBy { it.family } }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        byFamily.entries.forEach { (family, items) ->
            val shortFam = remember(family) {
                when {
                    family.contains("gemini", ignoreCase = true) -> "Gemini"
                    family.contains("claude", ignoreCase = true) -> "Claude & GPT"
                    else -> family
                }
            }
            Surface(
                color = DuetCard,
                border = BorderStroke(0.8.dp, DuetBorder),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = shortFam,
                        fontFamily = AnthropicSans,
                        color = DuetInk,
                        fontSize = 14.5.sp
                    )
                    // Full-width rows per quota window -> zero truncated reset timestamps!
                    items.forEachIndexed { i, q ->
                        if (i > 0) HorizontalDivider(color = DuetBorder.copy(alpha = 0.6f), thickness = 0.6.dp)
                        val barColor = when {
                            q.remainingPct <= 10 -> DuetDanger
                            q.remainingPct <= 25 -> DuetAmber
                            else -> DuetSage
                        }
                        val windowLabel = when (q.window.lowercase()) {
                            "5h" -> "5-hour window"
                            "weekly" -> "Weekly limit"
                            else -> if (q.window.endsWith("h") && q.window.dropLast(1).toIntOrNull() != null) {
                                "${q.window.dropLast(1)}-hour window"
                            } else q.window
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = windowLabel,
                                    fontFamily = AnthropicSans,
                                    color = DuetInkSecondary,
                                    fontSize = 13.5.sp,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = "${q.remainingPct}%",
                                    fontFamily = AnthropicMono,
                                    color = barColor,
                                    fontSize = 13.sp
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(5.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(DuetSurfaceMuted)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth((q.remainingPct / 100f).coerceIn(0f, 1f))
                                        .fillMaxHeight()
                                        .clip(RoundedCornerShape(50))
                                        .background(barColor)
                                )
                            }
                            if (q.resetAt.isNotBlank()) {
                                Text(
                                    text = resetCaption(q),
                                    fontFamily = AnthropicMono,
                                    color = DuetInkSecondary,
                                    fontSize = 11.5.sp,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun formatCompactTokens(tokens: Int): String {
    val n = tokens.coerceAtLeast(0)
    return when {
        n >= 1_000_000 -> String.format(java.util.Locale.US, "%.1fM", n / 1_000_000f).replace(".0M", "M")
        n >= 1_000 -> String.format(java.util.Locale.US, "%.1fK", n / 1_000f).replace(".0K", "K")
        else -> n.toString()
    }
}

@Composable
private fun CursorUsageCapCard(
    cap: CursorCapConfig,
    saving: Boolean,
    onSave: (enabled: Boolean, maxTurns: Int, maxTokens: Int, period: String) -> Unit
) {
    val haptic = LocalHapticFeedback.current
    var enabled by remember(cap.enabled, cap.maxTurns, cap.maxTokens, cap.period) { mutableStateOf(cap.enabled) }
    var period by remember(cap.enabled, cap.maxTurns, cap.maxTokens, cap.period) { mutableStateOf(cap.period) }
    var turnsText by remember(cap.enabled, cap.maxTurns, cap.maxTokens, cap.period) {
        mutableStateOf(if (cap.maxTurns > 0) cap.maxTurns.toString() else "")
    }
    var tokensKText by remember(cap.enabled, cap.maxTurns, cap.maxTokens, cap.period) {
        mutableStateOf(if (cap.maxTokens > 0) (cap.maxTokens / 1000).coerceAtLeast(1).toString() else "")
    }

    val parsedTurns = turnsText.trim().toIntOrNull()?.coerceIn(0, 100_000) ?: 0
    val parsedTokens = (tokensKText.trim().toIntOrNull()?.coerceIn(0, 1_000_000) ?: 0) * 1000
    val dirty = enabled != cap.enabled || period != cap.period || parsedTurns != cap.maxTurns || parsedTokens != cap.maxTokens
    val periodLabel = if (period == "daily") "today" else "this month"
    val barColor = when {
        cap.exceeded || cap.remainingPct <= 10 -> DuetDanger
        cap.remainingPct <= 25 -> DuetAmber
        else -> DuetSage
    }

    Surface(
        color = DuetCard,
        border = BorderStroke(0.8.dp, if (cap.exceeded) DuetDanger.copy(alpha = 0.55f) else DuetBorder),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Cursor usage cap", fontFamily = AnthropicSans, fontWeight = FontWeight.SemiBold, color = DuetInk, fontSize = 15.sp)
                    val statusLine = when {
                        !cap.installed -> "Install cursor-agent on Linux"
                        !cap.signedIn -> "Run `cursor-agent login` once on Linux"
                        cap.exceeded -> "Cap reached · blocked until reset or raised"
                        else -> "${cap.usedTurns} turns · ${formatCompactTokens(cap.usedTokens)} tokens $periodLabel"
                    }
                    Text(
                        text = statusLine,
                        fontFamily = AnthropicSans,
                        color = if (cap.exceeded) DuetDanger else if (!cap.signedIn) DuetAmber else DuetInkSecondary,
                        fontSize = 12.5.sp
                    )
                }
                Switch(
                    checked = enabled,
                    onCheckedChange = { next ->
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        enabled = next
                        if (next && parsedTurns == 0 && parsedTokens == 0) {
                            turnsText = "100"
                        }
                    },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = DuetTerracotta,
                        uncheckedThumbColor = DuetCard,
                        uncheckedTrackColor = DuetActivePill,
                        uncheckedBorderColor = Color.Transparent
                    )
                )
            }

            if (cap.enabled && (cap.maxTurns > 0 || cap.maxTokens > 0)) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(
                            text = if (cap.maxTurns > 0) "${cap.usedTurns} / ${cap.maxTurns} turns" else "${formatCompactTokens(cap.usedTokens)} / ${formatCompactTokens(cap.maxTokens)} tokens",
                            fontFamily = AnthropicMono,
                            color = DuetInkSecondary,
                            fontSize = 12.sp
                        )
                        Text(
                            text = "${cap.remainingPct}% left",
                            fontFamily = AnthropicMono,
                            color = barColor,
                            fontSize = 12.sp
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(5.dp)
                            .clip(RoundedCornerShape(50))
                            .background(DuetSurfaceMuted)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth((cap.remainingPct / 100f).coerceIn(0f, 1f))
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(50))
                                .background(barColor)
                        )
                    }
                    if (cap.resetAt.isNotBlank()) {
                        Text(
                            text = "Resets ${cap.resetAt}",
                            fontFamily = AnthropicMono,
                            color = DuetInkMuted,
                            fontSize = 11.sp
                        )
                    }
                }
            }

            if (enabled) {
                Surface(
                    color = DuetSurfaceMuted,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(Modifier.fillMaxWidth().padding(3.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        listOf("monthly" to "Monthly", "daily" to "Daily").forEach { (key, label) ->
                            val selected = period == key
                            Surface(
                                color = if (selected) DuetCard else Color.Transparent,
                                shape = RoundedCornerShape(9.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(9.dp))
                                    .clickable {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        period = key
                                    }
                            ) {
                                Box(Modifier.padding(vertical = 7.dp), contentAlignment = Alignment.Center) {
                                    Text(
                                        text = label,
                                        fontFamily = AnthropicSans,
                                        color = if (selected) DuetInk else DuetInkSecondary,
                                        fontSize = 13.sp,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                                    )
                                }
                            }
                        }
                    }
                }

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = turnsText,
                        onValueChange = { s -> turnsText = s.filter { it.isDigit() }.take(6) },
                        label = { Text("Max turns", fontSize = 12.sp) },
                        placeholder = { Text("Unlimited", fontSize = 13.sp) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    )
                    OutlinedTextField(
                        value = tokensKText,
                        onValueChange = { s -> tokensKText = s.filter { it.isDigit() }.take(6) },
                        label = { Text("Max K tokens", fontSize = 12.sp) },
                        placeholder = { Text("Unlimited", fontSize = 13.sp) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    )
                }

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("25" to 25, "100" to 100, "250" to 250, "500" to 500).forEach { (lbl, count) ->
                        val activePreset = parsedTurns == count
                        Surface(
                            color = if (activePreset) DuetActivePill else DuetSurfaceMuted,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    turnsText = count.toString()
                                }
                        ) {
                            Box(Modifier.padding(vertical = 6.dp), contentAlignment = Alignment.Center) {
                                Text(
                                    text = "$lbl turns",
                                    fontFamily = AnthropicSans,
                                    color = if (activePreset) DuetTerracotta else DuetInkSecondary,
                                    fontSize = 12.sp,
                                    fontWeight = if (activePreset) FontWeight.SemiBold else FontWeight.Normal
                                )
                            }
                        }
                    }
                }
            }

            if (dirty) {
                Button(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSave(enabled, parsedTurns, parsedTokens, period)
                    },
                    enabled = !saving,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = DuetTerracotta, contentColor = Color.White),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = if (saving) "Saving…" else if (enabled) "Save Cursor cap" else "Disable Cursor cap",
                        fontFamily = AnthropicSans,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun LocalLlmCard(
    status: LocalLlmStatus,
    busy: Boolean,
    onWarmup: () -> Unit,
    onUnload: () -> Unit,
    onUpdateSettings: (privacyMode: String?, idleUnloadSeconds: Int?) -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val stateColor = when (status.state.lowercase()) {
        "warm", "ready" -> DuetSage
        "standby", "starting" -> DuetAmber
        else -> DuetDanger
    }
    val stateLabel = when (status.state.lowercase()) {
        "warm" -> "Warm"
        "ready" -> "Ready"
        "standby" -> "Standby"
        "starting" -> "Loading…"
        "disabled" -> "Disabled"
        else -> "Unavailable"
    }

    Surface(
        color = DuetCard,
        border = BorderStroke(0.8.dp, DuetBorder),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Local Qwen3.5 4B", fontFamily = AnthropicSans, fontWeight = FontWeight.SemiBold, color = DuetInk, fontSize = 14.5.sp)
                        Spacer(Modifier.width(8.dp))
                        Box(Modifier.size(7.dp).clip(CircleShape).background(stateColor))
                        Spacer(Modifier.width(4.dp))
                        Text(stateLabel, fontFamily = AnthropicMono, color = stateColor, fontSize = 11.5.sp)
                    }
                    Text(
                        text = buildString {
                            if (status.running && status.serverRamMb > 0) append("${status.serverRamMb} MB RAM · ")
                            append("${status.threads}t · ${status.ctxSize} ctx · ${status.systemRamAvailableMb} MB free")
                        },
                        fontFamily = AnthropicMono,
                        color = DuetInkMuted,
                        fontSize = 11.5.sp
                    )
                }
                Button(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        if (status.running) onUnload() else onWarmup()
                    },
                    enabled = !busy && status.available,
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (status.running) DuetSurfaceMuted else DuetTerracotta,
                        contentColor = if (status.running) DuetInk else Color.White
                    )
                ) {
                    Text(
                        text = if (busy) "…" else if (status.running) "Unload" else "Warm up",
                        fontFamily = AnthropicSans,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 12.5.sp
                    )
                }
            }

            // Auto-mode privacy policy
            Text("Auto routing privacy", fontFamily = AnthropicSans, color = DuetInkSecondary, fontSize = 12.sp)
            Surface(
                color = DuetSurfaceMuted,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(Modifier.fillMaxWidth().padding(3.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf(
                        "local_first" to "Local + Cloud",
                        "strict_local" to "Local Only"
                    ).forEach { (key, lbl) ->
                        val selected = status.privacyMode == key
                        Surface(
                            color = if (selected) DuetCard else Color.Transparent,
                            shape = RoundedCornerShape(9.dp),
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(9.dp))
                                .clickable(enabled = !busy) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onUpdateSettings(key, null)
                                }
                        ) {
                            Box(Modifier.padding(vertical = 7.dp), contentAlignment = Alignment.Center) {
                                Text(
                                    text = lbl,
                                    fontFamily = AnthropicSans,
                                    color = if (selected) DuetInk else DuetInkSecondary,
                                    fontSize = 12.5.sp,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                                )
                            }
                        }
                    }
                }
            }

            // Idle auto-unload timer
            Text("Unload after idle", fontFamily = AnthropicSans, color = DuetInkSecondary, fontSize = 12.sp)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("5m" to 300, "10m" to 600, "30m" to 1800, "Never" to 0).forEach { (lbl, secs) ->
                    val active = status.idleUnloadSeconds == secs
                    Surface(
                        color = if (active) DuetActivePill else DuetSurfaceMuted,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(enabled = !busy) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onUpdateSettings(null, secs)
                            }
                    ) {
                        Box(Modifier.padding(vertical = 6.dp), contentAlignment = Alignment.Center) {
                            Text(
                                text = lbl,
                                fontFamily = AnthropicSans,
                                color = if (active) DuetTerracotta else DuetInkSecondary,
                                fontSize = 12.sp,
                                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal
                            )
                        }
                    }
                }
            }
        }
    }
}
