package lol.bestai.rjnish

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import lol.bestai.rjnish.data.RjnishClient
import lol.bestai.rjnish.ui.NotificationHelper
import java.util.concurrent.ConcurrentHashMap

/**
 * Lightweight Foreground Service that runs ONLY while one or more Linux agent jobs are active,
 * preventing Samsung One UI from freezing background network monitoring and ensuring reliable
 * heads-up completion notifications across ALL chats when you switch to another app.
 * Automatically stops itself the moment all tasks finish (zero idle battery usage).
 */
class AgentMonitorService : Service() {
    companion object {
        private const val EXTRA_BASE_URL = "base_url"
        private const val EXTRA_TOKEN = "token"
        private const val EXTRA_CHAT_ID = "chat_id"
        private const val EXTRA_CHAT_TITLE = "chat_title"
        private const val EXTRA_UPLOAD_COUNT = "upload_count"

        @Volatile
        var isAppVisible: Boolean = true

        @Volatile
        var activeVisibleChatId: String = ""

        @Volatile
        private var isServiceRunning: Boolean = false

        fun watchChat(context: Context, baseUrl: String, token: String, chatId: String, chatTitle: String, newTask: Boolean = false, startedAt: Long = 0L) {
            if (baseUrl.isBlank() || token.isBlank() || chatId.isBlank()) return
            if (!NotificationHelper.canPost(context)) return
            val intent = Intent(context.applicationContext, AgentMonitorService::class.java).apply {
                putExtra(EXTRA_BASE_URL, baseUrl)
                putExtra(EXTRA_TOKEN, token)
                putExtra(EXTRA_CHAT_ID, chatId)
                putExtra(EXTRA_CHAT_TITLE, chatTitle)
                putExtra("newTask", newTask)
                putExtra("startedAt", startedAt)
            }
            try {
                ContextCompat.startForegroundService(context.applicationContext, intent)
            } catch (_: Exception) {
            }
        }

        /**
         * Keeps the foreground dataSync service active while files/videos are uploading so
         * Samsung One UI NEVER freezes background DNS or sockets when switching to another app.
         */
        fun setUploadingCount(context: Context, count: Int) {
            val safe = count.coerceAtLeast(0)
            if (safe == 0 && !isServiceRunning) return
            if (!NotificationHelper.canPost(context)) return
            val intent = Intent(context.applicationContext, AgentMonitorService::class.java).apply {
                putExtra(EXTRA_UPLOAD_COUNT, safe)
            }
            try {
                if (isServiceRunning) {
                    context.applicationContext.startService(intent)
                } else {
                    ContextCompat.startForegroundService(context.applicationContext, intent)
                }
            } catch (_: Exception) {
            }
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val client = RjnishClient()
    private val clocks by lazy { getSharedPreferences("active_task_times", MODE_PRIVATE) }
    @Synchronized private fun track(id: String, serverStart: Long = 0L, newTask: Boolean = false) {
        val now = System.currentTimeMillis()
        val previous = watchedChats[id] ?: clocks.getLong(id, 0L)
        val start = when {
            serverStart > 0L -> serverStart.coerceAtMost(now)
            newTask || previous !in 1L..now -> now
            else -> previous
        }
        if (watchedChats.put(id, start) != start) clocks.edit().putLong(id, start).apply()
    }
    private val watchedChats = ConcurrentHashMap<String, Long>() // chatId -> startedAtMs
    private val chatTitles = ConcurrentHashMap<String, String>()
    private var baseUrl: String = ""
    private var authToken: String = ""
    @Volatile
    private var activeUploadCount: Int = 0
    @Volatile
    private var lastStartId: Int = -1
    private val serviceLock = Any()
    private var pollJob: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onTimeout(startId: Int, fgsType: Int) {
        // Required on Android 15+ (targetSdk >= 35) for dataSync foreground services
        isServiceRunning = false
        pollJob?.cancel()
        try {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } catch (_: Exception) {
        }
        stopSelf(startId)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        synchronized(serviceLock) {
            lastStartId = startId
            isServiceRunning = true
        }
        val url = intent?.getStringExtra(EXTRA_BASE_URL).orEmpty()
        val tok = intent?.getStringExtra(EXTRA_TOKEN).orEmpty()
        val cid = intent?.getStringExtra(EXTRA_CHAT_ID).orEmpty()
        val title = intent?.getStringExtra(EXTRA_CHAT_TITLE).orEmpty()

        if (url.isNotBlank()) baseUrl = url
        if (tok.isNotBlank()) authToken = tok
        if (cid.isNotBlank()) {
            track(cid, intent?.getLongExtra("startedAt", 0L) ?: 0L,
                intent?.getBooleanExtra("newTask", false) == true)
            if (title.isNotBlank()) chatTitles[cid] = title
        }
        if (intent?.hasExtra(EXTRA_UPLOAD_COUNT) == true) {
            activeUploadCount = intent.getIntExtra(EXTRA_UPLOAD_COUNT, 0).coerceAtLeast(0)
        }

        val notifTitle: String?
        val notifLabel: String
        if (activeUploadCount > 0 && watchedChats.isEmpty()) {
            notifTitle = "rjnish · Uploading"
            notifLabel = if (activeUploadCount == 1) {
                "Uploading 1 file to Linux…"
            } else {
                "Uploading $activeUploadCount files to Linux…"
            }
        } else if (activeUploadCount > 0) {
            notifTitle = "rjnish · Working & uploading"
            notifLabel = "Uploading $activeUploadCount file(s) · ${watchedChats.size} task(s) running"
        } else {
            notifTitle = null
            notifLabel = chatTitles[cid].orEmpty().ifBlank { "Working on Linux…" }
        }

        val notif = NotificationHelper.buildOngoingNotification(
            this,
            activeCount = maxOf(1, watchedChats.size),
            label = notifLabel,
            titleOverride = notifTitle,
            startedAtMs = watchedChats.values.minOrNull() ?: 0L
        )
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NotificationHelper.ONGOING_NOTIF_ID,
                    notif,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
                )
            } else {
                startForeground(NotificationHelper.ONGOING_NOTIF_ID, notif)
            }
        } catch (_: Exception) {
            isServiceRunning = false
            stopSelf(startId)
            return START_NOT_STICKY
        }

