package lol.bestai.rjnish.ui
import lol.bestai.rjnish.data.ActivityTrace
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.widget.Toast
import java.io.File
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.content.ReceiveContentListener
import androidx.compose.foundation.content.TransferableContent
import androidx.compose.foundation.content.consume
import androidx.compose.foundation.content.contentReceiver
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.TextButton
import androidx.compose.material3.IconButton
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.Reply
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.rounded.AccountTree
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddReaction
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.BookmarkAdded
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.foundation.border
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PlayCircleOutline
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.StopCircle
import androidx.compose.material.icons.rounded.ThumbUp
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import lol.bestai.rjnish.data.ConversationText
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import lol.bestai.rjnish.data.BotItem
import lol.bestai.rjnish.data.BriefItem
import lol.bestai.rjnish.data.CacheStore
import lol.bestai.rjnish.data.ChatItem
import lol.bestai.rjnish.data.ChatMessage
import lol.bestai.rjnish.data.EngineStatus
import lol.bestai.rjnish.data.MediaRef
import lol.bestai.rjnish.data.ModelOption
import lol.bestai.rjnish.data.QueuedMessage
import lol.bestai.rjnish.data.RjnishClient
import lol.bestai.rjnish.data.SkillItem
import lol.bestai.rjnish.data.UploadedFile
import java.util.Calendar
import java.util.Locale
private val QUICK_REACTIONS = listOf("👍", "❤️", "🔥", "😂", "😮", "🙏")
private val QUOTED_REPLY_REGEX = Regex("""^\[Replying to ([^\]]+)\]:\s*"([\s\S]*?)"\n+([\s\S]*)$""")
private fun cleanMessageSnippet(raw: String, maxLen: Int = 180): String {
    return ConversationText.masked(raw)
        .replace(Regex("""\[Attached file:\s*[^\]]+]\n?"""), "[Attachment] ")
        .replace(Regex("""\[\[PHONE_ACTION:\{.*?\}\]\]"""), "")
        .replace(QUOTED_REPLY_REGEX) { it.groupValues[3] }
        .replace(Regex("""[#*_`>]"""), "")
        .replace(Regex("""\s+"""), " ")
        .trim()
        .take(maxLen)
}
private fun formatDurationLabel(seconds: Double): String {
    val s = seconds.coerceAtLeast(0.0)
    return if (s < 60.0) {
        String.format(Locale.US, "%.1fs", s)
    } else {
        val total = s.toInt()
        val mins = total / 60
        val rem = total % 60
        "${mins}m ${rem}s"
    }
}
private fun timeOfDayGreeting(): String {
    val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    return when {
        hour < 12 -> "Morning, there"
        hour < 17 -> "Afternoon, there"
        else -> "Evening, there"
    }
}
internal fun humanizeStepLabel(raw: String): String {
    val clean = raw.trim().removePrefix("✓").trim()
    val lower = clean.lowercase()
    return when {
        clean.startsWith("Update: ") -> clean.removePrefix("Update: ")
        lower.startsWith("running a command") -> "Running on Linux…"
        lower.startsWith("searching “") ||
            lower.startsWith("reading ") ||
            lower.startsWith("saving ") ||
            lower.startsWith("editing ") ||
            lower.startsWith("writing ") ||
            lower.startsWith("running ") ||
            lower.startsWith("checking ") -> clean
        "wa_" in lower -> "Checking WhatsApp…"
        "pin_home_feed" in lower || "pin_search" in lower || "pin_" in lower -> "Browsing Pinterest…"
        "x_feed" in lower || "x_search" in lower || "x_posts" in lower || "x_tweet" in lower -> "Checking X feed…"
        "ig_" in lower -> "Checking Instagram…"
        "youtube" in lower || "yt_" in lower || "get_video" in lower -> "Inspecting YouTube…"
        "run_command" in lower || "bash" in lower || "shell" in lower -> "Running command on Linux…"
        "search_web" in lower || "web_search" in lower -> "Searching the web…"
        "read_file" in lower -> "Reading local file…"
        "write_file" in lower || "edit_file" in lower -> "Writing file…"
        "browser" in lower -> "Using browser agent…"
        "image" in lower -> "Generating image…"
        clean.startsWith("Tool:", ignoreCase = true) -> {
            val name = clean.substringAfter(":").trim().replace("_", " ")
            "Running $name…"
        }
        else -> clean.replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
    }
}
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun BotChatView(
    activityDock: @Composable () -> Unit,
    chat: ChatItem,
    bot: BotItem,
    engine: EngineStatus,
    client: RjnishClient,
    cache: CacheStore,
    authToken: String,
    models: List<ModelOption>,
    defaultModel: String,
    skills: List<SkillItem> = emptyList(),
    messages: List<ChatMessage>,
    streamingText: () -> String,
    streamingSteps: List<String>,
    isStreaming: Boolean,
    retrying: Boolean = false,
    streamingStartedAtMs: Long = 0L,
    queuedMessages: List<QueuedMessage> = emptyList(),
    pendingAttachments: List<UploadedFile> = emptyList(),
    uploadingCount: Int = 0,
    briefs: List<BriefItem> = emptyList(),
    chatCount: Int = 0,
    dotEmoji: String = "",
    dotColorHex: String = "",
    onOpenDrawer: () -> Unit,
    onNewChat: () -> Unit,
    onCustomizeDot: () -> Unit = {},
    onOpenProjectPicker: () -> Unit = {},
    onOpenSwarm: () -> Unit = {},
    onOpenModelPicker: () -> Unit,
    onRetry: () -> Unit,
    onToggleStar: () -> Unit,
    onRenameChat: (String) -> Unit,
    onDeleteChat: () -> Unit,
    onSend: (String) -> Unit,
    onQueueMessage: (String) -> Unit = {},
    onRemoveQueued: (String) -> Unit = {},
    onSteerMessage: (String) -> Unit = {},
    onRegenerate: () -> Unit = {},
    onCancel: () -> Unit,
    onOpenDetails: () -> Unit,
    onAttachFiles: () -> Unit,
    onPickPhotos: () -> Unit = {},
    onTakePhoto: () -> Unit = {},
    onPasteUris: (List<Uri>) -> Unit = {},
    onRemoveAttachment: (String) -> Unit = {},
    onClearAttachments: () -> Unit = {},
    onVoiceInput: () -> Unit,
    voiceDraft: Pair<Long, String>?,
    onVoiceDraftConsumed: () -> Unit,
    sharedDraft: String? = null,
    onSharedDraftConsumed: () -> Unit = {},
    restoredDraft: String? = null,
    onRestoredDraftConsumed: () -> Unit = {},
    noticeBanner: String? = null,
    onDismissNotice: () -> Unit = {},
    newlyCompletedMessageId: String? = null,
    onNewlyCompletedConsumed: () -> Unit = {},
    onRememberMessage: (String) -> Unit = {},
    onReactMessage: (messageId: String, emoji: String) -> Unit = { _, _ -> },
    onRetryConnection: () -> Unit = {},
    onMarkBriefRead: (String) -> Unit = {},
    onOpenCloudFallback: () -> Unit
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val keyboardController = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    val scope = rememberCoroutineScope()
    val speechReader = remember { SpeechReader(context) }
    DisposableEffect(Unit) {
        onDispose { speechReader.shutdown() }
    }
    val draftsByChat = remember { mutableStateMapOf<String, String>() }
    val inputState = rememberTextFieldState()
    val input = inputState.text.toString()
    var lastDraftChatId by remember { mutableStateOf(chat.id) }
    var isSharedContext by remember { mutableStateOf(false) }
    LaunchedEffect(chat.id) {
        if (lastDraftChatId != chat.id) {
            draftsByChat[lastDraftChatId] = inputState.text.toString()
            inputState.setTextAndPlaceCursorAtEnd(draftsByChat[chat.id].orEmpty())
            lastDraftChatId = chat.id
        }
    }
    LaunchedEffect(input) {
        draftsByChat[chat.id] = input
        if (input.isBlank()) isSharedContext = false
    }
    val latestOnPasteUris by rememberUpdatedState(onPasteUris)
    val receiveContentListener = remember {
        ReceiveContentListener { transferableContent: TransferableContent ->
            val pastedUris = mutableListOf<Uri>()
            val remaining = transferableContent.consume { item ->
                val uri = item.uri
                if (uri != null) {
                    pastedUris.add(uri)
                    true
                } else {
                    false
                }
            }
            if (pastedUris.isNotEmpty()) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                latestOnPasteUris(pastedUris)
            }
            remaining
        }
    }
    var showTitleMenu by remember { mutableStateOf(false) }
    var showAttachMenu by remember { mutableStateOf(false) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var manualSkillsOpen by remember { mutableStateOf(false) }
    var viewingMedia by remember { mutableStateOf<MediaRef?>(null) }
    var replyingTo by remember(chat.id) { mutableStateOf<ChatMessage?>(null) }
    var actionSheetMsg by remember { mutableStateOf<ChatMessage?>(null) }
    var selectableTextMsg by remember { mutableStateOf<String?>(null) }
    val rememberedIds = remember { mutableStateMapOf<String, Boolean>() }
    val triggeredActionIds = remember { mutableStateMapOf<String, Boolean>() }
    // Key listState per chat.id so switching chats NEVER leaves stale scroll offsets or overlapping ghost layers!
    val replyFocus = remember { FocusRequester() }
    var topSpace by remember { mutableStateOf(94.dp) }
    var bottomSpace by remember { mutableStateOf(84.dp) }
    val glassDensity = LocalDensity.current
    val listState = key(chat.id) { rememberLazyListState() }
    val isEmptyChat = messages.isEmpty() && !isStreaming
    val resolvedDotEmoji = remember(bot.avatar, dotEmoji) { dotEmoji.ifBlank { bot.avatar } }
    val botAccent = remember(bot, dotColorHex, dotEmoji, DuetIsDark) {
        resolveBotDotAccent(bot, overrideHex = dotColorHex, overrideEmoji = dotEmoji)
    }
    val headerModel = (if (chat.temporary) "24h · " else "") +
        shortModelLabel(chat.model.ifBlank { bot.model.ifBlank { defaultModel } }, models, defaultModel)
    val activeModelLabel = remember(chat.model, bot.model, models, defaultModel, chat.effort, chat.fast, chat.temporary) {
        val id = chat.model.ifBlank { bot.model.ifBlank { defaultModel } }
        val mode = if (id.startsWith("codex/") && models.any { it.id == id && it.efforts.isNotEmpty() })
            " · " + chat.effort.ifBlank { models.firstOrNull { it.id == id }?.defaultEffort ?: "medium" } + if (chat.fast) " · Fast" else ""
        else ""
        (if (chat.temporary) "24h · " else "") + shortModelLabel(id, models, defaultModel) + mode
    }
    val fallbackStart = remember(chat.id, isStreaming) { System.currentTimeMillis() }
    val isNearBottom by remember(listState) { derivedStateOf { !listState.canScrollForward } }
    var followTail by remember(chat.id) { mutableStateOf(true) }
    val dragging by listState.interactionSource.collectIsDraggedAsState()
    LaunchedEffect(chat.id, dragging, isNearBottom) {
        if (dragging) followTail = false
        else if (isNearBottom) followTail = true
    }
    val streamBucket by remember(streamingText) { derivedStateOf { streamingText().length / 96 } }
    // The end marker works even when the last answer spans several screens.
    LaunchedEffect(chat.id, bottomSpace, topSpace, messages.lastOrNull()?.id, isStreaming, streamBucket, streamingSteps.size) {
        if (messages.lastOrNull()?.id?.startsWith("local_") == true && !isStreaming) followTail = true
        if (!followTail || listState.isScrollInProgress || (messages.isEmpty() && !isStreaming)) return@LaunchedEffect
        androidx.compose.runtime.withFrameNanos { }
        val end = listState.layoutInfo.totalItemsCount - 1
        if (end >= 0 && followTail && !listState.isScrollInProgress && listState.canScrollForward) {
            listState.scrollToItem(end)
        }
    }
    LaunchedEffect(voiceDraft) {
        val spoken = voiceDraft?.second
        if (!spoken.isNullOrBlank()) {
            val cur = inputState.text.toString()
            val merged = when {
                cur.isBlank() -> spoken
                cur.endsWith(" ") || cur.endsWith("\n") -> "$cur$spoken"
                else -> "$cur $spoken"
            }
            inputState.setTextAndPlaceCursorAtEnd(merged)
            onVoiceDraftConsumed()
        }
    }
    LaunchedEffect(sharedDraft) {
        if (!sharedDraft.isNullOrBlank()) {
            inputState.setTextAndPlaceCursorAtEnd(sharedDraft)
            isSharedContext = true
            onSharedDraftConsumed()
        }
    }
    LaunchedEffect(restoredDraft) {
        if (!restoredDraft.isNullOrBlank()) {
            inputState.setTextAndPlaceCursorAtEnd(restoredDraft)
            onRestoredDraftConsumed()
        }
    }
    LaunchedEffect(newlyCompletedMessageId, messages) {
        if (newlyCompletedMessageId.isNullOrBlank()) return@LaunchedEffect
        val freshMsg = messages.firstOrNull { it.id == newlyCompletedMessageId && it.role != "user" } ?: return@LaunchedEffect
        val safeAutoTypes = setOf("alarm", "timer", "open_app", "copy")
        val (_, actions) = parsePhoneActions(freshMsg.content)
        actions.filter { it.auto && it.type in safeAutoTypes && triggeredActionIds[it.id] != true }.forEach { act ->
            triggeredActionIds[act.id] = true
            try {
                val toastText = executePhoneAction(context, act)
                Toast.makeText(context, toastText, Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                Toast.makeText(context, e.message ?: "Phone action failed", Toast.LENGTH_SHORT).show()
            }
        }
        onNewlyCompletedConsumed()
    }
    val slashQuery = remember(input) {
        if (input.startsWith("/")) input.removePrefix("/").substringBefore(" ").lowercase() else null
    }
    val showSkillsTray = (manualSkillsOpen || (slashQuery != null && !input.contains(" "))) && skills.isNotEmpty()
    val filteredSkills = remember(skills, slashQuery, manualSkillsOpen) {
        val q = slashQuery.orEmpty()
        if (q.isBlank()) skills else skills.filter {
            it.name.lowercase().contains(q) || it.description.lowercase().contains(q)
        }
    }
    fun buildCurrentPayload(overrideText: String? = null): String? {
        val txt = (overrideText ?: inputState.text.toString()).trim()
        val readyAttachments = pendingAttachments.filterNot { it.isUploading }
        val hasAtt = readyAttachments.isNotEmpty()
        if (!hasAtt && txt.isEmpty()) return null
        val quotedPrefix = replyingTo?.let { target ->
            val senderLabel = if (target.role == "user") "You" else bot.name
            val excerpt = cleanMessageSnippet(target.content, 180).replace("\"", "'").ifBlank { "message" }
            "[Replying to $senderLabel]: \"$excerpt\"\n\n"
        }.orEmpty()
        return if (hasAtt) {
            val headers = readyAttachments.joinToString("\n") { "[Attached file: ${it.path}]" }
            if (txt.isEmpty()) "$quotedPrefix$headers" else "$headers\n$quotedPrefix$txt"
        } else {
            "$quotedPrefix$txt"
        }
    }
    fun clearDraftInputs() {
        inputState.setTextAndPlaceCursorAtEnd("")
        draftsByChat.remove(chat.id)
        replyingTo = null
        isSharedContext = false
        manualSkillsOpen = false
        onClearAttachments()
    }
    fun submitCurrent(overrideText: String? = null) {
        if (uploadingCount > 0 || pendingAttachments.any { it.isUploading }) {
            Toast.makeText(context, "Finishing upload…", Toast.LENGTH_SHORT).show()
            return
        }
        val combined = buildCurrentPayload(overrideText) ?: return
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        clearDraftInputs()
        if (isStreaming) {
            onQueueMessage(combined)
        } else {
            onSend(combined)
        }
    }
    fun submitSteer() {
        if (!engine.online || uploadingCount > 0 || pendingAttachments.any { it.isUploading } || !isStreaming) return
        val combined = buildCurrentPayload() ?: return
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        clearDraftInputs()
        onSteerMessage(combined)
    }
    val overlayBlur by animateDpAsState(
        targetValue = if (actionSheetMsg != null || showAttachMenu || showTitleMenu) 14.dp else 0.dp,
        animationSpec = tween(180),
        label = "ios_overlay_blur"
    )
    // Keep the height stable through drag, fling, and streamed content updates.
    val chromeInk = DuetInkSecondary
    Column(
        modifier = Modifier
            .fillMaxSize()
            .let { mod ->
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && overlayBlur > 0.dp) {
                    mod.blur(overlayBlur)
                } else {
                    mod
                }
            }
            .imePadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .onSizeChanged { topSpace = with(glassDensity) { it.height.toDp() } }.background(DuetCanvas).statusBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(Modifier.fillMaxWidth().heightIn(min=62.dp).padding(horizontal=6.dp),
                verticalAlignment=Alignment.CenterVertically) {
                IconButton(onOpenDrawer) {
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, "Back", Modifier.size(30.dp), tint=DuetInk)
                }
                Column(Modifier.weight(1f),horizontalAlignment=Alignment.CenterHorizontally) {
                    Text((if(chat.starred) "★ " else "") + if(isEmptyChat) bot.name else chat.title.ifBlank { bot.name },
                        Modifier.clickable { showTitleMenu=true }.padding(horizontal=6.dp,vertical=3.dp),
                        fontFamily=AnthropicSans,fontSize=16.sp,fontWeight=FontWeight.Bold,
                        color=DuetInk,maxLines=1,overflow=TextOverflow.Ellipsis)
                    Row(Modifier.clickable(enabled=engine.online && !isStreaming,onClick=onOpenModelPicker)
                        .padding(horizontal=8.dp,vertical=3.dp),verticalAlignment=Alignment.CenterVertically) {
                        Text(headerModel.substringAfterLast('/').replace("gpt-","GPT-").replace("-astra"," Astra"),
                            Modifier.weight(1f,fill=false),fontFamily=AnthropicSans,color=DuetInkSecondary,
                            fontSize=12.sp,maxLines=1,overflow=TextOverflow.Ellipsis)
                        if(engine.online && !isStreaming) Icon(Icons.Rounded.KeyboardArrowDown,"Change model",Modifier.size(16.dp),tint=DuetInkSecondary)
                    }
                }
                if(isEmptyChat) IconButton(onCustomizeDot) {
                    Icon(Icons.Rounded.Palette,"Customize assistant",tint=DuetInk)
                } else IconButton(onNewChat,enabled=engine.online) {
                    Icon(Icons.Rounded.Edit,"New chat",tint=DuetInk)
                }
            }
            HorizontalDivider(color=DuetBorder,thickness=.5.dp)
            activityDock()
            // Floating compact offline pill (only when offline)
            AnimatedVisibility(visible = !engine.online && !engine.checking) {
                Surface(
                    color = DuetCard,
                    border = BorderStroke(0.8.dp, DuetBorder),
                    shape = RoundedCornerShape(50),
                    modifier = Modifier.padding(bottom = 5.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(DuetAmber))
                        Text("Offline", fontFamily = AnthropicSans, color = DuetInk, fontSize = 12.5.sp)
                        Text(
                            "Retry",
                            fontFamily = AnthropicSans,
                            fontWeight = FontWeight.Medium,
                            color = botAccent,
                            fontSize = 12.5.sp,
                            modifier = Modifier.clickable { onRetryConnection() }.padding(6.dp)
                        )
                        Text(
                            "Cloud",
                            fontFamily = AnthropicSans,
                            color = DuetInkSecondary,
                            fontSize = 12.5.sp,
                            modifier = Modifier.clickable { onOpenCloudFallback() }.padding(6.dp)
                        )
                    }
                }
            }
            // Floating slim Swarm active chip (only when Swarm is turned ON for this thread!)
            if (chat.swarm.enabled && chat.swarm.agents.size >= 2) {
                val modeBadge = when (chat.swarm.mode) {
                    "build" -> "Build"
                    "parallel" -> "Parallel"
                    else -> "Debate"
                }
                val roster = chat.swarm.agents.joinToString(" + ") { ag ->
                    val short = ag.name.ifBlank { shortModelLabel(ag.model, models, defaultModel) }
                        .replace("GPT-6.3-Astra", "Astra").replace("GPT-6.3 Astra", "Astra")
                        .replace("Local · Qwen3.5 4B", "Qwen")
                    if (ag.effort.isNotBlank()) "$short (${ag.effort.replaceFirstChar { it.titlecase() }})" else short
                }
                Surface(
                    color = DuetTerracotta.copy(alpha = 0.14f),
                    border = BorderStroke(0.75.dp, DuetTerracotta.copy(alpha = 0.45f)),
                    shape = RoundedCornerShape(50),
                    modifier = Modifier
                        .padding(top = 2.dp)
                        .clip(RoundedCornerShape(50))
                        .clickable(enabled = engine.online && !isStreaming) { onOpenSwarm() }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.Groups, contentDescription = null, tint = DuetTerracotta, modifier = Modifier.size(13.dp))
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = "Swarm · $modeBadge · $roster",
                            fontFamily = AnthropicSans,
                            fontWeight = FontWeight.Medium,
                            color = DuetInk,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
            // Floating slim Project / Worktree chip (only when thread is bound to a workspace)
            if (chat.workspace.isNotBlank()) {
                val isWorktree = chat.worktreePath.isNotBlank()
                Surface(
                    color = DuetCard.copy(alpha = 0.92f),
                    border = BorderStroke(0.7.dp, DuetBorder),
                    shape = RoundedCornerShape(50),
                    modifier = Modifier
                        .padding(top = 2.dp)
                        .clip(RoundedCornerShape(50))
                        .clickable(enabled = engine.online) { onOpenProjectPicker() }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            if (isWorktree) Icons.Rounded.AccountTree else Icons.Rounded.Folder,
                            contentDescription = null,
                            tint = if (isWorktree) botAccent else DuetInkSecondary,
                            modifier = Modifier.size(12.dp)
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = buildString {
                                append(chat.projectName.ifBlank { chat.workspace })
                                if (chat.gitBranch.isNotBlank()) append(" · ${chat.gitBranch}")
                            },
                            fontFamily = AnthropicMono,
                            color = DuetInkSecondary,
                            fontSize = 10.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
        Box(Modifier.fillMaxWidth().weight(1f).background(DuetCanvas).clipToBounds()) {
            if (isEmptyChat && briefs.none { !it.isRead }) {
                val markProgress = remember(chat.id) { Animatable(0f) }
                val textProgress = remember(chat.id) { Animatable(0f) }
                LaunchedEffect(chat.id) {
                    launch {
                        markProgress.animateTo(
                            1f,
                            animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessLow)
                        )
                    }
                    delay(75)
                    textProgress.animateTo(
                        1f,
                        animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing)
                    )
                }
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 28.dp)
                        .padding(vertical = 12.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .graphicsLayer {
                                val p = markProgress.value
                                alpha = p.coerceIn(0f, 1f)
                                val s = 0.86f + (0.14f * p)
                                scaleX = s
                                scaleY = s
                            }
                            .clip(CircleShape)
                            .bouncyClickable(pressedScale = 0.9f) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onCustomizeDot()
                            }
                    ) {
                        DotPlushMascot(
                            accent = botAccent,
                            emoji = resolvedDotEmoji,
                            size = 76.dp,
                            breathing = true
                        )
                    }
                    Spacer(Modifier.height(16.dp))
                    Text(
                        text = if (bot.isMain) timeOfDayGreeting() else bot.name,
                        fontFamily = RjnishEditorialDisplay,
                        fontWeight = if (IsEditorialFont) FontWeight.Normal else FontWeight.Bold,
                        color = DuetInk,
                        fontSize = if (IsEditorialFont) 36.sp else 27.sp,
                        lineHeight = if (IsEditorialFont) 40.sp else 33.sp,
                        letterSpacing = if (IsEditorialFont) (-0.4).sp else (-0.5).sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.graphicsLayer {
                            val p = textProgress.value
                            alpha = p
                            translationY = (1f - p) * 14f
                        }
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = if (!bot.isMain && bot.role.isNotBlank()) bot.role else "Tap character to customize look & color",
                        fontFamily = AnthropicSans,
                        color = DuetInkMuted,
                        fontSize = 13.5.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.graphicsLayer { alpha = textProgress.value }
                    )
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal=16.dp,vertical=10.dp),
                    verticalArrangement = Arrangement.spacedBy(9.dp)
                ) {
                    val unreadBriefs = briefs.filter { !it.isRead }
                    if (bot.isMain && unreadBriefs.isNotEmpty() && messages.isEmpty()) {
                        itemsIndexed(unreadBriefs, key = { _, b -> "brief_${b.id}" }) { _, brief ->
                            DuetPinnedBriefCard(brief = brief, onDismiss = { onMarkBriefRead(brief.id) })
                        }
                    }
                    val lastAssistantIdx = messages.indexOfLast { it.role != "user" }
                    val lastUserIdx = messages.indexOfLast { it.role == "user" }
                    itemsIndexed(messages, key = { _, m -> m.id }) { idx, msg ->
                        val prevMsg = if (idx > 0) messages[idx - 1] else null
                        val curMs = remember(msg.createdAt) { parseIsoEpochMs(msg.createdAt) }
                        val prevMs = remember(prevMsg?.createdAt) { parseIsoEpochMs(prevMsg?.createdAt) }
                        val showTimeHeader = remember(idx, curMs, prevMs) {
                            curMs > 0L && (idx == 0 || prevMs == 0L || (curMs - prevMs) >= 30L * 60L * 1000L)
                        }
                        val nextMsg = if (idx < messages.lastIndex) messages[idx + 1] else null
                        val nextMs = remember(nextMsg?.createdAt) { parseIsoEpochMs(nextMsg?.createdAt) }
                        val nextStartsNewTimeBlock = nextMsg != null && curMs > 0L && nextMs > 0L && (nextMs - curMs) >= 30L * 60L * 1000L
                        val isLastInGroup = idx == messages.lastIndex || nextStartsNewTimeBlock || messages[idx + 1].role != msg.role
                        Column(Modifier.fillMaxWidth()) {
                            if (showTimeHeader) {
                                val sectionStamp = remember(msg.createdAt) { formatIosSectionTimestamp(msg.createdAt) }
                                if (sectionStamp.isNotBlank()) {
                                    Text(
                                        text = sectionStamp,
                                        fontFamily = AnthropicSans,
                                        fontWeight = FontWeight.Medium,
                                        color = DuetInkSecondary,
                                        fontSize = 11.5.sp,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(top = if (idx == 0) 2.dp else 14.dp, bottom = 8.dp)
                                    )
                                }
                            }
                        EditorialMessageItem(
                            msg = msg,
                            botName = bot.name,
                            botAccent = botAccent,
                            showTail = isLastInGroup,
                            isLatestUser = idx == lastUserIdx && idx == messages.lastIndex,
                            canResendLatestUser = idx == lastUserIdx && idx == messages.lastIndex && !isStreaming && engine.online && !msg.id.startsWith("local_"),
                            isLatestAssistant = idx == lastAssistantIdx && !isStreaming,
                            isSpeaking = speechReader.speakingMessageId == msg.id,
                            isRemembered = rememberedIds[msg.id] == true,
                            triggeredActionIds = triggeredActionIds.keys,
                            client = client,
                            cache = cache,
                            baseUrl = engine.activeBaseUrl,
                            authToken = authToken,
                            reaction = msg.reaction.takeIf { it.isNotBlank() },
                            onAnswer = if (idx == messages.lastIndex && !isStreaming && msg.status != "error") { choice ->
                                val draft = inputState.text.toString()
                                val trimmedChoice = choice.trim()
                                if (trimmedChoice.isNotBlank()) {
                                    val alreadyIncluded = draft.lines().any { it.trim().equals(trimmedChoice, ignoreCase = true) }
                                    if (!alreadyIncluded) {
                                        inputState.setTextAndPlaceCursorAtEnd(
                                            if (draft.isBlank()) trimmedChoice else draft.trimEnd() + "\n" + trimmedChoice
                                        )
                                    }
                                }
                                replyingTo = msg
                                replyFocus.requestFocus()
                                keyboardController?.show()
                            } else null,
                            onReply = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                replyingTo = msg
                            },
                            onOpenActionSheet = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                actionSheetMsg = msg
                            },
                            onSelectText = { textToSelect ->
                                selectableTextMsg = textToSelect
                            },
                            onToggleSpeak = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                speechReader.toggleSpeak(msg.id, msg.content)
                            },
                            onRemember = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                val activeId = chat.model.ifBlank { bot.model.ifBlank { defaultModel } }.lowercase()
                                val canEditMem = !chat.temporary && (
                                    activeId.startsWith("gemini-") ||
                                    activeId.startsWith("gemini ") ||
                                    activeId.startsWith("codex/") ||
                                    activeId.startsWith("cursor/") ||
                                    activeId.startsWith("local/") ||
                                    activeId.startsWith("auto/")
                                )
                                if (canEditMem && engine.online) {
                                    rememberedIds[msg.id] = true
                                }
                                onRememberMessage(msg.content)
                            },
                            onRegenerate = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onRegenerate()
                            },
                            canRetry = idx == messages.lastIndex && lastUserIdx >= 0 && !isStreaming && engine.online,
                            switchModel = onOpenModelPicker,
                            onHelpful = { onReactMessage(msg.id,if(msg.reaction=="👍") "" else "👍") },
                            onResendUser = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                if (!isStreaming) onRetry()
                            },
                            onOpenMedia = { viewingMedia = it }
                        )
                        }
                    }
                    if (isStreaming) {
                        item(key = "agent_streaming") {
                            AgentLiveStreamingSection(
                                text = streamingText(),
                                steps = streamingSteps.ifEmpty { if (retrying) listOf("Retrying…") else listOfNotNull(chat.liveStep.takeIf { it.isNotBlank() }) },
                                startedAtMs = streamingStartedAtMs.takeIf { it > 0 } ?: fallbackStart,
                                botAccent = botAccent,
                                client = client,
                                cache = cache,
                                baseUrl = engine.activeBaseUrl,
                                authToken = authToken,
                                onOpenMedia = { viewingMedia = it }
                            )
                        }
                    }
                    item(key = "end_of_thread") { Spacer(Modifier.height(1.dp)) }
                }
            }

            if (!isEmptyChat && !isNearBottom) {
                Surface(modifier=Modifier.align(Alignment.BottomEnd).padding(end=18.dp,bottom=6.dp),
                    color=DuetCard,shape=CircleShape,shadowElevation=3.dp) {
                    IconButton({
                        scope.launch {
                            val end=listState.layoutInfo.totalItemsCount-1
                            if(end>=0) listState.scrollToItem(end)
                            followTail=true
                        }
                    },Modifier.size(40.dp)) {
                        Icon(Icons.Rounded.ArrowDownward,"Jump to latest",Modifier.size(20.dp),tint=GlassAction)
                    }
                }
            }
        }
        Box(Modifier.fillMaxWidth()
            .onSizeChanged { bottomSpace = with(glassDensity) { it.height.toDp() } }.background(DuetCanvas).navigationBarsPadding()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .padding(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Non-overlapping in-app notice pill (sits cleanly ABOVE the composer — never covers restored prompt text!)
                AnimatedVisibility(
                    visible = !noticeBanner.isNullOrBlank(),
                    enter = fadeIn(tween(180)) + slideInVertically(tween(180)) { it / 2 },
                    exit = fadeOut(tween(150)),
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                ) {
                    Surface(
                        color = Color(0xFF2B2A27),
                        shape = RoundedCornerShape(50),
                        modifier = Modifier
                            .shadow(6.dp, RoundedCornerShape(50))
                            .clip(RoundedCornerShape(50))
                            .clickable { onDismissNotice() }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RjnishMark(size = 16.dp)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = noticeBanner.orEmpty(),
                                fontFamily = AnthropicSans,
                                color = Color.White,
                                fontSize = 13.sp,
                                maxLines = 2
                            )
                        }
                    }
                }
                // 1-Tap Quick Actions for Content Shared from X / IG / YouTube / Pinterest / Chrome
                AnimatedVisibility(
                    visible = isSharedContext && input.isNotBlank() && !isStreaming,
                    enter = fadeIn(tween(180)) + slideInVertically(tween(180)) { it / 2 },
                    exit = fadeOut(tween(130))
                ) {
                    val sharePayload = input.trim()
                    val shareChips = listOf(
                        "Download with rjs" to "Use rjs to download this media and embed/link the saved file here:\n$sharePayload",
                        "Summarize" to "Summarize the key insights from this cleanly:\n$sharePayload",
                        "Hook breakdown" to "Analyze the hook, format, and takeaways from this:\n$sharePayload",
                        "Add to todo" to "Add this to my todo list using my todo CLI:\n$sharePayload"
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        shareChips.forEach { (label, prompt) ->
                            Surface(
                                color = DuetTerracotta.copy(alpha = 0.12f),
                                shape = RoundedCornerShape(50),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .clickable(enabled = engine.online) { submitCurrent(prompt) }
                            ) {
                                Text(
                                    text = label,
                                    fontFamily = AnthropicSans,
                                    color = DuetTerracotta,
                                    fontSize = 13.5.sp,
                                    modifier = Modifier.padding(horizontal = 13.dp, vertical = 8.dp)
                                )
                            }
                        }
                    }
                }
                // Subtle Empty-State Quick Chips (borderless soft fill, zero border-soup)
                AnimatedVisibility(
                    visible = isEmptyChat && engine.online && input.isEmpty() && !showSkillsTray && pendingAttachments.isEmpty() && uploadingCount == 0,
                    enter = fadeIn(tween(240)) + slideInVertically(tween(240)) { it / 2 },
                    exit = fadeOut(tween(140))
                ) {
                    val chips = remember(skills) {
                        val base = mutableListOf(
                            "Check my X feed" to "What's trending on my X feed today?",
                            "Top Pinterest pins" to "Show my top Pinterest feed pins with images",
                            "Today's todo" to "Show my current todo list"
                        )
                        if (skills.isNotEmpty()) {
                            base.add("Skills" to "__OPEN_SKILLS__")
                        }
                        base
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        chips.forEach { (label, prompt) ->
                            Surface(
                                color = DuetSurfaceMuted,
                                shape = RoundedCornerShape(50),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .bouncyClickable(pressedScale = 0.94f) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        if (prompt == "__OPEN_SKILLS__") manualSkillsOpen = true
                                        else submitCurrent(prompt)
                                    }
                            ) {
                                Text(
                                    text = label,
                                    fontFamily = AnthropicSans,
                                    color = DuetInkSecondary,
                                    fontSize = 13.5.sp,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                                )
                            }
                        }
                    }
                }
                // Quick @mention agent bar when user types '@' in composer (works even when Swarm is OFF!)
                val activeAtToken = remember(input) {
                    Regex("""(?:^|\s)@([A-Za-z0-9._:-]*)$""").find(input)?.groupValues?.get(1)
                }
                AnimatedVisibility(
                    visible = activeAtToken != null && !isStreaming,
                    enter = fadeIn(tween(130)) + expandVertically(expandFrom = Alignment.Bottom),
                    exit = fadeOut(tween(100)) + shrinkVertically(shrinkTowards = Alignment.Bottom)
                ) {
                    val mentionChoices = remember(models) {
                        buildList {
                            add("@gemini" to "Gemini")
                            add("@astra:high" to "Astra · High")
                            add("@astra:xhigh" to "Astra · XHigh")
                            add("@claude" to "Claude")
                            add("@cursor" to "Cursor")
                            add("@local" to "Local Qwen")
                        }
                    }.filter { (handle, label) ->
                        val q = activeAtToken.orEmpty().lowercase()
                        q.isBlank() || handle.lowercase().contains(q) || label.lowercase().contains(q)
                    }
                    if (mentionChoices.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            mentionChoices.forEach { (handle, label) ->
                                Surface(
                                    color = DuetCard,
                                    border = BorderStroke(0.75.dp, DuetBorder),
                                    shape = RoundedCornerShape(50),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .clickable {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            val replaced = input.replace(Regex("""@[A-Za-z0-9._:-]*$"""), "$handle ")
                                            inputState.setTextAndPlaceCursorAtEnd(replaced)
                                        }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(handle, fontFamily = AnthropicMono, color = DuetTerracotta, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                        Spacer(Modifier.width(5.dp))
                                        Text(label, fontFamily = AnthropicSans, color = DuetInkSecondary, fontSize = 11.5.sp)
                                    }
                                }
                            }
                        }
                    }
                }
                // Slash Skills Tray
                AnimatedVisibility(
                    visible = showSkillsTray,
                    enter = fadeIn(tween(160)) + expandVertically(expandFrom = Alignment.Bottom),
                    exit = fadeOut(tween(120)) + shrinkVertically(shrinkTowards = Alignment.Bottom)
                ) {
                    Surface(
                        color = DuetCard,
                        border = BorderStroke(0.8.dp, DuetBorder),
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .shadow(6.dp, RoundedCornerShape(18.dp), ambientColor = Color(0x16000000))
                    ) {
                        Column(modifier = Modifier.padding(vertical = 6.dp)) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = DuetTerracotta, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(7.dp))
                                Text(
                                    "Skills",
                                    fontFamily = AnthropicSans,
                                    color = DuetInkSecondary,
                                    fontSize = 13.sp,
                                    modifier = Modifier.weight(1f)
                                )
                                Icon(
                                    Icons.Rounded.Close,
                                    contentDescription = "Close",
                                    tint = DuetInkMuted,
                                    modifier = Modifier.size(18.dp).clickable { manualSkillsOpen = false }
                                )
                            }
                            HorizontalDivider(color = DuetBorder, thickness = 0.7.dp)
                            LazyColumn(
                                modifier = Modifier.fillMaxWidth().heightIn(max = 220.dp)
                            ) {
                                if (filteredSkills.isEmpty()) {
                                    item {
                                        Text(
                                            "No matching skills",
                                            fontFamily = AnthropicSans,
                                            color = DuetInkMuted,
                                            fontSize = 13.5.sp,
                                            modifier = Modifier.padding(14.dp)
                                        )
                                    }
                                } else {
                                    itemsIndexed(filteredSkills, key = { _, s -> s.name }) { _, sk ->
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable {
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    val curDraft = inputState.text.toString()
                                                    val prefix = "Use the ${sk.name} skill to "
                                                    val updatedDraft = if (curDraft.isBlank() || curDraft.trimStart().startsWith("/")) {
                                                        prefix
                                                    } else {
                                                        "$prefix$curDraft"
                                                    }
                                                    inputState.setTextAndPlaceCursorAtEnd(updatedDraft)
                                                    manualSkillsOpen = false
                                                }
                                                .padding(horizontal = 14.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                "/${sk.name}",
                                                fontFamily = AnthropicMono,
                                                color = DuetTerracotta,
                                                fontSize = 13.sp
                                            )
                                            Spacer(Modifier.width(10.dp))
                                            Text(
                                                text = sk.description.ifBlank { "Local skill" },
                                                fontFamily = AnthropicSans,
                                                color = DuetInkSecondary,
                                                fontSize = 13.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                // Queued Follow-Up Messages Tray (server-backed — auto-runs even if phone sleeps!)
                AnimatedVisibility(
                    visible = queuedMessages.isNotEmpty(),
                    enter = fadeIn(tween(180)) + expandVertically(),
                    exit = fadeOut(tween(140)) + shrinkVertically()
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        queuedMessages.forEachIndexed { idx, q ->
                            Surface(
                                color = DuetCard,
                                border = BorderStroke(0.9.dp, DuetTerracotta.copy(alpha = 0.32f)),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        Icons.Rounded.Schedule,
                                        contentDescription = null,
                                        tint = DuetTerracotta,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(Modifier.width(7.dp))
                                    Text(
                                        text = "Queued #${idx + 1}:",
                                        fontFamily = AnthropicSans,
                                        color = DuetTerracotta,
                                        fontSize = 12.sp
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = q.message.replace(Regex("""\[Attached file:[^\]]*]"""), "[file]").trim(),
                                        fontFamily = AnthropicSans,
                                        color = DuetInk,
                                        fontSize = 13.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Icon(
                                        Icons.Rounded.Close,
                                        contentDescription = "Remove queued",
                                        tint = DuetInkMuted,
                                        modifier = Modifier
                                            .size(17.dp)
                                            .clickable {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                onRemoveQueued(q.id)
                                            }
                                    )
                                }
                            }
                        }
                    }
                }
                // WhatsApp-style Quoted Reply Preview Bar right above the composer
                AnimatedVisibility(
                    visible = replyingTo != null,
                    enter = fadeIn(tween(150)) + expandVertically(
                        animationSpec = spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow)
                    ),
                    exit = fadeOut(tween(120)) + shrinkVertically(tween(140))
                ) {
                    replyingTo?.let { target ->
                        val senderLabel = if (target.role == "user") "You" else bot.name
                        val previewSnippet = remember(target.id, target.content) {
                            cleanMessageSnippet(target.content, 160).ifBlank { "Attachment" }
                        }
                        Surface(
                            color = DuetCard,
                            border = BorderStroke(0.9.dp, DuetBorder),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(3.5.dp)
                                        .height(34.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(if (target.role == "user") DuetInkSecondary else botAccent)
                                )
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Replying to $senderLabel",
                                        fontFamily = AnthropicSans,
                                        fontWeight = FontWeight.Medium,
                                        color = if (target.role == "user") DuetInk else botAccent,
                                        fontSize = 12.5.sp,
                                        maxLines = 1
                                    )
                                    Text(
                                        text = previewSnippet,
                                        fontFamily = AnthropicSans,
                                        color = DuetInkSecondary,
                                        fontSize = 13.sp,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                                Icon(
                                    Icons.Rounded.Close,
                                    contentDescription = "Cancel reply",
                                    tint = DuetInkMuted,
                                    modifier = Modifier
                                        .size(19.dp)
                                        .clip(CircleShape)
                                        .clickable {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            replyingTo = null
                                        }
                                )
                            }
                        }
                    }
                }
                val hasPayload = input.isNotBlank() || pendingAttachments.isNotEmpty()
                val hasPendingUpload = uploadingCount > 0 || pendingAttachments.any { it.isUploading }
                // Mid-Run Queue & Steer Floating Pills right above the iOS capsule when drafting during an active run
                AnimatedVisibility(
                    visible = isStreaming && hasPayload && engine.online && !hasPendingUpload,
                    enter = fadeIn(tween(150)) + expandVertically(),
                    exit = fadeOut(tween(120)) + shrinkVertically()
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            color = DuetTerracotta.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(50),
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .bouncyClickable(pressedScale = 0.92f) { submitCurrent() }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Rounded.Schedule, contentDescription = null, tint = DuetTerracotta, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(5.dp))
                                Text("Queue next", fontFamily = AnthropicSans, color = DuetTerracotta, fontSize = 12.5.sp)
                            }
                        }
                        Spacer(Modifier.width(8.dp))
                        Surface(
                            color = DuetInk,
                            shape = RoundedCornerShape(50),
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .bouncyClickable(pressedScale = 0.92f) { submitSteer() }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Rounded.Bolt, contentDescription = null, tint = DuetOnInk, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Steer now", fontFamily = AnthropicSans, color = DuetOnInk, fontSize = 12.5.sp)
                            }
                        }
                    }
                }
                if (input.contains("widget", ignoreCase = true) && input.length < 1200) {
                    lol.bestai.rjnish.widgets.WidgetOffer(request = input)
                }
                // OpenAI Dots Single Continuous Floating Glass Pill Composer (`+` · `Send a message` · Mic · Accent `↑` orb)
                Surface(
                    color = Color.Transparent,
                    shape = RoundedCornerShape(26.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .shadow(
                            elevation = 8.dp,
                            shape = RoundedCornerShape(26.dp),
                            ambientColor = Color.Black.copy(alpha = 0.06f),
                            spotColor = Color.Black.copy(alpha = 0.08f)
                        )
                        .background(DuetCard,RoundedCornerShape(26.dp)).border(1.dp,DuetBorder,RoundedCornerShape(26.dp))
                        .animateContentSize(
                            animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow)
                        )
                ) {
                    Column(modifier = Modifier.fillMaxWidth().background(Brush.linearGradient(
                        listOf(DuetInk.copy(alpha = .045f), Color.Transparent, botAccent.copy(alpha = .045f))
                    ))) {
                            // Integrated iOS iMessage Staged Attachments Tray inside top of the capsule
                            androidx.compose.animation.AnimatedVisibility(
                                visible = pendingAttachments.isNotEmpty() || uploadingCount > 0,
                                enter = fadeIn(tween(150)) + expandVertically(
                                    animationSpec = spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow)
                                ),
                                exit = fadeOut(tween(120)) + shrinkVertically(tween(140))
                            ) {
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState())
                                            .padding(start = 10.dp, end = 10.dp, top = 10.dp, bottom = 8.dp),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        val unrepresentedUploads = (uploadingCount - pendingAttachments.count { it.isUploading }).coerceAtLeast(0)
                                        if (unrepresentedUploads > 0) {
                                            Surface(
                                                color = DuetSurfaceMuted,
                                                shape = RoundedCornerShape(14.dp)
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 9.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 1.9.dp, color = DuetTerracotta)
                                                    Spacer(Modifier.width(7.dp))
                                                    Text(
                                                        if (unrepresentedUploads == 1) "Preparing…" else "Preparing $unrepresentedUploads…",
                                                        fontFamily = AnthropicSans,
                                                        color = DuetInkSecondary,
                                                        fontSize = 12.5.sp
                                                    )
                                                }
                                            }
                                        }
                                        pendingAttachments.forEach { att ->
                                            key(att.localId) {
                                                val ext = (att.name.substringAfterLast('.', "").ifBlank { att.path.substringAfterLast('.', "") }).lowercase()
                                                val isImg = ext in setOf("png", "jpg", "jpeg", "webp", "gif", "bmp", "heic", "heif", "avif") || att.mime.startsWith("image/")
                                                val isVid = ext in setOf("mp4", "webm", "mov") || att.mime.startsWith("video/")
                                                val openPreview = {
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    viewingMedia = MediaRef(
                                                        displayName = att.name,
                                                        source = if (att.isUploading && att.localPreviewPath.isNotBlank()) att.localPreviewPath else att.path,
                                                        isImage = isImg,
                                                        ext = ext.ifBlank { "txt" }
                                                    )
                                                }
                                                if (isImg || isVid) {
                                                    val thumbKey = att.localPreviewPath.ifBlank { att.path }
                                                    val thumbBmp by produceState<android.graphics.Bitmap?>(
                                                        initialValue = CacheStore.bitmapCache.get(thumbKey),
                                                        key1 = thumbKey
                                                    ) {
                                                        if (value != null) return@produceState
                                                        value = withContext(Dispatchers.IO) {
                                                            val localFile = att.localPreviewPath.takeIf { it.isNotBlank() }?.let { File(it) }?.takeIf { it.exists() && it.length() > 0 }
                                                                ?: cache.mediaCacheFile(att.path, ext).takeIf { it.exists() && it.length() > 0 }
                                                            if (localFile != null) {
                                                                val decoded = if (isImg) {
                                                                    decodeSampledBitmap(localFile, 256)
                                                                } else {
                                                                    val mmr = MediaMetadataRetriever()
                                                                    try {
                                                                        mmr.setDataSource(localFile.absolutePath)
                                                                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                                                                            mmr.getScaledFrameAtTime(
                                                                                300_000L,
                                                                                MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                                                                                256,
                                                                                256
                                                                            )
                                                                        } else {
                                                                            mmr.getFrameAtTime(300_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                                                                        }
                                                                    } catch (_: Throwable) {
                                                                        null
                                                                    } finally {
                                                                        try { mmr.release() } catch (_: Exception) {}
                                                                    }
                                                                }
                                                                decoded?.also { CacheStore.bitmapCache.put(thumbKey, it) }
                                                            } else null
                                                        }
                                                    }
                                                    Box(modifier = Modifier.size(68.dp)) {
                                                        Surface(
                                                            color = if (isVid) Color(0xFF1F1E1C) else DuetSurfaceMuted,
                                                            border = BorderStroke(
                                                                0.6.dp,
                                                                if (att.isUploading) DuetTerracotta.copy(alpha = 0.6f) else DuetBorder.copy(alpha = 0.7f)
                                                            ),
                                                            shape = RoundedCornerShape(14.dp),
                                                            modifier = Modifier
                                                                .fillMaxSize()
                                                                .clip(RoundedCornerShape(14.dp))
                                                                .bouncyClickable(pressedScale = 0.94f) { openPreview() }
                                                        ) {
                                                            Box(contentAlignment = Alignment.Center) {
                                                                val bmp = thumbBmp
                                                                if (bmp != null) {
                                                                    Image(
                                                                        bitmap = bmp.asImageBitmap(),
                                                                        contentDescription = att.name,
                                                                        contentScale = ContentScale.Crop,
                                                                        modifier = Modifier.fillMaxSize()
                                                                    )
                                                                    if (isVid && !att.isUploading) {
                                                                        Box(
                                                                            modifier = Modifier
                                                                                .fillMaxSize()
                                                                                .background(Color.Black.copy(alpha = 0.24f)),
                                                                            contentAlignment = Alignment.Center
                                                                        ) {
                                                                            Icon(Icons.Rounded.PlayCircleOutline, contentDescription = "Preview video", tint = Color.White, modifier = Modifier.size(22.dp))
                                                                        }
                                                                    }
                                                                } else {
                                                                    Icon(
                                                                        if (isVid) Icons.Rounded.PlayCircleOutline else Icons.Rounded.AttachFile,
                                                                        contentDescription = "Preview",
                                                                        tint = if (isVid) Color.White else DuetTerracotta,
                                                                        modifier = Modifier.size(20.dp)
                                                                    )
                                                                }
                                                                androidx.compose.animation.AnimatedVisibility(
                                                                    visible = att.isUploading,
                                                                    enter = fadeIn(tween(120)),
                                                                    exit = fadeOut(tween(180))
                                                                ) {
                                                                    Box(
                                                                        modifier = Modifier
                                                                            .fillMaxSize()
                                                                            .background(Color.Black.copy(alpha = 0.34f)),
                                                                        contentAlignment = Alignment.Center
                                                                    ) {
                                                                        CircularProgressIndicator(
                                                                            modifier = Modifier.size(20.dp),
                                                                            strokeWidth = 2.2.dp,
                                                                            color = Color.White
                                                                        )
                                                                    }
                                                                }
                                                            }
                                                        }
                                                        // Iconic iOS frosted circular remove badge
                                                        Surface(
                                                            color = Color(0xCC1E1D1A),
                                                            border = BorderStroke(0.8.dp, Color.White.copy(alpha = 0.32f)),
                                                            shape = CircleShape,
                                                            modifier = Modifier
                                                                .align(Alignment.TopEnd)
                                                                .padding(3.dp)
                                                                .size(19.dp)
                                                                .clip(CircleShape)
                                                                .clickable {
                                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                                    onRemoveAttachment(att.localId)
                                                                }
                                                        ) {
                                                            Box(contentAlignment = Alignment.Center) {
                                                                Icon(Icons.Rounded.Close, contentDescription = "Remove", tint = Color.White, modifier = Modifier.size(11.dp))
                                                            }
                                                        }
                                                    }
                                                } else {
                                                    val sizeStr = remember(att.size) {
                                                        when {
                                                            att.size >= 1024 * 1024 -> String.format(Locale.US, "%.1f MB", att.size / (1024f * 1024f))
                                                            att.size >= 1024 -> "${att.size / 1024} KB"
                                                            att.size > 0 -> "${att.size} B"
                                                            else -> ext.uppercase().ifBlank { "File" }
                                                        }
                                                    }
                                                    Box {
                                                        Surface(
                                                            color = DuetSurfaceMuted,
                                                            border = BorderStroke(
                                                                0.7.dp,
                                                                if (att.isUploading) DuetTerracotta.copy(alpha = 0.55f) else DuetBorder.copy(alpha = 0.7f)
                                                            ),
                                                            shape = RoundedCornerShape(14.dp),
                                                            modifier = Modifier
                                                                .clip(RoundedCornerShape(14.dp))
                                                                .bouncyClickable(pressedScale = 0.96f) { openPreview() }
                                                        ) {
                                                            Row(
                                                                modifier = Modifier.padding(start = 9.dp, end = 24.dp, top = 8.dp, bottom = 8.dp),
                                                                verticalAlignment = Alignment.CenterVertically
                                                            ) {
                                                                if (att.isUploading) {
                                                                    Box(
                                                                        modifier = Modifier.size(width = 30.dp, height = 36.dp),
                                                                        contentAlignment = Alignment.Center
                                                                    ) {
                                                                        CircularProgressIndicator(modifier = Modifier.size(17.dp), strokeWidth = 2.dp, color = DuetTerracotta)
                                                                    }
                                                                } else {
                                                                    IosDocumentIcon(
                                                                        extRaw = ext,
                                                                        modifier = Modifier.size(width = 30.dp, height = 36.dp)
                                                                    )
                                                                }
                                                                Spacer(Modifier.width(8.dp))
                                                                Column(modifier = Modifier.widthIn(min = 76.dp, max = 132.dp)) {
                                                                    Text(
                                                                        att.name,
                                                                        fontFamily = AnthropicSans,
                                                                        fontWeight = FontWeight.Medium,
                                                                        color = DuetInk,
                                                                        fontSize = 12.5.sp,
                                                                        maxLines = 1,
                                                                        overflow = TextOverflow.Ellipsis
                                                                    )
                                                                    Text(
                                                                        if (att.isUploading) "Uploading…" else sizeStr,
                                                                        fontFamily = AnthropicSans,
                                                                        color = if (att.isUploading) DuetTerracotta else DuetInkMuted,
                                                                        fontSize = 11.sp,
                                                                        maxLines = 1
                                                                    )
                                                                }
                                                            }
                                                        }
                                                        Surface(
                                                            color = Color(0xCC1E1D1A),
                                                            border = BorderStroke(0.8.dp, Color.White.copy(alpha = 0.32f)),
                                                            shape = CircleShape,
                                                            modifier = Modifier
                                                                .align(Alignment.TopEnd)
                                                                .padding(4.dp)
                                                                .size(18.dp)
                                                                .clip(CircleShape)
                                                                .clickable {
                                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                                    onRemoveAttachment(att.localId)
                                                                }
                                                        ) {
                                                            Box(contentAlignment = Alignment.Center) {
                                                                Icon(Icons.Rounded.Close, contentDescription = "Remove", tint = Color.White, modifier = Modifier.size(10.5.dp))
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                    HorizontalDivider(color = DuetBorder.copy(alpha = 0.55f), thickness = 0.6.dp)
                                }
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 6.dp, end = 5.dp, top = 5.dp, bottom = 5.dp),
                                verticalAlignment = Alignment.Bottom
                            ) {
                                // Inline `+` inside the unified OpenAI Dots floating capsule
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .bouncyClickable(enabled = true, pressedScale = 0.86f) {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            showAttachMenu = true
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        androidx.compose.ui.res.painterResource(lol.bestai.rjnish.R.drawable.sky_ic_plus),
                                        contentDescription = "Attach or Skills",
                                        tint = chromeInk,
                                        modifier = Modifier.size(21.dp)
                                    )
                                }
                                Spacer(Modifier.width(5.dp))
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .defaultMinSize(minHeight = 38.dp)
                                        .padding(vertical = 5.dp),
                                    contentAlignment = Alignment.CenterStart
                                ) {
                                    if (input.isEmpty()) {
                                        Text(
                                            text = when {
                                                !engine.online -> "Draft a message…"
                                                isStreaming -> "Draft next message…"
                                                else -> "Message rjnish…"
                                            },
                                            fontFamily = AnthropicSans,
                                            color = DuetInkSecondary,
                                            fontSize = 14.sp, lineHeight = 20.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    BasicTextField(
                                        state = inputState,
                                        enabled = true,
                                        lineLimits = TextFieldLineLimits.MultiLine(maxHeightInLines = 6),
                                        textStyle = TextStyle(
                                            color = DuetInk,
                                            fontSize = 16.sp,
                                            lineHeight = 22.sp,
                                            fontFamily = AnthropicSans
                                        ),
                                        cursorBrush = SolidColor(GlassAction),
                                        keyboardOptions = KeyboardOptions(
                                            capitalization = KeyboardCapitalization.Sentences,
                                            autoCorrectEnabled = true
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .focusRequester(replyFocus).contentReceiver(receiveContentListener)
                                    )
                                }
                                if (isSharedContext && input.isNotBlank()) {
                                    Icon(
                                        Icons.Rounded.Close,
                                        contentDescription = "Clear",
                                        tint = DuetInkMuted,
                                        modifier = Modifier
                                            .padding(bottom = 7.dp, end = 4.dp)
                                            .size(18.dp)
                                            .clickable {
                                                inputState.setTextAndPlaceCursorAtEnd("")
                                                isSharedContext = false
                                            }
                                    )
                                }
                                if (hasPayload || isStreaming)
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .bouncyClickable(pressedScale = 0.86f) {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onVoiceInput()
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        androidx.compose.ui.res.painterResource(lol.bestai.rjnish.R.drawable.sky_ic_mic),
                                        contentDescription = "Voice dictation",
                                        tint = chromeInk,
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                                Spacer(Modifier.width(3.dp))
                                val orbMode = when {
                                    isStreaming -> "STOP"
                                    hasPayload -> "SEND"
                                    else -> "IDLE"
                                }
                                val orbColor by animateColorAsState(
                                    targetValue = when (orbMode) {
                                        "STOP" -> DuetDanger.copy(alpha=.16f)
                                        "SEND" -> botAccent.copy(alpha = if (hasPendingUpload) .55f else 1f)
                                        else -> SkyBlue
                                    },
                                    animationSpec = tween(160),
                                    label = "ios_send_orb"
                                )
                                Surface(
                                    color = Color.Transparent,
                                    shape = CircleShape,
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(Brush.linearGradient(listOf(
                                            lerp(orbColor, Color.White.copy(alpha = orbColor.alpha), .15f),
                                            orbColor, lerp(orbColor, Color.Black.copy(alpha = orbColor.alpha), .10f)
                                        )))
                                        .bouncyClickable(
                                            enabled = true,
                                            pressedScale = 0.86f
                                        ) {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            when (orbMode) {
                                                "STOP" -> onCancel()
                                                "SEND" -> submitCurrent()
                                                else -> onVoiceInput()
                                            }
                                        }
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        AnimatedContent(
                                            targetState = orbMode,
                                            transitionSpec = {
                                                (fadeIn(tween(120)) + scaleIn(initialScale = 0.78f)) togetherWith
                                                    (fadeOut(tween(90)) + scaleOut(targetScale = 0.78f))
                                            },
                                            label = "ios_orb_icon"
                                        ) { mode ->
                                            when (mode) {
                                                "IDLE" -> Icon(androidx.compose.ui.res.painterResource(lol.bestai.rjnish.R.drawable.sky_ic_audiolines),"Voice",tint=Color.White)
                                                "STOP" -> Icon(Icons.Rounded.Stop, contentDescription = "Stop", tint = DuetDanger, modifier = Modifier.size(16.dp))
                                                else -> Icon(androidx.compose.ui.res.painterResource(lol.bestai.rjnish.R.drawable.sky_ic_arrowup), contentDescription = "Send", tint = Color.White, modifier = Modifier.size(18.dp))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
    }
    // Sleek Blurred Floating OpenAI Dots Header Menu (replaces boxy Material DropdownMenu!)
    if (showTitleMenu) {
        Dialog(
            onDismissRequest = { showTitleMenu = false },
            properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = if (DuetIsDark) 0.44f else 0.20f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { showTitleMenu = false }
                    .padding(top = 56.dp, start = 24.dp, end = 24.dp),
                contentAlignment = Alignment.TopCenter
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.width(276.dp)
                ) {
                    // Elevated Focus Preview of the Dot Mascot & Name Card
                    Box(contentAlignment = Alignment.TopCenter) {
                        Surface(
                            color = DuetCard,
                            border = BorderStroke(0.75.dp, DuetBorder),
                            shape = RoundedCornerShape(20.dp),
                            modifier = Modifier
                                .padding(top = 36.dp)
                                .fillMaxWidth()
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.padding(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 12.dp)
                            ) {
                                Text(
                                    text = if (isEmptyChat) bot.name else chat.title.ifBlank { bot.name },
                                    fontFamily = AnthropicSans,
                                    fontWeight = FontWeight.Bold,
                                    color = DuetInk,
                                    fontSize = 15.5.sp,
                                    textAlign = TextAlign.Center
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = if (engine.online) activeModelLabel else "Offline",
                                    fontFamily = AnthropicSans,
                                    color = DuetInkSecondary,
                                    fontSize = 12.sp
                                )
                            }
                        }
                        DotPlushMascot(
                            accent = botAccent,
                            emoji = resolvedDotEmoji,
                            size = 52.dp,
                            breathing = true
                        )
                    }
                    // Group 1: Dot Personalization & Model
                    Surface(
                        color = DuetCard.copy(alpha = 0.97f),
                        border = BorderStroke(0.75.dp, DuetBorder),
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column {
                            IosBubbleMenuRow(
                                label = "Customize rjnish & Color",
                                icon = Icons.Rounded.Palette,
                                tint = botAccent,
                                onClick = {
                                    showTitleMenu = false
                                    onCustomizeDot()
                                }
                            )
                            HorizontalDivider(color = DuetBorder.copy(alpha = 0.55f), thickness = 0.55.dp, modifier = Modifier.padding(start = 16.dp))
                            IosBubbleMenuRow(
                                label = "Switch AI Model",
                                icon = Icons.Rounded.AutoAwesome,
                                tint = DuetInk,
                                onClick = {
                                    showTitleMenu = false
                                    onOpenModelPicker()
                                }
                            )
                        }
                    }
                    // Group 2: Thread & Workspace Actions
                    Surface(
                        color = DuetCard.copy(alpha = 0.97f),
                        border = BorderStroke(0.75.dp, DuetBorder),
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column {
                            if (!isEmptyChat) {
                                IosBubbleMenuRow(
                                    label = if (chat.starred) "Unpin Chat" else "Pin Chat",
                                    icon = if (chat.starred) Icons.Rounded.Star else Icons.Outlined.StarOutline,
                                    tint = if (chat.starred) botAccent else DuetInk,
                                    onClick = {
                                        showTitleMenu = false
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onToggleStar()
                                    }
                                )
                                HorizontalDivider(color = DuetBorder.copy(alpha = 0.55f), thickness = 0.55.dp, modifier = Modifier.padding(start = 16.dp))
                                IosBubbleMenuRow(
                                    label = "Rename Chat",
                                    icon = Icons.Rounded.Edit,
                                    tint = DuetInk,
                                    onClick = {
                                        showTitleMenu = false
                                        showRenameDialog = true
                                    }
                                )
                                HorizontalDivider(color = DuetBorder.copy(alpha = 0.55f), thickness = 0.55.dp, modifier = Modifier.padding(start = 16.dp))
                            }
                            IosBubbleMenuRow(
                                label = if (chat.swarm.enabled) "Swarm Agents · On (${chat.swarm.agents.size})" else "Swarm Agents · Off",
                                icon = Icons.Rounded.Groups,
                                tint = if (chat.swarm.enabled) DuetTerracotta else DuetInk,
                                onClick = {
                                    showTitleMenu = false
                                    onOpenSwarm()
                                }
                            )
                            HorizontalDivider(color = DuetBorder.copy(alpha = 0.55f), thickness = 0.55.dp, modifier = Modifier.padding(start = 16.dp))
                            IosBubbleMenuRow(
                                label = "Projects & Worktrees",
                                icon = Icons.Rounded.AccountTree,
                                tint = DuetInk,
                                onClick = {
                                    showTitleMenu = false
                                    onOpenProjectPicker()
                                }
                            )
                            HorizontalDivider(color = DuetBorder.copy(alpha = 0.55f), thickness = 0.55.dp, modifier = Modifier.padding(start = 16.dp))
                            IosBubbleMenuRow(
                                label = "rjnish Settings & Memory",
                                icon = Icons.Rounded.Tune,
                                tint = DuetInk,
                                onClick = {
                                    showTitleMenu = false
                                    onOpenDetails()
                                }
                            )
                        }
                    }
                    // Group 3: Destructive Action (separated cleanly like iOS / Dots)
                    if (!isEmptyChat) {
                        Surface(
                            color = DuetCard.copy(alpha = 0.97f),
                            border = BorderStroke(0.75.dp, DuetBorder),
                            shape = RoundedCornerShape(20.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            IosBubbleMenuRow(
                                label = "Delete Chat",
                                icon = Icons.Rounded.Delete,
                                tint = DuetDanger,
                                onClick = {
                                    showTitleMenu = false
                                    onDeleteChat()
                                }
                            )
                        }
                    }
                }
            }
        }
    }
    if (showRenameDialog) {
        var newTitle by remember(chat.title) { mutableStateOf(chat.title) }
        AlertDialog(
            onDismissRequest = { showRenameDialog = false },
            containerColor = DuetCard,
            title = { Text("Rename Chat", fontFamily = AnthropicSerif, color = DuetInk) },
            text = {
                OutlinedTextField(
                    value = newTitle,
                    onValueChange = { newTitle = it },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (newTitle.isNotBlank()) {
                            showRenameDialog = false
                            onRenameChat(newTitle.trim())
                        }
                    },
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.buttonColors(containerColor = DuetInk, contentColor = DuetOnInk)
                ) { Text("Save", fontFamily = AnthropicSans, color = DuetOnInk) }
            },
            dismissButton = {
                TextButton(onClick = { showRenameDialog = false }) { Text("Cancel", fontFamily = AnthropicSans, color = DuetInkSecondary) }
            }
        )
    }
    viewingMedia?.let { media ->
        InAppFileViewerDialog(
            ref = media,
            client = client,
            cache = cache,
            baseUrl = engine.activeBaseUrl,
            token = authToken,
            onDismiss = { viewingMedia = null }
        )
    }
    // Authentic iOS 18 Floating `+` Attach Menu (colorful circular icon orbs over blurred chat!)
    if (showAttachMenu) {
        Dialog(
            onDismissRequest = { showAttachMenu = false },
            properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = if (DuetIsDark) 0.42f else 0.24f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { showAttachMenu = false }
                    .padding(start = 24.dp, end = 24.dp, bottom = 86.dp),
                contentAlignment = Alignment.BottomStart
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    horizontalAlignment = Alignment.Start
                ) {
                    IosAttachOrbItem(
                        icon = Icons.Rounded.PhotoCamera,
                        label = "Camera",
                        orbColor = Color(0xFF6B675E),
                        onClick = {
                            showAttachMenu = false
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onTakePhoto()
                        }
                    )
                    IosAttachOrbItem(
                        icon = Icons.Rounded.PhotoLibrary,
                        label = "Photos",
                        orbColor = DuetTerracotta,
                        onClick = {
                            showAttachMenu = false
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onPickPhotos()
                        }
                    )
                    IosAttachOrbItem(
                        icon = Icons.Rounded.FolderOpen,
                        label = "Files",
                        orbColor = DuetSage,
                        onClick = {
                            showAttachMenu = false
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onAttachFiles()
                        }
                    )
                    IosAttachOrbItem(
                        icon = Icons.Rounded.Groups,
                        label = if (chat.swarm.enabled) "Swarm (${chat.swarm.agents.size} active)" else "Swarm Agents",
                        orbColor = Color(0xFF7B5EA7),
                        onClick = {
                            showAttachMenu = false
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onOpenSwarm()
                        }
                    )
                    if (skills.isNotEmpty()) {
                        IosAttachOrbItem(
                            icon = Icons.Rounded.AutoAwesome,
                            label = "Skills & /imagine",
                            orbColor = DuetAmber,
                            onClick = {
                                showAttachMenu = false
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                manualSkillsOpen = !manualSkillsOpen
                            }
                        )
                    }
                }
            }
        }
    }
    // Authentic iOS Blurred Long-Press Overlay: Floating 6-Emoji Tapback Pill + Elevated Bubble Preview + Translucent iOS Context Menu
    actionSheetMsg?.let { target ->
        val isUserTarget = target.role == "user"
        val rawTargetText = remember(target.id, target.content) {
            val base = if (isUserTarget) {
                target.content
                    .replace(Regex("""\[Attached file:\s*[^\]]+]\n?"""), "")
                    .replace(QUOTED_REPLY_REGEX) { it.groupValues[3] }
                    .trim()
            } else {
                parsePhoneActions(target.content).first.trim()
            }
            base.ifBlank { target.content }
        }
        val cleanTargetText = remember(rawTargetText) { ConversationText.masked(rawTargetText) }
        val activeEmoji = target.reaction.takeIf { it.isNotBlank() }
        val previewBubbleShape = rememberIMessageBubbleShape(isUser = isUserTarget)
        Dialog(
            onDismissRequest = { actionSheetMsg = null },
            properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = if (DuetIsDark) 0.46f else 0.28f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { actionSheetMsg = null }
                    .padding(horizontal = 20.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = if (isUserTarget) Alignment.End else Alignment.Start,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // 1. Floating iOS Tapback Pill
                    Surface(
                        color = DuetCard.copy(alpha = 0.97f),
                        shape = RoundedCornerShape(50),
                        border = BorderStroke(0.75.dp, DuetBorder)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            QUICK_REACTIONS.forEach { emoji ->
                                val selected = activeEmoji == emoji
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(CircleShape)
                                        .background(if (selected) DuetTerracotta.copy(alpha = 0.18f) else Color.Transparent)
                                        .bouncyClickable(pressedScale = 0.80f) {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            val nextEmoji = if (selected) "" else emoji
                                            onReactMessage(target.id, nextEmoji)
                                            actionSheetMsg = null
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(emoji, fontSize = 22.sp)
                                }
                            }
                        }
                    }
                    // 2. Elevated Focus Preview of the Tapped Bubble (OpenAI Dots soft tailless pill!)
                    Surface(
                        color = if (isUserTarget) DuetBubbleUser else DuetBubbleBot,
                        shape = RoundedCornerShape(21.dp),
                        modifier = Modifier.widthIn(min = 64.dp, max = 300.dp)
                    ) {
                        Text(
                            text = cleanTargetText.replace(Regex("""[#*_`]"""), ""),
                            fontFamily = AnthropicSans,
                            color = if (isUserTarget) DuetBubbleUserInk else DuetInk,
                            fontSize = 15.5.sp,
                            lineHeight = 21.sp,
                            maxLines = 4,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                        )
                    }
                    // 3. Authentic Translucent iOS Context Menu (Label Left · Icon Right · Hairline Separators)
                    Surface(
                        color = DuetCard.copy(alpha = 0.97f),
                        shape = RoundedCornerShape(18.dp),
                        border = BorderStroke(0.75.dp, DuetBorder),
                        modifier = Modifier.width(248.dp)
                    ) {
                        Column {
                            if (isUserTarget && engine.online) {
                                IosBubbleMenuRow(
                                    label = "Resend",
                                    icon = Icons.Rounded.Refresh,
                                    tint = DuetTerracotta,
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        actionSheetMsg = null
                                        if (target.id == messages.lastOrNull { it.role == "user" }?.id &&
                                            (messages.lastOrNull()?.status == "error" || messages.lastOrNull()?.role == "user")) {
                                            if (!isStreaming) onRetry()
                                        } else if (isStreaming) onQueueMessage(target.content) else onSend(target.content)
                                    }
                                )
                                HorizontalDivider(color = DuetBorder.copy(alpha = 0.55f), thickness = 0.6.dp)
                                IosBubbleMenuRow(
                                    label = "Edit & Resend",
                                    icon = Icons.Rounded.Edit,
                                    tint = DuetInk,
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        actionSheetMsg = null
                                        inputState.setTextAndPlaceCursorAtEnd(rawTargetText)
                                    }
                                )
                                HorizontalDivider(color = DuetBorder.copy(alpha = 0.55f), thickness = 0.6.dp)
                            }
                            IosBubbleMenuRow(
                                label = "Reply",
                                icon = Icons.AutoMirrored.Rounded.Reply,
                                tint = DuetTerracotta,
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    replyingTo = target
                                    actionSheetMsg = null
                                }
                            )
                            HorizontalDivider(color = DuetBorder.copy(alpha = 0.55f), thickness = 0.6.dp)
                            IosBubbleMenuRow(
                                label = "Copy",
                                icon = Icons.Rounded.ContentCopy,
                                tint = DuetInk,
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    cm.setPrimaryClip(ClipData.newPlainText("rjnish", cleanTargetText))
                                    Toast.makeText(context, "Copied", Toast.LENGTH_SHORT).show()
                                    actionSheetMsg = null
                                }
                            )
                            HorizontalDivider(color = DuetBorder.copy(alpha = 0.55f), thickness = 0.6.dp)
                            IosBubbleMenuRow(
                                label = "Select Text",
                                icon = Icons.Rounded.SelectAll,
                                tint = DuetInk,
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    actionSheetMsg = null
                                    selectableTextMsg = cleanTargetText
                                }
                            )
                            if (!isUserTarget) {
                                HorizontalDivider(color = DuetBorder.copy(alpha = 0.55f), thickness = 0.6.dp)
                                IosBubbleMenuRow(
                                    label = if (rememberedIds[target.id] == true) "Saved to Memory" else "Remember",
                                    icon = if (rememberedIds[target.id] == true) Icons.Rounded.BookmarkAdded else Icons.Rounded.BookmarkAdd,
                                    tint = if (rememberedIds[target.id] == true) DuetSage else DuetInk,
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        val activeId = chat.model.ifBlank { bot.model.ifBlank { defaultModel } }.lowercase()
                                        val canEditMem = !chat.temporary && (
                                            activeId.startsWith("gemini-") ||
                                            activeId.startsWith("gemini ") ||
                                            activeId.startsWith("codex/") ||
                                            activeId.startsWith("cursor/") ||
                                            activeId.startsWith("local/") ||
                                            activeId.startsWith("auto/")
                                        )
                                        if (canEditMem && engine.online) {
                                            rememberedIds[target.id] = true
                                        }
                                        onRememberMessage(target.content)
                                        actionSheetMsg = null
                                    }
                                )
                            }
                            HorizontalDivider(color = DuetBorder.copy(alpha = 0.55f), thickness = 0.6.dp)
                            IosBubbleMenuRow(
                                label = "Share",
                                icon = Icons.Rounded.Share,
                                tint = DuetInk,
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    actionSheetMsg = null
                                    val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_TEXT, cleanTargetText)
                                    }
                                    context.startActivity(Intent.createChooser(sendIntent, "Share message"))
                                }
                            )
                        }
                    }
                }
            }
        }
    }
    // Dedicated Native Selectable Text Sheet (drag-select any word or paragraph!)
    selectableTextMsg?.let { textToSelect ->
        Dialog(onDismissRequest = { selectableTextMsg = null }) {
            Surface(
                color = DuetCard,
                shape = RoundedCornerShape(22.dp),
                border = BorderStroke(0.9.dp, DuetBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 520.dp)
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "Select text",
                            fontFamily = AnthropicSerif,
                            color = DuetInk,
                            fontSize = 18.sp,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cm.setPrimaryClip(ClipData.newPlainText("rjnish", textToSelect))
                                Toast.makeText(context, "Copied all", Toast.LENGTH_SHORT).show()
                                selectableTextMsg = null
                            }
                        ) {
                            Text("Copy all", fontFamily = AnthropicSans, color = DuetTerracotta)
                        }
                        IconButton(onClick = { selectableTextMsg = null }, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Rounded.Close, contentDescription = "Close", tint = DuetInkMuted, modifier = Modifier.size(19.dp))
                        }
                    }
                    HorizontalDivider(color = DuetBorder, thickness = 0.7.dp)
                    Spacer(Modifier.height(10.dp))
                    SelectionContainer {
                        Text(
                            text = textToSelect,
                            fontFamily = AnthropicSerif,
                            color = DuetInk,
                            fontSize = 15.5.sp,
                            lineHeight = 23.5.sp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState())
                        )
                    }
                }
            }
        }
    }
}
@Composable
private fun MessageActionRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: Color = DuetInkSecondary,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(horizontal = 18.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(14.dp))
        Text(label, fontFamily = AnthropicSans, color = DuetInk, fontSize = 15.5.sp)
    }
}
@Composable
private fun WaveformGlyph(color: Color) {
    Canvas(modifier = Modifier.size(18.dp)) {
        val heights = listOf(0.32f, 0.72f, 1.0f, 0.65f, 0.35f)
        val step = size.width / (heights.size + 1)
        val centerY = size.height / 2f
        heights.forEachIndexed { idx, frac ->
            val x = step * (idx + 1)
            val half = (size.height * 0.42f) * frac
            drawLine(
                color = color,
                start = Offset(x, centerY - half),
                end = Offset(x, centerY + half),
                strokeWidth = 2.1.dp.toPx(),
                cap = StrokeCap.Round
            )
        }
    }
}
@Composable
fun DuetPinnedBriefCard(brief: BriefItem, onDismiss: () -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Surface(
        color = DuetCard,
        border = BorderStroke(0.8.dp, DuetBorder),
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize()
            .clickable { expanded = !expanded }
    ) {
        Column {
            if (expanded) {
                MarkdownText(
                    markdown = brief.body,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 16.dp)
                )
            } else {
                Text(
                    text = brief.body.replace(Regex("[#*_`]"), ""),
                    fontFamily = AnthropicSerif,
                    color = DuetInk,
                    fontSize = 15.5.sp,
                    lineHeight = 23.sp,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 16.dp)
                )
            }
            HorizontalDivider(color = DuetBorder, thickness = 0.8.dp)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 13.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.Description, contentDescription = null, tint = DuetInk, modifier = Modifier.size(19.dp))
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(brief.title, fontFamily = AnthropicSans, color = DuetInk, fontSize = 15.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("Updated now", fontFamily = AnthropicSans, color = DuetInkSecondary, fontSize = 12.5.sp)
                }
                Icon(Icons.Rounded.PushPin, contentDescription = null, tint = DuetInkSecondary, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = DuetInkMuted, modifier = Modifier.size(19.dp))
            }
            AnimatedVisibility(visible = expanded) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = { expanded = false },
                        shape = RoundedCornerShape(50),
                        border = BorderStroke(1.dp, DuetBorder),
                        modifier = Modifier.weight(1f).height(44.dp)
                    ) {
                        Text("Not now", fontFamily = AnthropicSans, color = DuetInk, fontSize = 14.5.sp)
                    }
                    Button(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(50),
                        colors = ButtonDefaults.buttonColors(containerColor = DuetInk, contentColor = DuetOnInk),
                        modifier = Modifier.weight(1f).height(44.dp)
                    ) {
                        Text("Done", fontFamily = AnthropicSans, color = DuetOnInk, fontSize = 14.5.sp)
                    }
                }
            }
        }
    }
}
/**
 * Exact Apple iMessage speech-bubble path with the iconic curved bottom tail & crisp inner cusp.
 * Right-tailed for User messages; Left-tailed for Assistant messages.
 */
