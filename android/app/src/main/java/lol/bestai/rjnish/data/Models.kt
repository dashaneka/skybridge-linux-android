package lol.bestai.rjnish.data



data class ConnectionConfig(
    val cloudflareUrl: String = "",
    val tailscaleUrl: String = "",
    val lanUrl: String = "",
    val authToken: String = ""
)

data class EngineStatus(
    val online: Boolean = false,
    val activeBaseUrl: String = "",
    val routeLabel: String = "Offline",
    val hostname: String = "linux",
    val agyVersion: String = "",
    val checking: Boolean = true,
    val batteryPct: Int? = null,
    val batteryCharging: Boolean = false,
    val localLlmAvailable: Boolean = false,
    val localLlmState: String = "",
    val localLlmRamMb: Int = 0
)

data class ModelOption(
    val id: String,
    val label: String,
    val efforts: List<String> = emptyList(),
    val fastAvailable: Boolean = false,
    val defaultEffort: String = "medium",
    val subtitle: String = "",
    val badge: String = "",
    val available: Boolean = true
)

data class LocalLlmStatus(
    val available: Boolean = false,
    val enabled: Boolean = true,
    val running: Boolean = false,
    val warm: Boolean = false,
    val state: String = "standby",
    val reason: String = "",
    val modelLabel: String = "Local — Qwen3.5 4B",
    val serverRamMb: Int = 0,
    val systemRamAvailableMb: Int = 0,
    val cpuEstPct: Double = 0.0,
    val ctxSize: Int = 2048,
    val threads: Int = 6,
    val idleUnloadSeconds: Int = 600,
    val privacyMode: String = "local_first",
    val autoEscalateCloud: Boolean = true
)

data class QuotaItem(
    val family: String,
    val window: String,
    val label: String,
    val remainingPct: Int,
    val resetAt: String = "",
    val resetEpoch: Long = 0L
)

data class CursorCapConfig(
    val enabled: Boolean = false,
    val maxTurns: Int = 0,
    val maxTokens: Int = 0,
    val period: String = "monthly",
    val usedTurns: Int = 0,
    val usedTokens: Int = 0,
    val remainingPct: Int = 100,
    val exceeded: Boolean = false,
    val resetAt: String = "",
    val resetEpoch: Long = 0L,
    val signedIn: Boolean = false,
    val installed: Boolean = true
)

data class BotItem(
    val id: String,
    val name: String,
    val role: String,
    val avatar: String,
    val accentColor: String,
    val systemPrompt: String,
    val model: String,
    val workspace: String,
    val skills: List<String>,
    val isMain: Boolean,
    val isRunning: Boolean,
    val lastMessage: String? = null,
    val lastMessageAt: String? = null
)

data class SwarmAgentSpec(
    val id: String = "",
    val name: String = "",
    val model: String = "",
    val role: String = "",
    val effort: String = "",
    val fast: Boolean = false
)

data class SwarmConfig(
    val enabled: Boolean = false,
    val mode: String = "debate",
    val rounds: Int = 2,
    val agents: List<SwarmAgentSpec> = emptyList(),
    val moderatorId: String = ""
)

data class ChatItem(
    val id: String,
    val botId: String,
    val title: String,
    val model: String = "",
    val effort: String = "",
    val fast: Boolean = false,
    val temporary: Boolean = false,
    val liveStep: String = "",
    val liveStartedAtMs: Long = 0L,
    val starred: Boolean = false,
    val isRunning: Boolean = false,
    val queuedCount: Int = 0,
    val workspace: String = "",
    val worktreePath: String = "",
    val gitBranch: String = "",
    val botName: String = "rjnish",
    val botAvatar: String = "✦",
    val botColor: String = "#D6684E",
    val lastMessage: String? = null,
    val messageCount: Int = 0,
    val updatedAt: String = "",
    val sourceTitle: String = "",
    val swarm: SwarmConfig = SwarmConfig()
) {
    val projectName: String
        get() = workspace.trimEnd('/').substringAfterLast('/').ifBlank { "" }
}

