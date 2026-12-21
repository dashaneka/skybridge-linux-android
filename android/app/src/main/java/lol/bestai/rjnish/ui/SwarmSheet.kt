package lol.bestai.rjnish.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import lol.bestai.rjnish.data.ModelOption
import lol.bestai.rjnish.data.SwarmAgentSpec
import lol.bestai.rjnish.data.SwarmConfig

private val ROLE_PRESETS = listOf("Researcher", "Reviewer", "Frontend", "Backend", "Architect", "Critic")

private fun defaultSwarmAgents(models: List<ModelOption>, currentModel: String, defaultModel: String): List<SwarmAgentSpec> {
    val primaryId = currentModel.ifBlank { defaultModel }.ifBlank {
        models.firstOrNull { !it.id.startsWith("codex/") && !it.id.startsWith("auto/") }?.id
            ?: models.firstOrNull()?.id.orEmpty()
    }
    val primaryOpt = models.firstOrNull { it.id == primaryId }
    val codexOpt = models.firstOrNull { it.id.startsWith("codex/") && it.id.contains("astra", ignoreCase = true) }
        ?: models.firstOrNull { it.id.startsWith("codex/") }
        ?: models.firstOrNull { it.id != primaryId }
    val secondId = codexOpt?.id ?: primaryId
    return listOf(
        SwarmAgentSpec(
            id = "a1",
            name = shortModelLabel(primaryId, models, defaultModel),
            model = primaryId,
            role = "Researcher",
            effort = if (primaryId.startsWith("codex/")) primaryOpt?.defaultEffort ?: "high" else "",
            fast = false
        ),
        SwarmAgentSpec(
            id = "a2",
            name = shortModelLabel(secondId, models, defaultModel),
            model = secondId,
            role = "Reviewer",
            effort = if (secondId.startsWith("codex/")) "high" else "",
            fast = false
        )
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SwarmSheet(
    current: SwarmConfig,
    models: List<ModelOption>,
    currentModelId: String,
    defaultModel: String,
    saving: Boolean = false,
    onSave: (SwarmConfig) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val haptic = LocalHapticFeedback.current
    val initialAgents = remember(current, models) {
        if (current.agents.size >= 2) current.agents else defaultSwarmAgents(models, currentModelId, defaultModel)
    }

    var enabled by remember(current) { mutableStateOf(current.enabled) }
    var mode by remember(current) { mutableStateOf(current.mode.ifBlank { "debate" }) }
    val agents = remember(current, models) {
        mutableStateListOf<SwarmAgentSpec>().apply { addAll(initialAgents) }
    }

    fun applyPreset(targetMode: String, role1: String, role2: String) {
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        enabled = true
        mode = targetMode
        val defaults = defaultSwarmAgents(models, currentModelId, defaultModel)
        agents.clear()
        agents.add(defaults[0].copy(role = role1))
        agents.add(defaults[1].copy(role = role2))
    }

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
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header + Opt-in Master Switch
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.Groups, contentDescription = null, tint = DuetTerracotta, modifier = Modifier.size(24.dp))
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("Build a team", fontFamily = RjnishEditorialDisplay, color = DuetInk, fontSize = 29.sp)
                    Text(
                        if (enabled) "For this chat only" else "Off · one assistant",
                        fontFamily = AnthropicSans,
                        color = DuetInkSecondary,
                        fontSize = 12.5.sp
                    )
                }
                Switch(
                    checked = enabled,
                    onCheckedChange = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        enabled = it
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

            Row(Modifier.fillMaxWidth().background(DuetSurfaceMuted,RoundedCornerShape(24.dp)).padding(16.dp),
                horizontalArrangement = Arrangement.Center) {
                agents.forEachIndexed { i,_ ->
                    SkyBloom(listOf(SkyBlue,Color(0xFFFF9962),Color(0xFFAD9AFA),Color(0xFF81DEC3))[i%4],Modifier.size(54.dp))
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    color = if (enabled && mode == "debate") DuetActivePill else DuetCard,
                    border = BorderStroke(0.8.dp, if (enabled && mode == "debate") DuetTerracotta.copy(alpha = 0.5f) else DuetBorder),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { applyPreset("debate", "Researcher", "Reviewer") }
                ) {
                    Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                        Text("Research & Debate", fontFamily = AnthropicSans, fontWeight = FontWeight.SemiBold, color = DuetInk, fontSize = 13.sp)
                        Text("Compare two viewpoints", fontFamily = AnthropicSans, color = DuetInkSecondary, fontSize = 11.5.sp)
                    }
                }
                Surface(
                    color = if (enabled && mode == "build") DuetActivePill else DuetCard,
                    border = BorderStroke(0.8.dp, if (enabled && mode == "build") DuetTerracotta.copy(alpha = 0.5f) else DuetBorder),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { applyPreset("build", "Frontend", "Backend") }
                ) {
                    Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                        Text("Frontend + Backend", fontFamily = AnthropicSans, fontWeight = FontWeight.SemiBold, color = DuetInk, fontSize = 13.sp)
                        Text("Split the work", fontFamily = AnthropicSans, color = DuetInkSecondary, fontSize = 11.5.sp)
                    }
                }
            }

            // Collaboration Mode Picker
            Surface(
                color = DuetSurfaceMuted,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(Modifier.fillMaxWidth().padding(3.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf(
                        "debate" to "Debate",
                        "build" to "Split Build",
                        "parallel" to "Side-by-Side"
                    ).forEach { (key, lbl) ->
                        val selected = mode == key
                        Surface(
                            color = if (selected) DuetCard else Color.Transparent,
                            shape = RoundedCornerShape(9.dp),
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(9.dp))
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    mode = key
                                }
                        ) {
                            Box(Modifier.padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                                Text(
                                    text = lbl,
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

            val modeDesc = when (mode) {
                "debate" -> "All agents research in parallel, cross-review where they agree & disagree, then synthesize one final consensus."
                "build" -> "Each agent works in parallel on its assigned role (e.g. Frontend vs Backend), then checks integration with peers."
                else -> "All agents answer side-by-side in parallel right inside this thread."
            }
            Text(modeDesc, fontFamily = AnthropicSans, color = DuetInkSecondary, fontSize = 12.5.sp, lineHeight = 17.sp)

            // Agent Squad Cards
            agents.forEachIndexed { idx, ag ->
                SwarmAgentCard(
                    index = idx,
                    agent = ag,
                    models = models,
                    defaultModel = defaultModel,
                    canRemove = agents.size > 2,
                    onUpdate = { updated -> agents[idx] = updated },
                    onRemove = { agents.removeAt(idx) }
                )
            }

            if (agents.size < 4) {
                OutlinedButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        val pick = models.firstOrNull { m -> agents.none { it.model == m.id } } ?: models.firstOrNull()
                        val mid = pick?.id ?: defaultModel
                        agents.add(
                            SwarmAgentSpec(
                                id = "a${agents.size + 1}_${System.currentTimeMillis() % 1000}",
                                name = shortModelLabel(mid, models, defaultModel),
                                model = mid,
                                role = if (mode == "build") "Tester" else "Critic",
                                effort = if (mid.startsWith("codex/")) pick?.defaultEffort ?: "medium" else "",
                                fast = false
                            )
                        )
                    },
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(0.8.dp, DuetBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, tint = DuetTerracotta, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Add helper (${agents.size}/4)", fontFamily = AnthropicSans, color = DuetInk, fontSize = 13.5.sp)
                }
            }

            Spacer(Modifier.height(2.dp))
            Button(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onSave(
                        SwarmConfig(
                            enabled = enabled && agents.size >= 2,
                            mode = mode,
                            rounds = if (mode == "debate") 2 else 1,
                            agents = agents.toList(),
                            moderatorId = agents.firstOrNull()?.id.orEmpty()
                        )
                    )
                },
                enabled = !saving,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (enabled) DuetTerracotta else DuetInk,
                    contentColor = Color.White
                ),
                modifier = Modifier.fillMaxWidth().height(48.dp)
            ) {
                Text(
                    text = if (saving) "Saving…" else if (enabled) "Activate Swarm (${agents.size} agents)" else "Keep Single-Agent Mode",
                    fontFamily = AnthropicSans,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 15.sp
                )
            }
        }
    }
}

