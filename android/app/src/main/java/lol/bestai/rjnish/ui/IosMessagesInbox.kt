package lol.bestai.rjnish.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.rounded.AccountTree
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.LaptopMac
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import lol.bestai.rjnish.data.ChatItem
import lol.bestai.rjnish.data.DesktopThreadItem
import lol.bestai.rjnish.data.EngineStatus
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.OffsetDateTime
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs

/**
 * Shared ISO-8601 timestamp helpers for Authentic Apple iOS Messages formatting.
 */
fun parseIsoEpochMs(iso: String?): Long {
    val s = iso?.trim().orEmpty()
    if (s.isEmpty()) return 0L
    return try {
        Instant.parse(s).toEpochMilli()
    } catch (_: Exception) {
        try {
            OffsetDateTime.parse(s).toInstant().toEpochMilli()
        } catch (_: Exception) {
            try {
                val normalized = s.replace(" ", "T") + if (s.endsWith("Z") || s.contains("+")) "" else "Z"
                Instant.parse(normalized).toEpochMilli()
            } catch (_: Exception) {
                0L
            }
        }
    }
}

@Composable
fun formatIosInboxTime(iso: String?): String {
    val ms = parseIsoEpochMs(iso)
    if (ms <= 0L) return ""
    val target = Calendar.getInstance().apply { timeInMillis = ms }
    val now = Calendar.getInstance()
    val sameYear = target.get(Calendar.YEAR) == now.get(Calendar.YEAR)
    val sameDay = sameYear && target.get(Calendar.DAY_OF_YEAR) == now.get(Calendar.DAY_OF_YEAR)
    if (sameDay) {
        return android.text.format.DateFormat.getTimeFormat(androidx.compose.ui.platform.LocalContext.current).format(Date(ms))
    }
    val yesterday = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -1) }
    if (target.get(Calendar.YEAR) == yesterday.get(Calendar.YEAR) &&
        target.get(Calendar.DAY_OF_YEAR) == yesterday.get(Calendar.DAY_OF_YEAR)
    ) {
        return "Yesterday"
    }
    val diffDays = ((now.timeInMillis - ms) / 86_400_000L)
    if (diffDays in 0..6) {
        return SimpleDateFormat("EEEE", Locale.US).format(Date(ms))
    }
    return SimpleDateFormat(if (sameYear) "MMM d" else "M/d/yy", Locale.US).format(Date(ms))
}

fun formatIosBubbleTime(iso: String?): String {
    val ms = parseIsoEpochMs(iso)
    if (ms <= 0L) return ""
    return SimpleDateFormat("h:mm a", Locale.US).format(Date(ms))
}

fun formatIosSectionTimestamp(iso: String?): String {
    val ms = parseIsoEpochMs(iso)
    if (ms <= 0L) return ""
    val target = Calendar.getInstance().apply { timeInMillis = ms }
    val now = Calendar.getInstance()
    val timeStr = SimpleDateFormat("HH:mm", Locale.US).format(Date(ms))
    val sameYear = target.get(Calendar.YEAR) == now.get(Calendar.YEAR)
    val sameDay = sameYear && target.get(Calendar.DAY_OF_YEAR) == now.get(Calendar.DAY_OF_YEAR)
    if (sameDay) return "Today · $timeStr"
    val yesterday = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -1) }
    if (target.get(Calendar.YEAR) == yesterday.get(Calendar.YEAR) &&
        target.get(Calendar.DAY_OF_YEAR) == yesterday.get(Calendar.DAY_OF_YEAR)
    ) {
        return "Yesterday · $timeStr"
    }
    val diffDays = ((now.timeInMillis - ms) / 86_400_000L)
    if (diffDays in 0..6) {
        return "${SimpleDateFormat("EEEE", Locale.US).format(Date(ms))} · $timeStr"
    }
    val dateStr = SimpleDateFormat(if (sameYear) "EEE, MMM d" else "MMM d, yyyy", Locale.US).format(Date(ms))
    return "$dateStr · $timeStr"
}

