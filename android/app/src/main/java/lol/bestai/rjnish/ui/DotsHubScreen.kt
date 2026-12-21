package lol.bestai.rjnish.ui
import androidx.compose.material.icons.outlined.Home

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.LaptopMac
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.foundation.verticalScroll
import lol.bestai.rjnish.data.ChatTopic
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.Unarchive
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import lol.bestai.rjnish.data.ConversationText
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.rounded.AccountTree
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.LaptopMac
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import lol.bestai.rjnish.data.BotItem
import lol.bestai.rjnish.data.ChatItem
import lol.bestai.rjnish.data.DesktopThreadItem
import lol.bestai.rjnish.data.EngineStatus
import java.util.Calendar

private fun chatDateBucket(iso: String?): String {
    val ms = parseIsoEpochMs(iso)
    if (ms <= 0L) return "EARLIER"
    val target = Calendar.getInstance().apply { timeInMillis = ms }
    val now = Calendar.getInstance()
    val sameYear = target.get(Calendar.YEAR) == now.get(Calendar.YEAR)
    if (sameYear && target.get(Calendar.DAY_OF_YEAR) == now.get(Calendar.DAY_OF_YEAR)) return "TODAY"
    val yesterday = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -1) }
    if (target.get(Calendar.YEAR) == yesterday.get(Calendar.YEAR) &&
        target.get(Calendar.DAY_OF_YEAR) == yesterday.get(Calendar.DAY_OF_YEAR)
    ) {
        return "YESTERDAY"
    }
    val diffDays = (now.timeInMillis - ms) / 86_400_000L
    if (diffDays in 0..6) return "THIS WEEK"
    return "EARLIER"
}

