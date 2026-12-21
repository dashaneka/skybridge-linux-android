package lol.bestai.rjnish

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color as AndroidColor
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.OpenableColumns
import android.speech.RecognizerIntent
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import java.io.ByteArrayOutputStream
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import java.io.File
import java.io.FileOutputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import lol.bestai.rjnish.data.BotItem
import lol.bestai.rjnish.data.BriefItem
import lol.bestai.rjnish.data.CacheStore
import lol.bestai.rjnish.data.CachedAppState
import lol.bestai.rjnish.data.ChatItem
import lol.bestai.rjnish.data.ChatMessage
import lol.bestai.rjnish.data.DesktopThreadItem
import lol.bestai.rjnish.data.ActivityTrace
import lol.bestai.rjnish.data.EngineStatus
import lol.bestai.rjnish.widgets.publishDashboard
import lol.bestai.rjnish.widgets.clearReadings
import lol.bestai.rjnish.data.GlobalAppEvent
import lol.bestai.rjnish.data.MemoryItem
import lol.bestai.rjnish.data.ModelOption
import lol.bestai.rjnish.data.PrefsStore
import lol.bestai.rjnish.data.ProjectItem
import lol.bestai.rjnish.data.QueuedMessage
import lol.bestai.rjnish.data.CursorCapConfig
import lol.bestai.rjnish.data.QuotaItem
import lol.bestai.rjnish.data.RjnishClient
import lol.bestai.rjnish.data.RoutineItem
import lol.bestai.rjnish.data.SkillItem
import lol.bestai.rjnish.data.StreamEvent
import lol.bestai.rjnish.data.UploadedFile
import lol.bestai.rjnish.ui.AgyCloudScreen
import lol.bestai.rjnish.ui.AnthropicMono
import lol.bestai.rjnish.ui.AnthropicSans
import lol.bestai.rjnish.ui.AnthropicSerif
import lol.bestai.rjnish.ui.BotChatView
import lol.bestai.rjnish.ui.BotDetailsDialog
import lol.bestai.rjnish.ui.BotsRosterScreen
import lol.bestai.rjnish.ui.CreateBotDialog
import lol.bestai.rjnish.ui.ProjectWorktreeDialog
import lol.bestai.rjnish.ui.DesktopThreadScreen
import lol.bestai.rjnish.ui.DotCustomizerDialog
import lol.bestai.rjnish.ui.DotsHubScreen
import lol.bestai.rjnish.ui.DuetBorder
import lol.bestai.rjnish.ui.DuetCanvas
import lol.bestai.rjnish.ui.DuetInk
import lol.bestai.rjnish.ui.DuetIsDark
import lol.bestai.rjnish.ui.DuetTerracotta
import lol.bestai.rjnish.ui.ModelSwitcherDialog
import lol.bestai.rjnish.ui.ModelUsageSheet
import lol.bestai.rjnish.ui.NotificationHelper
import lol.bestai.rjnish.ui.ProfileUsageSheet
import lol.bestai.rjnish.ui.RjnishTheme
import lol.bestai.rjnish.ui.SettingsScreen
import lol.bestai.rjnish.ui.resolveBotDotAccent
import lol.bestai.rjnish.ui.setActiveDotAccent
import lol.bestai.rjnish.ui.shortModelLabel

class MainActivity : ComponentActivity() {
    companion object {
        const val ACTION_VOICE = "lol.bestai.rjnish.ACTION_VOICE"
        const val ACTION_NEW_CHAT = "lol.bestai.rjnish.ACTION_NEW_CHAT"
    }

    private val deepLinkChatId = mutableStateOf<String?>(null)
    private val sharedText = mutableStateOf<String?>(null)
    private val sharedStreamUris = mutableStateOf<List<Uri>>(emptyList())
    private val pendingShortcut = mutableStateOf<String?>(null)