private fun cleanInboxPreview(raw: String?): String {
    if (raw.isNullOrBlank()) return "No messages yet"
    val hasAttachment = raw.contains("[Attached file:")
    val stripped = raw
        .replace(Regex("""\[Attached file:\s*[^\]]+]\n?"""), "")
        .replace(Regex("""^\[Replying to [^\]]+\]:\s*"[\s\S]*?"\n+"""), "")
        .replace(Regex("""\[\[PHONE_ACTION:\{.*?\}\]\]"""), "")
        .replace(Regex("""!\[[^\]]*\]\([^)]+\)"""), "Photo ")
        .replace(Regex("""\[([^\]]+)\]\([^)]+\)"""), "$1")
        .replace(Regex("""[#*_`>]"""), "")
        .replace(Regex("""\s+"""), " ")
        .trim()
    return when {
        stripped.isNotBlank() -> stripped
        hasAttachment -> "Attachment"
        else -> "No messages yet"
    }
}

/**
 * Calm, harmonious warm-editorial monogram circle so every thread has a distinct,
 * whisper-clean iOS avatar instead of 15 identical repeated logos.
 */
@Composable
private fun IosChatMonogram(
    chat: ChatItem,
    size: Dp = 42.dp
) {
    val isMainBot = chat.botId == "main"
    val initial = remember(chat.title) {
        val ch = chat.title.trim().firstOrNull { it.isLetterOrDigit() }
        ch?.uppercaseChar()?.toString() ?: "R"
    }
    val paletteLight = remember {
        listOf(
            Color(0xFFECE6DA) to Color(0xFF7B5D45), // Warm Sand
            Color(0xFFF3E2DC) to Color(0xFFB8543C), // Soft Terracotta Mist
            Color(0xFFE3EBE5) to Color(0xFF3E6F57), // Sage Mist
            Color(0xFFE7E6EC) to Color(0xFF565770), // Quiet Slate
            Color(0xFFF1E9D8) to Color(0xFF8C6A2E), // Soft Ochre
        )
    }
    val paletteDark = remember {
        listOf(
            Color(0xFF2B2822) to Color(0xFFD5C4AD), // Warm Stone
            Color(0xFF33231E) to Color(0xFFE4846C), // Terracotta Dusk
            Color(0xFF212C26) to Color(0xFF8AC4A4), // Sage Night
            Color(0xFF26262E) to Color(0xFFB3B5CE), // Slate Dusk
            Color(0xFF2F2A1F) to Color(0xFFD8B878), // Ochre Night
        )
    }
    val idx = remember(chat.id) { abs(chat.id.hashCode()) % 5 }
    val (bg, fg) = if (DuetIsDark) paletteDark[idx] else paletteLight[idx]

    Surface(
        color = bg,
        shape = CircleShape,
        modifier = Modifier.size(size)
    ) {
        Box(contentAlignment = Alignment.Center) {
            if (!isMainBot && chat.botAvatar.isNotBlank()) {
                Text(
                    text = chat.botAvatar,
                    fontSize = (size.value * 0.46f).sp
                )
            } else {
                Text(
                    text = initial,
                    fontFamily = AnthropicSans,
                    fontWeight = FontWeight.SemiBold,
                    color = fg,
                    fontSize = (size.value * 0.40f).sp
                )
            }
        }
    }
}