@Composable
private fun rememberIMessageBubbleShape(
    isUser: Boolean,
    cornerRadiusDp: Float = 18.5f,
    tailWidthDp: Float = 6.5f
): GenericShape {
    val density = LocalDensity.current
    val rPx = with(density) { cornerRadiusDp.dp.toPx() }
    val tailPx = with(density) { tailWidthDp.dp.toPx() }
    val dp1 = with(density) { 1.dp.toPx() }
    return remember(isUser, rPx, tailPx, dp1) {
        GenericShape { size, _ ->
            val w = size.width
            val h = size.height
            val tw = tailPx.coerceAtMost(w * 0.20f)
            val bodyW = (w - tw).coerceAtLeast(2f)
            val r = rPx.coerceAtMost(minOf(bodyW, h) / 2f)
            if (isUser) {
                // Iconic Apple iMessage right bubble: full pill body [0..bodyW] + pointed bottom-right hook + inner notch
                val tailStartY = (h - 11f * dp1).coerceAtLeast(r)
                val mergeX = (bodyW - 14f * dp1).coerceAtLeast(r)
                val cuspX = (bodyW - 5.2f * dp1).coerceAtLeast(mergeX)
                val cuspY = (h - 3.0f * dp1).coerceAtLeast(r * 0.5f)
                moveTo(r, 0f)
                lineTo(bodyW - r, 0f)
                arcTo(Rect(bodyW - 2 * r, 0f, bodyW, 2 * r), -90f, 90f, false)
                lineTo(bodyW, tailStartY)
                // Smooth concave flare out to sharp bottom-right tip (w, h)
                cubicTo(
                    bodyW, h - 4.2f * dp1,
                    bodyW + tw * 0.38f, h - 1.0f * dp1,
                    w, h
                )
                // Crisp underside sweep into the iconic Apple inner notch
                cubicTo(
                    bodyW + tw * 0.08f, h + 0.1f * dp1,
                    bodyW - 2.6f * dp1, h - 0.5f * dp1,
                    cuspX, cuspY
                )
                // Smooth curve back down into the flat bottom edge
                cubicTo(
                    bodyW - 8.2f * dp1, h - 0.5f * dp1,
                    bodyW - 11.2f * dp1, h,
                    mergeX, h
                )
                lineTo(r, h)
                arcTo(Rect(0f, h - 2 * r, 2 * r, h), 90f, 90f, false)
                lineTo(0f, r)
                arcTo(Rect(0f, 0f, 2 * r, 2 * r), 180f, 90f, false)
                close()
            } else {
                // Exact mirror for Apple iMessage left bubble: full pill body [tw..w] + pointed bottom-left hook + inner notch
                val tailStartY = (h - 11f * dp1).coerceAtLeast(r)
                val mergeX = (tw + 14f * dp1).coerceAtMost(w - r)
                val cuspX = (tw + 5.2f * dp1).coerceAtMost(mergeX)
                val cuspY = (h - 3.0f * dp1).coerceAtLeast(r * 0.5f)
                moveTo(tw + r, 0f)
                lineTo(w - r, 0f)
                arcTo(Rect(w - 2 * r, 0f, w, 2 * r), -90f, 90f, false)
                lineTo(w, h - r)
                arcTo(Rect(w - 2 * r, h - 2 * r, w, h), 0f, 90f, false)
                lineTo(mergeX, h)
                // Smooth curve up into the iconic Apple inner notch
                cubicTo(
                    tw + 11.2f * dp1, h,
                    tw + 8.2f * dp1, h - 0.5f * dp1,
                    cuspX, cuspY
                )
                // Crisp underside sweep out to sharp bottom-left tip (0, h)
                cubicTo(
                    tw + 2.6f * dp1, h - 0.5f * dp1,
                    tw - tw * 0.08f, h + 0.1f * dp1,
                    0f, h
                )
                // Smooth concave flare back up into the left body wall
                cubicTo(
                    tw - tw * 0.38f, h - 1.0f * dp1,
                    tw, h - 4.2f * dp1,
                    tw, tailStartY
                )
                lineTo(tw, r)
                arcTo(Rect(tw, 0f, tw + 2 * r, 2 * r), 180f, 90f, false)
                close()
            }
        }
    }
}
@Composable
private fun IosAttachOrbItem(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    orbColor: Color,
    onClick: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .bouncyClickable(pressedScale = 0.94f) { onClick() }
            .padding(end = 12.dp, top = 2.dp, bottom = 2.dp)
    ) {
        Surface(
            color = orbColor,
            shape = CircleShape,
            modifier = Modifier.size(44.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = label, tint = Color.White, modifier = Modifier.size(22.dp))
            }
        }
        Spacer(Modifier.width(14.dp))
        Text(
            text = label,
            fontFamily = AnthropicSans,
            fontWeight = FontWeight.SemiBold,
            color = Color.White,
            fontSize = 17.sp
        )
    }
}
@Composable
private fun IosBubbleMenuRow(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: Color,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.5.dp),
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
private fun SwipeToReplyContainer(
    timestampLabel: String = "",
    onReply: () -> Unit,
    content: @Composable () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val offsetX = remember { Animatable(0f) }
    var triggered by remember { mutableStateOf(false) }
    val latestOnReply by rememberUpdatedState(onReply)
    val latestTimestampLabel by rememberUpdatedState(timestampLabel)
    val thresholdPx = 110f
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { triggered = false },
                    onDragCancel = {
                        scope.launch {
                            offsetX.animateTo(0f, spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow))
                        }
                    },
                    onDragEnd = {
                        val shouldReply = offsetX.value >= thresholdPx
                        scope.launch {
                            offsetX.animateTo(0f, spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow))
                        }
                        if (shouldReply) latestOnReply()
                    },
                    onHorizontalDrag = { _, dragAmount ->
                        val minX = if (latestTimestampLabel.isNotBlank()) -155f else 0f
                        val next = (offsetX.value + dragAmount * 0.65f).coerceIn(minX, 175f)
                        scope.launch { offsetX.snapTo(next) }
                        if (!triggered && next >= thresholdPx) {
                            triggered = true
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        } else if (triggered && next < thresholdPx * 0.8f) {
                            triggered = false
                        }
                    }
                )
            }
    ) {
        // Right-swipe reply indicator (left side)
        val replyProgress = (offsetX.value / thresholdPx).coerceIn(0f, 1f)
        if (offsetX.value > 6f) {
            Surface(
                color = if (replyProgress >= 1f) DuetTerracotta else DuetSurfaceMuted,
                shape = CircleShape,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 6.dp)
                    .size(34.dp)
                    .graphicsLayer {
                        alpha = replyProgress
                        val sc = 0.68f + 0.36f * replyProgress
                        scaleX = sc
                        scaleY = sc
                    }
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.AutoMirrored.Rounded.Reply,
                        contentDescription = "Reply",
                        tint = if (replyProgress >= 1f) Color.White else DuetInkSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
        // Classic Apple iMessage Left-Swipe Timestamp Peek (right side)
        if (offsetX.value < -6f && timestampLabel.isNotBlank()) {
            val timeAlpha = (-offsetX.value / 100f).coerceIn(0f, 1f)
            Text(
                text = timestampLabel,
                fontFamily = AnthropicSans,
                color = DuetInkMuted,
                fontSize = 11.5.sp,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 6.dp)
                    .graphicsLayer { alpha = timeAlpha }
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer { translationX = offsetX.value }
        ) {
            content()
        }
    }
}
@Composable
private fun IosTapbackBadge(
    emoji: String,
    isUserSide: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .offset(x = if (isUserSide) (-8).dp else 8.dp, y = (-10).dp)
            .bouncyClickable(pressedScale = 0.84f) { onClick() }
    ) {
        Surface(
            color = DuetCard,
            border = BorderStroke(0.9.dp, DuetBorder),
            shape = CircleShape,
            modifier = Modifier.size(28.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(text = emoji, fontSize = 14.sp)
            }
        }
    }
}
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun EditorialMessageItem(
    msg: ChatMessage,
    botName: String = "rjnish",
    botAccent: Color,
    showTail: Boolean = true,
    isLatestUser: Boolean = false,
    canResendLatestUser: Boolean = false,
    isLatestAssistant: Boolean,
    isSpeaking: Boolean = false,
    isRemembered: Boolean = false,
    triggeredActionIds: Set<String> = emptySet(),
    client: RjnishClient,
    cache: CacheStore,
    baseUrl: String,
    authToken: String,
    reaction: String?,
    onAnswer: ((String) -> Unit)? = null,
    onReply: () -> Unit = {},
    onOpenActionSheet: () -> Unit = {},
    onSelectText: (String) -> Unit = {},
    onToggleSpeak: () -> Unit = {},
    onRemember: () -> Unit = {},
    onRegenerate: () -> Unit,
    onResendUser: () -> Unit = {},
    canRetry: Boolean,
    switchModel: () -> Unit,
    onHelpful: () -> Unit,
    onOpenMedia: (MediaRef) -> Unit
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val isUser = msg.role == "user"
    var showSteps by remember { mutableStateOf(false) }
    var revealActions by remember(msg.id) { mutableStateOf(false) }
    var showMoreMenu by remember { mutableStateOf(false) }
    var copiedJustNow by remember(msg.id) { mutableStateOf(false) }
    val (updates, answer) = remember(msg.content, msg.steps, isUser) {
        if (isUser || msg.steps.isEmpty() || msg.steps.any { it.startsWith("Update: ") }) emptyList<String>() to msg.content
        else ConversationText.splitUpdates(msg.content)
    }
    val (rawContent, phoneActions) = remember(answer, isUser) {
        if (isUser) answer to emptyList() else parsePhoneActions(answer).let { ConversationText.masked(it.first) to it.second }
    }
    val mediaRefs = remember(rawContent, isUser) {
        extractMediaRefs(rawContent, skipInlineMarkdownImages = !isUser)
    }
    val cleanContent = remember(rawContent, isUser) {
        if (isUser) rawContent else withoutFileCardLinks(rawContent, mediaRefs)
    }
    LaunchedEffect(copiedJustNow) {
        if (copiedJustNow) {
            delay(1600)
            copiedJustNow = false
        }
    }
    val dotsBubbleShape = remember(isUser) { RoundedCornerShape(if (isUser) 23.dp else 18.dp) }
    val actionInk = DuetInk
    val bubbleTimestamp = remember(msg.createdAt) { formatIosBubbleTime(msg.createdAt) }
    SwipeToReplyContainer(timestampLabel = bubbleTimestamp, onReply = onReply) {
    if (isUser) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(0.84f),
                horizontalAlignment = Alignment.End
            ) {
                val rawNoAtt = remember(msg.content) {
                    msg.content.replace(Regex("""\[Attached file:\s*[^\]]+]\n?"""), "").trim()
                }
                val parsedQuote = remember(rawNoAtt) {
                    val m = QUOTED_REPLY_REGEX.matchEntire(rawNoAtt)
                    if (m != null) Triple(m.groupValues[1], m.groupValues[2], m.groupValues[3].trim()) else null
                }
                val displayText = parsedQuote?.third ?: rawNoAtt
                if (displayText.isNotEmpty() || parsedQuote != null || mediaRefs.isEmpty()) {
                    Column(horizontalAlignment = Alignment.End) {
                        if (parsedQuote != null) {
                            Surface(
                                color = DuetSurfaceMuted,
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .padding(bottom = 3.dp)
                                    .widthIn(max = 260.dp)
                            ) {
                                Text(
                                    text = ConversationText.masked(parsedQuote.second),
                                    fontFamily = AnthropicSans,
                                    color = DuetInkSecondary,
                                    fontSize = 12.5.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                )
                            }
                        }
                        Box(
                            modifier = Modifier.padding(top = if (!reaction.isNullOrBlank()) 8.dp else 0.dp)
                        ) {
                            // Pure OpenAI Dots Soft Tailless Pill Bubble (color dynamically matches active Dot!)
                            Surface(
                                color = Color.Transparent,
                                shape = dotsBubbleShape,
                                modifier = Modifier
                                    .then(if(mediaRefs.isNotEmpty()) Modifier.fillMaxWidth() else Modifier.defaultMinSize(minWidth = 52.dp))
                                    .combinedClickable(
                                        onClick = {},
                                        onLongClick = { onOpenActionSheet() }
                                    )
                            ) {
                                Text(
                                    text = ConversationText.masked(displayText.ifBlank { msg.content }),
                                    fontFamily = AnthropicSans,
                                    color = DuetBubbleUserInk,
                                    fontSize = 14.5.sp,
                                    lineHeight = 20.sp,
                                    modifier = Modifier.background(Brush.linearGradient(listOf(
                                        lerp(DuetBubbleUser, Color.White, .02f), DuetBubbleUser,
                                        lerp(DuetBubbleUser, Color.Black, .035f)
                                    ))).padding(horizontal = 14.dp, vertical = 9.dp)
                                )
                            }
                            if (!reaction.isNullOrBlank()) {
                                IosTapbackBadge(
                                    emoji = reaction,
                                    isUserSide = true,
                                    onClick = onOpenActionSheet,
                                    modifier = Modifier.align(Alignment.TopStart)
                                )
                            }
                        }
                    }
                }
                if (mediaRefs.isNotEmpty()) {
                    MessageAttachmentsRow(
                        refs = mediaRefs,
                        client = client,
                        cache = cache,
                        baseUrl = baseUrl,
                        token = authToken,
                        isUser = true,
                        onOpenRef = onOpenMedia
                    )
                }
                if (isLatestUser && (canResendLatestUser || msg.id.startsWith("local_"))) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(top = 3.dp, end = 6.dp)
                    ) {
                        Text(
                            text = if (msg.id.startsWith("local_")) "Sending…" else "No reply yet",
                            fontFamily = AnthropicSans,
                            color = DuetInkMuted,
                            fontSize = 11.sp
                        )
                        if (canResendLatestUser) {
                            Text("·", fontFamily = AnthropicSans, color = DuetInkMuted, fontSize = 11.sp)
                            Text(
                                text = "Try again",
                                fontFamily = AnthropicSans,
                                fontWeight = FontWeight.Medium,
                                color = DuetTerracotta,
                                fontSize = 11.sp,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable { onResendUser() }
                                    .padding(horizontal = 3.dp, vertical = 1.dp)
                            )
                        }
                    }
                }
            }
        }
    } else {
        val visibleSteps = remember(msg.steps, updates) {
            updates.map { "Update: $it" } + ActivityTrace.rows(msg.steps)
        }
        val durationLabel = remember(msg.durationSeconds) {
            msg.durationSeconds?.takeIf { it > 0.05 }?.let { formatDurationLabel(it) }
        }
        val modelBadgeLabel = remember(msg.modelUsed) {
            val raw = msg.modelUsed.trim()
            when {
                raw.isBlank() -> ""
                raw == "local/qwen3.5-4b" -> "Local Qwen3.5 4B"
                raw.startsWith("local/") -> "Local · ${raw.removePrefix("local/")}"
                raw.startsWith("codex/") -> raw.removePrefix("codex/")
                raw.startsWith("cursor/") -> raw.removePrefix("cursor/")
                raw.startsWith("opencode/") -> raw.removePrefix("opencode/")
                else -> raw
            }
        }
        val mapLink = phoneActions.singleOrNull()?.takeIf {
            it.type == "maps" && it.raw.optString("query").isNotBlank() &&
                cleanContent.isNotBlank() && msg.status != "error" && !it.auto
        }
        val isCompactReply = remember(cleanContent) {
            cleanContent.length <= 140 &&
                !cleanContent.contains("\n") &&
                !cleanContent.contains("```") &&
                !cleanContent.contains("|") &&
                !cleanContent.contains("# ") &&
                !cleanContent.contains("![")
        }
        Column(
            modifier = Modifier.fillMaxWidth().combinedClickable(
                onClick = { if (!isLatestAssistant) revealActions = !revealActions },
                onLongClick = onOpenActionSheet
            ),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            if (msg.status != "error") Row(Modifier.padding(vertical=5.dp),
                verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                SkyBloom(botAccent,Modifier.size(28.dp))
                Text(botName.ifBlank { "rjnish" },color=DuetInk,fontFamily=AnthropicSans,fontWeight=FontWeight.Bold,
                    fontSize=15.sp,maxLines=1,overflow=TextOverflow.Ellipsis,modifier=Modifier.weight(1f,fill=false))
                if(durationLabel != null) Text(durationLabel,color=DuetInkSecondary,fontSize=12.sp,fontFamily=AnthropicSans)
            }
            if (visibleSteps.isNotEmpty() && msg.status != "error") {
                val traceSummary = remember(visibleSteps, durationLabel, modelBadgeLabel) {
                    val count = visibleSteps.count { !it.startsWith("Update: ") }
                    val stepPart = when (count) { 0 -> "Activity"; 1 -> "1 step"; else -> "$count steps" }
                    listOfNotNull(
                        stepPart
                    ).joinToString(" · ")
                }
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            showSteps = !showSteps
                        }
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(Modifier.size(5.dp).background(DuetInkSecondary.copy(alpha = .65f), CircleShape))
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = traceSummary,
                        fontFamily = AnthropicSans,
                        color = DuetInkSecondary,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Icon(
                        imageVector = if (showSteps) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                        contentDescription = "Toggle steps",
                        tint = DuetInkSecondary,
                        modifier = Modifier.size(14.dp)
                    )
                }
                AnimatedVisibility(visible = showSteps) {
                    AgentStepTimelineCard(steps = visibleSteps, isRunning = false)
                }
            }
            // Pure OpenAI Dots Soft Tailless Assistant Bubble
            if (msg.status == "error") {
                Surface(color=DuetDanger.copy(alpha=.075f),shape=RoundedCornerShape(20.dp)) {
                    Column(Modifier.fillMaxWidth().padding(15.dp),verticalArrangement=Arrangement.spacedBy(7.dp)) {
                        val unavailable = msg.content.contains("model unavailable",true)
                        Text(if(unavailable) "This model is unavailable" else "Couldn’t finish this reply",
                            fontFamily=AnthropicSans,fontWeight=FontWeight.Bold,color=DuetInk,fontSize=15.sp)
                        val detail = ConversationText.masked(msg.content).removePrefix("Error:").trim()
                        Text(if(unavailable && msg.content.startsWith("Error:")) "Your message is here. Choose another model, then try again." else detail,
                            fontFamily=AnthropicSans,color=DuetInkSecondary,fontSize=14.sp,lineHeight=20.sp)
                        if(canRetry) Row(verticalAlignment=Alignment.CenterVertically) {
                            Button(onClick=onResendUser,colors=ButtonDefaults.buttonColors(containerColor=SkyBlue)) {
                                Text("Try again",color=Color.White,fontWeight=FontWeight.Bold)
                            }
                            TextButton(onClick=switchModel) { Text("Switch model",color=GlassAction,fontWeight=FontWeight.Bold) }
                        }
                    }
                }
            } else if (cleanContent.isNotBlank()) {
                val question = remember(cleanContent, onAnswer != null) {
                    if (onAnswer != null) lol.bestai.rjnish.data.parseQuestion(cleanContent) else null
                }
                val isSimpleCompact = question == null && mapLink == null && isCompactReply &&
                    !cleanContent.contains("**") && !cleanContent.contains("`") && !cleanContent.contains("[")
                Box(
                    modifier = Modifier.padding(top = if (!reaction.isNullOrBlank()) 8.dp else 0.dp)
                ) {
                    Surface(
                        color = Color.Transparent,
                        shape = androidx.compose.ui.graphics.RectangleShape,
                        modifier = if (isSimpleCompact) {
                            Modifier.widthIn(min = 56.dp).padding(end = if (!reaction.isNullOrBlank()) 28.dp else 0.dp)
                        } else {
                            Modifier.fillMaxWidth()
                        }
                    ) {
                        Column {
                            SelectionContainer {
                                if (isSimpleCompact) {
                                    Text(
                                        text = cleanContent,
                                        fontFamily = AnthropicSans,
                                        color = DuetInk,
                                        fontSize = 14.5.sp,
                                        lineHeight = 20.sp,
                                        modifier = Modifier.padding(horizontal = 3.dp, vertical = 6.dp)
                                    )
                                } else {
                                    MarkdownText(
                                        markdown = question?.prompt ?: cleanContent,
                                        textColor = DuetInk,
                                        client = client,
                                        cache = cache,
                                        baseUrl = baseUrl,
                                        authToken = authToken,
                                        onOpenMedia = onOpenMedia,
                                        modifier = Modifier.padding(horizontal = 3.dp, vertical = 6.dp)
                                    )
                                }
                            }
                            if (question != null && onAnswer != null) {
                                for (choice in question.options) {
                                    val shape = RoundedCornerShape(18.dp)
                                    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)
                                        .clip(shape).background(DuetCard)
                                        .border(0.8.dp, DuetBorder, shape)
                                        .clickable { onAnswer(choice) }
                                        .heightIn(min = 48.dp).padding(horizontal = 15.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically) {
                                        Text(choice,
                                            fontFamily = AnthropicSans, fontSize = 14.sp, lineHeight = 20.sp,
                                            color = if (choice.isEmpty()) GlassAction else DuetInk,
                                            modifier = Modifier.weight(1f))
                                    }
                                }
                            }
                            if (mapLink != null) {
                                HorizontalDivider(Modifier.padding(horizontal = 14.dp), color = DuetBorder)
                                Row(
                                    modifier = Modifier.fillMaxWidth().clickable {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        try {
                                            executePhoneAction(context, mapLink)
                                        } catch (e: Exception) {
                                            Toast.makeText(context, e.message ?: "Maps unavailable", Toast.LENGTH_SHORT).show()
                                        }
                                    }.padding(horizontal = 15.dp, vertical = 13.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(9.dp)
                                ) {
                                    Icon(Icons.Outlined.Map, mapLink.raw.optString("query"),
                                        tint = GlassAction, modifier = Modifier.size(19.dp))
                                    Text("Open in Maps", fontFamily = AnthropicSans, fontSize = 15.sp,
                                        fontWeight = FontWeight.SemiBold, color = GlassAction)
                                    Icon(Icons.AutoMirrored.Rounded.OpenInNew, null,
                                        tint = GlassAction, modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                    if (!reaction.isNullOrBlank()) {
                        IosTapbackBadge(
                            emoji = reaction,
                            isUserSide = false,
                            onClick = onOpenActionSheet,
                            modifier = Modifier.align(Alignment.TopEnd)
                        )
                    }
                }
            }
            if (mediaRefs.isNotEmpty()) {
                MessageAttachmentsRow(
                    refs = mediaRefs,
                    client = client,
                    cache = cache,
                    baseUrl = baseUrl,
                    token = authToken,
                    isUser = false,
                    onOpenRef = onOpenMedia
                )
            }
            if (phoneActions.isNotEmpty() && mapLink == null) {
                PhoneActionCardsColumn(
                    actions = phoneActions,
                    alreadyTriggeredIds = triggeredActionIds
                )
            }
            // Older responses reveal controls on tap and keep their long-press menu.
            if ((isLatestAssistant || revealActions || isSpeaking) && msg.status != "error") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    if(onAnswer != null) {
                        Row(Modifier.clip(CircleShape).background(GlassAction.copy(alpha=.11f))
                            .clickable { onAnswer("") }.padding(horizontal=13.dp,vertical=9.dp),
                            verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Outlined.ChatBubbleOutline,null,Modifier.size(16.dp),tint=GlassAction)
                            Text("Reply",fontFamily=AnthropicSans,fontSize=13.sp,color=GlassAction,fontWeight=FontWeight.Bold)
                        }
                        Spacer(Modifier.weight(1f))
                    }
                    EditorialActionIcon(
                        icon = if (copiedJustNow) Icons.Rounded.Check else Icons.Outlined.ContentCopy,
                        contentDescription = "Copy",
                        tint = if (copiedJustNow) DuetSage else actionInk,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("rjnish", rawContent.ifBlank { msg.content }))
                            copiedJustNow = true
                            Toast.makeText(context, "Copied", Toast.LENGTH_SHORT).show()
                        }
                    )

                    EditorialActionIcon(
                        icon = if (isSpeaking) Icons.Rounded.StopCircle else Icons.AutoMirrored.Outlined.VolumeUp,
                        contentDescription = if (isSpeaking) "Stop reading" else "Read aloud",
                        tint = if (isSpeaking) GlassAction else actionInk,
                        onClick = onToggleSpeak
                    )
                    EditorialActionIcon(Icons.Outlined.ThumbUp,"Helpful",if(reaction=="👍") GlassAction else actionInk,onHelpful)
                    Box {
                        EditorialActionIcon(
                            icon = Icons.Rounded.MoreHoriz,
                            contentDescription = "More actions",
                            tint = if (isRemembered) GlassAction else actionInk,
                            onClick = { showMoreMenu = true }
                        )
                        DropdownMenu(
                            expanded = showMoreMenu,
                            onDismissRequest = { showMoreMenu = false },
                            modifier = Modifier.background(DuetCard)
                        ) {
                            if(isLatestAssistant) DropdownMenuItem(
                                text={ Text("Regenerate",color=DuetInk) },
                                leadingIcon={ Icon(Icons.Rounded.Refresh,null,tint=DuetInkSecondary) },
                                onClick={ showMoreMenu=false; onRegenerate() })
                            DropdownMenuItem(
                                text = { Text("Reply", fontFamily = AnthropicSans, color = DuetInk) },
                                leadingIcon = { Icon(Icons.AutoMirrored.Rounded.Reply, null, tint = DuetInkSecondary) },
                                onClick = { showMoreMenu = false; onReply() }
                            )
                            DropdownMenuItem(
                                text = { Text("React", fontFamily = AnthropicSans, color = DuetInk) },
                                leadingIcon = { Icon(Icons.Rounded.AddReaction, null, tint = DuetInkSecondary) },
                                onClick = { showMoreMenu = false; onOpenActionSheet() }
                            )
                            DropdownMenuItem(
                                text = { Text("Select text", fontFamily = AnthropicSans, color = DuetInk, fontSize = 15.sp) },
                                leadingIcon = { Icon(Icons.Rounded.SelectAll, contentDescription = null, tint = DuetInkSecondary, modifier = Modifier.size(18.dp)) },
                                onClick = {
                                    showMoreMenu = false
                                    onSelectText(rawContent.ifBlank { msg.content })
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(if (isRemembered) "Saved to memory" else "Remember this", fontFamily = AnthropicSans, color = DuetInk, fontSize = 15.sp) },
                                leadingIcon = {
                                    Icon(
                                        if (isRemembered) Icons.Rounded.BookmarkAdded else Icons.Rounded.BookmarkAdd,
                                        contentDescription = null,
                                        tint = if (isRemembered) DuetSage else DuetInkSecondary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                },
                                onClick = {
                                    showMoreMenu = false
                                    onRemember()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Share text", fontFamily = AnthropicSans, color = DuetInk, fontSize = 15.sp) },
                                leadingIcon = { Icon(Icons.Rounded.Share, contentDescription = null, tint = DuetInkSecondary, modifier = Modifier.size(18.dp)) },
                                onClick = {
                                    showMoreMenu = false
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_TEXT, rawContent.ifBlank { msg.content })
                                    }
                                    context.startActivity(Intent.createChooser(sendIntent, "Share response"))
                                }
                            )
                        }
                    }
                }
            }
        }
    }
    }
}
@Composable
private fun EditorialActionIcon(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    tint: Color,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(36.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = contentDescription, tint = tint, modifier = Modifier.size(18.dp))
    }
}
@Composable
private fun AgentLiveStreamingSection(
    text: String,
    steps: List<String>,
    startedAtMs: Long,
    botAccent: Color,
    client: RjnishClient,
    cache: CacheStore,
    baseUrl: String,
    authToken: String,
    onOpenMedia: (MediaRef) -> Unit
) {
    var expanded by remember(startedAtMs) { mutableStateOf(false) }
    val snapshot = steps.toList()
    val visibleSteps = remember(snapshot) { ActivityTrace.rows(snapshot) }
    val seconds = activityElapsed(startedAtMs)
    val latestStep = remember(snapshot) { liveActivityLabel(ActivityTrace.current(snapshot)) }
    val displayStream = remember(text) {
        text.replace(Regex("""\[\[PHONE_ACTION:.*"""), "").trim()
    }
    val dotsPillShape = remember { RoundedCornerShape(21.dp) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                .clickable(enabled = visibleSteps.isNotEmpty()) { expanded = !expanded }
                .padding(horizontal = 5.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            ActivityPulse()
            Text(latestStep, fontFamily = AnthropicSans, fontSize = 13.sp, lineHeight = 18.sp,
                fontWeight = FontWeight.Medium, color = DuetInk, maxLines = 2,
                overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Text(seconds, fontFamily = AnthropicSans, color = DuetInkSecondary, fontSize = 12.sp)
            if (visibleSteps.isNotEmpty()) {
                Icon(
                    imageVector = if (expanded) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                    contentDescription = if (expanded) "Collapse steps" else "Expand steps",
                    tint = DuetInkSecondary,
                    modifier = Modifier.size(14.dp)
                )
            }
        }
        AnimatedVisibility(visible = expanded && visibleSteps.isNotEmpty()) {
            AgentStepTimelineCard(steps = visibleSteps, isRunning = true)
        }
        if (displayStream.isNotBlank()) {
            Surface(
                color = Color.Transparent,
                shape = androidx.compose.ui.graphics.RectangleShape,
                modifier = Modifier.fillMaxWidth()
            ) {
                MarkdownText(
                    markdown = remember(displayStream) { ConversationText.masked(displayStream) },
                    streaming = true,
                    textColor = DuetInk,
                    client = client,
                    cache = cache,
                    baseUrl = baseUrl,
                    authToken = authToken,
                    onOpenMedia = onOpenMedia,
                    modifier = Modifier.padding(horizontal = 3.dp, vertical = 6.dp)
                )
            }
        } else if (!expanded && visibleSteps.isEmpty()) {
            val dotAnim = rememberInfiniteTransition(label = "ios_typing_dots")
            val dot1 by dotAnim.animateFloat(
                initialValue = 0.28f,
                targetValue = 0.95f,
                animationSpec = infiniteRepeatable(tween(520, easing = FastOutSlowInEasing), RepeatMode.Reverse),
                label = "d1"
            )
            val dot2 by dotAnim.animateFloat(
                initialValue = 0.55f,
                targetValue = 0.28f,
                animationSpec = infiniteRepeatable(tween(520, delayMillis = 160, easing = FastOutSlowInEasing), RepeatMode.Reverse),
                label = "d2"
            )
            val dot3 by dotAnim.animateFloat(
                initialValue = 0.35f,
                targetValue = 1.0f,
                animationSpec = infiniteRepeatable(tween(520, delayMillis = 320, easing = FastOutSlowInEasing), RepeatMode.Reverse),
                label = "d3"
            )
            // Soft OpenAI Dots 3-dot breathing pill (3rd dot glows in active Dot accent!)
            Surface(
                color = DuetBubbleBot,
                shape = dotsPillShape,
                modifier = Modifier
                    .clip(dotsPillShape)
                    .clickable(enabled = visibleSteps.isNotEmpty()) { expanded = !expanded }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 13.dp),
                    horizontalArrangement = Arrangement.spacedBy(5.5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(DuetInkSecondary.copy(alpha = dot1)))
                    Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(DuetInkSecondary.copy(alpha = dot2)))
                    Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(botAccent.copy(alpha = dot3)))
                }
            }
        }
    }
}
internal val activityCoral get() = GlassAction
internal fun liveActivityLabel(raw: String): String = ConversationText.masked(
    if (raw.isBlank() || raw.trimStart().startsWith("✓")) "Preparing reply…"
    else ActivityTrace.live(humanizeStepLabel(raw))
)
@Composable
internal fun activityElapsed(start: Long): String {
    var now by remember(start) { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(start) {
        while (true) {
            delay(1000)
            now = System.currentTimeMillis()
        }
    }
    val seconds = ((now - start) / 1000).coerceAtLeast(0L)
    return if (seconds < 60) seconds.toString() + "s" else formatDurationLabel(seconds.toDouble())
}
@Composable
private fun ActivityPulse() {
    val animation = rememberInfiniteTransition(label = "activity")
    val intensity by animation.animateFloat(.25f, .95f,
        infiniteRepeatable(tween(850, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "glow")
    val coral = activityCoral
    Canvas(Modifier.size(12.dp)) {
        drawCircle(Brush.radialGradient(listOf(coral.copy(alpha = intensity),Color.Transparent)))
        drawCircle(coral, radius = 3.dp.toPx())
    }
}
@Composable
private fun AgentStepTimelineCard(steps: List<String>, isRunning: Boolean) {
    var all by remember { mutableStateOf(false) }
    val count = steps.count { !it.startsWith("Update: ") }
    val visible = if (all) steps else steps.takeLast(6)
    val line = DuetInk.copy(alpha = .16f)
    val active = if (isRunning) steps.indexOfLast { !it.startsWith("Update: ") && !it.startsWith("✓") }
        .takeIf { it >= 0 } else null
    val shape = RoundedCornerShape(20.dp)
    Column(Modifier.fillMaxWidth().clip(shape).background(DuetCard.copy(alpha = .90f))
        .border(.7.dp,DuetInk.copy(alpha = .08f),shape).padding(horizontal = 15.dp, vertical = 12.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("ACTIVITY", color = DuetInkSecondary, fontFamily = AnthropicSans, fontSize = 11.sp, letterSpacing = 1.4.sp)
            if (count > 0) Text(if (count == 1) "1 step" else "$count steps", color = DuetInkSecondary,
                fontSize = 11.sp, fontFamily = AnthropicSans)
        }
        if (steps.size > 6) {
            Text(if (all) "Show recent only" else "Show " + (steps.size - 6) + " earlier",
                Modifier.clickable { all = !all }.padding(vertical = 8.dp),color = GlassAction,
                fontFamily = AnthropicSans, fontSize = 12.sp)
        } else Spacer(Modifier.height(6.dp))
        visible.forEachIndexed { index, raw ->
            val current = index + steps.size - visible.size == active
            val label = when {
                raw.startsWith("Update: ") -> raw.removePrefix("Update: ")
                current -> liveActivityLabel(raw)
                else -> ActivityTrace.completed(humanizeStepLabel(raw))
            }
            Row(Modifier.fillMaxWidth().drawBehind {
                val x = 6.dp.toPx()
                val y = 15.dp.toPx()
                drawLine(line,Offset(x, if (index == 0) y else 0f),
                    Offset(x, if (index == visible.lastIndex) y else size.height),1.dp.toPx())
            }) {
                Box(Modifier.padding(top = 9.dp).size(12.dp),contentAlignment = Alignment.Center) {
                    if (current) ActivityPulse()
                    else Box(Modifier.size(5.dp).background(DuetInkSecondary, CircleShape))
                }
                Spacer(Modifier.width(10.dp))
                Text(ConversationText.masked(label), Modifier.weight(1f).padding(vertical = 6.dp),
                    fontFamily = AnthropicSans, fontSize = 13.sp, lineHeight = 18.sp,
                    color = if (current) activityCoral else DuetInkSecondary)
            }
        }
    }
}