@Composable
private fun SwarmAgentCard(
    index: Int,
    agent: SwarmAgentSpec,
    models: List<ModelOption>,
    defaultModel: String,
    canRemove: Boolean,
    onUpdate: (SwarmAgentSpec) -> Unit,
    onRemove: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    var modelMenuOpen by remember { mutableStateOf(false) }
    val selectedModelOpt = remember(agent.model, models) { models.firstOrNull { it.id == agent.model } }
    val isCodex = agent.model.startsWith("codex/")
    val efforts = remember(selectedModelOpt, isCodex) {
        val list = selectedModelOpt?.efforts.orEmpty()
        if (list.isNotEmpty()) list else if (isCodex) listOf("low", "medium", "high", "xhigh") else emptyList()
    }

    Surface(
        color = DuetCard,
        border = BorderStroke(0.8.dp, DuetBorder),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(if (index == 0) DuetTerracotta else DuetSage),
                    contentAlignment = Alignment.Center
                ) {
                    Text("${index + 1}", fontFamily = AnthropicMono, color = Color.White, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    if (index == 0) "Lead Agent" else "Agent ${index + 1}",
                    fontFamily = AnthropicSans,
                    fontWeight = FontWeight.SemiBold,
                    color = DuetInk,
                    fontSize = 13.5.sp,
                    modifier = Modifier.weight(1f)
                )
                if (canRemove) {
                    IconButton(onClick = onRemove, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Rounded.Close, contentDescription = "Remove agent", tint = DuetInkMuted, modifier = Modifier.size(16.dp))
                    }
                }
            }

            // Model dropdown selector
            Box {
                Surface(
                    color = DuetSurfaceMuted,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { modelMenuOpen = true }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = DuetTerracotta, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = shortModelLabel(agent.model, models, defaultModel),
                            fontFamily = AnthropicSans,
                            fontWeight = FontWeight.Medium,
                            color = DuetInk,
                            fontSize = 14.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Pick model", tint = DuetInkSecondary, modifier = Modifier.size(18.dp))
                    }
                }
                DropdownMenu(
                    expanded = modelMenuOpen,
                    onDismissRequest = { modelMenuOpen = false },
                    modifier = Modifier.heightIn(max = 320.dp).background(DuetCard)
                ) {
                    models.filter { !it.id.startsWith("auto/") }.forEach { m ->
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = shortModelLabel(m.id, models, defaultModel),
                                    fontFamily = AnthropicSans,
                                    color = if (m.id == agent.model) DuetTerracotta else DuetInk,
                                    fontWeight = if (m.id == agent.model) FontWeight.SemiBold else FontWeight.Normal,
                                    fontSize = 14.sp
                                )
                            },
                            onClick = {
                                modelMenuOpen = false
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onUpdate(
                                    agent.copy(
                                        model = m.id,
                                        name = shortModelLabel(m.id, models, defaultModel),
                                        effort = if (m.id.startsWith("codex/")) m.defaultEffort.ifBlank { "high" } else "",
                                        fast = if (m.id.startsWith("codex/")) agent.fast else false
                                    )
                                )
                            }
                        )
                    }
                }
            }

            // Codex Thinking Effort & Fast controls (for Astra / Codex models!)
            if (isCodex && efforts.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    efforts.forEach { lvl ->
                        val active = (agent.effort.ifBlank { selectedModelOpt?.defaultEffort ?: "medium" }) == lvl
                        val lbl = if (lvl == "xhigh") "XHigh" else lvl.replaceFirstChar { it.titlecase() }
                        Surface(
                            color = if (active) DuetActivePill else DuetSurfaceMuted,
                            shape = RoundedCornerShape(9.dp),
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(9.dp))
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onUpdate(agent.copy(effort = lvl))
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
                    if (selectedModelOpt?.fastAvailable != false) {
                        Surface(
                            color = if (agent.fast) DuetTerracotta else DuetSurfaceMuted,
                            shape = RoundedCornerShape(9.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(9.dp))
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onUpdate(agent.copy(fast = !agent.fast))
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Rounded.Bolt, contentDescription = "Fast", tint = if (agent.fast) Color.White else DuetInkSecondary, modifier = Modifier.size(14.dp))
                                Text("Fast", fontFamily = AnthropicSans, color = if (agent.fast) Color.White else DuetInkSecondary, fontSize = 11.5.sp)
                            }
                        }
                    }
                }
            }

            // Quick role chips + custom role input
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ROLE_PRESETS.forEach { preset ->
                    val chosen = agent.role.equals(preset, ignoreCase = true)
                    Surface(
                        color = if (chosen) DuetActivePill else DuetSurfaceMuted,
                        shape = RoundedCornerShape(50),
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onUpdate(agent.copy(role = preset))
                            }
                    ) {
                        Text(
                            text = preset,
                            fontFamily = AnthropicSans,
                            color = if (chosen) DuetTerracotta else DuetInkSecondary,
                            fontSize = 11.5.sp,
                            fontWeight = if (chosen) FontWeight.SemiBold else FontWeight.Normal,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
            }
            OutlinedTextField(
                value = agent.role,
                onValueChange = { onUpdate(agent.copy(role = it.take(40))) },
                placeholder = { Text("Custom role (e.g. Frontend, Backend, Fact-Checker)", fontSize = 12.5.sp) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            )
        }
    }
}