/**
 * 100% OpenAI Dots 3-Tab Home Hub:
 * - Dots tab: Your Dots plush mascot roster + grouped Recent Activity card
 * - Chats tab: Full searchable thread inbox + Pinned Dots + Desktop threads
 * - Tools tab: OpenAI Dots modular 2-column Tools Grid (Customize Dot, Theme, Projects, Desktop, Usage, Settings)
 * Anchored by the signature floating bottom 3-tab frosted glass pill!
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun DotsHubScreen(
    activityDock: @Composable () -> Unit,
    models: List<lol.bestai.rjnish.data.ModelOption>,
    quotas: List<lol.bestai.rjnish.data.QuotaItem>,
    modelId: String,
    defaultModel: String,
    bots: List<BotItem>,
    chats: List<ChatItem>,
    hasOlder: Boolean,
    loadingOlder: Boolean,
    loadOlder: () -> Unit,
    desktopThreads: List<DesktopThreadItem>,
    homeEffort: String, homeFast: Boolean, starting: Boolean,
    onModel: () -> Unit, onTuning: (String, Boolean) -> Unit, onMemory: () -> Unit,
    activeProvider: String,
    streamingChatId: String?,
    engine: EngineStatus,
    themeMode: String,
    fontPreset: String = "editorial",
    mainDotEmoji: String,
    mainDotColorHex: String,
    onSelectThemeMode: (String) -> Unit,
    onSelectFontPreset: (String) -> Unit = {},
    draft: String, updateDraft: (String) -> Unit, onHomeSend: () -> Unit, onHomeAttach: () -> Unit,
    onHomeVoice: () -> Unit, onProfile: () -> Unit, onDownloads: () -> Unit, onActivity: () -> Unit,
    onTeam: () -> Unit, onCompanions: () -> Unit, onRoutines: () -> Unit,
    onNewChat: () -> Unit,
    onNewProjectChat: () -> Unit,
    onSelectBot: (BotItem) -> Unit,
    onCreateBot: () -> Unit,
    onCustomizeBot: (BotItem) -> Unit,
    onSelectChat: (ChatItem) -> Unit,
    onSelectDesktopThread: (DesktopThreadItem) -> Unit,
    onRefreshDesktopThreads: () -> Unit,
    onToggleStarChat: (ChatItem) -> Unit,
    onRenameChat: (String, String) -> Unit,
    onDeleteChat: (String) -> Unit,
    onOpenProfile: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenCloud: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    var hubTab by rememberSaveable { mutableStateOf("DOTS") } // "CHATS" | "DOTS" | "TOOLS"
    
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var chatsSubTab by rememberSaveable { mutableStateOf("ALL") } // "ALL" | "DESKTOP"
    var projectFilter by rememberSaveable { mutableStateOf("") }
    var filtersOpen by remember { mutableStateOf(false) }
    var choosingIcon by remember { mutableStateOf<ChatItem?>(null) }
    var contextChat by remember { mutableStateOf<ChatItem?>(null) }
    var renamingChat by remember { mutableStateOf<ChatItem?>(null) }

    val mainBot = remember(bots) {
        bots.firstOrNull { it.isMain } ?: BotItem(
            id = "main",
            name = "rjnish",
            role = "Personal Assistant",
            avatar = "✦",
            accentColor = "#D6684E",
            systemPrompt = "",
            model = "",
            workspace = "",
            skills = emptyList(),
            isMain = true,
            isRunning = false
        )
    }
    val mainAccent = remember(mainBot, mainDotColorHex, mainDotEmoji, DuetIsDark) {
        resolveBotDotAccent(mainBot, overrideHex = mainDotColorHex, overrideEmoji = mainDotEmoji)
    }
    val mainEmojiResolved = remember(mainBot, mainDotEmoji) {
        mainDotEmoji.ifBlank { mainBot.avatar.ifBlank { "✦" } }
    }

    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("inbox-state", android.content.Context.MODE_PRIVATE) }
    var archived by remember { mutableStateOf(prefs.getStringSet("archive", null).orEmpty().toSet()) }
    var showArchive by rememberSaveable { mutableStateOf(false) }
    val iconPrefs = remember { context.getSharedPreferences("inbox-icons", android.content.Context.MODE_PRIVATE) }
    var overrides by remember { mutableStateOf(iconPrefs.all.mapNotNull { (id, name) ->
        ChatTopic.entries.find { it.name == name }?.let { id to it }
    }.toMap()) }
    val inArchive = hubTab == "CHATS" && chatsSubTab == "ALL" && showArchive
    fun toggleArchive(chat: ChatItem) {
        val restoring = chat.id in archived
        archived = if (restoring) archived - chat.id else archived + chat.id
        prefs.edit().putStringSet("archive", archived).apply()
        if (archived.isEmpty()) showArchive = false
        android.widget.Toast.makeText(context, if (restoring) "Restored to Chats" else "Archived on this phone", android.widget.Toast.LENGTH_SHORT).show()
    }
    LaunchedEffect(chats) {
        val editor = prefs.edit()
        for (chat in chats) {
            val key = "seen-" + chat.id
            if (!prefs.contains(key) || chat.messageCount < prefs.getInt(key, 0)) editor.putInt(key, chat.messageCount)
        }
        editor.apply()
    }
    fun unread(chat: ChatItem) = !chat.isRunning && chat.messageCount > prefs.getInt("seen-" + chat.id, chat.messageCount)

    val projectNames = remember(chats) {
        chats.mapNotNull { it.projectName.takeIf { n -> n.isNotBlank() } }.distinct().sorted()
    }
    val filteredChats = remember(chats, searchQuery, projectFilter, archived, inArchive, hubTab) {
        val q = if (hubTab == "CHATS") searchQuery.trim().lowercase() else ""
        chats.filter { c ->
            ((c.id in archived) == inArchive) &&
                (hubTab != "CHATS" || projectFilter.isEmpty() || c.projectName == projectFilter) &&
                (q.isEmpty() ||
                    c.title.lowercase().contains(q) || c.sourceTitle.lowercase().contains(q) ||
                    (c.lastMessage ?: "").lowercase().contains(q) ||
                    c.projectName.lowercase().contains(q))
        }
    }
    val visibleChats = remember(filteredChats) {
        filteredChats.filter { it.messageCount > 0 || it.starred || it.isRunning }.sortedByDescending { it.updatedAt }
    }
    val pinnedChats = remember(visibleChats, searchQuery) {
        visibleChats.filter { it.starred }
    }
    val unpinnedChats = remember(visibleChats, searchQuery) {
        visibleChats.filter { !it.starred }
    }
    val groupedByDate = remember(unpinnedChats) {
        val order = listOf("TODAY", "YESTERDAY", "THIS WEEK", "EARLIER")
        val byKey = unpinnedChats.groupBy { chatDateBucket(it.updatedAt) }
        order.mapNotNull { k -> byKey[k]?.takeIf { it.isNotEmpty() }?.let { k to it } }
    }
    val filteredDesktop = remember(desktopThreads, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) desktopThreads else desktopThreads.filter { it.title.lowercase().contains(q) }
    }
    val runningCount = remember(chats, streamingChatId) {
        chats.count { it.isRunning || it.id == streamingChatId }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(DuetCanvas)
    ) {
        val dockScope = rememberCoroutineScope()
        val homeScroll = rememberLazyListState()
        val chatsScroll = rememberLazyListState()
        val toolsScroll = rememberScrollState()
        var filtersReady by remember { mutableStateOf(false) }
        LaunchedEffect(searchQuery, projectFilter, chatsSubTab, inArchive) {
            if (filtersReady) chatsScroll.scrollToItem(0)
            filtersReady = true
        }
        val filteredInbox = hubTab == "CHATS" && (inArchive || projectFilter.isNotEmpty() || chatsSubTab == "DESKTOP")
        androidx.activity.compose.BackHandler(enabled = filteredInbox || (hubTab != "TOOLS" && searchQuery.isNotEmpty())) {
            if (searchQuery.isNotEmpty()) searchQuery = "" else {
                showArchive = false
                projectFilter = ""
                chatsSubTab = "ALL"
            }
        }
        Column(Modifier.fillMaxSize().then(if (hubTab == "DOTS") Modifier else Modifier.statusBarsPadding()).navigationBarsPadding().imePadding(),
            horizontalAlignment = Alignment.CenterHorizontally) {
        if (hubTab != "DOTS") activityDock()
        AnimatedContent(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            targetState = hubTab,
            transitionSpec = { fadeIn(tween(170)) togetherWith fadeOut(tween(120)) },
            label = "dots_hub_tab"
        ) { currentTab ->
            when (currentTab) {
                "DOTS" -> {
                    val recentSlice = visibleChats.take(4)
                    LazyColumn(state = homeScroll, modifier = Modifier.fillMaxSize()) {
                        item(key = "sky") {
                            SkyHero(mainAccent, mainEmojiResolved, onProfile,
                                { onSelectThemeMode(if (DuetIsDark) "light" else "dark") },onDownloads)
                            activityDock()
                            if (!engine.online) {
                                Text(if (engine.checking) "Connecting to Linux…" else "Linux offline   ·   Connection settings  ›",
                                    Modifier.padding(horizontal=20.dp).clip(CircleShape).background(DuetSurfaceMuted)
                                        .clickable(onClick=onOpenSettings).padding(horizontal=16.dp,vertical=11.dp),
                                    fontFamily=AnthropicSans,color=DuetInkSecondary,fontSize=13.sp)
                            }
                        }
                        item(key = "recent_activity_header") {
                            Row(Modifier.fillMaxWidth().padding(horizontal=20.dp,vertical=0.dp), verticalAlignment = Alignment.CenterVertically) {
                                HubHeading("Recent chats", Modifier.weight(1f))
                                Text("See all ›", fontFamily = AnthropicSans, fontSize = 14.sp,
                                    color = GlassAction, modifier = Modifier.clickable { searchQuery = ""; chatsSubTab = "ALL"; showArchive = false; projectFilter = ""; hubTab = "CHATS" }.padding(vertical = 12.dp))
                            }
                        }
                        if (recentSlice.isEmpty()) {
                            item(key = "recent_empty") {
                                Surface(
                                    color = DuetCard,
                                    border = BorderStroke(0.75.dp, DuetBorder),
                                    shape = RoundedCornerShape(24.dp),
                                    modifier = Modifier.fillMaxWidth().padding(horizontal=20.dp)
                                ) {
                                    Box(
                                        modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp, horizontal = 20.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "Your conversations will appear here.",
                                            fontFamily = AnthropicSans,
                                            color = DuetInkSecondary,
                                            fontSize = 14.sp
                                        )
                                    }
                                }
                            }
                        } else {
                            itemsIndexed(recentSlice, key = { _, chat -> "recent_${chat.id}" }) { index, chat ->
                                if (index > 0) HorizontalDivider(Modifier.padding(start = 72.dp,end = 20.dp), color = DuetInk.copy(alpha = .13f), thickness = .5.dp)
                                val isLive = chat.isRunning || streamingChatId == chat.id
                                DotsActivityRow(
                                    chat = chat,
                                    compact = true, unread = unread(chat), custom = overrides[chat.id],
                                    isLiveRunning = isLive,
                                    liveAccent = mainAccent,
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onSelectChat(chat)
                                    },
                                    onLongClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        contextChat = chat
                                    }
                                )
                            }
                        }
                    }
                }

                "CHATS" -> {
                    LazyColumn(
                        state = chatsScroll,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 56.dp),
                        verticalArrangement = Arrangement.spacedBy(0.dp)
                    ) {
                        item(key = "chats_header") {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text(when {
                                    inArchive -> "Archive"
                                    chatsSubTab == "DESKTOP" -> "Desktop"
                                    else -> "Chats"
                                }, fontFamily = RjnishEditorialDisplay,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = if (IsEditorialFont) 38.sp else 32.sp, color = DuetInk,
                                    modifier = Modifier.weight(1f))
                                ComposeChatButton(engine.online, click = onNewChat)
                            }
                        }
                        item(key = "chats_search") {
                            Column(Modifier.padding(top = 12.dp, bottom = 4.dp)) {
                                DotsSearchBar(query = searchQuery,
                                    onFilters = if (projectNames.isEmpty() || chatsSubTab == "DESKTOP") null else ({ filtersOpen = true }),
                                    filterMenu = {
                                        HubMenu(filtersOpen, { filtersOpen = false }) {
                                            MenuChoice("All projects", projectFilter.isEmpty(), Icons.Outlined.Folder) {
                                                filtersOpen = false
                                                projectFilter = ""
                                            }
                                            projectNames.forEach { name ->
                                                MenuChoice(name, name == projectFilter, Icons.Outlined.Folder) {
                                                    filtersOpen = false
                                                    projectFilter = name
                                                }
                                            }
                                        }
                                    },
                                    filtered = filtersOpen || projectFilter.isNotBlank(),
                                    onQueryChange = { searchQuery = it })
                                SkyOptions(listOf("Recent", "Desktop", "Archived"),
                                    when { inArchive -> 2; chatsSubTab == "DESKTOP" -> 1; else -> 0 }) { tab ->
                                    projectFilter = ""
                                    showArchive = tab == 2
                                    chatsSubTab = if(tab == 1) "DESKTOP" else "ALL"
                                    if (tab == 1) onRefreshDesktopThreads()
                                }
                                if (projectFilter.isNotBlank()) {
                                    Text("$projectFilter  ×", fontFamily = AnthropicSans, fontSize = 14.sp,
                                        color = DuetInkSecondary, modifier = Modifier.clickable { projectFilter = "" }
                                            .padding(vertical = 10.dp))
                                }
                            }
                        }

                        if (chatsSubTab == "DESKTOP") {
                            if (filteredDesktop.isEmpty()) {
                                item(key = "desktop_empty") {
                                    Box(modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp), contentAlignment = Alignment.Center) {
                                        Text("No Desktop threads found", fontFamily = AnthropicSans, color = DuetInkSecondary, fontSize = 14.5.sp)
                                    }
                                }
                            } else {
                                itemsIndexed(filteredDesktop) { idx, dt ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                onSelectDesktopThread(dt)
                                            }
                                            .padding(vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Surface(
                                            color = mainAccent.copy(alpha = 0.13f),
                                            shape = RoundedCornerShape(11.dp),
                                            modifier = Modifier.size(36.dp)
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(Icons.Rounded.LaptopMac, contentDescription = null, tint = mainAccent, modifier = Modifier.size(18.dp))
                                            }
                                        }
                                        Spacer(Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = dt.title,
                                                fontFamily = AnthropicSans,
                                                fontWeight = FontWeight.Medium,
                                                color = DuetInk,
                                                fontSize = 16.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "${dt.turnCount} turns" + if (dt.artifactCount > 0) " · ${dt.artifactCount} files" else "",
                                                fontFamily = AnthropicSans,
                                                color = DuetInkSecondary,
                                                fontSize = 12.sp
                                            )
                                        }
                                        Text(
                                            text = formatIosInboxTime(dt.updatedAt),
                                            fontFamily = AnthropicSans,
                                            color = DuetInkSecondary,
                                            fontSize = 12.sp
                                        )
                                    }
                                    if (idx < filteredDesktop.lastIndex) HorizontalDivider(color = DuetBorder, thickness = 0.5.dp)
                                }
                            }
                        } else {
                            if (visibleChats.isEmpty()) item {
                                Text(if (searchQuery.isNotBlank()) "No matching chats" else if (inArchive) "No archived chats" else "No conversations yet",
                                    Modifier.padding(vertical = 20.dp), color = DuetInkSecondary, fontFamily = AnthropicSans)
                            }
                            val sections = listOf("PINNED" to pinnedChats).filter { it.second.isNotEmpty() } + groupedByDate
                            sections.forEach { (bucket, rows) ->
                                val pinned = bucket == "PINNED"
                                itemsIndexed(rows, key = { _, chat -> "thread_" + chat.id }) { index, chat ->
                                Column {
                                    if (!pinned && index == 0) {
                                    Text(if (bucket == "THIS WEEK") "This Week" else bucket.lowercase().replaceFirstChar { it.titlecase() },
                                        fontFamily = RjnishEditorialDisplay,
                                        fontWeight = FontWeight.Bold,
                                        color = DuetInk, fontSize = if (IsEditorialFont) 26.sp else 21.sp,
                                        modifier = Modifier.padding(start = 3.dp, top = 10.dp, bottom = 3.dp))
                                }
                                        if (pinned) Spacer(Modifier.height(10.dp))
                                        InboxSwipe(chat, inArchive, mainAccent, { onToggleStarChat(chat) }, { toggleArchive(chat) }) {
                                            DotsActivityRow(chat, chat.isRunning || streamingChatId == chat.id,
                                                unread = unread(chat), liveAccent = mainAccent, custom = overrides[chat.id],
                                                onClick = { onSelectChat(chat) }, onLongClick = { contextChat = chat })
                                        }
                                        if (!pinned && index < rows.lastIndex) HorizontalDivider(Modifier.padding(start = 52.dp), color = DuetInk.copy(alpha = 0.13f), thickness = 0.5.dp)
                                    }
                                }
                            }
                            if (hasOlder) item(key = "older_threads") {
                                Text(if (loadingOlder) "Loading…" else "Load older chats",
                                    fontFamily = AnthropicSans, color = mainAccent, fontSize = 14.sp,
                                    modifier = Modifier.fillMaxWidth().clickable(enabled = !loadingOlder, onClick = loadOlder)
                                        .padding(vertical = 16.dp))
                            }
                        }
                    }
                }

                "TOOLS" -> {
                    Column(Modifier.fillMaxSize().verticalScroll(toolsScroll)
                        .padding(horizontal = 18.dp, vertical = 14.dp)) {
                        ToolIndex(engine, mainAccent, mainEmojiResolved, mainDotColorHex.ifBlank { mainBot.accentColor },
                            activeProvider, themeMode, fontPreset, onSelectThemeMode, onSelectFontPreset,
                            style = { onCustomizeBot(mainBot) }, usage = onOpenProfile, memory = onMemory,
                            companions = onCompanions, team = onTeam, routines = onRoutines,
                            create = onCreateBot, projects = onNewProjectChat, desktop = {
                                searchQuery = ""
                                projectFilter = ""
                                showArchive = false
                                chatsSubTab = "DESKTOP"
                                hubTab = "CHATS"
                                onRefreshDesktopThreads()
                            }, settings = onOpenSettings, cloud = onOpenCloud)
                    }
                }
            }
        }

        if (hubTab == "DOTS") {
            SkyComposer(draft,updateDraft,shortModelLabel(modelId,models,defaultModel),
                starting,onModel,onHomeAttach,onHomeVoice,onHomeSend)
        }
        SkyDock(hubTab, runningCount > 0 || PhoneSaves.active.isNotEmpty()) { dest ->
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            when (dest) {
                "PROFILE" -> onProfile()
                "ACTIVITY" -> dockScope.launch {
                    if (hubTab == "DOTS") homeScroll.scrollToItem(0)
                    onActivity()
                }
                else -> {
                    searchQuery = ""
                    hubTab = dest
                }
            }
        }
        }
    }

    choosingIcon?.let { target ->
        TopicPicker(overrides[target.id], mainAccent, { choosingIcon = null }) { choice ->
            overrides = if (choice == null) overrides - target.id else overrides + (target.id to choice)
            if (!target.temporary) iconPrefs.edit().putString(target.id, choice?.name).apply()
            choosingIcon = null
        }
    }

    // Long-press Context Sheet for any chat row
    contextChat?.let { target ->
        Dialog(onDismissRequest = { contextChat = null }) {
            Surface(
                color = DuetCard,
                border = BorderStroke(0.8.dp, DuetBorder),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.verticalScroll(rememberScrollState()).padding(vertical = 4.dp)) {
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
                    DotsContextActionRow(
                        label = if (target.id in archived) "Restore to Chats" else "Archive",
                        icon = if (target.id in archived) Icons.Rounded.Unarchive else Icons.Rounded.Archive,
                        tint = DuetInk,
                        onClick = { contextChat = null; toggleArchive(target) }
                    )
                    if (target.id !in archived) DotsContextActionRow(
                        label = if (target.starred) "Unpin" else "Pin to Top",
                        icon = if (target.starred) Icons.Outlined.PushPin else Icons.Rounded.PushPin,
                        tint = mainAccent,
                        onClick = {
                            contextChat = null
                            onToggleStarChat(target)
                        }
                    )
                    HorizontalDivider(color = DuetBorder.copy(alpha = 0.45f), thickness = 0.5.dp, modifier = Modifier.padding(start = 18.dp))
                    DotsContextActionRow(
                        label = "Change icon", icon = Icons.Outlined.GridView, tint = DuetInk,
                        onClick = { contextChat = null; choosingIcon = target }
                    )
                    DotsContextActionRow(
                        label = "Rename",
                        icon = Icons.Rounded.Edit,
                        tint = DuetInk,
                        onClick = {
                            contextChat = null
                            renamingChat = target
                        }
                    )
                    HorizontalDivider(color = DuetBorder.copy(alpha = 0.45f), thickness = 0.5.dp, modifier = Modifier.padding(start = 18.dp))
                    DotsContextActionRow(
                        label = "Delete",
                        icon = Icons.Rounded.Delete,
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
                    colors = ButtonDefaults.buttonColors(containerColor = mainAccent, contentColor = dotContrastInk(mainAccent))
                ) { Text("Save", fontFamily = AnthropicSans) }
            },
            dismissButton = {
                TextButton(onClick = { renamingChat = null }) {
                    Text("Cancel", fontFamily = AnthropicSans, color = DuetInkSecondary)
                }
            }
        )
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.DotsFloatingTabButton(
    label: String,
    selected: Boolean,
    leading: @Composable (Color) -> Unit,
    onClick: () -> Unit
) {
    val contentColor = if (selected) GlassAction else DuetInkSecondary
    Surface(
        color = if (selected) DuetSurfaceMuted else Color.Transparent,
        shape = RoundedCornerShape(50),
        modifier = Modifier.weight(1f).heightIn(min = 42.dp)
            .clip(RoundedCornerShape(50))
            .bouncyClickable(pressedScale = 0.92f) { onClick() }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally)
        ) {
            leading(contentColor)
            Text(
                text = label,
                fontFamily = RjnishDisplay,
                fontWeight = FontWeight.Bold,
                color = contentColor,
                fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun DotsSearchBar(
    query: String,
    onFilters: (() -> Unit)? = null,
    filterMenu: @Composable () -> Unit = {},
    filtered: Boolean = false,
    onQueryChange: (String) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(DuetSurfaceMuted)
            .heightIn(min = 46.dp).padding(start = 14.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Rounded.Search, contentDescription = null, tint = DuetInkSecondary, modifier = Modifier.size(19.dp))
        Spacer(Modifier.width(7.dp))
        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (query.isEmpty()) {
                Text("Search chats", fontFamily = AnthropicSans, color = DuetInkSecondary, fontSize = 15.sp)
            }
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                textStyle = TextStyle(color = DuetInk, fontSize = 15.sp, fontFamily = AnthropicSans),
                cursorBrush = SolidColor(DuetTerracotta),
                modifier = Modifier.fillMaxWidth()
            )
        }
        if (query.isNotEmpty()) {
            Icon(
                Icons.Rounded.Close,
                contentDescription = "Clear",
                tint = DuetInkSecondary,
                modifier = Modifier.size(42.dp).clickable { onQueryChange("") }.padding(12.dp)
            )
        }
        if (onFilters != null) {
            Box(Modifier.size(46.dp).clip(CircleShape).clickable(onClick = onFilters), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Tune, "Filter chats", tint = if (filtered) DuetTerracotta else DuetInkSecondary,
                    modifier = Modifier.size(21.dp))
                filterMenu()
            }
        }
    }
}

private fun blendColor(a: Color, b: Color, ratio: Float): Color {
    val t = ratio.coerceIn(0f, 1f)
    return Color(
        red = a.red * (1f - t) + b.red * t,
        green = a.green * (1f - t) + b.green * t,
        blue = a.blue * (1f - t) + b.blue * t,
        alpha = a.alpha * (1f - t) + b.alpha * t
    )
}

@Composable
private fun InboxSwipe(
    chat: ChatItem, archived: Boolean, accent: Color,
    pin: () -> Unit, archive: () -> Unit, content: @Composable () -> Unit
) {
    val state = rememberSwipeToDismissBoxState(positionalThreshold = { it * 0.36f })
    val scope = rememberCoroutineScope()
    SwipeToDismissBox(
        state = state,
        enableDismissFromStartToEnd = !archived,
        backgroundContent = {
            val right = state.dismissDirection == SwipeToDismissBoxValue.StartToEnd
            Box(Modifier.fillMaxSize().background(accent.copy(alpha = 0.12f)).padding(horizontal = 14.dp),
                contentAlignment = if (right) Alignment.CenterStart else Alignment.CenterEnd) {
                Text(if (right) { if (chat.starred) "Unpin" else "Pin" } else if (archived) "Restore" else "Archive",
                    fontFamily = AnthropicSans, fontWeight = FontWeight.SemiBold, color = DuetInk)
            }
        },
        onDismiss = { direction ->
            scope.launch {
                state.snapTo(SwipeToDismissBoxValue.Settled)
                when (direction) {
                    SwipeToDismissBoxValue.StartToEnd -> pin()
                    SwipeToDismissBoxValue.EndToStart -> archive()
                    else -> Unit
                }
            }
        }
    ) { Box(Modifier.fillMaxWidth().background(DuetCanvas)) { content() } }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DotsActivityRow(
    chat: ChatItem, isLiveRunning: Boolean, compact: Boolean = false, unread: Boolean,
    liveAccent: Color, custom: ChatTopic? = null, onClick: () -> Unit, onLongClick: () -> Unit
) {
    val preview = remember(chat.lastMessage, compact) {
        ConversationText.preview(chat.lastMessage)
    }
    val pinned = !compact && chat.starred
    val time = formatIosInboxTime(chat.updatedAt).takeUnless { !compact && !pinned && it == "Yesterday" }.orEmpty()
    val stamp = if (isLiveRunning && chat.liveStartedAtMs > 0) activityElapsed(chat.liveStartedAtMs) else time
    val card = if (pinned) Modifier.clip(RoundedCornerShape(16.dp))
        .background(blendColor(DuetCard, liveAccent, if (DuetIsDark) .13f else .10f)) else Modifier
    Row(Modifier.fillMaxWidth().then(card).combinedClickable(onClick = onClick, onLongClick = onLongClick)
        .padding(horizontal = if (compact) 20.dp else if (pinned) 10.dp else 0.dp, vertical = if (compact) 7.dp else if (pinned) 13.dp else 10.dp),
        verticalAlignment = Alignment.CenterVertically) {
        run {
            val topic = custom ?: remember(chat.title, chat.sourceTitle, chat.projectName) {
                ChatTopic.detect(chat.title, chat.sourceTitle, chat.projectName)
            }
            InboxGlyph(topic, liveAccent, unread, pinned, custom != null)
            Spacer(Modifier.width(10.dp))
        }
        Column(Modifier.weight(1f)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                if (compact && isLiveRunning) {
                    Box(Modifier.size(7.dp).clip(CircleShape).background(liveAccent))
                    Spacer(Modifier.width(7.dp))
                }
                Text(chat.title.ifBlank { "New Chat" }, fontFamily = AnthropicSans,
                    fontWeight = if (unread) FontWeight.ExtraBold else FontWeight.Bold,
                    fontSize = 15.sp, lineHeight = 20.sp, color = DuetInk, maxLines = 1,
                    overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                if (stamp.isNotBlank()) {
                    Spacer(Modifier.width(9.dp))
                    Text(stamp, fontFamily = AnthropicSans, fontSize = 12.sp, maxLines = 1, color = DuetInkSecondary)
                }
            }
            if ((preview.isNotBlank() || isLiveRunning || chat.botId != "main")) {
                Spacer(Modifier.height(5.dp))
                Text(if (isLiveRunning) liveActivityLabel(chat.liveStep) else preview.ifBlank { chat.botName },
                    fontFamily = AnthropicSans, fontSize = 13.sp,
                    color = if (isLiveRunning) activityCoral else DuetInkSecondary, maxLines = 1, lineHeight = 18.sp,
                    overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun DotsContextActionRow(
    label: String,
    icon: ImageVector,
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
