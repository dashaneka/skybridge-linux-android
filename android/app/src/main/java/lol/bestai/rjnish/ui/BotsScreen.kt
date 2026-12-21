package lol.bestai.rjnish.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import lol.bestai.rjnish.data.BotItem
import lol.bestai.rjnish.data.BriefItem
import lol.bestai.rjnish.data.EngineStatus
import lol.bestai.rjnish.data.MemoryItem
import lol.bestai.rjnish.data.RoutineItem
import lol.bestai.rjnish.data.SkillItem

@Composable
fun BotsRosterScreen(
    bots: List<BotItem>,
    engine: EngineStatus,
    onSelectBot: (BotItem) -> Unit,
    onCreateBotClick: () -> Unit,
    onDetails: (BotItem) -> Unit,
    onStyle: (BotItem) -> Unit,
    onOpenCloud: () -> Unit
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(DuetCanvas),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (!engine.online) {
            item {
                Button(
                    onClick = onOpenCloud,
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.buttonColors(containerColor = DuetInk, contentColor = DuetOnInk),
                    modifier = Modifier.fillMaxWidth().height(44.dp)
                ) { Text("Open Antigravity Cloud", fontFamily = AnthropicSans) }
            }
        }

        if (engine.online) item {
            Button(onClick=onCreateBotClick,modifier=Modifier.fillMaxWidth().height(48.dp),
                colors=ButtonDefaults.buttonColors(containerColor=SkyBlue,contentColor=Color.White)) {
                Text("+   New companion",fontFamily=AnthropicSans)
            }
        }
        items(bots, key = { it.id }) { bot ->
            val accent = if (bot.isMain) DuetTerracotta else parseHexColor(bot.accentColor, DuetTerracotta)
            Surface(
                color = DuetCard,
                border = BorderStroke(1.dp, DuetBorder),
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelectBot(bot) }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    DotPlushMascot(accent,bot.avatar,44.dp)
                    Spacer(Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(bot.name, fontFamily = AnthropicSans, color = DuetInk, fontSize = 16.sp)
                        Text(
                            bot.role.ifBlank { "Custom Agent" },
                            fontFamily = AnthropicSans,
                            color = DuetInkSecondary,
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    androidx.compose.material3.TextButton(onClick = { onStyle(bot) }) {
                        Text("Style",color=GlassAction)
                    }
                    androidx.compose.material3.TextButton(onClick = { onDetails(bot) }) {
                        Text("Details",color=GlassAction)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CreateBotDialog(
    availableSkills: List<SkillItem>,
    onDismiss: () -> Unit,
    onCreate: (
        name: String,
        role: String,
        avatar: String,
        color: String,
        prompt: String,
        model: String,
        skills: List<String>
    ) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var role by remember { mutableStateOf("") }
    var avatar by remember { mutableStateOf("c:tri") }
    var color by remember { mutableStateOf(suggestColorHexForEmoji("c:tri")) }
    var prompt by remember { mutableStateOf("") }
    var model by remember { mutableStateOf("") }
    val selectedSkills = remember { mutableStateListOf<String>() }

    val previewAccent = remember(color, avatar, DuetIsDark) { resolveDotAccentColor(color, avatar, DuetIsDark) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = DuetCard,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                DotPlushMascot(accent = previewAccent, emoji = avatar, size = 34.dp, breathing = true)
                Text("New companion", fontFamily = RjnishEditorialDisplay, color = DuetInk, fontSize = 25.sp)
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = role, onValueChange = { role = it }, label = { Text("Role") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    RJNISH_CHARACTERS.forEach { preset ->
                        val sel = avatar == preset.id
                        val c = resolveDotAccentColor(preset.defaultHex, preset.id, DuetIsDark)
                        Surface(
                            color = if (sel) previewAccent.copy(alpha = 0.16f) else DuetSurfaceMuted,
                            border = if (sel) BorderStroke(1.3.dp, previewAccent) else null,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.size(42.dp).clickable {
                                avatar = preset.id
                                color = preset.defaultHex
                            }
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                DotPlushMascot(accent = if (sel) previewAccent else c, emoji = preset.id, size = 28.dp)
                            }
                        }
                    }
                    DOT_EMOJI_PRESETS.forEach { emo ->
                        Surface(
                            color = if (avatar == emo) previewAccent.copy(alpha = 0.22f) else DuetSurfaceMuted,
                            border = if (avatar == emo) BorderStroke(1.3.dp, previewAccent) else null,
                            shape = CircleShape,
                            modifier = Modifier.size(42.dp).clickable {
                                avatar = emo
                                color = suggestColorHexForEmoji(emo)
                            }
                        ) { Box(contentAlignment = Alignment.Center) { Text(emo, fontSize = 17.sp) } }
                    }
                }
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    DOT_COLOR_PRESETS.forEach { swatch ->
                        Box(
                            modifier = Modifier.size(28.dp).clip(CircleShape).background(swatch.color).clickable { color = swatch.hex }
                        ) {
                            if (color.equals(swatch.hex, ignoreCase = true)) {
                                Box(modifier = Modifier.size(9.dp).align(Alignment.Center).clip(CircleShape).background(dotContrastInk(swatch.color)))
                            }
                        }
                    }
                }
                OutlinedTextField(value = prompt, onValueChange = { prompt = it }, label = { Text("Instructions") }, minLines = 3, maxLines = 5, modifier = Modifier.fillMaxWidth())
                if (availableSkills.isNotEmpty()) {
                    Text("Local Skills", fontFamily = AnthropicSans, color = DuetInkSecondary, fontSize = 12.sp)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        availableSkills.forEach { sk ->
                            val picked = selectedSkills.contains(sk.name)
                            FilterChip(
                                selected = picked,
                                onClick = { if (picked) selectedSkills.remove(sk.name) else selectedSkills.add(sk.name) },
                                label = { Text(sk.name, fontFamily = AnthropicMono, fontSize = 11.sp) }
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (name.isNotBlank()) {
                        onCreate(name.trim(), role.trim(), avatar, color, prompt.trim(), model.trim(), selectedSkills.toList())
                    }
                },
                enabled = name.isNotBlank(),
                shape = RoundedCornerShape(50),
                colors = ButtonDefaults.buttonColors(containerColor = DuetInk, contentColor = DuetOnInk)
            ) { Text("Create", fontFamily = AnthropicSans) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", fontFamily = AnthropicSans, color = DuetInkSecondary) }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BotDetailsDialog(
    bot: BotItem,
    initialTab: Int,
    canClearChat: Boolean,
    availableSkills: List<SkillItem>,
    memories: List<MemoryItem>,
    editable: Boolean,
    routines: List<RoutineItem>,
    onDismiss: () -> Unit,
    onSavePersona: (name: String, role: String, prompt: String, model: String, skills: List<String>) -> Unit,
    onAddMemory: (content: String, scope: String) -> Unit,
    onDeleteMemory: (String) -> Unit,
    onCreateRoutine: (name: String, prompt: String, cron: String) -> Unit,
    onToggleRoutine: (String, Boolean) -> Unit,
    onDeleteRoutine: (String) -> Unit,
    onRunRoutineNow: (String) -> Unit,
    onDeleteBot: () -> Unit,
    onClearChat: () -> Unit
) {
    var tab by remember { mutableIntStateOf(initialTab) }
    var name by remember { mutableStateOf(bot.name) }
    var role by remember { mutableStateOf(bot.role) }
    var prompt by remember { mutableStateOf(bot.systemPrompt) }
    var model by remember { mutableStateOf(bot.model) }
    val skills = remember { mutableStateListOf<String>().apply { addAll(bot.skills) } }

    var newMem by remember { mutableStateOf("") }
    var memGlobal by remember { mutableStateOf(false) }

    var rtnName by remember { mutableStateOf("") }
    var rtnPrompt by remember { mutableStateOf("") }
    var hour by remember { mutableIntStateOf(8) }
    var minute by remember { mutableIntStateOf(0) }
    var repeat by remember { mutableIntStateOf(0) }
    var custom by remember { mutableStateOf("0 8 * * *") }
    val rtnCron = if(repeat == 2) custom else "$minute $hour * * " + if(repeat == 0) "*" else "1-5"
    val context = androidx.compose.ui.platform.LocalContext.current

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = DuetCard,
        title = { Text(bot.name, fontFamily = AnthropicSerif, color = DuetInk, fontSize = 21.sp) },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                SkyOptions(listOf("Profile","Memory","Routines"), tab) { tab = it }
                Spacer(Modifier.height(10.dp))

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(330.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    when (tab) {
                        0 -> {
                            OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(value = role, onValueChange = { role = it }, label = { Text("Role") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(value = prompt, onValueChange = { prompt = it }, label = { Text("Instructions") }, minLines = 3, maxLines = 6, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(value = model, onValueChange = { model = it }, label = { Text("Model (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            if (availableSkills.isNotEmpty()) {
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    availableSkills.forEach { sk ->
                                        val picked = skills.contains(sk.name)
                                        FilterChip(
                                            selected = picked,
                                            onClick = { if (picked) skills.remove(sk.name) else skills.add(sk.name) },
                                            label = { Text(sk.name, fontFamily = AnthropicMono, fontSize = 11.sp) }
                                        )
                                    }
                                }
                            }
                            Button(
                                onClick = { onSavePersona(name.trim(), role.trim(), prompt.trim(), model.trim(), skills.toList()) },
                                shape = RoundedCornerShape(50),
                                colors = ButtonDefaults.buttonColors(containerColor = DuetInk, contentColor = DuetOnInk),
                                modifier = Modifier.fillMaxWidth()
                            ) { Text("Save", fontFamily = AnthropicSans) }

                            HorizontalDivider(color = DuetBorder, modifier = Modifier.padding(vertical = 4.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (canClearChat) TextButton(onClick = onClearChat) { Text("Clear chat", fontFamily = AnthropicSans, color = DuetAmber) }
                                if (!bot.isMain) {
                                    TextButton(onClick = onDeleteBot) { Text("Delete bot", fontFamily = AnthropicSans, color = DuetDanger) }
                                }
                            }
                        }

                        1 -> {
                            if (editable) {
                            OutlinedTextField(value = newMem, onValueChange = { newMem = it }, label = { Text("Remember something…") }, modifier = Modifier.fillMaxWidth())
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("All bots", fontFamily = AnthropicSans, color = DuetInkSecondary, fontSize = 12.sp, modifier = Modifier.weight(1f))
                                Switch(checked = memGlobal, onCheckedChange = { memGlobal = it })
                                Spacer(Modifier.width(8.dp))
                                Button(
                                    onClick = {
                                        if (newMem.isNotBlank()) {
                                            onAddMemory(newMem.trim(), if (memGlobal) "global" else "bot")
                                            newMem = ""
                                        }
                                    },
                                    enabled = newMem.isNotBlank(),
                                    shape = RoundedCornerShape(50),
                                    colors = ButtonDefaults.buttonColors(containerColor = DuetInk, contentColor = DuetOnInk)
                                ) { Text("Add", fontFamily = AnthropicSans) }
                            }
                            } else Text("Read only · Select Gemini or Codex to edit", color = DuetInkSecondary)
                            memories.forEach { mem ->
                                Surface(color = DuetSurfaceMuted, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                                    Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Text(mem.content, fontFamily = AnthropicSans, color = DuetInk, fontSize = 13.sp, modifier = Modifier.weight(1f))
                                        if (editable) IconButton(onClick = { onDeleteMemory(mem.id) }, modifier = Modifier.size(30.dp)) {
                                            Icon(Icons.Rounded.Delete, contentDescription = "Delete", tint = DuetInkSecondary, modifier = Modifier.size(16.dp))
                                        }
                                    }
                                }
                            }
                        }

                        2 -> {
                            OutlinedTextField(value = rtnName, onValueChange = { rtnName = it }, label = { Text("Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(value = rtnPrompt, onValueChange = { rtnPrompt = it }, label = { Text("Prompt") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                            SkyOptions(listOf("Daily","Weekdays","Custom"),repeat) { repeat=it }
                            if (repeat == 2) {
                                OutlinedTextField(value = custom, onValueChange = { custom = it }, label = { Text("Cron schedule") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            } else {
                                TextButton(onClick = {
                                    android.app.TimePickerDialog(context, { _, h, m -> hour=h; minute=m },hour,minute,true).show()
                                }) {
                                    Text("Time on Linux   %02d:%02d".format(hour,minute),fontFamily=AnthropicSans,color=GlassAction)
                                }
                            }
                            Button(
                                onClick = {
                                    if (rtnName.isNotBlank() && rtnPrompt.isNotBlank() && rtnCron.isNotBlank()) {
                                        onCreateRoutine(rtnName.trim(), rtnPrompt.trim(), rtnCron.trim())
                                        rtnName = ""
                                        rtnPrompt = ""
                                    }
                                },
                                enabled = rtnName.isNotBlank() && rtnPrompt.isNotBlank(),
                                shape = RoundedCornerShape(50),
                                colors = ButtonDefaults.buttonColors(containerColor = DuetInk, contentColor = DuetOnInk),
                                modifier = Modifier.fillMaxWidth()
                            ) { Text("Add", fontFamily = AnthropicSans) }

                            routines.forEach { r ->
                                Surface(color = DuetSurfaceMuted, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                                    Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(r.name, fontFamily = AnthropicSans, color = DuetInk, fontSize = 13.sp)
                                            Text(scheduleLabel(r.cron), fontFamily = AnthropicSans, color = DuetInkSecondary, fontSize = 11.sp)
                                        }
                                        IconButton(onClick = { onRunRoutineNow(r.id) }, modifier = Modifier.size(30.dp)) {
                                            Icon(Icons.Rounded.PlayArrow, contentDescription = "Run", tint = DuetInk)
                                        }
                                        Switch(checked = r.enabled, onCheckedChange = { onToggleRoutine(r.id, it) })
                                        IconButton(onClick = { onDeleteRoutine(r.id) }, modifier = Modifier.size(30.dp)) {
                                            Icon(Icons.Rounded.Delete, contentDescription = "Delete", tint = DuetInkSecondary, modifier = Modifier.size(16.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Done", fontFamily = AnthropicSans, color = DuetInk) }
        }
    )
}

private fun scheduleLabel(cron: String): String {
    val parts = cron.trim().split(" ")
    if (parts.size != 5 || parts[2] != "*" || parts[3] != "*") return cron
    val days = when(parts[4]) { "*" -> "Daily"; "1-5" -> "Weekdays"; else -> return cron }
    return "%s · %02d:%02d".format(days,parts[1].toIntOrNull() ?: return cron,parts[0].toIntOrNull() ?: return cron)
}