data class ProjectItem(
    val name: String,
    val path: String,
    val group: String = "",
    val isGit: Boolean = false,
    val branch: String = "",
    val dirty: Boolean = false
)

data class QueuedMessage(
    val id: String,
    val message: String,
    val model: String? = null
)

data class DesktopThreadItem(
    val id: String,
    val title: String,
    val model: String = "",
    val turnCount: Int = 0,
    val artifactCount: Int = 0,
    val updatedAt: String = ""
)

data class ChatMessage(
    val id: String,
    val botId: String,
    val chatId: String = "",
    val role: String,
    val content: String,
    val steps: List<String> = emptyList(),
    val durationSeconds: Double? = null,
    val status: String = "done",
    val reaction: String = "",
    val modelUsed: String = "",
    val createdAt: String = ""
)

data class MemoryItem(
    val id: String,
    val botId: String,
    val content: String,
    val createdAt: String
)

data class RoutineItem(
    val id: String,
    val botId: String,
    val name: String,
    val prompt: String,
    val cron: String,
    val timezone: String,
    val enabled: Boolean,
    val lastRunAt: String? = null,
    val lastSummary: String? = null
)

data class BriefItem(
    val id: String,
    val botId: String,
    val botName: String,
    val botAvatar: String,
    val botColor: String,
    val title: String,
    val body: String,
    val isRead: Boolean,
    val createdAt: String
)

data class SkillItem(
    val name: String,
    val description: String
)

data class ActiveJobSnapshot(
    val running: Boolean,
    val text: String = "",
    val steps: List<String> = emptyList(),
    val startedAtMs: Long = 0L,
    val queued: List<QueuedMessage> = emptyList()
)

data class ChatSyncResult(
    val incremental: Boolean,
    val messages: List<ChatMessage>,
    val totalCount: Int,
    val active: ActiveJobSnapshot
)

sealed class GlobalAppEvent {
    data class JobStarted(val chatId: String, val startedAtMs: Long, val userMessage: ChatMessage?) : GlobalAppEvent()
    data class MessageDone(val chatId: String, val message: ChatMessage, val isRunning: Boolean = false) : GlobalAppEvent()
    data class JobStopped(val chatId: String) : GlobalAppEvent()
    data class MessageReaction(val chatId: String, val messageId: String, val reaction: String) : GlobalAppEvent()
}

data class UploadedFile(
    val name: String,
    val path: String,
    val size: Long,
    val mime: String,
    val localId: String = path,
    val isUploading: Boolean = false,
    val localPreviewPath: String = ""
)

data class MediaRef(
    val displayName: String,
    val source: String,
    val isImage: Boolean,
    val ext: String
)

data class FileMeta(
    val path: String,
    val name: String,
    val isDir: Boolean,
    val size: Long,
    val sizeHuman: String,
    val ext: String
)

data class DirectoryEntry(
    val name: String,
    val path: String,
    val isDir: Boolean,
    val size: Long,
    val sizeHuman: String,
    val ext: String
)

data class DirectoryListing(
    val path: String,
    val name: String,
    val parent: String,
    val entries: List<DirectoryEntry>
)

sealed class StreamEvent {
    data class Status(val text: String, val startedAtMs: Long = 0L) : StreamEvent()
    data class Step(val label: String) : StreamEvent()
    data class Delta(val text: String) : StreamEvent()
    data class Done(val message: ChatMessage) : StreamEvent()
    data class Error(val message: String) : StreamEvent()
    data object Idle : StreamEvent()
}

data class LiveJob(val id: String, val step: String, val helpers: Map<String, String>)
data class LiveWork(val jobs: Map<String, LiveJob> = emptyMap(), val downloads: Map<String, Int> = emptyMap())
data class LaptopFile(val ref: MediaRef, val size: Long, val chat: String)