        synchronized(serviceLock) {
            if (watchedChats.isEmpty() && activeUploadCount == 0) {
                isServiceRunning = false
                try {
                    stopForeground(STOP_FOREGROUND_REMOVE)
                } catch (_: Exception) {
                }
                stopSelf(startId)
                return START_NOT_STICKY
            }
            ensurePollingLocked()
        }
        return START_NOT_STICKY
    }

    private fun ensurePollingLocked() {
        if (pollJob?.isActive == true) return
        pollJob = scope.launch {
            var consecutiveErrors = 0
            while (isActive) {
                if (watchedChats.isEmpty() && activeUploadCount == 0) break
                delay(3_000)
                if (watchedChats.isEmpty()) {
                    consecutiveErrors = 0
                    continue
                }
                if (baseUrl.isBlank() || authToken.isBlank()) {
                    if (activeUploadCount > 0) continue else break
                }
                try {
                    val allChats = client.listChats(baseUrl, authToken)
                    consecutiveErrors = 0
                    val chatById = allChats.associateBy { it.id }

                    // Also pick up any OTHER chat currently running on Linux!
                    allChats.filter { it.isRunning }.forEach { runningChat ->
                        track(runningChat.id, runningChat.liveStartedAtMs)
                        if (runningChat.title.isNotBlank()) chatTitles[runningChat.id] = runningChat.title
                    }

                    val now = System.currentTimeMillis()
                    val running = allChats.filter { it.isRunning }.minByOrNull { watchedChats[it.id] ?: Long.MAX_VALUE }
                    if (running != null && activeUploadCount == 0) {
                        val stage = running.liveStep.ifBlank { "Working" }
                        val notification = NotificationHelper.buildOngoingNotification(applicationContext,
                            watchedChats.size, stage, running.title, watchedChats[running.id] ?: now)
                        getSystemService(android.app.NotificationManager::class.java).notify(NotificationHelper.ONGOING_NOTIF_ID, notification)
                    }
                    val finishedIds = mutableListOf<String>()
                    for ((cid, startedAt) in watchedChats) {
                        val serverChat = chatById[cid]
                        if (serverChat != null && serverChat.title.isNotBlank()) {
                            chatTitles[cid] = serverChat.title
                        }
                        val isStillRunning = serverChat?.isRunning == true
                        // Wait at least 3.5s after launch so server has registered the active job
                        if (!isStillRunning && (now - startedAt > 3_500)) {
                            finishedIds.add(cid)
                        }
                    }

                    for (cid in finishedIds) {
                        val watchedAt = watchedChats.remove(cid) ?: continue
                        clocks.edit().remove(cid).apply()
                        val shouldNotify = !isAppVisible || activeVisibleChatId != cid
                        if (shouldNotify) {
                            val title = chatTitles[cid] ?: chatById[cid]?.title ?: "rjnish"
                            val latestMsg = try {
                                client.listChatMessages(baseUrl, authToken, cid).lastOrNull()
                            } catch (_: Exception) {
                                null
                            }
                            // Only fire "Done" if an assistant reply actually landed as the latest message!
                            // Allow up to 120s of phone/laptop clock skew while filtering out old stopped jobs.
                            val msgMs = latestMsg?.let { lol.bestai.rjnish.ui.parseIsoEpochMs(it.createdAt) } ?: 0L
                            if (latestMsg != null && latestMsg.role != "user" && (msgMs <= 0L || msgMs >= watchedAt - 120_000L)) {
                                NotificationHelper.notifyResult(applicationContext, cid, title, latestMsg)
                            }
                        }
                    }
                } catch (_: Exception) {
                    consecutiveErrors++
                    if (consecutiveErrors >= 20 && activeUploadCount == 0) break
                }
            }
            synchronized(serviceLock) {
                pollJob = null
                if (watchedChats.isNotEmpty() || activeUploadCount > 0) {
                    ensurePollingLocked()
                } else {
                    isServiceRunning = false
                    try {
                        stopForeground(STOP_FOREGROUND_REMOVE)
                    } catch (_: Exception) {
                    }
                    stopSelf(lastStartId)
                }
            }
        }
    }

    override fun onDestroy() {
        isServiceRunning = false
        pollJob?.cancel()
        scope.cancel()
        super.onDestroy()
    }
}