/**
 * Ultra-Clean Pure iOS Messages Full-Screen Inbox:
 * Minimal 2-button top bar, pure airy "Messages" title, slim iOS search pill,
 * distinct calm monogram avatars, and generous whitespace.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun IosMessagesInboxScreen(
    chats: List<ChatItem>,
    desktopThreads: List<DesktopThreadItem>,
    activeChatId: String,
    streamingChatId: String?,
    engine: EngineStatus,
    onNewChat: () -> Unit,
    onNewProjectChat: () -> Unit,
    onSelectChat: (ChatItem) -> Unit,
    onSelectDesktopThread: (DesktopThreadItem) -> Unit,
    onRefreshDesktopThreads: () -> Unit,
    onToggleStarChat: (ChatItem) -> Unit,
    onRenameChat: (String, String) -> Unit,
    onDeleteChat: (String) -> Unit,
    onOpenBots: () -> Unit,
    onOpenProfile: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    var searchQuery by remember { mutableStateOf("") }
    var activeTab by remember { mutableStateOf("ALL") } // "ALL" | "DESKTOP"
    var projectFilter by remember { mutableStateOf("") }
    var showTopMenu by remember { mutableStateOf(false) }
    var contextChat by remember { mutableStateOf<ChatItem?>(null) }
    var renamingChat by remember { mutableStateOf<ChatItem?>(null) }

    val projectNames = remember(chats) {
        chats.mapNotNull { it.projectName.takeIf { n -> n.isNotBlank() } }.distinct().sorted()
    }
    val filteredChats = remember(chats, searchQuery, projectFilter) {
        val q = searchQuery.trim().lowercase()
        chats.filter { c ->
            (projectFilter.isEmpty() || c.projectName == projectFilter) &&
                (q.isEmpty() ||
                    c.title.lowercase().contains(q) ||
                    (c.lastMessage ?: "").lowercase().contains(q) ||
                    c.projectName.lowercase().contains(q))
        }
    }
    val pinnedChats = remember(filteredChats, searchQuery) {
        if (searchQuery.isNotBlank()) emptyList() else filteredChats.filter { it.starred }
    }
    val listChats = remember(filteredChats, searchQuery, activeChatId) {
        val base = if (searchQuery.isNotBlank()) filteredChats else filteredChats.filter { !it.starred }
        if (searchQuery.isNotBlank()) base
        else base.filter { it.messageCount > 0 || it.id == activeChatId || it.isRunning }
    }
    val filteredDesktop = remember(desktopThreads, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) desktopThreads else desktopThreads.filter { it.title.lowercase().contains(q) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(DuetCanvas)
    ) {
        // Minimal Pure iOS Top Bar: Left quiet menu (or ‹ Messages when in Desktop) · Right single terracotta Compose icon
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (activeTab == "DESKTOP") {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            activeTab = "ALL"
                        }
                        .padding(horizontal = 4.dp, vertical = 4.dp)
                ) {
                    Icon(
                        Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                        contentDescription = "Messages",
                        tint = DuetTerracotta,
                        modifier = Modifier.size(25.dp)
                    )
                    Text("Messages", fontFamily = AnthropicSans, color = DuetTerracotta, fontSize = 16.sp)
                }
            } else {
                Box {
                    IconButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            showTopMenu = true
                        },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            Icons.Rounded.MoreHoriz,
                            contentDescription = "Menu",
                            tint = DuetTerracotta,
                            modifier = Modifier.size(24.dp)
                        )
                    }

                    DropdownMenu(
                        expanded = showTopMenu,
                        onDismissRequest = { showTopMenu = false },
                        modifier = Modifier.background(DuetCard)
                    ) {
                        DropdownMenuItem(
                            text = { Text("Desktop Threads", fontFamily = AnthropicSans, color = DuetInk, fontSize = 15.sp) },
                            leadingIcon = { Icon(Icons.Rounded.LaptopMac, contentDescription = null, tint = DuetTerracotta, modifier = Modifier.size(18.dp)) },
                            onClick = {
                                showTopMenu = false
                                activeTab = "DESKTOP"
                                onRefreshDesktopThreads()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Projects & Worktrees", fontFamily = AnthropicSans, color = DuetInk, fontSize = 15.sp) },
                            leadingIcon = { Icon(Icons.Rounded.AccountTree, contentDescription = null, tint = DuetInkSecondary, modifier = Modifier.size(18.dp)) },
                            onClick = {
                                showTopMenu = false
                                onNewProjectChat()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Bots", fontFamily = AnthropicSans, color = DuetInk, fontSize = 15.sp) },
                            leadingIcon = { Icon(Icons.Outlined.GridView, contentDescription = null, tint = DuetInkSecondary, modifier = Modifier.size(18.dp)) },
                            onClick = {
                                showTopMenu = false
                                onOpenBots()
                            }
                        )
                        HorizontalDivider(color = DuetBorder.copy(alpha = 0.6f), thickness = 0.6.dp)
                        DropdownMenuItem(
                            text = { Text("Profile, Theme & Usage", fontFamily = AnthropicSans, color = DuetInk, fontSize = 15.sp) },
                            leadingIcon = { Icon(Icons.Rounded.Person, contentDescription = null, tint = DuetInkSecondary, modifier = Modifier.size(18.dp)) },
                            onClick = {
                                showTopMenu = false
                                onOpenProfile()
                            }
                        )
                    }
                }
            }

            Spacer(Modifier.weight(1f))

            IconButton(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onNewChat()
                },
                enabled = engine.online,
                modifier = Modifier.size(36.dp)
            ) {
                Icon(
                    Icons.Rounded.EditNote,
                    contentDescription = "New Message",
                    tint = if (engine.online) DuetTerracotta else DuetInkMuted,
                    modifier = Modifier.size(24.dp)
                )
            }
        }

        // Pure, Airy iOS Large Title (zero competing controls crammed beside it)
        Text(
            text = if (activeTab == "DESKTOP") "Desktop" else "Messages",
            fontFamily = AnthropicSans,
            fontWeight = FontWeight.Bold,
            color = DuetInk,
            fontSize = 31.sp,
            letterSpacing = (-0.6).sp,
            modifier = Modifier.padding(start = 18.dp, end = 18.dp, top = 0.dp, bottom = 10.dp)
        )

        // Slim, Quiet iOS Search Capsule
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(DuetSurfaceMuted)
                .padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Rounded.Search, contentDescription = null, tint = DuetInkMuted, modifier = Modifier.size(17.dp))
            Spacer(Modifier.width(6.dp))
            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                if (searchQuery.isEmpty()) {
                    Text("Search", fontFamily = AnthropicSans, color = DuetInkMuted, fontSize = 15.sp)
                }
                BasicTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    singleLine = true,
                    textStyle = TextStyle(color = DuetInk, fontSize = 15.sp, fontFamily = AnthropicSans),
                    cursorBrush = SolidColor(DuetTerracotta),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            if (searchQuery.isNotEmpty()) {
                Surface(
                    color = DuetInkMuted.copy(alpha = 0.35f),
                    shape = CircleShape,
                    modifier = Modifier
                        .size(17.dp)
                        .clip(CircleShape)
                        .clickable { searchQuery = "" }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Close, contentDescription = "Clear", tint = DuetCanvas, modifier = Modifier.size(11.dp))
                    }
                }
            }
        }

        // Optional Project Filter Chips (only when project-bound chats exist)
        if (activeTab == "ALL" && projectNames.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 9.dp, start = 16.dp, end = 16.dp)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                (listOf("") + projectNames).forEach { proj ->
                    val sel = projectFilter == proj
                    Surface(
                        color = if (sel) DuetTerracotta else DuetSurfaceMuted,
                        shape = RoundedCornerShape(50),
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                projectFilter = proj
                            }
                    ) {
                        Text(
                            text = if (proj.isEmpty()) "All" else proj,
                            fontFamily = AnthropicSans,
                            fontWeight = if (sel) FontWeight.Medium else FontWeight.Normal,
                            color = if (sel) Color.White else DuetInkSecondary,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(bottom = 28.dp)
        ) {
            if (activeTab == "DESKTOP") {
                if (filteredDesktop.isEmpty()) {
                    item(key = "desktop_empty") {
                        Box(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp, horizontal = 24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (!engine.online) "Connect to view Desktop threads"
                                else if (searchQuery.isNotBlank()) "No matching Desktop threads"
                                else "No Desktop threads found",
                                fontFamily = AnthropicSans,
                                color = DuetInkMuted,
                                fontSize = 14.5.sp,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                } else {
                    itemsIndexed(filteredDesktop, key = { _, dt -> "dt_${dt.id}" }) { idx, dt ->
                        IosDesktopInboxRow(
                            thread = dt,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSelectDesktopThread(dt)
                            }
                        )
                        if (idx < filteredDesktop.lastIndex) {
                            HorizontalDivider(
                                color = DuetBorder.copy(alpha = 0.45f),
                                thickness = 0.5.dp,
                                modifier = Modifier.padding(start = 70.dp)
                            )
                        }
                    }
                }
            } else {
                // Iconic iOS Pinned Circular Avatars Grid (for Starred Conversations!)
                if (pinnedChats.isNotEmpty()) {
                    item(key = "ios_pinned_grid") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            pinnedChats.chunked(3).forEach { rowChats ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceEvenly
                                ) {
                                    rowChats.forEach { chat ->
                                        IosPinnedChatTile(
                                            chat = chat,
                                            isLiveRunning = chat.isRunning || streamingChatId == chat.id,
                                            onClick = {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                onSelectChat(chat)
                                            },
                                            onLongClick = {
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                contextChat = chat
                                            },
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                    repeat(3 - rowChats.size) {
                                        Spacer(Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                        HorizontalDivider(
                            color = DuetBorder.copy(alpha = 0.45f),
                            thickness = 0.5.dp,
                            modifier = Modifier.padding(top = 8.dp, bottom = 4.dp)
                        )
                    }
                }

                if (listChats.isEmpty() && pinnedChats.isEmpty()) {
                    item(key = "inbox_empty") {
                        Box(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 56.dp, horizontal = 24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (searchQuery.isNotBlank()) "No matching messages" else "Tap the compose icon to start a chat",
                                fontFamily = AnthropicSans,
                                color = DuetInkMuted,
                                fontSize = 14.5.sp,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                } else {
                    itemsIndexed(listChats, key = { _, c -> c.id }) { idx, chat ->
                        IosInboxChatRow(
                            chat = chat,
                            isLiveRunning = chat.isRunning || streamingChatId == chat.id,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSelectChat(chat)
                            },
                            onLongClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                contextChat = chat
                            }
                        )
                        if (idx < listChats.lastIndex) {
                            HorizontalDivider(
                                color = DuetBorder.copy(alpha = 0.45f),
                                thickness = 0.5.dp,
                                modifier = Modifier.padding(start = 70.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    // Authentic iOS Context Action Dialog on Long-Press
    contextChat?.let { target ->
        Dialog(onDismissRequest = { contextChat = null }) {
            Surface(
                color = DuetCard,
                border = BorderStroke(0.7.dp, DuetBorder),
                shape = RoundedCornerShape(18.dp),
                shadowElevation = 10.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(vertical = 4.dp)) {
                    Text(
                        text = target.title.ifBlank { "Chat" },
                        fontFamily = AnthropicSans,
                        fontWeight = FontWeight.SemiBold,
                        color = DuetInkSecondary,
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp)
                    )
                    HorizontalDivider(color = DuetBorder.copy(alpha = 0.55f), thickness = 0.5.dp)
                    IosContextRow(
                        icon = if (target.starred) Icons.Outlined.PushPin else Icons.Rounded.PushPin,
                        label = if (target.starred) "Unpin" else "Pin to Top",
                        tint = DuetTerracotta,
                        onClick = {
                            contextChat = null
                            onToggleStarChat(target)
                        }
                    )
                    HorizontalDivider(color = DuetBorder.copy(alpha = 0.45f), thickness = 0.5.dp, modifier = Modifier.padding(start = 18.dp))
                    IosContextRow(
                        icon = Icons.Rounded.Edit,
                        label = "Rename",
                        tint = DuetInk,
                        onClick = {
                            contextChat = null
                            renamingChat = target
                        }
                    )
                    HorizontalDivider(color = DuetBorder.copy(alpha = 0.45f), thickness = 0.5.dp, modifier = Modifier.padding(start = 18.dp))
                    IosContextRow(
                        icon = Icons.Rounded.Delete,
                        label = "Delete",
                        tint = DuetDanger,
                        onClick = {
                            contextChat = null
                            onDeleteChat(target.id)
                        }
                    )
                }
            }
        }
    }

    renamingChat?.let { target ->
        var editedTitle by remember(target.id) { mutableStateOf(target.title) }
        AlertDialog(
            onDismissRequest = { renamingChat = null },
            containerColor = DuetCard,
            title = { Text("Rename Chat", fontFamily = AnthropicSans, fontWeight = FontWeight.SemiBold, color = DuetInk, fontSize = 17.sp) },
            text = {
                OutlinedTextField(
                    value = editedTitle,
                    onValueChange = { editedTitle = it },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (editedTitle.isNotBlank()) {
                            onRenameChat(target.id, editedTitle.trim())
                            renamingChat = null
                        }
                    },
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.buttonColors(containerColor = DuetTerracotta, contentColor = Color.White)
                ) { Text("Save", fontFamily = AnthropicSans, color = Color.White) }
            },
            dismissButton = {
                TextButton(onClick = { renamingChat = null }) {
                    Text("Cancel", fontFamily = AnthropicSans, color = DuetInkSecondary)
                }
            }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun IosPinnedChatTile(
    chat: ChatItem,
    isLiveRunning: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 6.dp, vertical = 4.dp)
    ) {
        Box {
            IosChatMonogram(chat = chat, size = 56.dp)
            if (isLiveRunning) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(1.dp)
                ) {
                    InboxPulsingDot()
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = chat.title.trim().ifBlank { "New Chat" },
            fontFamily = AnthropicSans,
            color = DuetInkSecondary,
            fontSize = 12.sp,
            lineHeight = 14.5.sp,
            maxLines = 2,
            textAlign = TextAlign.Center,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun IosInboxChatRow(
    chat: ChatItem,
    isLiveRunning: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val prettyTitle = remember(chat.title) {
        chat.title.trim().ifBlank { "New Chat" }
    }
    val preview = remember(chat.lastMessage, isLiveRunning) {
        if (isLiveRunning) "Thinking…" else cleanInboxPreview(chat.lastMessage)
    }
    val timeLabel = formatIosInboxTime(chat.updatedAt)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(start = 4.dp, end = 14.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier.width(14.dp),
            contentAlignment = Alignment.Center
        ) {
            if (isLiveRunning) {
                InboxPulsingDot()
            }
        }

        IosChatMonogram(chat = chat, size = 42.dp)

        Spacer(Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = prettyTitle,
                    fontFamily = AnthropicSans,
                    fontWeight = FontWeight.SemiBold,
                    color = DuetInk,
                    fontSize = 15.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (timeLabel.isNotBlank()) {
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = timeLabel,
                        fontFamily = AnthropicSans,
                        color = DuetInkMuted,
                        fontSize = 12.5.sp
                    )
                }
                Spacer(Modifier.width(2.dp))
                Icon(
                    Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = null,
                    tint = DuetInkMuted.copy(alpha = 0.55f),
                    modifier = Modifier.size(15.dp)
                )
            }
            Spacer(Modifier.height(2.dp))
            Text(
                text = preview,
                fontFamily = AnthropicSans,
                color = if (isLiveRunning) DuetTerracotta else DuetInkMuted,
                fontSize = 13.5.sp,
                lineHeight = 17.5.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun IosDesktopInboxRow(
    thread: DesktopThreadItem,
    onClick: () -> Unit
) {
    val timeLabel = formatIosInboxTime(thread.updatedAt)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(start = 18.dp, end = 14.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            color = DuetSurfaceMuted,
            shape = CircleShape,
            modifier = Modifier.size(42.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.LaptopMac, contentDescription = null, tint = DuetInkSecondary, modifier = Modifier.size(19.dp))
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = thread.title,
                    fontFamily = AnthropicSans,
                    fontWeight = FontWeight.SemiBold,
                    color = DuetInk,
                    fontSize = 15.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (timeLabel.isNotBlank()) {
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = timeLabel,
                        fontFamily = AnthropicSans,
                        color = DuetInkMuted,
                        fontSize = 12.5.sp
                    )
                }
                Spacer(Modifier.width(2.dp))
                Icon(
                    Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = null,
                    tint = DuetInkMuted.copy(alpha = 0.55f),
                    modifier = Modifier.size(15.dp)
                )
            }
            Spacer(Modifier.height(2.dp))
            Text(
                text = buildString {
                    append("${thread.turnCount} ${if (thread.turnCount == 1) "turn" else "turns"}")
                    if (thread.artifactCount > 0) append(" · ${thread.artifactCount} files")
                },
                fontFamily = AnthropicSans,
                color = DuetInkMuted,
                fontSize = 13.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun IosContextRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 12.5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            fontFamily = AnthropicSans,
            color = tint,
            fontSize = 15.5.sp,
            modifier = Modifier.weight(1f)
        )
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun InboxPulsingDot() {
    val transition = rememberInfiniteTransition(label = "inbox_live_dot")
    val haloAlpha by transition.animateFloat(
        initialValue = 0.2f,
        targetValue = 0.6f,
        animationSpec = infiniteRepeatable(
            animation = tween(850, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "inbox_halo"
    )
    Box(modifier = Modifier.size(11.dp), contentAlignment = Alignment.Center) {
        Box(
            modifier = Modifier
                .size(11.dp)
                .clip(CircleShape)
                .background(DuetTerracotta.copy(alpha = haloAlpha))
        )
        Box(
            modifier = Modifier
                .size(6.5.dp)
                .clip(CircleShape)
                .background(DuetTerracotta)
        )
    }
}