    @Suppress("DEPRECATION")
    private fun consumeIntent(intent: Intent?) {
        if (intent == null) return
        val cid = intent.getStringExtra(NotificationHelper.EXTRA_CHAT_ID)
        if (!cid.isNullOrBlank()) {
            deepLinkChatId.value = cid
        }
        when (intent.action) {
            ACTION_VOICE, ACTION_NEW_CHAT -> pendingShortcut.value = intent.action
            Intent.ACTION_SEND -> {
                val txt = intent.getStringExtra(Intent.EXTRA_TEXT)
                if (!txt.isNullOrBlank()) sharedText.value = txt.trim()
                val streamUri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    intent.getParcelableExtra(Intent.EXTRA_STREAM)
                }
                if (streamUri != null) sharedStreamUris.value = listOf(streamUri)
            }
            Intent.ACTION_SEND_MULTIPLE -> {
                val txt = intent.getStringExtra(Intent.EXTRA_TEXT)
                if (!txt.isNullOrBlank()) sharedText.value = txt.trim()
                val uris = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM)
                }
                if (!uris.isNullOrEmpty()) sharedStreamUris.value = uris
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
        )
        // Prefer 120Hz display refresh rate on Android for silky scrolling & streaming
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            try {
                val curDisplay = display
                val currentMode = curDisplay?.mode
                val bestMode = curDisplay?.supportedModes
                    ?.filter { currentMode == null || (it.physicalWidth == currentMode.physicalWidth && it.physicalHeight == currentMode.physicalHeight) }
                    ?.maxByOrNull { it.refreshRate }
                if (bestMode != null && (currentMode == null || bestMode.refreshRate > currentMode.refreshRate)) {
                    window.attributes = window.attributes.apply {
                        preferredDisplayModeId = bestMode.modeId
                    }
                }
            } catch (_: Exception) {
            }
        }
        NotificationHelper.ensureChannel(this)
        consumeIntent(intent)
        val prefs = PrefsStore(this)
        val cache = CacheStore(this)
        setContent {
            var themeMode by remember { mutableStateOf(prefs.loadThemeMode()) }
            var fontPreset by remember { mutableStateOf(prefs.loadFontPreset()) }
            RjnishTheme(themeMode = themeMode, fontPreset = fontPreset) {
                val darkNow = DuetIsDark
                LaunchedEffect(darkNow) {
                    val barStyle = if (darkNow) {
                        SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                    }
                    enableEdgeToEdge(statusBarStyle = barStyle, navigationBarStyle = barStyle)
                }
                var linked by remember { mutableStateOf(lol.bestai.rjnish.data.BridgeLink.ready) }
                if (!linked) {
                    lol.bestai.rjnish.ui.PairScreen { linked = true }
                    return@RjnishTheme
                }
                val client = RjnishClient.shared
                RjnishAppRoot(
                    prefs = prefs,
                    cache = cache,
                    client = client,
                    themeMode = themeMode,
                    onSelectThemeMode = { next ->
                        themeMode = next
                        prefs.saveThemeMode(next)
                    },
                    fontPreset = fontPreset,
                    onSelectFontPreset = { next ->
                        fontPreset = next
                        prefs.saveFontPreset(next)
                    },
                    requestedChatId = deepLinkChatId.value,
                    onRequestedChatConsumed = { deepLinkChatId.value = null },
                    incomingSharedText = sharedText.value,
                    onIncomingSharedTextConsumed = { sharedText.value = null },
                    incomingSharedUris = sharedStreamUris.value,
                    onIncomingSharedUrisConsumed = { sharedStreamUris.value = emptyList() },
                    incomingShortcut = pendingShortcut.value,
                    onIncomingShortcutConsumed = { pendingShortcut.value = null }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        consumeIntent(intent)
    }
}

private enum class ActiveScreen { INBOX, CHAT, DESKTOP_THREAD, BOTS, CLOUD, SETTINGS }

@Composable
private fun RjnishAppRoot(
    prefs: PrefsStore,
    cache: CacheStore,
    client: RjnishClient,
    themeMode: String = "system",
    onSelectThemeMode: (String) -> Unit = {},
    fontPreset: String = "editorial",
    onSelectFontPreset: (String) -> Unit = {},
    requestedChatId: String? = null,
    onRequestedChatConsumed: () -> Unit = {},
    incomingSharedText: String? = null,
    onIncomingSharedTextConsumed: () -> Unit = {},
    incomingSharedUris: List<Uri> = emptyList(),
    onIncomingSharedUrisConsumed: () -> Unit = {},
    incomingShortcut: String? = null,
    onIncomingShortcutConsumed: () -> Unit = {}
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    var isAppForeground by remember { mutableStateOf(true) }
    var notifPrompted by remember { mutableStateOf(false) }
    var newlyCompletedMessageId by remember { mutableStateOf<String?>(null) }
    var restoredDraft by remember { mutableStateOf<String?>(null) }
    var noticeBanner by remember { mutableStateOf<String?>(null) }
    var lastSentAttachments by remember { mutableStateOf<List<UploadedFile>>(emptyList()) }

    LaunchedEffect(noticeBanner) {
        if (!noticeBanner.isNullOrBlank()) {
            delay(4200)
            noticeBanner = null
        }
    }

    val defaultMainBot = remember {
        BotItem(
            id = "main",
            name = "rjnish",
            role = "Antigravity Assistant",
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

    var loaded by remember { mutableStateOf<CachedAppState?>(null) }
    LaunchedEffect(cache) { loaded = withContext(Dispatchers.IO) { cache.load() } }
    val initialCache = loaded ?: return
    LaunchedEffect(isAppForeground) {
        if (isAppForeground) {
            try {
                lol.bestai.rjnish.ui.PhoneSaves.observe(context.applicationContext)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                noticeBanner = "Couldn’t refresh downloads"
            }
        }
    }

    var config by remember { mutableStateOf(prefs.load()) }
    var engine by remember { mutableStateOf(EngineStatus(checking = true)) }
    var screen by remember { mutableStateOf(ActiveScreen.INBOX) }
    var homeDraft by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
    var requestDownloads by remember { mutableStateOf("") }

    var bots by remember { mutableStateOf(initialCache.bots.ifEmpty { listOf(defaultMainBot) }) }
    var chats by remember { mutableStateOf(initialCache.chats) }
    var loadingOlder by remember { mutableStateOf(false) }
    var activeChatId by remember { mutableStateOf(initialCache.chats.firstOrNull()?.id ?: "") }
    var messagesByChat by remember { mutableStateOf(initialCache.messagesByChat) }
    var models by remember { mutableStateOf(initialCache.models) }
    var defaultModel by remember { mutableStateOf(initialCache.defaultModel) }
    var quotas by remember { mutableStateOf<List<QuotaItem>>(emptyList()) }
    var cursorCap by remember { mutableStateOf<CursorCapConfig?>(null) }
    var savingCursorCap by remember { mutableStateOf(false) }
    var localStatus by remember { mutableStateOf<lol.bestai.rjnish.data.LocalLlmStatus?>(null) }
    var busyLocal by remember { mutableStateOf(false) }
    // Share authenticated app results with the launcher even when background jobs are delayed.
    LaunchedEffect(engine) {
        if (engine.online && !engine.checking) runCatching { context.publishDashboard(engine = engine) }
    }
    suspend fun updateUsage(base: String, refresh: Boolean) {
        val connection = config
        val started = System.currentTimeMillis()
        val result = client.getUsageQuota(base, connection.authToken, refresh)
        val capResult = runCatching { client.getCursorCap(base, connection.authToken) }.getOrNull()
        val localResult = runCatching { client.getLocalStatus(base, connection.authToken) }.getOrNull()
        if (config != connection) return
        quotas = result
        if (capResult != null) cursorCap = capResult
        if (localResult != null) localStatus = localResult
        runCatching {
            context.publishDashboard(quotas = result, started = started,
                attempted = setOf("codex","gemini","cursor"), error = "Usage")
        }
    }
    var loadingQuota by remember { mutableStateOf(false) }
    var skills by remember { mutableStateOf(initialCache.skills) }
    var briefs by remember { mutableStateOf(initialCache.briefs) }

    // Antigravity Desktop App read-only threads state
    var desktopThreads by remember { mutableStateOf<List<DesktopThreadItem>>(emptyList()) }
    var activeDesktopThread by remember { mutableStateOf<DesktopThreadItem?>(null) }
    var desktopMessages by remember { mutableStateOf<List<ChatMessage>>(emptyList()) }
    var loadingDesktopThread by remember { mutableStateOf(false) }
    var continuingDesktopThread by remember { mutableStateOf(false) }

    var retryingChatId by remember { mutableStateOf<String?>(null) }
    var streamingChatId by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(streamingChatId) { if (retryingChatId != streamingChatId) retryingChatId = null }
    var streamingText by remember { mutableStateOf("") }
    val streamingSteps = remember { mutableStateListOf<String>() }
    var streamingStartedAtByChat by remember { mutableStateOf<Map<String, Long>>(emptyMap()) }
    var streamJob by remember { mutableStateOf<Job?>(null) }
    var queuedByChat by remember { mutableStateOf<Map<String, List<QueuedMessage>>>(emptyMap()) }
    var projects by remember { mutableStateOf<List<ProjectItem>>(emptyList()) }
    var loadingProjects by remember { mutableStateOf(false) }
    var creatingProjectChat by remember { mutableStateOf(false) }
    var showProjectPicker by remember { mutableStateOf(false) }

    var pendingAttachments by remember { mutableStateOf<List<UploadedFile>>(emptyList()) }
    var uploadingCount by remember { mutableStateOf(0) }

    val notifPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val activeCid = streamingChatId
        if (granted && activeCid != null && engine.online) {
            val title = chats.firstOrNull { it.id == activeCid }?.title ?: "rjnish"
            AgentMonitorService.watchChat(context, engine.activeBaseUrl, config.authToken, activeCid, title)
        }
    }

    LaunchedEffect(Unit) {
        if (!notifPrompted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !NotificationHelper.canPost(context)) {
            notifPrompted = true
            notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    var showHomePicker by remember { mutableStateOf(false) }
    var showMemory by remember { mutableStateOf(false) }
    var startingHome by remember { mutableStateOf(false) }
    val homePrefs = remember { context.getSharedPreferences("home-model", android.content.Context.MODE_PRIVATE) }
    var homeChoice by remember {
        mutableStateOf(ChatItem(id = "", botId = "main", title = "New Chat",
            model = homePrefs.getString("model", "").orEmpty(),
            effort = homePrefs.getString("effort", "").orEmpty(), fast = homePrefs.getBoolean("fast", false)))
    }
    var savedHomeChoice by remember { mutableStateOf(homeChoice) }
    fun chooseHome(model: String, effort: String, fast: Boolean, persist: Boolean = true) {
        homeChoice = homeChoice.copy(model = model, effort = effort, fast = fast)
        if (!persist) return
        savedHomeChoice = homeChoice
        homePrefs.edit().putString("model", model).putString("effort", effort).putBoolean("fast", fast).apply()
    }
    var showModelPicker by remember { mutableStateOf(false) }
    var showSwarmSheet by remember { mutableStateOf(false) }
    var savingSwarm by remember { mutableStateOf(false) }
    var showProfileSheet by remember { mutableStateOf(false) }
    var showUsageSheet by remember { mutableStateOf(false) }
    var showCreateBot by remember { mutableStateOf(false) }
    var detailsBot by remember { mutableStateOf<BotItem?>(null) }
    var detailsMemories by remember { mutableStateOf<List<MemoryItem>>(emptyList()) }
    var detailsRoutines by remember { mutableStateOf<List<RoutineItem>>(emptyList()) }

    var persistJob by remember { mutableStateOf<Job?>(null) }

    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) { cache.pruneMediaCache() }
    }

    fun persistCache(
        b: List<BotItem> = bots,
        c: List<ChatItem> = chats,
        m: Map<String, List<ChatMessage>> = messagesByChat,
        md: List<ModelOption> = models,
        dm: String = defaultModel,
        s: List<SkillItem> = skills,
        br: List<BriefItem> = briefs
    ) {
        persistJob?.cancel()
        persistJob = scope.launch(Dispatchers.IO) {
            delay(300)
            cache.save(CachedAppState(b, c, m, md, dm, s, br))
        }
    }

    var reviewSpeech by remember { mutableStateOf<String?>(null) }
    var voiceDraft by remember { mutableStateOf<Pair<Long, String>?>(null) }
    val voiceLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        if (res.resultCode == Activity.RESULT_OK) {
            val spoken = res.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
            if (!spoken.isNullOrBlank()) {
                if (screen == ActiveScreen.INBOX) reviewSpeech = spoken.trim()
                else voiceDraft = System.nanoTime() to spoken.trim()
            }
        }
    }

    val uploadSemaphore = remember { Semaphore(2) }

    // Keep Foreground Service alive while uploading so switching to Instagram / other apps
    // on Samsung One UI never freezes DNS or sockets mid-upload!
    LaunchedEffect(uploadingCount) {
        AgentMonitorService.setUploadingCount(context, uploadingCount)
    }

    fun uploadUrisToLinux(uris: List<Uri>, fastCompressImages: Boolean = false) {
        if (uris.isEmpty()) return
        // Clean up stale preview files older than 24h on background without blocking
        scope.launch(Dispatchers.IO) {
            try {
                val previewDir = File(context.cacheDir, "pending_previews")
                val cutoff = System.currentTimeMillis() - 24L * 60L * 60L * 1000L
                previewDir.listFiles()?.forEach { f ->
                    if (f.lastModified() < cutoff) f.delete()
                }
            } catch (_: Exception) {
            }
        }
        // Queue all selected files with bounded concurrency (2 at a time) + zero-RAM disk streaming
        // so 9+ videos & high-res photos NEVER OOM-crash the app!
        uris.forEachIndexed { idx, uri ->
            val localId = "up_${System.currentTimeMillis()}_${idx}_${(0..9999).random()}"
            uploadingCount += 1
            scope.launch {
                try {
                    uploadSemaphore.withPermit {
                        val prepared = withContext(Dispatchers.IO) {
                            var name = "attachment_${System.currentTimeMillis()}_$idx"
                            try {
                                context.contentResolver.query(uri, null, null, null, null)?.use { c ->
                                    val idxCol = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                                    if (idxCol >= 0 && c.moveToFirst()) {
                                        val fetched = c.getString(idxCol)
                                        if (!fetched.isNullOrBlank()) name = fetched
                                    }
                                }
                            } catch (_: Exception) {
                            }
                            var mime = context.contentResolver.getType(uri) ?: "application/octet-stream"
                            if (!name.contains(".")) {
                                val inferredExt = when {
                                    mime.contains("heic") -> "heic"
                                    mime.contains("heif") -> "heif"
                                    mime.contains("png") -> "png"
                                    mime.contains("webp") -> "webp"
                                    mime.contains("gif") -> "gif"
                                    mime.contains("jpeg") || mime.contains("jpg") -> "jpg"
                                    mime.contains("pdf") -> "pdf"
                                    mime.contains("mp4") -> "mp4"
                                    mime.contains("mov") -> "mov"
                                    mime.contains("webm") -> "webm"
                                    mime.contains("mkv") -> "mkv"
                                    else -> "bin"
                                }
                                name = "$name.$inferredExt"
                            }
                            val extLow = name.substringAfterLast('.', "").lowercase()
                            if (mime == "application/octet-stream") {
                                mime = when (extLow) {
                                    "jpg", "jpeg" -> "image/jpeg"
                                    "png" -> "image/png"
                                    "webp" -> "image/webp"
                                    "heic" -> "image/heic"
                                    "gif" -> "image/gif"
                                    "mp4" -> "video/mp4"
                                    "mov" -> "video/quicktime"
                                    "webm" -> "video/webm"
                                    "pdf" -> "application/pdf"
                                    else -> mime
                                }
                            }

                            val previewDir = File(context.cacheDir, "pending_previews").apply { mkdirs() }
                            val rawExt = name.substringAfterLast('.', "bin").lowercase()
                                .replace(Regex("[^a-z0-9]"), "")
                                .take(12)
                                .ifBlank { "bin" }
                            var stagedFile = File(previewDir, "${localId}.$rawExt")

                            // Stream directly from ContentResolver to disk in 64KB chunks (ZERO heap bloat!)
                            val inputStream = context.contentResolver.openInputStream(uri)
                                ?: throw IllegalStateException("Cannot read selected file")
                            inputStream.use { input ->
                                FileOutputStream(stagedFile).use { output ->
                                    input.copyTo(output, bufferSize = 64 * 1024)
                                }
                            }
                            val rawSize = stagedFile.length()

                            // Fast smart-resize for huge camera snaps / >1.2MB raster images -> ~300KB JPEG (~0.5s upload!)
                            val isStaticRasterImage = extLow in setOf("jpg", "jpeg", "png", "webp", "heic", "heif")
                            if (isStaticRasterImage && (fastCompressImages || rawSize > 1_200_000L)) {
                                try {
                                    val decodedBmp: Bitmap? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                                        val src = ImageDecoder.createSource(stagedFile)
                                        ImageDecoder.decodeBitmap(src) { decoder, info, _ ->
                                            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                                            val maxDim = maxOf(info.size.width, info.size.height)
                                            if (maxDim > 2048) {
                                                val scale = 2048f / maxDim.toFloat()
                                                decoder.setTargetSize(
                                                    (info.size.width * scale).toInt().coerceAtLeast(1),
                                                    (info.size.height * scale).toInt().coerceAtLeast(1)
                                                )
                                            }
                                        }
                                    } else {
                                        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                                        BitmapFactory.decodeFile(stagedFile.absolutePath, bounds)
                                        val maxRaw = maxOf(bounds.outWidth, bounds.outHeight)
                                        var sample = 1
                                        while (maxRaw / sample > 2048) sample *= 2
                                        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
                                        BitmapFactory.decodeFile(stagedFile.absolutePath, opts)
                                    }
                                    if (decodedBmp != null) {
                                        val compressedFile = File(previewDir, "${localId}_c.jpg")
                                        FileOutputStream(compressedFile).use { out ->
                                            decodedBmp.compress(Bitmap.CompressFormat.JPEG, 88, out)
                                        }
                                        decodedBmp.recycle()
                                        if (compressedFile.length() in 1 until rawSize) {
                                            stagedFile.delete()
                                            stagedFile = compressedFile
                                            mime = "image/jpeg"
                                            val stem = name.substringBeforeLast('.')
                                            name = "$stem.jpg"
                                        } else {
                                            compressedFile.delete()
                                        }
                                    }
                                } catch (_: Throwable) {
                                }
                            }
                            Triple(name, mime, stagedFile)
                        }

                        val (fileName, mimeType, stagedFile) = prepared
                        val localPreviewPath = stagedFile.absolutePath

                        // Show instant optimistic card in composer strip BEFORE network upload starts!
                        val optimisticItem = UploadedFile(
                            name = fileName,
                            path = localPreviewPath,
                            size = stagedFile.length(),
                            mime = mimeType,
                            localId = localId,
                            isUploading = true,
                            localPreviewPath = localPreviewPath
                        )
                        pendingAttachments = pendingAttachments + optimisticItem

                        // Prefer direct LAN -> Tailscale -> Cloudflare for uploads (avoids Cloudflare DNS drops & 100MB cap!)
                        var base = engine.activeBaseUrl
                        val usingCloudflare = engine.routeLabel.equals("Cloudflare", ignoreCase = true) ||
                            (config.cloudflareUrl.isNotBlank() && base.startsWith(config.cloudflareUrl.trim().trimEnd('/')))
                        if (base.isBlank() || !engine.online || usingCloudflare) {
                            val detected = client.detectUploadEngine(config)
                            if (detected.online) {
                                engine = detected
                                base = detected.activeBaseUrl
                            }
                        }
                        if (base.isBlank()) {
                            throw IllegalStateException("Linux is offline")
                        }

                        // Auto-retry up to 3 times with route re-probe if Wi-Fi/5G/DNS blips mid-upload!
                        val transferId = java.util.UUID.randomUUID().toString().replace("-", "")
                        var uploaded: UploadedFile? = null
                        var lastErr: Throwable? = null
                        for (attempt in 1..3) {
                            try {
                                uploaded = client.uploadFile(base, config.authToken, fileName, mimeType, stagedFile, transferId)
                                lastErr = null
                                break
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Throwable) {
                                lastErr = e
                                if (attempt < 3) {
                                    delay(1200L * attempt)
                                    val redetected = client.detectUploadEngine(config)
                                    if (redetected.online) {
                                        engine = redetected
                                        base = redetected.activeBaseUrl
                                    }
                                }
                            }
                        }
                        val finalUploaded = uploaded ?: throw (lastErr ?: IllegalStateException("Upload failed"))
                        withContext(Dispatchers.IO) {
                            try {
                                // Stream-copy into media cache for instant replay (skip duplicating >80MB videos)
                                if (stagedFile.length() <= 80L * 1024L * 1024L) {
                                    val ext = finalUploaded.path.substringAfterLast('.', "bin").lowercase()
                                    val localCacheFile = cache.mediaCacheFile(finalUploaded.path, ext)
                                    stagedFile.inputStream().use { inp ->
                                        FileOutputStream(localCacheFile).use { out ->
                                            inp.copyTo(out, bufferSize = 64 * 1024)
                                        }
                                    }
                                }
                            } catch (_: Exception) {
                            }
                        }

                        // Swap optimistic card seamlessly in-place with finalized server attachment!
                        val readyItem = finalUploaded.copy(
                            localId = localId,
                            isUploading = false,
                            localPreviewPath = localPreviewPath
                        )
                        val stillPresent = pendingAttachments.any { it.localId == localId }
                        if (stillPresent) {
                            pendingAttachments = pendingAttachments.map {
                                if (it.localId == localId) readyItem else it
                            }
                        }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Throwable) {
                    pendingAttachments = pendingAttachments.filterNot { it.localId == localId }
                    val msg = e.message?.takeIf { it.isNotBlank() } ?: e.javaClass.simpleName
                    Toast.makeText(context, "Upload failed: $msg", Toast.LENGTH_LONG).show()
                } finally {
                    uploadingCount = (uploadingCount - 1).coerceAtLeast(0)
                }
            }
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(10)
    ) { uris: List<Uri> ->
        if (uris.isNotEmpty()) uploadUrisToLinux(uris, fastCompressImages = true)
    }

    val filePickerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris: List<Uri> ->
        if (uris.isNotEmpty()) uploadUrisToLinux(uris, fastCompressImages = false)
    }

    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }
    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val uri = pendingCameraUri
        pendingCameraUri = null
        if (ok && uri != null) {
            uploadUrisToLinux(listOf(uri), fastCompressImages = true)
        }
    }

    fun launchCameraSnap() {
        try {
            val snapsDir = File(context.cacheDir, "camera_snaps").apply { mkdirs() }
            val photoFile = File(snapsDir, "snap_${System.currentTimeMillis()}.jpg")
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", photoFile)
            pendingCameraUri = uri
            cameraLauncher.launch(uri)
        } catch (e: Exception) {
            Toast.makeText(context, "Camera unavailable: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    fun launchVoice() {
        try {
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak to rjnish")
            }
            voiceLauncher.launch(intent)
        } catch (_: Exception) {
            Toast.makeText(context, "Voice input unavailable", Toast.LENGTH_SHORT).show()
        }
    }

    suspend fun loadChatMessages(chatId: String, baseUrl: String) {
        if (chatId.isBlank()) return
        try {
            val serverMsgs = client.listChatMessages(baseUrl, config.authToken, chatId)
            // Smart-merge: never erase an in-flight optimistic local_ user prompt if the server
            // response doesn't yet contain it (e.g. when returning from another app mid-flight!)
            val existingLocal = (messagesByChat[chatId] ?: emptyList()).filter { m ->
                m.id.startsWith("local_") && m.role == "user"
            }
            val nowMs = System.currentTimeMillis()
            val pendingOptimistic = existingLocal.filter { opt ->
                val ts = opt.id.substringAfterLast('_').toLongOrNull() ?: 0L
                val isRecent = (nowMs - ts) < 60_000L || streamingChatId == chatId
                val alreadyOnServer = serverMsgs.takeLast(6).any { sm ->
                    sm.role == "user" && sm.content.trim() == opt.content.trim()
                }
                isRecent && !alreadyOnServer
            }
            val merged = if (pendingOptimistic.isEmpty()) serverMsgs else serverMsgs + pendingOptimistic
            val updated = messagesByChat + (chatId to merged)
            messagesByChat = updated
            persistCache(m = updated)
        } catch (_: Exception) {
        }
    }

    fun attachToRunningJob(
        chatId: String,
        baseUrl: String,
        serverStartedAtMs: Long = 0L,
        forceReattach: Boolean = false,
        snapshotText: String = "",
        snapshotSteps: List<String> = emptyList()
    ) {
        if (serverStartedAtMs > 0L) {
            streamingStartedAtByChat = streamingStartedAtByChat + (chatId to serverStartedAtMs)
        } else if (streamingStartedAtByChat[chatId] == null) {
            streamingStartedAtByChat = streamingStartedAtByChat + (chatId to System.currentTimeMillis())
        }
        // Immediately hydrate live text & steps from snapshot on Frame 1 before SSE even connects!
        if (streamingChatId == chatId) {
            if (snapshotText.length > streamingText.length) {
                streamingText = snapshotText
            }
            if (snapshotSteps.isNotEmpty() && snapshotSteps.size > streamingSteps.size) {
                streamingSteps.clear()
                streamingSteps.addAll(snapshotSteps)
            }
        }
        if (!forceReattach && streamingChatId == chatId && streamJob?.isActive == true) return
        streamJob?.cancel()
        streamingChatId = chatId
        streamingText = snapshotText
        streamingSteps.clear()
        if (snapshotSteps.isNotEmpty()) streamingSteps.addAll(snapshotSteps)
        val runningTitle = chats.firstOrNull { it.id == chatId }?.title ?: "rjnish"
        AgentMonitorService.watchChat(context, baseUrl, config.authToken, chatId, runningTitle, startedAt = serverStartedAtMs)

        streamJob = scope.launch {
            val deltaBuf = StringBuilder()
            var lastFlushAt = 0L
            fun flushDelta(force: Boolean = false) {
                if (deltaBuf.isEmpty()) return
                val now = System.currentTimeMillis()
                if (force || now - lastFlushAt >= 70L) {
                    streamingText += deltaBuf.toString()
                    deltaBuf.setLength(0)
                    lastFlushAt = now
                }
            }
            val replay = ActivityTrace.Replay(snapshotSteps)
            var receivedFirstDelta = false
            var finishedNormally = false
            var handledDisconnect = false
            try {
                client.attachChatStream(baseUrl, config.authToken, chatId).collect { evt ->
                    when (evt) {
                        is StreamEvent.Status -> {
                            if (evt.startedAtMs > 0L) {
                                streamingStartedAtByChat = streamingStartedAtByChat + (chatId to evt.startedAtMs)
                            }
                        }
                        is StreamEvent.Step -> {
                            flushDelta(force = true)
                            if (replay.accept(evt.label)) {
                                streamingSteps.add(evt.label)
                            }
                        }
                        is StreamEvent.Delta -> {
                            // First replay delta on attach contains full accumulated text; avoid duplicating snapshotText!
                            if (!receivedFirstDelta && snapshotText.isNotEmpty() && evt.text.startsWith(snapshotText)) {
                                receivedFirstDelta = true
                                val extra = evt.text.removePrefix(snapshotText)
                                if (extra.isNotEmpty()) {
                                    deltaBuf.append(extra)
                                    flushDelta(force = true)
                                }
                            } else {
                                receivedFirstDelta = true
                                deltaBuf.append(evt.text)
                                flushDelta(force = false)
                            }
                        }
                        is StreamEvent.Idle, is StreamEvent.Done -> {
                            finishedNormally = true
                            flushDelta(force = true)
                            val finalPreview = streamingText
                            loadChatMessages(chatId, baseUrl)
                            val latestDoneId = (evt as? StreamEvent.Done)?.message?.id
                                ?: messagesByChat[chatId]?.lastOrNull { it.role != "user" }?.id
                            if (!latestDoneId.isNullOrBlank()) {
                                newlyCompletedMessageId = latestDoneId
                            }
                            if (streamingChatId == chatId) {
                                streamingChatId = null
                                streamingText = ""
                                streamingSteps.clear()
                            }
                            streamingStartedAtByChat = streamingStartedAtByChat - chatId
                            chats = try { client.listChats(baseUrl, config.authToken) } catch (_: Exception) { chats }
                            persistCache(c = chats)
                            if (isAppForeground) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            } else {
                                val title = chats.firstOrNull { it.id == chatId }?.title ?: "rjnish"
                                val lastReply = messagesByChat[chatId]?.lastOrNull { it.role != "user" }
                                if (lastReply != null) NotificationHelper.notifyResult(context, chatId, title, lastReply)
                                else NotificationHelper.notifyAgentDone(context, chatId, title, finalPreview)
                            }
                            // If Linux auto-started a queued follow-up, smoothly re-attach (only if still viewing this chat)!
                            delay(280)
                            val nextSnap = try { client.getActiveChatJob(baseUrl, config.authToken, chatId) } catch (_: Exception) { null }
                            if (nextSnap != null) {
                                queuedByChat = queuedByChat + (chatId to nextSnap.queued)
                                if (nextSnap.running) {
                                    loadChatMessages(chatId, baseUrl)
                                    if (chatId == activeChatId) {
                                        attachToRunningJob(chatId, baseUrl, nextSnap.startedAtMs, forceReattach = true, snapshotText = nextSnap.text, snapshotSteps = nextSnap.steps)
                                    }
                                }
                            }
                        }
                        is StreamEvent.Error -> {
                            handledDisconnect = true
                            // Never drop the live thinking bar blindly on a socket blip — verify with Linux!
                            scope.launch {
                                delay(450)
                                val snap = try {
                                    client.getActiveChatJob(baseUrl, config.authToken, chatId)
                                } catch (_: Exception) {
                                    delay(450)
                                    try { client.getActiveChatJob(baseUrl, config.authToken, chatId) } catch (_: Exception) { null }
                                }
                                if (snap != null) {
                                    queuedByChat = queuedByChat + (chatId to snap.queued)
                                    if (snap.running) {
                                        if (chatId == activeChatId) {
                                            attachToRunningJob(chatId, baseUrl, snap.startedAtMs, forceReattach = true, snapshotText = snap.text, snapshotSteps = snap.steps)
                                        }
                                    } else {
                                        streamingStartedAtByChat = streamingStartedAtByChat - chatId
                                        chats = chats.map { if (it.id == chatId && it.isRunning) it.copy(isRunning = false) else it }
                                        if (streamingChatId == chatId) {
                                            streamingChatId = null
                                            streamingText = ""
                                            streamingSteps.clear()
                                        }
                                        loadChatMessages(chatId, baseUrl)
                                    }
                                }
                            }
                        }
                    }
                }
                if (!finishedNormally && !handledDisconnect) {
                    handledDisconnect = true
                    // Stream hit EOF (e.g. background sleep or proxy cycle) — reconcile with Linux without clearing UI!
                    scope.launch {
                        delay(450)
                        val snap = try {
                            client.getActiveChatJob(baseUrl, config.authToken, chatId)
                        } catch (_: Exception) {
                            delay(450)
                            try { client.getActiveChatJob(baseUrl, config.authToken, chatId) } catch (_: Exception) { null }
                        }
                        if (snap != null) {
                            queuedByChat = queuedByChat + (chatId to snap.queued)
                            if (snap.running) {
                                if (chatId == activeChatId) {
                                    attachToRunningJob(chatId, baseUrl, snap.startedAtMs, forceReattach = true, snapshotText = snap.text, snapshotSteps = snap.steps)
                                }
                            } else {
                                streamingStartedAtByChat = streamingStartedAtByChat - chatId
                                chats = chats.map { if (it.id == chatId && it.isRunning) it.copy(isRunning = false) else it }
                                if (streamingChatId == chatId) {
                                    streamingChatId = null
                                    streamingText = ""
                                    streamingSteps.clear()
                                }
                                loadChatMessages(chatId, baseUrl)
                            }
                        }
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Exception) {
                if (!handledDisconnect) {
                    handledDisconnect = true
                    scope.launch {
                        delay(450)
                        val snap = try {
                            client.getActiveChatJob(baseUrl, config.authToken, chatId)
                        } catch (_: Exception) {
                            delay(450)
                            try { client.getActiveChatJob(baseUrl, config.authToken, chatId) } catch (_: Exception) { null }
                        }
                        if (snap != null) {
                            queuedByChat = queuedByChat + (chatId to snap.queued)
                            if (snap.running) {
                                if (chatId == activeChatId) {
                                    attachToRunningJob(chatId, baseUrl, snap.startedAtMs, forceReattach = true, snapshotText = snap.text, snapshotSteps = snap.steps)
                                }
                            } else {
                                streamingStartedAtByChat = streamingStartedAtByChat - chatId
                                chats = chats.map { if (it.id == chatId && it.isRunning) it.copy(isRunning = false) else it }
                                if (streamingChatId == chatId) {
                                    streamingChatId = null
                                    streamingText = ""
                                    streamingSteps.clear()
                                }
                                loadChatMessages(chatId, baseUrl)
                            }
                        }
                    }
                }
            }
        }
    }

    suspend fun checkAndReattach(chatId: String, baseUrl: String, forceReattach: Boolean = false) {
        if (chatId.isBlank()) return
        try {
            val active = client.getActiveChatJob(baseUrl, config.authToken, chatId)
            queuedByChat = queuedByChat + (chatId to active.queued)
            if (active.running) {
                attachToRunningJob(
                    chatId = chatId,
                    baseUrl = baseUrl,
                    serverStartedAtMs = active.startedAtMs,
                    forceReattach = forceReattach,
                    snapshotText = active.text,
                    snapshotSteps = active.steps
                )
            } else {
                streamingStartedAtByChat = streamingStartedAtByChat - chatId
                if (streamingChatId == chatId) {
                    // Job already finished while we were in another app — kill stale zombie socket & show reply now!
                    streamJob?.cancel()
                    streamingChatId = null
                    streamingText = ""
                    streamingSteps.clear()
                    loadChatMessages(chatId, baseUrl)
                }
            }
        } catch (_: Exception) {
        }
    }

    suspend fun syncChatFast(chatId: String, baseUrl: String, forceReattach: Boolean = false) {
        if (chatId.isBlank() || baseUrl.isBlank()) return
        try {
            val currentList = messagesByChat[chatId] ?: emptyList()
            val lastServerId = currentList.lastOrNull { !it.id.startsWith("local_") }?.id.orEmpty()
            // Retry once after 350ms if Android Doze half-closed the pooled HTTP/2 socket!
            val res = try {
                client.syncChat(baseUrl, config.authToken, chatId, afterId = lastServerId)
            } catch (_: Exception) {
                delay(350)
                client.syncChat(baseUrl, config.authToken, chatId, afterId = lastServerId)
            }

            val serverList = if (res.incremental) {
                val existingReal = currentList.filterNot { it.id.startsWith("local_") }
                val existingIds = existingReal.map { it.id }.toHashSet()
                val fresh = res.messages.filter { it.id !in existingIds }
                val combined = existingReal + fresh
                if (res.totalCount < existingReal.size) {
                    // Messages were deleted/cleared on server -> do a clean full fetch
                    client.listChatMessages(baseUrl, config.authToken, chatId)
                } else {
                    combined
                }
            } else {
                res.messages
            }

            // Preserve any recent in-flight optimistic local_ user message not yet mirrored in serverList
            val nowMs = System.currentTimeMillis()
            val pendingOptimistic = currentList.filter { m ->
                if (!m.id.startsWith("local_") || m.role != "user") return@filter false
                val ts = m.id.substringAfterLast('_').toLongOrNull() ?: 0L
                val isRecent = (nowMs - ts) < 60_000L || streamingChatId == chatId
                val alreadyOnServer = serverList.takeLast(6).any { sm ->
                    sm.role == "user" && sm.content.trim() == m.content.trim()
                }
                isRecent && !alreadyOnServer
            }
            val merged = if (pendingOptimistic.isEmpty()) serverList else serverList + pendingOptimistic
            if (merged != currentList) {
                val updated = messagesByChat + (chatId to merged)
                messagesByChat = updated
                persistCache(m = updated)
            }

            // Apply live active-job snapshot from the SAME single round-trip!
            val active = res.active
            queuedByChat = queuedByChat + (chatId to active.queued)
            if (active.running) {
                if (active.startedAtMs > 0L) {
                    streamingStartedAtByChat = streamingStartedAtByChat + (chatId to active.startedAtMs)
                }
                chats = chats.map { if (it.id == chatId && !it.isRunning) it.copy(isRunning = true) else it }
                if (chatId == activeChatId) {
                    attachToRunningJob(
                        chatId = chatId,
                        baseUrl = baseUrl,
                        serverStartedAtMs = active.startedAtMs,
                        forceReattach = forceReattach,
                        snapshotText = active.text,
                        snapshotSteps = active.steps
                    )
                }
            } else {
                streamingStartedAtByChat = streamingStartedAtByChat - chatId
                chats = chats.map { if (it.id == chatId && it.isRunning) it.copy(isRunning = false) else it }
                if (streamingChatId == chatId) {
                    streamJob?.cancel()
                    streamingChatId = null
                    streamingText = ""
                    streamingSteps.clear()
                }
            }
        } catch (_: Exception) {
            // Fallback gracefully for older server versions without /sync
            loadChatMessages(chatId, baseUrl)
            checkAndReattach(chatId, baseUrl, forceReattach = forceReattach)
        }
    }

    fun openProjectPicker() {
        if (!engine.online) return
        showProjectPicker = true
        if (!loadingProjects) {
            loadingProjects = true
            scope.launch {
                try {
                    projects = client.listProjects(engine.activeBaseUrl, config.authToken)
                } catch (_: Exception) {
                } finally {
                    loadingProjects = false
                }
            }
        }
    }

    fun startProjectChat(project: ProjectItem, useWorktree: Boolean) {
        if (!engine.online || creatingProjectChat) return
        creatingProjectChat = true
        scope.launch {
            try {
                val created = client.createChat(
                    baseUrl = engine.activeBaseUrl,
                    token = config.authToken,
                    botId = "main",
                    title = project.name,
                    workspace = project.path,
                    useWorktree = useWorktree
                )
                chats = listOf(created) + chats.filter { it.id != created.id }
                activeChatId = created.id
                messagesByChat = messagesByChat + (created.id to emptyList())
                screen = ActiveScreen.CHAT
                persistCache(c = chats, m = messagesByChat)
                showProjectPicker = false
                noticeBanner = if (created.worktreePath.isNotBlank()) {
                    "Isolated worktree ready: ${created.gitBranch}"
                } else {
                    "Workspace: ${project.name}"
                }
            } catch (e: Exception) {
                noticeBanner = e.message ?: "Could not open project"
            } finally {
                creatingProjectChat = false
            }
        }
    }

    suspend fun refreshAll(status: EngineStatus) {
        if (!status.online) return
        val base = status.activeBaseUrl
        try {
            // Fire critical & secondary API calls in parallel (eliminates 8-step serial waterfall!)
            coroutineScope {
                val chatsDeferred = async { try { client.listChats(base, config.authToken) } catch (_: Exception) { null } }
                val activeIdNow = activeChatId
                val msgsDeferred = if (activeIdNow.isNotBlank()) {
                    async { try { client.listChatMessages(base, config.authToken, activeIdNow) } catch (_: Exception) { null } }
                } else null
                val botsDeferred = async { try { client.listBots(base, config.authToken) } catch (_: Exception) { null } }
                val modelsDeferred = async { try { client.listModels(base, config.authToken) } catch (_: Exception) { null } }
                val skillsDeferred = async { try { client.listSkills(base, config.authToken) } catch (_: Exception) { null } }
                val briefsDeferred = async { try { client.listBriefs(base, config.authToken) } catch (_: Exception) { null } }

                // Apply critical chats + active chat messages FIRST as soon as they land
                val fetchedChats = chatsDeferred.await()
                if (fetchedChats != null) {
                    chats = fetchedChats
                    if (activeChatId.isBlank() || fetchedChats.none { it.id == activeChatId }) {
                        activeChatId = fetchedChats.firstOrNull()?.id ?: ""
                    }
                    fetchedChats.filter { it.isRunning }.forEach { runningChat ->
                        AgentMonitorService.watchChat(context, base, config.authToken, runningChat.id, runningChat.title, startedAt = runningChat.liveStartedAtMs)
                    }
                }

                val preloadedMsgs = msgsDeferred?.await()
                if (activeChatId.isNotBlank()) {
                    if (preloadedMsgs != null && activeChatId == activeIdNow) {
                        messagesByChat = messagesByChat + (activeChatId to preloadedMsgs)
                    } else {
                        launch { loadChatMessages(activeChatId, base) }
                    }
                    launch { checkAndReattach(activeChatId, base) }
                }

                // Collect parallel metadata without blocking message render
                botsDeferred.await()?.takeIf { it.isNotEmpty() }?.let { bots = it }
                modelsDeferred.await()?.let { (fetchedModels, defModel) ->
                    if (fetchedModels.isNotEmpty()) models = fetchedModels
                    defaultModel = defModel
                }
                skillsDeferred.await()?.let { skills = it }
                briefsDeferred.await()?.let { briefs = it }
            }

            // Defer non-critical desktop threads, quota fetch & top-3 chat prefetch to background (0ms chat switches!)
            scope.launch {
                try { desktopThreads = client.listDesktopThreads(base, config.authToken) } catch (_: Exception) {}
            }
            scope.launch {
                try { updateUsage(base, refresh = false) } catch (_: Exception) {}
            }
            scope.launch {
                val topOthers = chats.filter { it.id != activeChatId && it.messageCount > 0 }.take(3)
                topOthers.forEach { c ->
                    if (messagesByChat[c.id].isNullOrEmpty()) {
                        try { loadChatMessages(c.id, base) } catch (_: Exception) {}
                    }
                }
            }
            persistCache(b = bots, c = chats, m = messagesByChat, md = models, dm = defaultModel, s = skills, br = briefs)
        } catch (_: Exception) {
        }
    }

    suspend fun probeAndSync() {
        engine = engine.copy(checking = true)
        val detected = client.detectEngine(config)
        engine = detected
        if (detected.online) {
            refreshAll(detected)
        }
    }

    LaunchedEffect(requestedChatId) {
        if (requestedChatId == "__usage__") {
            showUsageSheet = true
            onRequestedChatConsumed()
        } else if (!requestedChatId.isNullOrBlank()) {
            activeChatId = requestedChatId
            screen = ActiveScreen.CHAT
            onRequestedChatConsumed()
            if (engine.online) {
                syncChatFast(requestedChatId, engine.activeBaseUrl, forceReattach = true)
            }
        }
    }

    // Real-time global push stream: background chats land in RAM the instant Linux finishes them (0ms chat switches!)
    LaunchedEffect(engine.online, engine.activeBaseUrl, config.authToken) {
        if (!engine.online || engine.activeBaseUrl.isBlank()) return@LaunchedEffect
        val base = engine.activeBaseUrl
        while (true) {
            try {
                client.streamGlobalEvents(base, config.authToken).collect { evt ->
                    when (evt) {
                        is GlobalAppEvent.JobStarted -> {
                            val cid = evt.chatId
                            if (evt.startedAtMs > 0L) {
                                streamingStartedAtByChat = streamingStartedAtByChat + (cid to evt.startedAtMs)
                            }
                            chats = chats.map { if (it.id == cid) it.copy(isRunning = true) else it }
                            val uMsg = evt.userMessage
                            if (uMsg != null) {
                                val cur = messagesByChat[cid] ?: emptyList()
                                if (cur.none { it.id == uMsg.id }) {
                                    // Replace matching optimistic local_ message or append cleanly
                                    val cleaned = cur.filterNot {
                                        it.id.startsWith("local_") && it.role == "user" && it.content.trim() == uMsg.content.trim()
                                    }
                                    val updated = messagesByChat + (cid to (cleaned + uMsg))
                                    messagesByChat = updated
                                    persistCache(m = updated)
                                }
                            }
                        }
                        is GlobalAppEvent.MessageDone -> {
                            val cid = evt.chatId
                            val msg = evt.message
                            // Intermediate Swarm agent messages arrive with isRunning=true -> append live in-place!
                            if (evt.isRunning) {
                                val cur = messagesByChat[cid] ?: emptyList()
                                if (cur.none { it.id == msg.id }) {
                                    val updated = messagesByChat + (cid to (cur + msg))
                                    messagesByChat = updated
                                    persistCache(m = updated)
                                }
                            } else if (streamingChatId != cid || streamJob?.isActive != true) {
                                val cur = messagesByChat[cid] ?: emptyList()
                                if (cur.none { it.id == msg.id }) {
                                    val updated = messagesByChat + (cid to (cur + msg))
                                    messagesByChat = updated
                                    persistCache(m = updated)
                                }
                                streamingStartedAtByChat = streamingStartedAtByChat - cid
                                chats = chats.map {
                                    if (it.id == cid) it.copy(isRunning = false, lastMessage = msg.content, messageCount = maxOf(it.messageCount + 1, (messagesByChat[cid]?.size ?: 0)))
                                    else it
                                }
                                if (streamingChatId == cid) {
                                    streamingChatId = null
                                    streamingText = ""
                                    streamingSteps.clear()
                                    newlyCompletedMessageId = msg.id
                                }
                            }
                        }
                        is GlobalAppEvent.JobStopped -> {
                            val cid = evt.chatId
                            streamingStartedAtByChat = streamingStartedAtByChat - cid
                            chats = chats.map { if (it.id == cid) it.copy(isRunning = false) else it }
                        }
                        is GlobalAppEvent.MessageReaction -> {
                            val cid = evt.chatId
                            val cur = messagesByChat[cid]
                            if (cur != null) {
                                val updated = messagesByChat + (cid to cur.map { m ->
                                    if (m.id == evt.messageId) m.copy(reaction = evt.reaction) else m
                                })
                                messagesByChat = updated
                                persistCache(m = updated)
                            }
                        }
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Exception) {
            }
            delay(3_000)
        }
    }

    LaunchedEffect(incomingSharedText) {
        if (!incomingSharedText.isNullOrBlank()) {
            screen = ActiveScreen.CHAT
        }
    }

    LaunchedEffect(incomingSharedUris, engine.online) {
        if (incomingSharedUris.isNotEmpty() && engine.online) {
            screen = ActiveScreen.CHAT
            uploadUrisToLinux(incomingSharedUris)
            onIncomingSharedUrisConsumed()
        }
    }

    LaunchedEffect(incomingShortcut, engine.online) {
        if (incomingShortcut != null) {
            when (incomingShortcut) {
                MainActivity.ACTION_VOICE -> {
                    screen = ActiveScreen.CHAT
                    onIncomingShortcutConsumed()
                    delay(250)
                    launchVoice()
                }
                MainActivity.ACTION_NEW_CHAT -> {
                    if (engine.online) {
                        onIncomingShortcutConsumed()
                        try {
                            val created = client.createChat(engine.activeBaseUrl, config.authToken, botId = "main")
                            chats = listOf(created) + chats
                            activeChatId = created.id
                            messagesByChat = messagesByChat + (created.id to emptyList())
                            screen = ActiveScreen.CHAT
                            persistCache(c = chats, m = messagesByChat)
                        } catch (_: Exception) {
                        }
                    }
                }
            }
        }
    }

    DisposableEffect(lifecycleOwner, config) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE) {
                isAppForeground = false
                AgentMonitorService.isAppVisible = false
            } else if (event == Lifecycle.Event.ON_RESUME) {
                isAppForeground = true
                AgentMonitorService.isAppVisible = true
                val knownBase = engine.activeBaseUrl
                val cid = activeChatId
                var launchedFastSync = false
                // Frame-0 fast-path: ONE single tiny GZipped delta /sync call gets new msgs + active job state!
                if (knownBase.isNotBlank() && cid.isNotBlank()) {
                    launchedFastSync = true
                    scope.launch { syncChatFast(cid, knownBase, forceReattach = true) }
                }
                scope.launch {
                    val detected = if (knownBase.isNotBlank()) {
                        // Refresh chats immediately in parallel with health check
                        val chatsRes = try { client.listChats(knownBase, config.authToken) } catch (_: Exception) { null }
                        if (chatsRes != null) {
                            if (!engine.online) {
                                engine = engine.copy(online = true)
                            }
                            chats = chatsRes
                            chatsRes.filter { it.isRunning }.forEach { runningChat ->
                                AgentMonitorService.watchChat(context, knownBase, config.authToken, runningChat.id, runningChat.title, startedAt = runningChat.liveStartedAtMs)
                            }
                            // If active chat is running on Linux and UI isn't attached yet (and we didn't just kick off fastSync), re-attach!
                            if (!launchedFastSync && cid.isNotBlank() && chatsRes.any { it.id == cid && it.isRunning } && streamingChatId != cid) {
                                launch { syncChatFast(cid, knownBase, forceReattach = true) }
                            }
                            // Pre-sync up to 2 other recently updated chats in background so switching is 0ms!
                            chatsRes
                                .filter { it.id != cid && it.messageCount > (messagesByChat[it.id]?.size ?: 0) }
                                .take(2)
                                .forEach { staleChat ->
                                    launch { syncChatFast(staleChat.id, knownBase, forceReattach = false) }
                                }
                            null // Existing route is already live and fast!
                        } else {
                            val first = client.detectEngine(config)
                            if (first.online) first else {
                                delay(450)
                                client.detectEngine(config)
                            }
                        }
                    } else {
                        val first = client.detectEngine(config)
                        if (first.online) first else {
                            delay(450)
                            client.detectEngine(config)
                        }
                    }
                    if (detected != null) {
                        engine = detected
                        if (detected.online) {
                            if (activeChatId.isNotBlank()) {
                                launch { syncChatFast(activeChatId, detected.activeBaseUrl, forceReattach = true) }
                            }
                            val latestChats = try { client.listChats(detected.activeBaseUrl, config.authToken) } catch (_: Exception) { chats }
                            chats = latestChats
                            latestChats.filter { it.isRunning }.forEach { runningChat ->
                                AgentMonitorService.watchChat(context, detected.activeBaseUrl, config.authToken, runningChat.id, runningChat.title, startedAt = runningChat.liveStartedAtMs)
                            }
                        }
                    }
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Self-healing foreground guard: if active chat is marked running on Linux but UI lost attachment, re-attach!
    LaunchedEffect(isAppForeground, activeChatId, engine.online, streamingChatId, chats) {
        if (!isAppForeground || !engine.online || activeChatId.isBlank() || engine.activeBaseUrl.isBlank()) return@LaunchedEffect
        val activeItem = chats.firstOrNull { it.id == activeChatId }
        if (activeItem?.isRunning == true && streamingChatId != activeChatId) {
            syncChatFast(activeChatId, engine.activeBaseUrl, forceReattach = true)
        }
    }

    LaunchedEffect(config) {
        probeAndSync()
        var consecutiveFails = 0
        while (true) {
            delay(30_000)
            if (streamingChatId == null) {
                val detected = client.detectEngine(config)
                if (detected.online) {
                    consecutiveFails = 0
                    val cameBack = !engine.online
                    engine = detected
                    if (cameBack) refreshAll(detected)
                } else {
                    consecutiveFails++
                    // Tolerate a single transient network blip without falsely locking the composer!
                    if (consecutiveFails >= 2) {
                        engine = detected
                    }
                }
            }
        }
    }

    fun startNewChat(botId: String = "main") {
        // Reuse existing empty chat for this bot instantaneously (0ms, no network round-trip!)
        val existingEmpty = chats.firstOrNull {
            it.botId == botId && !it.temporary && it.messageCount == 0 && !it.starred && (messagesByChat[it.id]?.isEmpty() != false)
        }
        if (existingEmpty != null) {
            activeChatId = existingEmpty.id
            screen = ActiveScreen.CHAT
            return
        }
        scope.launch {
            var base = if (engine.online && engine.activeBaseUrl.isNotBlank()) engine.activeBaseUrl else ""
            if (base.isBlank()) {
                val detected = client.detectEngine(config)
                if (detected.online) {
                    engine = detected
                    base = detected.activeBaseUrl
                }
            }
            if (base.isBlank()) {
                Toast.makeText(context, "Linux is offline", Toast.LENGTH_SHORT).show()
                return@launch
            }
            try {
                val created = client.createChat(base, config.authToken, botId = botId)
                chats = listOf(created) + chats.filter { it.id != created.id }
                activeChatId = created.id
                messagesByChat = messagesByChat + (created.id to emptyList())
                screen = ActiveScreen.CHAT
                persistCache(c = chats, m = messagesByChat)
            } catch (e: Exception) {
                Toast.makeText(context, "Could not create chat: ${e.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun openChat(chatId: String) {
        activeChatId = chatId
        screen = ActiveScreen.CHAT
        if (engine.online && engine.activeBaseUrl.isNotBlank()) {
            scope.launch { syncChatFast(chatId, engine.activeBaseUrl, forceReattach = false) }
        }
    }

    fun openDesktopThread(thread: DesktopThreadItem) {
        activeDesktopThread = thread
        desktopMessages = emptyList()
        loadingDesktopThread = true
        screen = ActiveScreen.DESKTOP_THREAD
        scope.launch {
            if (engine.online) {
                try {
                    desktopMessages = client.getDesktopThreadMessages(engine.activeBaseUrl, config.authToken, thread.id)
                } catch (e: Exception) {
                    Toast.makeText(context, "Could not load thread: ${e.message}", Toast.LENGTH_SHORT).show()
                }
            }
            loadingDesktopThread = false
        }
    }

    var detailTab by remember { mutableStateOf(0) }
    fun openBotDetails(bot: BotItem, tab: Int = 0) {
        detailTab = tab
        detailsMemories = emptyList()
        detailsRoutines = emptyList()
        detailsBot = bot
        if (!engine.online) return
        scope.launch {
            try {
                client.listMemories(engine.activeBaseUrl, config.authToken, bot.id).let { if (detailsBot?.id == bot.id) detailsMemories = it }
                client.listRoutines(engine.activeBaseUrl, config.authToken, bot.id).let { if (detailsBot?.id == bot.id) detailsRoutines = it }
            } catch (_: Exception) {
            }
        }
    }

    fun restoreUnsentDraft(rawText: String, attachments: List<UploadedFile>) {
        if (attachments.isNotEmpty()) {
            pendingAttachments = attachments
            val cleanText = rawText
                .lines()
                .filterNot { it.trim().startsWith("[Attached file:") && it.trim().endsWith("]") }
                .joinToString("\n")
                .trim()
            if (cleanText.isNotBlank()) restoredDraft = cleanText
        } else if (rawText.isNotBlank()) {
            restoredDraft = rawText
        }
        noticeBanner = "Couldn’t reach Linux — prompt restored"
    }

    fun sendChat(chatId: String, text: String, retryId: String? = null) {
        if (streamingChatId == chatId) return
        if (!engine.online || engine.activeBaseUrl.isBlank()) {
            // Auto-probe Linux once if user hits Send during a brief network blip instead of silently dropping!
            val attachmentsSnapshot = lastSentAttachments
            lastSentAttachments = emptyList()
            scope.launch {
                val detected = client.detectEngine(config)
                if (detected.online) {
                    engine = detected
                    lastSentAttachments = attachmentsSnapshot
                    sendChat(chatId, text, retryId)
                } else {
                    restoreUnsentDraft(text, attachmentsSnapshot)
                }
            }
            return
        }
        if (!notifPrompted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !NotificationHelper.canPost(context)) {
            notifPrompted = true
            notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        val base = engine.activeBaseUrl
        val currentChat = chats.firstOrNull { it.id == chatId }
        val botId = currentChat?.botId ?: "main"
        val attachmentsSnapshot = lastSentAttachments
        lastSentAttachments = emptyList()

        val optimistic = ChatMessage(
            id = "local_${System.currentTimeMillis()}",
            botId = botId,
            chatId = chatId,
            role = "user",
            content = text
        )
        val updatedMsgs = if (retryId != null) messagesByChat else messagesByChat + (chatId to ((messagesByChat[chatId] ?: emptyList()) + optimistic))
        messagesByChat = updatedMsgs
        chats = chats.map {
            if (it.id != chatId) it else it.copy(isRunning = true, lastMessage = text,
                title = if (it.title == "New Chat" && it.messageCount == 0)
                    lol.bestai.rjnish.data.ConversationText.title(text, false, null) else it.title)
        }
        persistCache(c = chats, m = updatedMsgs)

        streamJob?.cancel()
        retryingChatId = if (retryId != null) chatId else null
        streamingChatId = chatId
        streamingText = ""
        streamingSteps.clear()
        streamingStartedAtByChat = streamingStartedAtByChat + (chatId to System.currentTimeMillis())
        AgentMonitorService.watchChat(context, base, config.authToken, chatId, chats.firstOrNull { it.id == chatId }?.title ?: "rjnish", newTask = true)

        streamJob = scope.launch {
            var serverAccepted = false
            var finishedNormally = false
            var recovered = false
            var handledError = false

            suspend fun recoverIfUndelivered(): Boolean {
                if (serverAccepted || finishedNormally || recovered) return false
                // If user switched to another app right after sending, Android may drop the SSE socket;
                // never erase their visible prompt while backgrounded — ON_RESUME will reconcile cleanly!
                if (!isAppForeground) return false
                // Confirm Linux didn't already receive and start/save the prompt before dropping
                val active = try { client.getActiveChatJob(base, config.authToken, chatId) } catch (_: Exception) { null }
                if (active?.running == true) {
                    serverAccepted = true
                    if (chatId == activeChatId) {
                        attachToRunningJob(chatId, base, active.startedAtMs, forceReattach = true, snapshotText = active.text, snapshotSteps = active.steps)
                    }
                    return false
                }
                val serverMsgs = try { client.listChatMessages(base, config.authToken, chatId) } catch (_: Exception) { null }
                if (serverMsgs != null && serverMsgs.takeLast(4).any { it.role == "user" && it.content.trim() == text.trim() }) {
                    serverAccepted = true
                    messagesByChat = messagesByChat + (chatId to serverMsgs)
                    persistCache(m = messagesByChat)
                    return false
                }
                recovered = true
                if (retryId != null) return true
                val rolledBack = (messagesByChat[chatId] ?: emptyList()).filterNot { it.id == optimistic.id }
                val newMap = messagesByChat + (chatId to rolledBack)
                messagesByChat = newMap
                persistCache(m = newMap)
                restoreUnsentDraft(text, attachmentsSnapshot)
                return true
            }

            val deltaBuf = StringBuilder()
            var lastFlushAt = 0L
            fun flushDelta(force: Boolean = false) {
                if (deltaBuf.isEmpty()) return
                val now = System.currentTimeMillis()
                if (force || now - lastFlushAt >= 70L) {
                    streamingText += deltaBuf.toString()
                    deltaBuf.setLength(0)
                    lastFlushAt = now
                }
            }

            try {
                client.streamChat(base, config.authToken, chatId, text, currentChat?.model?.ifBlank { null }, retryId).collect { evt ->
                    when (evt) {
                        is StreamEvent.Status -> {
                            serverAccepted = true
                            if (evt.startedAtMs > 0L) {
                                streamingStartedAtByChat = streamingStartedAtByChat + (chatId to evt.startedAtMs)
                            }
                        }
                        is StreamEvent.Step -> {
                            serverAccepted = true
                            flushDelta(force = true)
                            if (evt.label.isNotBlank() && streamingSteps.lastOrNull() != evt.label) streamingSteps.add(evt.label)
                        }
                        is StreamEvent.Delta -> {
                            serverAccepted = true
                            deltaBuf.append(evt.text)
                            flushDelta(force = false)
                        }
                        is StreamEvent.Idle, is StreamEvent.Done -> {
                            flushDelta(force = true)
                            serverAccepted = true
                            finishedNormally = true
                            val finalPreview = streamingText
                            loadChatMessages(chatId, base)
                            val latestDoneId = (evt as? StreamEvent.Done)?.message?.id
                                ?: messagesByChat[chatId]?.lastOrNull { it.role != "user" }?.id
                            if (!latestDoneId.isNullOrBlank()) {
                                newlyCompletedMessageId = latestDoneId
                            }
                            if (streamingChatId == chatId) {
                                streamingChatId = null
                                streamingText = ""
                                streamingSteps.clear()
                            }
                            streamingStartedAtByChat = streamingStartedAtByChat - chatId
                            chats = try { client.listChats(base, config.authToken) } catch (_: Exception) { chats }
                            persistCache(c = chats)
                            if (isAppForeground) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            } else {
                                val title = chats.firstOrNull { it.id == chatId }?.title ?: "rjnish"
                                val lastReply = messagesByChat[chatId]?.lastOrNull { it.role != "user" }
                                if (lastReply != null) NotificationHelper.notifyResult(context, chatId, title, lastReply)
                                else NotificationHelper.notifyAgentDone(context, chatId, title, finalPreview)
                            }
                            delay(280)
                            val nextSnap = try { client.getActiveChatJob(base, config.authToken, chatId) } catch (_: Exception) { null }
                            if (nextSnap != null) {
                                queuedByChat = queuedByChat + (chatId to nextSnap.queued)
                                if (nextSnap.running) {
                                    loadChatMessages(chatId, base)
                                    if (chatId == activeChatId) {
                                        attachToRunningJob(chatId, base, nextSnap.startedAtMs, forceReattach = true, snapshotText = nextSnap.text, snapshotSteps = nextSnap.steps)
                                    }
                                }
                            }
                        }
                        is StreamEvent.Error -> {
                            handledError = true
                            if (!recoverIfUndelivered()) {
                                // Do NOT blindly wipe streamingChatId — Linux may still be running after a mobile network blip!
                                scope.launch {
                                    delay(450)
                                    syncChatFast(chatId, base, forceReattach = (chatId == activeChatId))
                                }
                            } else if (streamingChatId == chatId) {
                                streamingChatId = null
                                streamingText = ""
                                streamingSteps.clear()
                            }
                        }
                    }
                }
                if (!finishedNormally && !handledError) {
                    handledError = true
                    if (!serverAccepted) {
                        if (streamingChatId == chatId) streamingChatId = null
                        recoverIfUndelivered()
                    } else {
                        // Server already accepted & started the job; stream closed early -> silently re-sync/re-attach!
                        scope.launch {
                            delay(450)
                            syncChatFast(chatId, base, forceReattach = (chatId == activeChatId))
                        }
                    }
                }
            } catch (ce: CancellationException) {
                // Switching to another chat & starting a new prompt cancels this collector cleanly —
                // NEVER touch streamingChatId or roll back the optimistic prompt!
                throw ce
            } catch (_: Exception) {
                if (!handledError) {
                    handledError = true
                    if (!recoverIfUndelivered()) {
                        scope.launch {
                            delay(450)
                            syncChatFast(chatId, base, forceReattach = (chatId == activeChatId))
                        }
                    } else if (streamingChatId == chatId) {
                        streamingChatId = null
                    }
                }
            }
        }
    }

    fun cancelActive(chatId: String, job: String = "") {
        if (!engine.online) {
            Toast.makeText(context, "Reconnect to stop this chat", Toast.LENGTH_SHORT).show()
            return
        }
        scope.launch {
            try {
                if (client.cancelChat(engine.activeBaseUrl, config.authToken, chatId, job)) {
                    queuedByChat = queuedByChat - chatId
                }
                syncChatFast(chatId, engine.activeBaseUrl)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                Toast.makeText(context, "Couldn’t confirm the stop. Check your connection.", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val activityDock: @Composable () -> Unit = {
        lol.bestai.rjnish.ui.ActivityDock(chats, activeChatId.takeIf { screen == ActiveScreen.CHAT },
            client, cache, if (engine.online) engine.activeBaseUrl else "", config.authToken,
            isAppForeground, ::openChat, ::cancelActive, requestDownloads) { requestDownloads = "" }
    }

    fun enqueueChatMessage(chatId: String, text: String) {
        val attachmentsSnapshot = lastSentAttachments
        lastSentAttachments = emptyList()
        if (!engine.online || chatId.isBlank()) {
            restoreUnsentDraft(text, attachmentsSnapshot)
            return
        }
        val base = engine.activeBaseUrl
        val currentChat = chats.firstOrNull { it.id == chatId }
        scope.launch {
            try {
                val (startedNow, updatedQueue) = client.enqueueMessage(
                    baseUrl = base,
                    token = config.authToken,
                    chatId = chatId,
                    message = text,
                    model = currentChat?.model?.ifBlank { null }
                )
                queuedByChat = queuedByChat + (chatId to updatedQueue)
                if (startedNow) {
                    loadChatMessages(chatId, base)
                    if (chatId == activeChatId) attachToRunningJob(chatId, base)
                } else {
                    noticeBanner = "Queued — auto-sends when current turn finishes"
                }
            } catch (e: Exception) {
                restoreUnsentDraft(text, attachmentsSnapshot)
                noticeBanner = "Queue failed: ${e.message}"
            }
        }
    }

    fun removeQueuedChatMessage(chatId: String, queueId: String) {
        if (!engine.online || chatId.isBlank()) return
        scope.launch {
            try {
                val updatedQueue = client.removeQueuedMessage(engine.activeBaseUrl, config.authToken, chatId, queueId)
                queuedByChat = queuedByChat + (chatId to updatedQueue)
            } catch (_: Exception) {
            }
        }
    }

    fun steerChatMessage(chatId: String, text: String) {
        val attachmentsSnapshot = lastSentAttachments
        lastSentAttachments = emptyList()
        if (!engine.online || chatId.isBlank()) {
            restoreUnsentDraft(text, attachmentsSnapshot)
            return
        }
        val base = engine.activeBaseUrl
        val currentChat = chats.firstOrNull { it.id == chatId }
        val botId = currentChat?.botId ?: "main"

        streamJob?.cancel()
        val optimistic = ChatMessage(
            id = "local_steer_${System.currentTimeMillis()}",
            botId = botId,
            chatId = chatId,
            role = "user",
            content = text
        )
        val updatedMsgs = messagesByChat + (chatId to ((messagesByChat[chatId] ?: emptyList()) + optimistic))
        messagesByChat = updatedMsgs
        persistCache(m = updatedMsgs)

        streamingChatId = chatId
        streamingText = ""
        streamingSteps.clear()
        if (streamingStartedAtByChat[chatId] == null) streamingStartedAtByChat = streamingStartedAtByChat + (chatId to System.currentTimeMillis())
        noticeBanner = "Steering agent…"
        AgentMonitorService.watchChat(context, base, config.authToken, chatId, currentChat?.title ?: "rjnish")

        streamJob = scope.launch {
            var serverAccepted = false
            var rolledBackSteer = false
            fun rollbackSteerIfUnaccepted(): Boolean {
                if (serverAccepted || rolledBackSteer || !isAppForeground) return false
                rolledBackSteer = true
                val cleaned = (messagesByChat[chatId] ?: emptyList()).filterNot { it.id == optimistic.id }
                messagesByChat = messagesByChat + (chatId to cleaned)
                persistCache(m = messagesByChat)
                restoreUnsentDraft(text, attachmentsSnapshot)
                return true
            }
            try {
                client.steerChat(base, config.authToken, chatId, text, currentChat?.model?.ifBlank { null }).collect { evt ->
                    when (evt) {
                        is StreamEvent.Status -> {
                            serverAccepted = true
                            if (evt.startedAtMs > 0L) {
                                streamingStartedAtByChat = streamingStartedAtByChat + (chatId to evt.startedAtMs)
                            }
                        }
                        is StreamEvent.Step -> {
                            serverAccepted = true
                            if (evt.label.isNotBlank() && streamingSteps.lastOrNull() != evt.label) {
                                streamingSteps.add(evt.label)
                            }
                        }
                        is StreamEvent.Delta -> {
                            serverAccepted = true
                            streamingText += evt.text
                        }
                        is StreamEvent.Idle, is StreamEvent.Done -> {
                            serverAccepted = true
                            val finalPreview = streamingText
                            loadChatMessages(chatId, base)
                            val latestDoneId = (evt as? StreamEvent.Done)?.message?.id
                                ?: messagesByChat[chatId]?.lastOrNull { it.role != "user" }?.id
                            if (!latestDoneId.isNullOrBlank()) newlyCompletedMessageId = latestDoneId
                            if (streamingChatId == chatId) {
                                streamingChatId = null
                                streamingText = ""
                                streamingSteps.clear()
                            }
                            streamingStartedAtByChat = streamingStartedAtByChat - chatId
                            chats = try { client.listChats(base, config.authToken) } catch (_: Exception) { chats }
                            persistCache(c = chats)
                            if (isAppForeground) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            } else {
                                val title = chats.firstOrNull { it.id == chatId }?.title ?: "rjnish"
                                val lastReply = messagesByChat[chatId]?.lastOrNull { it.role != "user" }
                                if (lastReply != null) NotificationHelper.notifyResult(context, chatId, title, lastReply)
                                else NotificationHelper.notifyAgentDone(context, chatId, title, finalPreview)
                            }
                            delay(280)
                            val nextSnap = try { client.getActiveChatJob(base, config.authToken, chatId) } catch (_: Exception) { null }
                            if (nextSnap != null) {
                                queuedByChat = queuedByChat + (chatId to nextSnap.queued)
                                if (nextSnap.running) {
                                    loadChatMessages(chatId, base)
                                    if (chatId == activeChatId) attachToRunningJob(chatId, base)
                                }
                            }
                        }
                        is StreamEvent.Error -> {
                            if (streamingChatId == chatId) {
                                streamingChatId = null
                                streamingText = ""
                                streamingSteps.clear()
                            }
                            if (!rollbackSteerIfUnaccepted()) {
                                loadChatMessages(chatId, base)
                            }
                        }
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Exception) {
                if (streamingChatId == chatId) {
                    streamingChatId = null
                    streamingText = ""
                    streamingSteps.clear()
                }
                if (!rollbackSteerIfUnaccepted()) {
                    loadChatMessages(chatId, base)
                    if (chatId == activeChatId) checkAndReattach(chatId, base)
                }
            }
        }
    }

    var mainDotEmoji by remember { mutableStateOf(prefs.loadDotEmoji("main")) }
    var mainDotColorHex by remember { mutableStateOf(prefs.loadDotColorHex("main").ifBlank { "#3858C8" }) }
    var customizingBot by remember { mutableStateOf<BotItem?>(null) }

    val activeChat = chats.firstOrNull { it.id == activeChatId }
        ?: chats.firstOrNull()
        ?: ChatItem(id = "", botId = "main", title = "New Chat")
    val activeBot = bots.firstOrNull { it.id == activeChat.botId } ?: bots.firstOrNull { it.isMain } ?: defaultMainBot
    val memoryModel = activeChat.model.ifBlank { activeBot.model.ifBlank { defaultModel } }.lowercase()
    val editableMemory = !activeChat.temporary && (
        memoryModel.startsWith("codex/") ||
        memoryModel.startsWith("cursor/") ||
        memoryModel.startsWith("local/") ||
        memoryModel.startsWith("auto/") ||
        memoryModel.startsWith("gemini-") ||
        memoryModel.startsWith("gemini ")
    )
    val mainBotResolved = bots.firstOrNull { it.isMain } ?: defaultMainBot

    val homeDefault = mainBotResolved.model.ifBlank { defaultModel }
    val requested = homeChoice.model.ifBlank { homeDefault }
    val option = models.firstOrNull { it.id == requested || it.label == requested }
    val homeId = option?.id ?: requested
    val homeEffort = option?.let { model ->
        homeChoice.effort.takeIf { it in model.efforts }
            ?: model.defaultEffort.takeIf { it in model.efforts } ?: model.efforts.firstOrNull()
    }.orEmpty()
    val homeFast = homeChoice.fast && option?.fastAvailable == true
    fun startHomeChat(message: String = "", attach: Boolean = false, team: Boolean = false) {
        if (startingHome) return
        startingHome = true
        val pendingChoice = homeChoice
        scope.launch {
            try {
                val base = if (engine.online) engine.activeBaseUrl else client.detectEngine(config).also { engine = it }.activeBaseUrl
                if (base.isBlank()) error("Linux is offline")
                val picked = if (homeChoice.model.isNotBlank() || homeId.startsWith("codex/")) homeId else ""
                if (picked.startsWith("codex/") && homeChoice.fast && !homeFast)
                    error("Fast is unavailable. Select Standard in the model picker.")
                val blank = client.createChat(base, config.authToken, botId = "main", model = picked)
                if (blank.messageCount > 0 || blank.temporary || blank.isRunning) error("Could not find an empty chat")
                val effort = if (picked.startsWith("codex/")) homeEffort else ""
                val speed = picked.startsWith("codex/") && homeFast
                val created = if (blank.model != picked || blank.effort != effort || blank.fast != speed) {
                    client.updateChat(base, config.authToken, blank.id, model = picked, effort = effort, fast = speed)
                } else blank
                if (created.model != picked || created.effort != effort || created.fast != speed)
                    error("Could not apply the selected model settings")
                if (homeChoice == pendingChoice) homeChoice = savedHomeChoice
                chats = listOf(created) + chats.filterNot { it.id == created.id }
                activeChatId = created.id
                messagesByChat = messagesByChat + (created.id to emptyList())
                screen = ActiveScreen.CHAT
                persistCache(c = chats, m = messagesByChat)
                when {
                    attach -> {
                        if (homeDraft.isNotBlank()) {
                            restoredDraft = homeDraft
                            homeDraft = ""
                        }
                        filePickerLauncher.launch(arrayOf("*/*"))
                    }
                    team -> showSwarmSheet = true
                    message.isNotBlank() -> {
                        homeDraft = ""
                        sendChat(created.id, message)
                    }
                }
            } catch (e: Exception) {
                Toast.makeText(context, "Could not start chat: ${e.message}", Toast.LENGTH_SHORT).show()
            } finally { startingHome = false }
        }
    }

    // Dynamically re-theme the ENTIRE app to match the active Dot's emoji / color profile!
    val currentThemeBot = if (screen == ActiveScreen.CHAT) activeBot else mainBotResolved
    val effectiveDotAccent = resolveBotDotAccent(
        bot = currentThemeBot,
        overrideHex = if (currentThemeBot.isMain) mainDotColorHex else null,
        overrideEmoji = if (currentThemeBot.isMain) mainDotEmoji else null
    )
    LaunchedEffect(effectiveDotAccent) {
        setActiveDotAccent(effectiveDotAccent)
    }

    val inboxPrefs = remember { context.getSharedPreferences("inbox-state", android.content.Context.MODE_PRIVATE) }
    LaunchedEffect(activeChat.id, activeChat.messageCount, screen, isAppForeground) {
        if (screen == ActiveScreen.CHAT && isAppForeground && activeChat.id.isNotBlank()) {
            inboxPrefs.edit().putInt("seen-" + activeChat.id, activeChat.messageCount).apply()
        }
    }

    LaunchedEffect(activeChat.id, screen) {
        AgentMonitorService.activeVisibleChatId = if (screen == ActiveScreen.CHAT) activeChat.id else ""
    }

    BackHandler(enabled = screen != ActiveScreen.INBOX) {
        screen = ActiveScreen.INBOX
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(DuetCanvas)
            .then(if (screen == ActiveScreen.CHAT) Modifier.background(
                androidx.compose.ui.graphics.Brush.verticalGradient(
                    listOf(lol.bestai.rjnish.ui.DuetTerracotta.copy(alpha = .105f), DuetCanvas),
                    endY = with(androidx.compose.ui.platform.LocalDensity.current) { 152.dp.toPx() }
                )) else Modifier)
            .then(if (screen == ActiveScreen.INBOX || screen == ActiveScreen.CHAT) Modifier else Modifier.statusBarsPadding().navigationBarsPadding())
    ) {
        val hubState = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
        AnimatedContent(
            targetState = screen,
            transitionSpec = {
                val poppingToInbox = targetState == ActiveScreen.INBOX
                val pushingFromInbox = initialState == ActiveScreen.INBOX
                when {
                    pushingFromInbox -> (
                        slideInHorizontally(tween(240, easing = FastOutSlowInEasing)) { it } +
                            fadeIn(tween(180))
                        ) togetherWith (
                        slideOutHorizontally(tween(240, easing = FastOutSlowInEasing)) { -it / 4 } +
                            fadeOut(tween(180))
                        )
                    poppingToInbox -> (
                        slideInHorizontally(tween(230, easing = FastOutSlowInEasing)) { -it / 4 } +
                            fadeIn(tween(180))
                        ) togetherWith (
                        slideOutHorizontally(tween(230, easing = FastOutSlowInEasing)) { it } +
                            fadeOut(tween(180))
                        )
                    else -> fadeIn(tween(190)) togetherWith fadeOut(tween(150))
                }
            },
            label = "ios_nav_switch"
        ) { currentScreen ->
            when (currentScreen) {
                ActiveScreen.INBOX -> hubState.SaveableStateProvider("inbox") {
                    DotsHubScreen(
                        activityDock = activityDock,
                        models = models,
                        quotas = quotas,
                        modelId = homeId,
                        defaultModel = defaultModel,
                        bots = bots,
                        chats = if (streamingChatId == null) chats else chats.map { row ->
                            if (row.id != streamingChatId) row else row.copy(
                                liveStep = ActivityTrace.current(streamingSteps).ifBlank { row.liveStep },
                                liveStartedAtMs = streamingStartedAtByChat[row.id] ?: row.liveStartedAtMs
                            )
                        },
                        hasOlder = chats.size >= client.chatLimit,
                        loadingOlder = loadingOlder,
                        loadOlder = {
                            if (!loadingOlder) {
                                loadingOlder = true
                                scope.launch {
                                    try {
                                        chats = client.listChats(engine.activeBaseUrl, config.authToken, client.chatLimit + 80)
                                    } catch (_: Exception) {
                                        Toast.makeText(context, "Couldn’t load older chats", Toast.LENGTH_SHORT).show()
                                    } finally {
                                        loadingOlder = false
                                    }
                                }
                            }
                        },
                        desktopThreads = desktopThreads,
                        homeEffort = homeEffort, homeFast = homeFast, starting = startingHome,
                        onModel = { showHomePicker = true },
                        onTuning = { effort, fast -> chooseHome(homeId, effort, fast) },
                        onMemory = { showMemory = true },
                        activeProvider = when {
                            homeId.startsWith("codex/") -> "Codex"
                            homeId.startsWith("cursor/") -> "Cursor"
                            homeId.startsWith("opencode/") -> "OpenCode"
                            homeId.isBlank() -> "Auto"
                            else -> "Antigravity"
                        },
                        streamingChatId = streamingChatId,
                        engine = engine,
                        themeMode = themeMode,
                        fontPreset = fontPreset,
                        mainDotEmoji = mainDotEmoji,
                        mainDotColorHex = mainDotColorHex,
                        onSelectThemeMode = onSelectThemeMode,
                        onSelectFontPreset = onSelectFontPreset,
                        onNewChat = { startHomeChat() },
                        draft = homeDraft,
                        updateDraft = { homeDraft = it },
                        onHomeSend = { startHomeChat(message = homeDraft.trim()) },
                        onHomeVoice = { launchVoice() },
                        onHomeAttach = { startHomeChat(attach = true) },
                        onDownloads = { requestDownloads = "Downloads" },
                        onActivity = { requestDownloads = "Activity" },
                        onProfile = { showProfileSheet = true },
                        onTeam = { startHomeChat(team = true) },
                        onCompanions = { screen = ActiveScreen.BOTS },
                        onRoutines = { openBotDetails(mainBotResolved, 2) },
                        onNewProjectChat = { openProjectPicker() },
                        onSelectBot = { picked ->
                            val existing = chats.firstOrNull { it.botId == picked.id }
                            if (existing != null) openChat(existing.id) else startNewChat(picked.id)
                        },
                        onCreateBot = { showCreateBot = true },
                        onCustomizeBot = { targetBot -> customizingBot = targetBot },
                        onSelectChat = { openChat(it.id) },
                        onSelectDesktopThread = { openDesktopThread(it) },
                        onRefreshDesktopThreads = {
                            if (engine.online) {
                                scope.launch {
                                    desktopThreads = try { client.listDesktopThreads(engine.activeBaseUrl, config.authToken) } catch (_: Exception) { desktopThreads }
                                }
                            }
                        },
                        onToggleStarChat = { chatItem ->
                            if (engine.online) {
                                val nextStar = !chatItem.starred
                                chats = chats.map { if (it.id == chatItem.id) it.copy(starred = nextStar) else it }
                                    .sortedByDescending { it.starred }
                                persistCache(c = chats)
                                scope.launch {
                                    try {
                                        client.updateChat(engine.activeBaseUrl, config.authToken, chatItem.id, starred = nextStar)
                                    } catch (_: Exception) {
                                        Toast.makeText(context, "Couldn’t update pin", Toast.LENGTH_SHORT).show()
                                        chats = chats.map { if (it.id == chatItem.id) it.copy(starred = !nextStar) else it }
                                        chats = try { client.listChats(engine.activeBaseUrl, config.authToken) } catch (_: Exception) { chats }
                                    }
                                }
                            } else Toast.makeText(context, "Connect to Linux to change pins", Toast.LENGTH_SHORT).show()
                        },
                        onRenameChat = { cid, newTitle ->
                            if (engine.online) {
                                chats = chats.map { if (it.id == cid) it.copy(title = newTitle, sourceTitle = newTitle) else it }
                                persistCache(c = chats)
                                scope.launch {
                                    try {
                                        client.updateChat(engine.activeBaseUrl, config.authToken, cid, title = newTitle)
                                    } catch (_: Exception) {
                                        chats = try { client.listChats(engine.activeBaseUrl, config.authToken) } catch (_: Exception) { chats }
                                    }
                                }
                            }
                        },
                        onDeleteChat = { cid ->
                            if (streamingChatId == cid) {
                                streamJob?.cancel()
                                streamingChatId = null
                                streamingText = ""
                                streamingSteps.clear()
                            }
                            queuedByChat = queuedByChat - cid
                            streamingStartedAtByChat = streamingStartedAtByChat - cid
                            messagesByChat = messagesByChat - cid
                            val prevChats = chats
                            val remaining = chats.filterNot { it.id == cid }
                            chats = remaining
                            if (activeChatId == cid) {
                                activeChatId = remaining.firstOrNull()?.id ?: ""
                            }
                            persistCache(c = chats, m = messagesByChat)
                            scope.launch {
                                try {
                                    client.deleteChat(engine.activeBaseUrl, config.authToken, cid)
                                    if (activeChatId.isNotBlank() && messagesByChat[activeChatId].isNullOrEmpty()) {
                                        loadChatMessages(activeChatId, engine.activeBaseUrl)
                                    }
                                } catch (_: Exception) {
                                    chats = prevChats
                                }
                            }
                        },
                        onOpenProfile = {
                            showUsageSheet = true
                            if (engine.online && !loadingQuota) {
                                loadingQuota = true
                                scope.launch {
                                    try {
                                        updateUsage(engine.activeBaseUrl, refresh = false)
                                    } catch (_: Exception) {
                                    } finally {
                                        loadingQuota = false
                                    }
                                }
                            }
                        },
                        onOpenSettings = { screen = ActiveScreen.SETTINGS },
                        onOpenCloud = { screen = ActiveScreen.CLOUD }
                    )
                }

                ActiveScreen.CLOUD -> AgyCloudScreen(
                    engine = engine,
                    onClose = { screen = ActiveScreen.INBOX }
                )

                ActiveScreen.SETTINGS -> SettingsScreen(
                    config = config,
                    engine = engine,
                    onBack = { screen = ActiveScreen.INBOX },
                    onSaveConfig = { newCfg ->
                        if (newCfg != config) {
                            quotas = emptyList()
                            engine = EngineStatus(checking = true)
                            context.clearReadings()
                        }
                        prefs.save(newCfg)
                        config = newCfg
                        scope.launch { probeAndSync() }
                    },
                    onReconnect = { scope.launch { probeAndSync() } }
                )

                ActiveScreen.BOTS -> Column(modifier = Modifier.fillMaxSize().background(DuetCanvas)) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { screen = ActiveScreen.INBOX }) {
                            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, "Back", tint = DuetInk)
                        }
                        Text("Companions", Modifier.weight(1f), fontFamily = lol.bestai.rjnish.ui.RjnishEditorialDisplay,
                            fontSize = 29.sp, color = DuetInk)
                        IconButton(onClick = { showCreateBot = true }, enabled = engine.online) {
                            Icon(Icons.Rounded.Add, "New companion", tint = DuetInk)
                        }
                    }
                    BotsRosterScreen(
                        bots = bots,
                        engine = engine,
                        onSelectBot = { picked ->
                            val existing = chats.firstOrNull { it.botId == picked.id }
                            if (existing != null) openChat(existing.id) else startNewChat(picked.id)
                        },
                        onCreateBotClick = { showCreateBot = true },
                        onStyle = { customizingBot = it },
                        onDetails = { openBotDetails(it) },
                        onOpenCloud = { screen = ActiveScreen.CLOUD }
                    )
                }

                ActiveScreen.DESKTOP_THREAD -> {
                    val thread = activeDesktopThread
                    if (thread != null) {
                        DesktopThreadScreen(
                            thread = thread,
                            messages = desktopMessages,
                            loading = loadingDesktopThread,
                            continuing = continuingDesktopThread,
                            engine = engine,
                            client = client,
                            cache = cache,
                            authToken = config.authToken,
                            onOpenDrawer = { screen = ActiveScreen.INBOX },
                            onRefresh = { openDesktopThread(thread) },
                            onContinueInRjnish = {
                                if (engine.online && !continuingDesktopThread) {
                                    continuingDesktopThread = true
                                    scope.launch {
                                        try {
                                            val (newChat, seededMsgs) = client.continueDesktopThread(
                                                engine.activeBaseUrl,
                                                config.authToken,
                                                thread.id
                                            )
                                            chats = listOf(newChat) + chats.filter { it.id != newChat.id }
                                            messagesByChat = messagesByChat + (newChat.id to seededMsgs)
                                            activeChatId = newChat.id
                                            screen = ActiveScreen.CHAT
                                            persistCache(c = chats, m = messagesByChat)
                                            Toast.makeText(context, "Continued in rjnish", Toast.LENGTH_SHORT).show()
                                        } catch (e: Exception) {
                                            Toast.makeText(context, "Continue failed: ${e.message}", Toast.LENGTH_LONG).show()
                                        } finally {
                                            continuingDesktopThread = false
                                        }
                                    }
                                }
                            }
                        )
                    } else {
                        screen = ActiveScreen.INBOX
                    }
                }

                ActiveScreen.CHAT -> BotChatView(
                    activityDock = activityDock,
                    chat = activeChat,
                    bot = activeBot,
                    engine = engine,
                    client = client,
                    cache = cache,
                    authToken = config.authToken,
                    models = models,
                    defaultModel = defaultModel,
                    skills = skills,
                    messages = remember(messagesByChat[activeChat.id], streamingChatId == activeChat.id) {
                        lol.bestai.rjnish.data.visibleTurns(messagesByChat[activeChat.id].orEmpty(), streamingChatId == activeChat.id)
                    },
                    onRetry = {
                        val history = messagesByChat[activeChat.id].orEmpty()
                        val last = history.lastOrNull()
                        val prompt = history.lastOrNull { it.role == "user" }
                        if (prompt != null && last != null && engine.online &&
                            (last.status == "error" || last.role == "user")) {
                            sendChat(activeChat.id, prompt.content, last.id)
                        }
                    },
                    streamingText = { if (streamingChatId == activeChat.id) streamingText else "" },
                    streamingSteps = if (streamingChatId == activeChat.id) streamingSteps else emptyList(),
                    isStreaming = streamingChatId == activeChat.id,
                    retrying = retryingChatId == activeChat.id,
                    streamingStartedAtMs = streamingStartedAtByChat[activeChat.id] ?: activeChat.liveStartedAtMs,
                    queuedMessages = queuedByChat[activeChat.id] ?: emptyList(),
                    pendingAttachments = pendingAttachments,
                    uploadingCount = uploadingCount,
                    briefs = briefs,
                    chatCount = chats.size,
                    dotEmoji = if (activeBot.isMain) mainDotEmoji else activeBot.avatar,
                    dotColorHex = if (activeBot.isMain) mainDotColorHex else activeBot.accentColor,
                    onOpenDrawer = { screen = ActiveScreen.INBOX },
                    onNewChat = { startNewChat(activeBot.id) },
                    onCustomizeDot = { customizingBot = activeBot },
                    onOpenProjectPicker = { openProjectPicker() },
                    onOpenSwarm = { showSwarmSheet = true },
                    onOpenModelPicker = { showModelPicker = true },
                    onToggleStar = {
                        if (activeChat.id.isNotBlank() && engine.online) {
                            val nextStar = !activeChat.starred
                            chats = chats.map { if (it.id == activeChat.id) it.copy(starred = nextStar) else it }
                                .sortedByDescending { it.starred }
                            persistCache(c = chats)
                            scope.launch {
                                try {
                                    client.updateChat(engine.activeBaseUrl, config.authToken, activeChat.id, starred = nextStar)
                                } catch (_: Exception) {
                                    chats = try { client.listChats(engine.activeBaseUrl, config.authToken) } catch (_: Exception) { chats }
                                }
                            }
                        }
                    },
                    onRenameChat = { newTitle ->
                        if (activeChat.id.isNotBlank() && engine.online) {
                            chats = chats.map { if (it.id == activeChat.id) it.copy(title = newTitle, sourceTitle = newTitle) else it }
                            persistCache(c = chats)
                            scope.launch {
                                try {
                                    client.updateChat(engine.activeBaseUrl, config.authToken, activeChat.id, title = newTitle)
                                } catch (_: Exception) {
                                    chats = try { client.listChats(engine.activeBaseUrl, config.authToken) } catch (_: Exception) { chats }
                                }
                            }
                        }
                    },
                    onDeleteChat = {
                        val delId = activeChat.id
                        if (delId.isNotBlank() && engine.online) {
                            if (streamingChatId == delId) {
                                streamJob?.cancel()
                                streamingChatId = null
                                streamingText = ""
                                streamingSteps.clear()
                            }
                            queuedByChat = queuedByChat - delId
                            streamingStartedAtByChat = streamingStartedAtByChat - delId
                            messagesByChat = messagesByChat - delId
                            scope.launch {
                                try {
                                    client.deleteChat(engine.activeBaseUrl, config.authToken, delId)
                                    val remaining = client.listChats(engine.activeBaseUrl, config.authToken)
                                    if (remaining.isEmpty()) {
                                        val fresh = client.createChat(engine.activeBaseUrl, config.authToken, "main")
                                        chats = listOf(fresh)
                                        activeChatId = fresh.id
                                    } else {
                                        chats = remaining
                                        activeChatId = remaining.first().id
                                        loadChatMessages(activeChatId, engine.activeBaseUrl)
                                    }
                                    persistCache(c = chats, m = messagesByChat)
                                } catch (_: Exception) {
                                }
                            }
                        }
                    },
                    onSend = { text ->
                        if (activeChat.id.isBlank()) {
                            val snap = lastSentAttachments
                            lastSentAttachments = emptyList()
                            scope.launch {
                                try {
                                    val base = if (engine.online && engine.activeBaseUrl.isNotBlank()) {
                                        engine.activeBaseUrl
                                    } else {
                                        val probed = client.detectEngine(config)
                                        engine = probed
                                        if (!probed.online) throw IllegalStateException("Offline")
                                        probed.activeBaseUrl
                                    }
                                    val created = client.createChat(base, config.authToken, activeBot.id)
                                    chats = listOf(created) + chats
                                    activeChatId = created.id
                                    lastSentAttachments = snap
                                    sendChat(created.id, text)
                                } catch (_: Exception) {
                                    restoreUnsentDraft(text, snap)
                                }
                            }
                        } else {
                            sendChat(activeChat.id, text)
                        }
                    },
                    onRegenerate = {
                        val lastUserPrompt = (messagesByChat[activeChat.id] ?: emptyList())
                            .lastOrNull { it.role == "user" }?.content
                        if (!lastUserPrompt.isNullOrBlank() && activeChat.id.isNotBlank() && engine.online) {
                            sendChat(activeChat.id, lastUserPrompt)
                        }
                    },
                    onQueueMessage = { text -> enqueueChatMessage(activeChat.id, text) },
                    onRemoveQueued = { qid -> removeQueuedChatMessage(activeChat.id, qid) },
                    onSteerMessage = { text -> steerChatMessage(activeChat.id, text) },
                    onCancel = { cancelActive(activeChat.id) },
                    onOpenDetails = { openBotDetails(activeBot) },
                    onAttachFiles = { filePickerLauncher.launch(arrayOf("*/*")) },
                    onPickPhotos = {
                        photoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                        )
                    },
                    onTakePhoto = { launchCameraSnap() },
                    onPasteUris = { uris -> uploadUrisToLinux(uris, fastCompressImages = true) },
                    onRemoveAttachment = { key ->
                        pendingAttachments = pendingAttachments.filter { it.localId != key && it.path != key }
                    },
                    onClearAttachments = {
                        lastSentAttachments = pendingAttachments.filterNot { it.isUploading }
                        pendingAttachments = pendingAttachments.filter { it.isUploading }
                    },
                    onVoiceInput = { launchVoice() },
                    voiceDraft = voiceDraft,
                    onVoiceDraftConsumed = { voiceDraft = null },
                    sharedDraft = incomingSharedText,
                    onSharedDraftConsumed = {
                        screen = ActiveScreen.CHAT
                        onIncomingSharedTextConsumed()
                    },
                    restoredDraft = restoredDraft,
                    onRestoredDraftConsumed = { restoredDraft = null },
                    noticeBanner = noticeBanner,
                    onDismissNotice = { noticeBanner = null },
                    newlyCompletedMessageId = newlyCompletedMessageId,
                    onNewlyCompletedConsumed = { newlyCompletedMessageId = null },
                    onRememberMessage = { content ->
                        if (!editableMemory) Toast.makeText(context, "Memory is read-only for this chat", Toast.LENGTH_SHORT).show()
                        else if (engine.online) {
                            val cleanSnippet = lol.bestai.rjnish.data.ConversationText.masked(content)
                                .replace(Regex("""\[\[PHONE_ACTION:\{.*?\}\]\]"""), "")
                                .replace(Regex("""[#*_`>]"""), "")
                                .replace(Regex("""\s+"""), " ")
                                .trim()
                                .take(460)
                            if (cleanSnippet.isNotBlank()) {
                                scope.launch {
                                    try {
                                        client.addMemory(engine.activeBaseUrl, config.authToken, activeBot.id, cleanSnippet, "bot", activeChat.id)
                                        Toast.makeText(context, "Saved to memory", Toast.LENGTH_SHORT).show()
                                    } catch (e: Exception) {
                                        Toast.makeText(context, "Memory save failed: ${e.message}", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            }
                        }
                    },
                    onReactMessage = { messageId, emoji ->
                        val cid = activeChat.id
                        if (cid.isNotBlank()) {
                            // 0ms optimistic reaction update + background persist to Linux DB (AI gets reaction context!)
                            val cur = messagesByChat[cid] ?: emptyList()
                            val updated = messagesByChat + (cid to cur.map { m ->
                                if (m.id == messageId) m.copy(reaction = emoji) else m
                            })
                            messagesByChat = updated
                            persistCache(m = updated)
                            if (engine.online && engine.activeBaseUrl.isNotBlank() && !messageId.startsWith("local_")) {
                                scope.launch {
                                    try {
                                        client.setMessageReaction(engine.activeBaseUrl, config.authToken, messageId, emoji)
                                    } catch (_: Exception) {
                                    }
                                }
                            }
                        }
                    },
                    onRetryConnection = { scope.launch { probeAndSync() } },
                    onMarkBriefRead = { bid ->
                        scope.launch {
                            try {
                                client.markBriefRead(engine.activeBaseUrl, config.authToken, bid)
                                briefs = client.listBriefs(engine.activeBaseUrl, config.authToken)
                                persistCache(br = briefs)
                            } catch (_: Exception) {
                            }
                        }
                    },
                    onOpenCloudFallback = { screen = ActiveScreen.CLOUD }
                )
            }
        }
    }

    reviewSpeech?.let { words ->
        lol.bestai.rjnish.ui.SkyVoiceReview(words,
            retry = { reviewSpeech = null; launchVoice() },
            use = { homeDraft = (homeDraft + " " + words).trim(); reviewSpeech = null },
            dismiss = { reviewSpeech = null })
    }

    if (showSwarmSheet) {
        lol.bestai.rjnish.ui.SwarmSheet(
            current = activeChat.swarm,
            models = models,
            currentModelId = activeChat.model.ifBlank { activeBot.model },
            defaultModel = defaultModel,
            saving = savingSwarm,
            onDismiss = { showSwarmSheet = false },
            onSave = { newSwarm ->
                if (!engine.online || savingSwarm) return@SwarmSheet
                savingSwarm = true
                scope.launch {
                    try {
                        val targetId = if (activeChat.id.isBlank()) {
                            val created = client.createChat(engine.activeBaseUrl, config.authToken, activeBot.id)
                            chats = listOf(created) + chats
                            activeChatId = created.id
                            created.id
                        } else activeChat.id
                        val updated = client.updateChat(
                            baseUrl = engine.activeBaseUrl,
                            token = config.authToken,
                            chatId = targetId,
                            swarm = newSwarm
                        )
                        chats = chats.map { if (it.id == targetId) updated else it }
                        persistCache(c = chats)
                        showSwarmSheet = false
                        noticeBanner = if (updated.swarm.enabled) {
                            "Swarm active · ${updated.swarm.agents.size} agents (${updated.swarm.mode})"
                        } else {
                            "Swarm turned off · single-agent mode"
                        }
                    } catch (e: Exception) {
                        Toast.makeText(context, e.message ?: "Could not save swarm", Toast.LENGTH_SHORT).show()
                    } finally {
                        savingSwarm = false
                    }
                }
            }
        )
    }

    if (showProjectPicker) {
        ProjectWorktreeDialog(
            projects = projects,
            loading = loadingProjects,
            creating = creatingProjectChat,
            onDismiss = { showProjectPicker = false },
            onSelectProject = { proj, useWt -> startProjectChat(proj, useWt) }
        )
    }

    LaunchedEffect(quotas) { if (quotas.isNotEmpty()) lol.bestai.rjnish.ui.UsageAlarm.schedule(context, quotas) }
    if (showMemory) {
        lol.bestai.rjnish.ui.MemorySheet(activeChat, client, engine, config.authToken, { showMemory = false }) { id ->
            scope.launch {
                try {
                    chats = client.listChats(engine.activeBaseUrl, config.authToken)
                    showMemory = false
                    openChat(id)
                } catch (_: Exception) {
                    Toast.makeText(context, "Refresh chats to open the temporary chat", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }
    if (showHomePicker || showModelPicker) {
        LaunchedEffect(engine.activeBaseUrl,engine.online) {
            if(engine.online) {
                try {
                    val (catalog,default) = client.listModels(engine.activeBaseUrl,config.authToken)
                    if(catalog.isNotEmpty()) models=catalog
                    if(default.isNotBlank()) defaultModel=default
                } catch (e: CancellationException) { throw e }
                catch (_: Exception) { /* Keep the cached selection available. */ }
            }
        }
    }
    if (showHomePicker) {
        ModelSwitcherDialog(
            onSettings = { showHomePicker=false; showProfileSheet=true },
            onToggleTheme = { onSelectThemeMode(if (DuetIsDark) "light" else "dark") },
            models = models, currentModelId = homeChoice.model, defaultModel = homeDefault,
            active = homeChoice.copy(model = homeId, effort = homeEffort, fast = homeFast),
            onDismiss = { showHomePicker = false },
            onControls = { showHomePicker = false; showUsageSheet = true },
            onSelect = { id, makeDefault, effort, fast ->
                chooseHome(id, effort.orEmpty(), fast == true, persist=makeDefault)
                showHomePicker = false
                if (makeDefault) scope.launch {
                    try {
                        client.setDefaultModel(engine.activeBaseUrl, config.authToken, id)
                        defaultModel = id.ifBlank { defaultModel }
                        persistCache(dm = defaultModel)
                    } catch (_: Exception) {
                        Toast.makeText(context, "Saved on phone. Couldn’t change the Linux default.", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        )
    }
    if (showModelPicker) {
        ModelSwitcherDialog(
            onSettings = { showModelPicker=false; showProfileSheet=true },
            onToggleTheme = { onSelectThemeMode(if (DuetIsDark) "light" else "dark") },
            active = activeChat,
            onControls = { showModelPicker = false; showUsageSheet = true },
            models = models,
            currentModelId = activeChat.model,
            defaultModel = activeBot.model.ifBlank { defaultModel },
            onDismiss = { showModelPicker = false },
            onSelect = { pickedId, makeDefault, effort, fast ->
                showModelPicker = false
                scope.launch {
                    try {
                        val target = if (activeChat.id.isBlank()) {
                            client.createChat(engine.activeBaseUrl, config.authToken, botId = activeBot.id).id
                        } else activeChat.id
                        val changed = client.updateChat(engine.activeBaseUrl, config.authToken, target, model = pickedId, effort = effort, fast = fast)
                        if (effort != null && (changed.effort != effort || changed.fast != fast)) error("Update the Linux bridge for thinking and speed controls")
                        if (activeChat.id.isBlank()) activeChatId = target
                        if (makeDefault) {
                            client.setDefaultModel(engine.activeBaseUrl, config.authToken, pickedId)
                            chooseHome(pickedId,effort.orEmpty(),fast==true)
                            defaultModel = pickedId.ifBlank { defaultModel }
                        }
                        chats = client.listChats(engine.activeBaseUrl, config.authToken)
                        persistCache(c = chats, dm = defaultModel)
                        val label = models.firstOrNull { it.id == pickedId }?.label ?: "Default"
                        Toast.makeText(context, "Model: $label", Toast.LENGTH_SHORT).show()
                    } catch (e: Exception) {
                        Toast.makeText(context, "Switch failed: ${e.message}", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        )
    }

    if (showProfileSheet) {
        ProfileUsageSheet(
            modelLabel = (if(screen==ActiveScreen.CHAT) activeChat.model else homeChoice.model)
                .let { if(it.isBlank()) "Auto" else shortModelLabel(it,models,defaultModel) },
            onModels = { if(screen==ActiveScreen.CHAT) showModelPicker=true else showHomePicker=true },
            onCharacter = { customizingBot=mainBotResolved },
            engine = engine,
            quotas = quotas,
            themeMode = themeMode,
            onSelectThemeMode = onSelectThemeMode,
            onOpenUsage = {
                showUsageSheet = true
                if (engine.online && !loadingQuota) {
                    loadingQuota = true
                    scope.launch {
                        try {
                            updateUsage(engine.activeBaseUrl, refresh = false)
                        } catch (_: Exception) {
                        } finally {
                            loadingQuota = false
                        }
                    }
                }
            },
            onOpenCloud = { screen = ActiveScreen.CLOUD },
            onOpenSettings = { screen = ActiveScreen.SETTINGS },
            onDismiss = { showProfileSheet = false }
        )
    }

    if (showUsageSheet) {
        LaunchedEffect(engine.activeBaseUrl) {
            while (engine.online) {
                if (!loadingQuota) {
                    loadingQuota = true
                    try { updateUsage(engine.activeBaseUrl, refresh = true) }
                    catch (_: Exception) {} finally { loadingQuota = false }
                }
                val now = System.currentTimeMillis()/1000
                val until = quotas.map { it.resetEpoch - now }.filter { it > 0 }.minOrNull() ?: 60L
                delay((until + 2).coerceIn(5L,60L)*1000L)
            }
        }
        ModelUsageSheet(
            dashboard = {
                lol.bestai.rjnish.ui.ControlPanel(activeChat, client, engine.activeBaseUrl, config.authToken) { id ->
                    scope.launch {
                        try {
                            chats = client.listChats(engine.activeBaseUrl, config.authToken)
                            showUsageSheet = false
                            openChat(id)
                        } catch (_: Exception) { Toast.makeText(context,"Refresh chats to open the temporary chat",Toast.LENGTH_SHORT).show() }
                    }
                }
            },
            engine = engine,
            quotas = quotas,
            loadingQuota = loadingQuota,
            activeModelLabel = if (screen == ActiveScreen.INBOX) shortModelLabel(homeId, models, homeDefault)
                else shortModelLabel(activeChat.model.ifBlank { activeBot.model }, models, defaultModel),
            forNewChats = screen == ActiveScreen.INBOX,
            cursorCap = cursorCap,
            savingCursorCap = savingCursorCap,
            localStatus = localStatus,
            busyLocal = busyLocal,
            onWarmupLocal = {
                if (engine.online && !busyLocal) {
                    busyLocal = true
                    scope.launch {
                        try {
                            localStatus = client.warmupLocal(engine.activeBaseUrl, config.authToken)
                            Toast.makeText(context, "Local Qwen3.5 4B warmed up", Toast.LENGTH_SHORT).show()
                        } catch (e: Exception) {
                            Toast.makeText(context, e.message ?: "Could not start local model", Toast.LENGTH_SHORT).show()
                        } finally {
                            busyLocal = false
                        }
                    }
                }
            },
            onUnloadLocal = {
                if (engine.online && !busyLocal) {
                    busyLocal = true
                    scope.launch {
                        try {
                            localStatus = client.unloadLocal(engine.activeBaseUrl, config.authToken)
                            Toast.makeText(context, "Local Qwen3.5 4B unloaded", Toast.LENGTH_SHORT).show()
                        } catch (e: Exception) {
                            Toast.makeText(context, e.message ?: "Unload failed", Toast.LENGTH_SHORT).show()
                        } finally {
                            busyLocal = false
                        }
                    }
                }
            },
            onUpdateLocalSettings = { privacyMode, idleSec ->
                if (engine.online && !busyLocal) {
                    busyLocal = true
                    scope.launch {
                        try {
                            localStatus = client.updateLocalSettings(
                                engine.activeBaseUrl,
                                config.authToken,
                                privacyMode = privacyMode,
                                autoEscalateCloud = if (privacyMode != null) privacyMode == "local_first" else null,
                                idleUnloadSeconds = idleSec
                            )
                            Toast.makeText(context, "Local AI settings saved", Toast.LENGTH_SHORT).show()
                        } catch (e: Exception) {
                            Toast.makeText(context, e.message ?: "Could not save settings", Toast.LENGTH_SHORT).show()
                        } finally {
                            busyLocal = false
                        }
                    }
                }
            },
            onSaveCursorCap = { enabled, maxTurns, maxTokens, period ->
                if (engine.online && !savingCursorCap) {
                    savingCursorCap = true
                    scope.launch {
                        try {
                            val updated = client.setCursorCap(
                                engine.activeBaseUrl,
                                config.authToken,
                                enabled = enabled,
                                maxTurns = maxTurns,
                                maxTokens = maxTokens,
                                period = period
                            )
                            cursorCap = updated
                            runCatching { updateUsage(engine.activeBaseUrl, refresh = false) }
                            Toast.makeText(
                                context,
                                if (updated.enabled) "Cursor usage cap saved" else "Cursor usage cap disabled",
                                Toast.LENGTH_SHORT
                            ).show()
                        } catch (e: Exception) {
                            Toast.makeText(context, e.message ?: "Failed to save Cursor cap", Toast.LENGTH_SHORT).show()
                        } finally {
                            savingCursorCap = false
                        }
                    }
                }
            },
            onOpenModelPicker = {
                showUsageSheet = false
                if (screen == ActiveScreen.INBOX) showHomePicker = true else showModelPicker = true
            },
            onRefreshQuota = {
                if (engine.online && !loadingQuota) {
                    loadingQuota = true
                    scope.launch {
                        try {
                            updateUsage(engine.activeBaseUrl, refresh = true)
                        } catch (_: Exception) {
                        } finally {
                            loadingQuota = false
                        }
                    }
                }
            },
            onDismiss = { showUsageSheet = false }
        )
    }

    customizingBot?.let { targetBot ->
        val initEmoji = if (targetBot.isMain) mainDotEmoji.ifBlank { targetBot.avatar } else targetBot.avatar
        val initColor = if (targetBot.isMain) mainDotColorHex.ifBlank { targetBot.accentColor } else targetBot.accentColor
        DotCustomizerDialog(
            dotName = targetBot.name,
            currentEmoji = initEmoji,
            currentColorHex = initColor,
            onDismiss = { customizingBot = null },
            onSave = { pickedEmoji, pickedHex ->
                customizingBot = null
                if (targetBot.isMain) {
                    mainDotEmoji = pickedEmoji
                    mainDotColorHex = pickedHex
                    prefs.saveDotEmoji("main", pickedEmoji)
                    prefs.saveDotColorHex("main", pickedHex)
                }
                bots = bots.map {
                    if (it.id == targetBot.id) it.copy(avatar = pickedEmoji, accentColor = pickedHex) else it
                }
                chats = chats.map {
                    if (it.botId == targetBot.id) it.copy(botAvatar = pickedEmoji, botColor = pickedHex) else it
                }
                persistCache(b = bots, c = chats)
                if (engine.online && engine.activeBaseUrl.isNotBlank()) {
                    scope.launch {
                        try {
                            client.updateBot(
                                engine.activeBaseUrl,
                                config.authToken,
                                targetBot.id,
                                targetBot.name,
                                targetBot.role,
                                pickedEmoji,
                                pickedHex,
                                targetBot.systemPrompt,
                                targetBot.model,
                                targetBot.skills
                            )
                        } catch (_: Exception) {
                        }
                    }
                }
            }
        )
    }

    if (showCreateBot) {
        CreateBotDialog(
            availableSkills = skills,
            onDismiss = { showCreateBot = false },
            onCreate = { name, role, avatar, color, prompt, model, pickedSkills ->
                showCreateBot = false
                scope.launch {
                    try {
                        val (_, newChat) = client.createBot(
                            engine.activeBaseUrl,
                            config.authToken,
                            name,
                            role,
                            avatar,
                            color,
                            prompt,
                            model,
                            pickedSkills
                        )
                        bots = client.listBots(engine.activeBaseUrl, config.authToken)
                        chats = client.listChats(engine.activeBaseUrl, config.authToken)
                        if (newChat != null) {
                            activeChatId = newChat.id
                            screen = ActiveScreen.CHAT
                        }
                        persistCache(b = bots, c = chats)
                    } catch (e: Exception) {
                        Toast.makeText(context, "Create failed: ${e.message}", Toast.LENGTH_LONG).show()
                    }
                }
            }
        )
    }

    detailsBot?.let { bot ->
        BotDetailsDialog(
            initialTab = detailTab,
            canClearChat = screen == ActiveScreen.CHAT && activeChat.botId == bot.id,
            bot = bot,
            availableSkills = skills,
            memories = detailsMemories,
            editable = editableMemory && bot.id == activeChat.botId,
            routines = detailsRoutines,
            onDismiss = { detailsBot = null },
            onSavePersona = { n, r, p, m, s ->
                scope.launch {
                    try {
                        val updated = client.updateBot(engine.activeBaseUrl, config.authToken, bot.id, n, r, bot.avatar, bot.accentColor, p, m, s)
                        bots = client.listBots(engine.activeBaseUrl, config.authToken)
                        persistCache(b = bots)
                        detailsBot = updated
                        Toast.makeText(context, "Saved", Toast.LENGTH_SHORT).show()
                    } catch (e: Exception) {
                        Toast.makeText(context, e.message, Toast.LENGTH_SHORT).show()
                    }
                }
            },
            onAddMemory = { content, memScope ->
                scope.launch {
                    try {
                        client.addMemory(engine.activeBaseUrl, config.authToken, bot.id, content, memScope, activeChat.id)
                        client.listMemories(engine.activeBaseUrl, config.authToken, bot.id).let { if (detailsBot?.id == bot.id) detailsMemories = it }
                    } catch (_: Exception) {
                    }
                }
            },
            onDeleteMemory = { memId ->
                scope.launch {
                    try {
                        client.deleteMemory(engine.activeBaseUrl, config.authToken, memId, activeChat.id)
                        client.listMemories(engine.activeBaseUrl, config.authToken, bot.id).let { if (detailsBot?.id == bot.id) detailsMemories = it }
                    } catch (_: Exception) {
                    }
                }
            },
            onCreateRoutine = { rName, rPrompt, rCron ->
                scope.launch {
                    try {
                        client.createRoutine(engine.activeBaseUrl, config.authToken, bot.id, rName, rPrompt, rCron)
                        client.listRoutines(engine.activeBaseUrl, config.authToken, bot.id).let { if (detailsBot?.id == bot.id) detailsRoutines = it }
                    } catch (e: Exception) {
                        Toast.makeText(context, "Could not save routine. Check the schedule and connection.", Toast.LENGTH_LONG).show()
                    }
                }
            },
            onToggleRoutine = { rid, enabled ->
                scope.launch {
                    try {
                        client.toggleRoutine(engine.activeBaseUrl, config.authToken, rid, enabled)
                        client.listRoutines(engine.activeBaseUrl, config.authToken, bot.id).let { if (detailsBot?.id == bot.id) detailsRoutines = it }
                    } catch (_: Exception) {
                    }
                }
            },
            onDeleteRoutine = { rid ->
                scope.launch {
                    try {
                        client.deleteRoutine(engine.activeBaseUrl, config.authToken, rid)
                        client.listRoutines(engine.activeBaseUrl, config.authToken, bot.id).let { if (detailsBot?.id == bot.id) detailsRoutines = it }
                    } catch (_: Exception) {
                    }
                }
            },
            onRunRoutineNow = { rid ->
                Toast.makeText(context, "Running on Linux…", Toast.LENGTH_SHORT).show()
                scope.launch {
                    try {
                        client.runRoutineNow(engine.activeBaseUrl, config.authToken, rid)
                        briefs = client.listBriefs(engine.activeBaseUrl, config.authToken)
                        persistCache(br = briefs)
                        Toast.makeText(context, "Brief ready", Toast.LENGTH_SHORT).show()
                    } catch (e: Exception) {
                        Toast.makeText(context, e.message, Toast.LENGTH_SHORT).show()
                    }
                }
            },
            onDeleteBot = {
                scope.launch {
                    try {
                        client.deleteBot(engine.activeBaseUrl, config.authToken, bot.id)
                        detailsBot = null
                        bots = client.listBots(engine.activeBaseUrl, config.authToken)
                        chats = client.listChats(engine.activeBaseUrl, config.authToken)
                        persistCache(b = bots, c = chats)
                    } catch (_: Exception) {
                    }
                }
            },
            onClearChat = {
                scope.launch {
                    try {
                        if (activeChat.id.isNotBlank()) {
                            client.clearChatMessages(engine.activeBaseUrl, config.authToken, activeChat.id)
                            messagesByChat = messagesByChat + (activeChat.id to emptyList())
                            chats = client.listChats(engine.activeBaseUrl, config.authToken)
                            persistCache(c = chats, m = messagesByChat)
                        }
                        Toast.makeText(context, "Chat cleared", Toast.LENGTH_SHORT).show()
                    } catch (_: Exception) {
                    }
                }
            }
        )
    }
}

