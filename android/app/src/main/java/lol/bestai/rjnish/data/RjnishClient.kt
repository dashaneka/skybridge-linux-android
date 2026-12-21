package lol.bestai.rjnish.data

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

class DirectoryPathException(val path: String) : Exception("Path is a directory")

class RjnishClient {
    companion object {
        @Volatile private var instance: RjnishClient? = null
        val shared: RjnishClient get() = synchronized(this) { instance ?: RjnishClient().also { instance=it } }
        fun reset() = synchronized(this) { instance=null }
    }

    // Shared HTTP/2 connection pool + high-concurrency per-host dispatchers so active SSE streams
    // NEVER starve /health, /api/chats, or parallel prompts in new chats!
    private val sharedPool = ConnectionPool(16, 5, TimeUnit.MINUTES)

    private fun highConcurrencyDispatcher(): Dispatcher = Dispatcher().apply {
        maxRequests = 64
        maxRequestsPerHost = 32
    }

    private val probeClient = BridgeLink.builder()
        .dispatcher(highConcurrencyDispatcher())
        .connectionPool(sharedPool)
        .connectTimeout(3000, TimeUnit.MILLISECONDS)
        .readTimeout(3500, TimeUnit.MILLISECONDS)
        .retryOnConnectionFailure(true)
        .build()

    private val apiClient = BridgeLink.builder()
        .dispatcher(highConcurrencyDispatcher())
        .connectionPool(sharedPool)
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(180, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .pingInterval(25, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    private val uploadClient = apiClient.newBuilder()
        .writeTimeout(70, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    private val streamClient = BridgeLink.builder()
        .dispatcher(highConcurrencyDispatcher())
        .connectionPool(sharedPool)
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .pingInterval(25, TimeUnit.SECONDS)
        .build()

    private val jsonType = "application/json; charset=utf-8".toMediaType()

    suspend fun detectEngine(config: ConnectionConfig): EngineStatus = withContext(Dispatchers.IO) {
        // Race LAN, Tailscale, and Cloudflare in parallel — first 200 OK wins immediately (~12ms LAN / ~150ms 5G)!
        val candidates = listOf(
            "LAN" to config.lanUrl.trim().trimEnd('/'),
            "Tailscale" to config.tailscaleUrl.trim().trimEnd('/'),
            "Cloudflare" to config.cloudflareUrl.trim().trimEnd('/')
        ).filter { it.second.isNotBlank() }

        if (candidates.isEmpty()) {
            return@withContext EngineStatus(online = false, routeLabel = "Offline", checking = false)
        }

        coroutineScope {
            val winner = CompletableDeferred<EngineStatus>()
            val remaining = java.util.concurrent.atomic.AtomicInteger(candidates.size)
            val activeCalls = java.util.Collections.synchronizedList(mutableListOf<Call>())
            val authFailed = java.util.concurrent.atomic.AtomicBoolean(false)
            val lockedOut = java.util.concurrent.atomic.AtomicBoolean(false)
            val jobs = candidates.map { (label, base) ->
                launch {
                    try {
                        val reqBuilder = Request.Builder().url("$base/health").get()
                        if (config.authToken.isNotBlank()) {
                            reqBuilder.header("Authorization", "Bearer ${config.authToken}")
                        }
                        val call = probeClient.newCall(reqBuilder.build())
                        activeCalls.add(call)
                        call.execute().use { resp ->
                            if (resp.code == 401) {
                                authFailed.set(true)
                            } else if (resp.code == 429) {
                                lockedOut.set(true)
                            } else if (resp.isSuccessful) {
                                val body = resp.body?.string().orEmpty()
                                val json = JSONObject(body)
                                // Require authenticated metadata ("engine") so blank/wrong tokens never show Online
                                if (json.optStr("status") == "ok" && json.optStr("engine").isNotBlank()) {
                                    val batPct = if (json.has("battery_pct") && !json.isNull("battery_pct")) {
                                        json.optInt("battery_pct")
                                    } else null
                                    val localObj = json.optJSONObject("local_llm")
                                    winner.complete(
                                        EngineStatus(
                                            online = true,
                                            activeBaseUrl = base,
                                            routeLabel = label,
                                            hostname = json.optStr("hostname", "linux"),
                                            agyVersion = json.optStr("agy_version", ""),
                                            checking = false,
                                            batteryPct = batPct,
                                            batteryCharging = json.optBoolean("battery_charging", false),
                                            localLlmAvailable = localObj?.optBoolean("available", false) ?: false,
                                            localLlmState = localObj?.optStr("state", "") ?: "",
                                            localLlmRamMb = localObj?.optInt("server_ram_mb", 0) ?: 0
                                        )
                                    )
                                } else if (json.optStr("status") == "ok") {
                                    authFailed.set(true)
                                }
                            }
                        }
                    } catch (_: Exception) {
                    } finally {
                        if (remaining.decrementAndGet() == 0 && !winner.isCompleted) {
                            val reason = when {
                                lockedOut.get() -> "Locked out (15m)"
                                authFailed.get() -> "Invalid token"
                                else -> "Offline"
                            }
                            winner.complete(EngineStatus(online = false, routeLabel = reason, checking = false))
                        }
                    }
                }
            }
            val result = winner.await()
            synchronized(activeCalls) { activeCalls.forEach { it.cancel() } }
            jobs.forEach { it.cancel() }
            result
        }
    }

    /**
     * Strict LAN -> Tailscale -> Cloudflare priority probe for file/video uploads.
     * Direct IP routes (LAN / Tailscale) never hit Cloudflare's 100 MB cap, never suffer
     * background DNS resolution drops, and transfer large videos 5-10x faster.
     */
    suspend fun detectUploadEngine(config: ConnectionConfig): EngineStatus = withContext(Dispatchers.IO) {
        val candidates = listOf(
            Triple("LAN", config.lanUrl.trim().trimEnd('/'), 1200L),
            Triple("Tailscale", config.tailscaleUrl.trim().trimEnd('/'), 1800L),
            Triple("Cloudflare", config.cloudflareUrl.trim().trimEnd('/'), 3500L)
        ).filter { it.second.isNotBlank() }

        for ((label, base, timeoutMs) in candidates) {
            try {
                val quickProbe = probeClient.newBuilder()
                    .connectTimeout(timeoutMs, TimeUnit.MILLISECONDS)
                    .readTimeout(timeoutMs, TimeUnit.MILLISECONDS)
                    .build()
                val reqBuilder = Request.Builder().url("$base/health").get()
                if (config.authToken.isNotBlank()) {
                    reqBuilder.header("Authorization", "Bearer ${config.authToken}")
                }
                quickProbe.newCall(reqBuilder.build()).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val body = resp.body?.string().orEmpty()
                        val json = JSONObject(body)
                        if (json.optStr("status") == "ok" && json.optStr("engine").isNotBlank()) {
                            val batPct = if (json.has("battery_pct") && !json.isNull("battery_pct")) {
                                json.optInt("battery_pct")
                            } else null
                            return@withContext EngineStatus(
                                online = true,
                                activeBaseUrl = base,
                                routeLabel = label,
                                hostname = json.optStr("hostname", "linux"),
                                agyVersion = json.optStr("agy_version", ""),
                                checking = false,
                                batteryPct = batPct,
                                batteryCharging = json.optBoolean("battery_charging", false)
                            )
                        }
                    }
                }
            } catch (_: Exception) {
            }
        }
        EngineStatus(online = false, routeLabel = "Offline", checking = false)
    }

    private fun JSONObject.optStr(key: String, fallback: String = ""): String =
        if (isNull(key)) fallback else optString(key, fallback)

    private fun isSameOrigin(url: String, baseUrl: String): Boolean {
        if (baseUrl.isBlank()) return false
        val target = url.toHttpUrlOrNull() ?: return false
        val origin = baseUrl.toHttpUrlOrNull() ?: return false
        return target.scheme.equals(origin.scheme, ignoreCase = true) &&
            target.host.equals(origin.host, ignoreCase = true) &&
            target.port == origin.port
    }

    private fun authReq(baseUrl: String, path: String, token: String): Request.Builder {
        return Request.Builder()
            .url("$baseUrl$path")
            .header("Authorization", "Bearer $token")
    }

    private suspend fun executeJson(req: Request): JSONObject = withContext(Dispatchers.IO) {
        apiClient.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IllegalStateException("HTTP ${resp.code}: ${raw.take(240)}")
            }
            if (raw.isBlank()) JSONObject() else JSONObject(raw)
        }
    }

    fun buildMediaUrl(baseUrl: String, token: String, source: String): String {
        val s = source.trim()
        if (s.startsWith("http://") || s.startsWith("https://")) return s
        val encodedPath = URLEncoder.encode(s, "UTF-8")
        // Never leak Bearer token in URL query string; sent strictly via Authorization header!
        return "$baseUrl/api/files?path=$encodedPath"
    }

    suspend fun downloadMedia(
        cache: CacheStore,
        baseUrl: String,
        token: String,
        source: String,
        ext: String,
        progress: (Long, Long) -> Unit = { _, _ -> }
    ): File = withContext(Dispatchers.IO) {
        val target = cache.mediaCacheFile(source, ext)
        // Only short-circuit direct local files if they live inside our own app cache directory
        val appCacheRoot = target.parentFile?.parentFile?.canonicalPath
        val directLocal = File(source)
        if (
            appCacheRoot != null &&
            directLocal.isFile &&
            directLocal.length() > 0 &&
            runCatching { directLocal.canonicalPath.startsWith(appCacheRoot + File.separator) }.getOrDefault(false)
        ) {
            return@withContext directLocal
        }

        // Always re-fetch APKs fresh so new builds never get shadowed by a stale cached APK!
        val allowCache = !ext.equals("apk", ignoreCase = true)
        if (allowCache && target.length() > 0) {
            target.setLastModified(System.currentTimeMillis())
            return@withContext target
        }

        val url = buildMediaUrl(baseUrl, token, source)
        if (!url.startsWith("http://") && !url.startsWith("https://")) {
            throw IllegalStateException("Linux is offline — reconnect to load this file")
        }
        val reqBuilder = Request.Builder().url(url).get()
        // Strictly match scheme + host + port so Bearer token is NEVER sent to external image domains
        if (token.isNotBlank() && isSameOrigin(url, baseUrl)) {
            reqBuilder.header("Authorization", "Bearer $token")
        }
        val current = java.util.concurrent.atomic.AtomicReference<Call?>()
        val watchdog = launch(start = CoroutineStart.UNDISPATCHED) {
            try { awaitCancellation() } finally { current.get()?.cancel() }
        }
        try {
            MediaTransfer.fetch(target, reqBuilder.build(), !allowCache, progress) { request ->
                val call = (if (isSameOrigin(request.url.toString(),baseUrl)) mediaClient else externalMedia).newCall(request)
                current.set(call)
                ensureActive()
                call.execute().also { response ->
                    if (response.code == 422) {
                        response.close()
                        throw DirectoryPathException(source)
                    }
                }
            }
        } finally {
            current.set(null)
            watchdog.cancel()
        }
    }

    private val externalMedia = OkHttpClient.Builder().followSslRedirects(false).callTimeout(90,TimeUnit.SECONDS).build()
    private val mediaClient = apiClient.newBuilder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .callTimeout(0, TimeUnit.SECONDS)
        .build()

    suspend fun getFileMeta(baseUrl: String, token: String, path: String): FileMeta {
        val enc = URLEncoder.encode(path, "UTF-8")
        val o = executeJson(authReq(baseUrl, "/api/files/meta?path=$enc", token).get().build())
        return FileMeta(
            path = o.optString("path", path),
            name = o.optString("name"),
            isDir = o.optBoolean("is_dir", false),
            size = o.optLong("size", 0L),
            sizeHuman = o.optString("size_human"),
            ext = o.optString("ext")
        )
    }

    suspend fun listDirectory(baseUrl: String, token: String, path: String): DirectoryListing {
        val enc = URLEncoder.encode(path, "UTF-8")
        val root = executeJson(authReq(baseUrl, "/api/files/list?path=$enc", token).get().build())
        val arr = root.optJSONArray("entries") ?: JSONArray()
        val entries = (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            DirectoryEntry(
                name = o.optString("name"),
                path = o.optString("path"),
                isDir = o.optBoolean("is_dir", false),
                size = o.optLong("size", 0L),
                sizeHuman = o.optString("size_human"),
                ext = o.optString("ext")
            )
        }
        return DirectoryListing(
            path = root.optString("path", path),
            name = root.optString("name"),
            parent = root.optString("parent"),
            entries = entries
        )
    }

    suspend fun uploadFile(
        baseUrl: String,
        token: String,
        fileName: String,
        mimeType: String,
        file: File,
        transferId: String = java.util.UUID.randomUUID().toString().replace("-", "")
    ): UploadedFile = withContext(Dispatchers.IO) {
        val total = file.length()
        val block = 4 * 1024 * 1024
        require(total <= 150L * 1024 * 1024) { "Files must be 150 MB or smaller" }
        if (total > block) java.io.RandomAccessFile(file, "r").use { input ->
            val buffer = ByteArray(block)
            var offset = 0L
            while (offset < total) {
                ensureActive()
                val length = minOf(block.toLong(), total - offset).toInt()
                input.seek(offset)
                input.readFully(buffer, 0, length)
                val part = buffer.toRequestBody(mimeType.toMediaTypeOrNull(), 0, length)
                val form = MultipartBody.Builder().setType(MultipartBody.FORM)
                    .addFormDataPart("file", fileName, part).build()
                val path = "/api/upload/chunk?key=$transferId&offset=$offset&total=$total"
                val response = uploadClient.newCall(authReq(baseUrl, path, token).post(form).build()).execute().use {
                    if (offset == 0L && it.code == 404) null
                    else {
                        check(it.isSuccessful) { "Upload interrupted (HTTP ${it.code})" }
                        JSONObject(it.body!!.string())
                    }
                } ?: break // older bridge accepts only single-part uploads
                val next = response.getLong("offset")
                check(next > offset && next <= total)
                if (next == total) return@withContext UploadedFile(name = fileName,
                    path = response.getString("path"), size = total, mime = mimeType)
                offset = next
            }
        }
        val body = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("file", fileName, file.asRequestBody(mimeType.toMediaTypeOrNull()))
            .build()
        val req = authReq(baseUrl, "/api/upload", token).post(body).build()
        uploadClient.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                val msg = runCatching { JSONObject(raw).optString("detail") }.getOrNull()
                    ?.takeIf { it.isNotBlank() } ?: "HTTP ${resp.code}"
                throw IllegalStateException(msg)
            }
            val o = if (raw.isBlank()) JSONObject() else JSONObject(raw)
            UploadedFile(
                name = o.optString("name", fileName),
                path = o.optString("path"),
                size = o.optLong("size", file.length()),
                mime = o.optString("mime", mimeType)
            )
        }
    }

    // --- Models ---

    suspend fun listModels(baseUrl: String, token: String): Pair<List<ModelOption>, String> {
        val root = executeJson(authReq(baseUrl, "/api/models", token).get().build())
        val arr = root.optJSONArray("models") ?: JSONArray()
        val list = (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            val levels = o.optJSONArray("efforts") ?: JSONArray()
            ModelOption(
                id = o.optStr("id"),
                label = o.optStr("label"),
                efforts = List(levels.length()) { index -> levels.optString(index) }.filter { it.isNotBlank() },
                fastAvailable = o.optStr("fast_tier").isNotBlank(),
                defaultEffort = o.optStr("default_effort", "medium").ifBlank { "medium" },
                subtitle = o.optStr("subtitle", ""),
                badge = o.optStr("badge", ""),
                available = o.optBoolean("available", true)
            )
        }
        return list to root.optStr("default_model")
    }

    suspend fun setDefaultModel(baseUrl: String, token: String, model: String) {
        val payload = JSONObject().put("model", model)
        executeJson(authReq(baseUrl, "/api/models/default", token).post(payload.toString().toRequestBody(jsonType)).build())
    }

    suspend fun getUsageQuota(baseUrl: String, token: String, refresh: Boolean = false): List<QuotaItem> {
        val path = if (refresh) "/api/usage?refresh=true" else "/api/usage"
        val root = executeJson(authReq(baseUrl, path, token).get().build())
        val arr = root.optJSONArray("quotas") ?: JSONArray()
        return (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            QuotaItem(
                family = o.optString("family"),
                window = o.optString("window"),
                label = o.optString("label"),
                remainingPct = o.optInt("remaining_pct", 0),
                resetAt = o.optString("reset_at"), resetEpoch = o.optLong("reset_epoch")
            )
        }
    }

    private fun parseCursorCap(o: JSONObject): CursorCapConfig = CursorCapConfig(
        enabled = o.optBoolean("enabled", false),
        maxTurns = o.optInt("max_turns", 0),
        maxTokens = o.optInt("max_tokens", 0),
        period = o.optStr("period", "monthly").ifBlank { "monthly" },
        usedTurns = o.optInt("used_turns", 0),
        usedTokens = o.optInt("used_tokens", 0),
        remainingPct = o.optInt("remaining_pct", 100),
        exceeded = o.optBoolean("exceeded", false),
        resetAt = o.optStr("reset_at", ""),
        resetEpoch = o.optLong("reset_epoch", 0L),
        signedIn = o.optBoolean("signed_in", false),
        installed = o.optBoolean("installed", true)
    )

    suspend fun getCursorCap(baseUrl: String, token: String): CursorCapConfig {
        val root = executeJson(authReq(baseUrl, "/api/cursor/cap", token).get().build())
        return parseCursorCap(root.optJSONObject("cap") ?: root)
    }

    suspend fun setCursorCap(
        baseUrl: String,
        token: String,
        enabled: Boolean,
        maxTurns: Int,
        maxTokens: Int,
        period: String
    ): CursorCapConfig {
        val payload = JSONObject()
            .put("enabled", enabled)
            .put("max_turns", maxTurns.coerceAtLeast(0))
            .put("max_tokens", maxTokens.coerceAtLeast(0))
            .put("period", if (period == "daily") "daily" else "monthly")
        val root = executeJson(
            authReq(baseUrl, "/api/cursor/cap", token)
                .post(payload.toString().toRequestBody(jsonType))
                .build()
        )
        return parseCursorCap(root.optJSONObject("cap") ?: root)
    }

    private fun parseLocalStatus(o: JSONObject): LocalLlmStatus = LocalLlmStatus(
        available = o.optBoolean("available", false),
        enabled = o.optBoolean("enabled", true),
        running = o.optBoolean("running", false),
        warm = o.optBoolean("warm", false),
        state = o.optStr("state", "standby"),
        reason = o.optStr("reason", ""),
        modelLabel = o.optStr("model_label", "Local — Qwen3.5 4B"),
        serverRamMb = o.optInt("server_ram_mb", 0),
        systemRamAvailableMb = o.optInt("system_ram_available_mb", 0),
        cpuEstPct = o.optDouble("cpu_est_pct", 0.0),
        ctxSize = o.optInt("ctx_size", 2048),
        threads = o.optInt("threads", 6),
        idleUnloadSeconds = o.optInt("idle_unload_seconds", 600),
        privacyMode = o.optStr("privacy_mode", "local_first").ifBlank { "local_first" },
        autoEscalateCloud = o.optBoolean("auto_escalate_cloud", true)
    )

    suspend fun getLocalStatus(baseUrl: String, token: String): LocalLlmStatus {
        val root = executeJson(authReq(baseUrl, "/api/local/status", token).get().build())
        return parseLocalStatus(root.optJSONObject("local") ?: root)
    }

    suspend fun warmupLocal(baseUrl: String, token: String): LocalLlmStatus {
        val root = executeJson(authReq(baseUrl, "/api/local/warmup", token).post("{}".toRequestBody(jsonType)).build())
        return parseLocalStatus(root.optJSONObject("local") ?: root)
    }

    suspend fun unloadLocal(baseUrl: String, token: String): LocalLlmStatus {
        val root = executeJson(authReq(baseUrl, "/api/local/unload", token).post("{}".toRequestBody(jsonType)).build())
        return parseLocalStatus(root.optJSONObject("local") ?: root)
    }

    suspend fun updateLocalSettings(
        baseUrl: String,
        token: String,
        enabled: Boolean? = null,
        privacyMode: String? = null,
        autoEscalateCloud: Boolean? = null,
        idleUnloadSeconds: Int? = null
    ): LocalLlmStatus {
        val payload = JSONObject().apply {
            if (enabled != null) put("enabled", enabled)
            if (privacyMode != null) put("privacy_mode", privacyMode)
            if (autoEscalateCloud != null) put("auto_escalate_cloud", autoEscalateCloud)
            if (idleUnloadSeconds != null) put("idle_unload_seconds", idleUnloadSeconds)
        }
        val root = executeJson(
            authReq(baseUrl, "/api/local/settings", token)
                .post(payload.toString().toRequestBody(jsonType))
                .build()
        )
        return parseLocalStatus(root.optJSONObject("local") ?: root)
    }

    // --- Chats ---

    @Volatile var chatLimit = 80
        private set

    suspend fun listChats(baseUrl: String, token: String, limit: Int = chatLimit): List<ChatItem> {
        val root = executeJson(authReq(baseUrl, "/api/chats?limit=$limit", token).get().build())
        val arr = root.optJSONArray("chats") ?: JSONArray()
        val result = (0 until arr.length()).map { parseChat(arr.getJSONObject(it)) }
        chatLimit = maxOf(chatLimit, limit)
        return result
    }

    suspend fun createChat(
        baseUrl: String,
        token: String,
        botId: String = "main",
        title: String = "New Chat",
        model: String = "",
        workspace: String = "",
        useWorktree: Boolean = false
    ): ChatItem {
        val payload = JSONObject().apply {
            put("bot_id", botId)
            put("title", title)
            put("model", model)
            if (workspace.isNotBlank()) put("workspace", workspace)
            if (useWorktree) put("use_worktree", true)
        }
        val req = authReq(baseUrl, "/api/chats", token).post(payload.toString().toRequestBody(jsonType)).build()
        return parseChat(executeJson(req).getJSONObject("chat"))
    }

    suspend fun updateChat(
        baseUrl: String,
        token: String,
        chatId: String,
        title: String? = null,
        model: String? = null,
        starred: Boolean? = null,
        effort: String? = null, fast: Boolean? = null,
        workspace: String? = null,
        swarm: SwarmConfig? = null
    ): ChatItem {
        val payload = JSONObject().apply {
            if (title != null) put("title", title)
            if (model != null) put("model", model)
            if (effort != null) put("effort", effort)
            if (fast != null) put("fast", fast)
            if (starred != null) put("starred", starred)
            if (workspace != null) put("workspace", workspace)
            if (swarm != null) put("swarm", encodeSwarm(swarm))
        }
        val req = authReq(baseUrl, "/api/chats/$chatId", token).patch(payload.toString().toRequestBody(jsonType)).build()
        return parseChat(executeJson(req).getJSONObject("chat"))
    }

    suspend fun listProjects(baseUrl: String, token: String): List<ProjectItem> {
        val root = executeJson(authReq(baseUrl, "/api/projects", token).get().build())
        val arr = root.optJSONArray("projects") ?: JSONArray()
        return (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            ProjectItem(
                name = o.optString("name"),
                path = o.optString("path"),
                group = o.optString("group"),
                isGit = o.optBoolean("is_git", false),
                branch = o.optString("branch"),
                dirty = o.optBoolean("dirty", false)
            )
        }
    }

    suspend fun deleteChat(baseUrl: String, token: String, chatId: String) {
        executeJson(authReq(baseUrl, "/api/chats/$chatId", token).delete().build())
    }

    suspend fun listChatMessages(baseUrl: String, token: String, chatId: String): List<ChatMessage> {
        val root = executeJson(authReq(baseUrl, "/api/chats/$chatId/messages", token).get().build())
        val arr = root.optJSONArray("messages") ?: JSONArray()
        return (0 until arr.length()).map { parseMessage(arr.getJSONObject(it)) }
    }

    suspend fun clearChatMessages(baseUrl: String, token: String, chatId: String) {
        executeJson(authReq(baseUrl, "/api/chats/$chatId/messages", token).delete().build())
    }

    suspend fun setMessageReaction(baseUrl: String, token: String, messageId: String, reaction: String) {
        val payload = JSONObject().put("reaction", reaction)
        executeJson(
            authReq(baseUrl, "/api/messages/$messageId/reaction", token)
                .patch(payload.toString().toRequestBody(jsonType))
                .build()
        )
    }

    private fun parseActiveSnapshot(o: JSONObject): ActiveJobSnapshot {
        val qArr = o.optJSONArray("queued") ?: JSONArray()
        val queued = parseQueuedList(qArr)
        if (!o.optBoolean("running", false)) return ActiveJobSnapshot(running = false, queued = queued)
        val stepsArr = o.optJSONArray("steps") ?: JSONArray()
        val steps = (0 until stepsArr.length()).map { stepsArr.getString(it) }
        val startedSec = o.optDouble("started_at", 0.0)
        val startedMs = if (startedSec > 1_000_000_000.0) (startedSec * 1000.0).toLong() else 0L
        return ActiveJobSnapshot(running = true, text = o.optString("text"), steps = steps, startedAtMs = startedMs, queued = queued)
    }

    suspend fun getActiveChatJob(baseUrl: String, token: String, chatId: String): ActiveJobSnapshot {
        val o = executeJson(authReq(baseUrl, "/api/chats/$chatId/active", token).get().build())
        return parseActiveSnapshot(o)
    }

    suspend fun syncChat(baseUrl: String, token: String, chatId: String, afterId: String = ""): ChatSyncResult {
        val qs = if (afterId.isNotBlank()) "?after_id=${URLEncoder.encode(afterId, "UTF-8")}" else ""
        val root = executeJson(authReq(baseUrl, "/api/chats/$chatId/sync$qs", token).get().build())
        val incremental = root.optBoolean("incremental", false)
        val arr = root.optJSONArray("messages") ?: JSONArray()
        val msgs = (0 until arr.length()).map { parseMessage(arr.getJSONObject(it)) }
        val totalCount = root.optInt("total_count", msgs.size)
        val activeObj = root.optJSONObject("active") ?: JSONObject()
        return ChatSyncResult(
            incremental = incremental,
            messages = msgs,
            totalCount = totalCount,
            active = parseActiveSnapshot(activeObj)
        )
    }

    fun streamGlobalEvents(baseUrl: String, token: String): Flow<GlobalAppEvent> = callbackFlow {
        val req = authReq(baseUrl, "/api/events", token)
            .header("Accept", "text/event-stream")
            .get()
            .build()
        val call = streamClient.newCall(req)
        val worker = Thread {
            try {
                call.execute().use { resp ->
                    if (!resp.isSuccessful) {
                        close()
                        return@Thread
                    }
                    val stream = resp.body?.byteStream() ?: run {
                        close()
                        return@Thread
                    }
                    BufferedReader(InputStreamReader(stream)).use { reader ->
                        var line: String?
                        while (reader.readLine().also { line = it } != null) {
                            val trimmed = line!!.trim()
                            if (!trimmed.startsWith("data:")) continue
                            val dataStr = trimmed.removePrefix("data:").trim()
                            if (dataStr.isEmpty()) continue
                            val obj = runCatching { JSONObject(dataStr) }.getOrNull() ?: continue
                            val cid = obj.optStr("chat_id", "")
                            if (cid.isBlank()) continue
                            when (obj.optString("type")) {
                                "job_started" -> {
                                    val startedSec = obj.optDouble("started_at", 0.0)
                                    val startedMs = if (startedSec > 1_000_000_000.0) (startedSec * 1000.0).toLong() else 0L
                                    val uObj = obj.optJSONObject("user_message")
                                    val uMsg = if (uObj != null) parseMessage(uObj) else null
                                    trySend(GlobalAppEvent.JobStarted(cid, startedMs, uMsg))
                                }
                                "message_done" -> {
                                    val mObj = obj.optJSONObject("message")
                                    if (mObj != null) {
                                        trySend(GlobalAppEvent.MessageDone(cid, parseMessage(mObj), obj.optBoolean("is_running", false)))
                                    }
                                }
                                "job_stopped" -> trySend(GlobalAppEvent.JobStopped(cid))
                                "message_reaction" -> {
                                    val mid = obj.optString("message_id", "")
                                    if (mid.isNotBlank()) {
                                        trySend(GlobalAppEvent.MessageReaction(cid, mid, obj.optString("reaction", "")))
                                    }
                                }
                            }
                        }
                    }
                    close()
                }
            } catch (_: Exception) {
                close()
            }
        }
        worker.start()
        awaitClose { call.cancel() }
    }

    suspend fun enqueueMessage(baseUrl: String, token: String, chatId: String, message: String, model: String? = null): Pair<Boolean, List<QueuedMessage>> {
        val payload = JSONObject().apply {
            put("message", message)
            if (model != null) put("model", model)
        }
        val root = executeJson(
            authReq(baseUrl, "/api/chats/$chatId/queue", token)
                .post(payload.toString().toRequestBody(jsonType))
                .build()
        )
        val startedNow = root.optBoolean("started_immediately", false)
        val queued = parseQueuedList(root.optJSONArray("queued") ?: JSONArray())
        return startedNow to queued
    }

    suspend fun removeQueuedMessage(baseUrl: String, token: String, chatId: String, queueId: String): List<QueuedMessage> {
        val root = executeJson(
            authReq(baseUrl, "/api/chats/$chatId/queue/$queueId", token)
                .delete()
                .build()
        )
        return parseQueuedList(root.optJSONArray("queued") ?: JSONArray())
    }

    fun steerChat(baseUrl: String, token: String, chatId: String, message: String, model: String? = null): Flow<StreamEvent> {
        val payload = JSONObject().apply {
            put("message", message)
            if (model != null) put("model", model)
        }.toString()
        val req = authReq(baseUrl, "/api/chats/$chatId/steer", token)
            .header("Accept", "text/event-stream")
            .post(payload.toRequestBody(jsonType))
            .build()
        return readSseFlow(req)
    }

    private fun parseQueuedList(arr: JSONArray): List<QueuedMessage> {
        return (0 until arr.length()).map {
            val q = arr.getJSONObject(it)
            QueuedMessage(
                id = q.optString("id"),
                message = q.optString("message"),
                model = if (q.isNull("model")) null else q.optString("model")
            )
        }
    }

    fun streamChat(baseUrl: String, token: String, chatId: String, message: String, model: String? = null, retryId: String? = null): Flow<StreamEvent> {
        val payload = JSONObject().apply {
            put("message", message)
            if (retryId != null) put("retry_id", retryId)
            if (model != null) put("model", model)
        }.toString()
        val req = authReq(baseUrl, "/api/chats/$chatId/chat", token)
            .header("Accept", "text/event-stream")
            .post(payload.toRequestBody(jsonType))
            .build()
        return readSseFlow(req)
    }

    fun attachChatStream(baseUrl: String, token: String, chatId: String): Flow<StreamEvent> {
        val req = authReq(baseUrl, "/api/chats/$chatId/stream", token)
            .header("Accept", "text/event-stream")
            .get()
            .build()
        return readSseFlow(req)
    }

    suspend fun cancelChat(baseUrl: String, token: String, chatId: String, job: String = ""): Boolean {
        val suffix = if (job.isBlank()) "" else "?job_id=" + URLEncoder.encode(job, "UTF-8")
        return executeJson(authReq(baseUrl, "/api/chats/$chatId/cancel$suffix", token)
            .post("{}".toRequestBody(jsonType)).build()).optBoolean("cancelled")
    }

    suspend fun activity(base: String, token: String): LiveWork {
        val root = executeJson(authReq(base, "/api/activity", token).get().build())
        val jobs = root.getJSONArray("jobs")
        val downloads = root.getJSONArray("downloads")
        return LiveWork((0 until jobs.length()).associate {
            val row = jobs.getJSONObject(it)
            val helpers = row.getJSONObject("helpers")
            row.getString("id") to LiveJob(row.getString("job"), row.optString("step"),
                helpers.keys().asSequence().associateWith { name -> helpers.getString(name) })
        }, (0 until downloads.length()).associate {
            val row = downloads.getJSONObject(it)
            row.getString("id") to row.optInt("percent", -1)
        })
    }

    suspend fun recentFiles(base: String, token: String): List<LaptopFile> {
        val files = executeJson(authReq(base, "/api/downloads", token).get().build()).getJSONArray("files")
        return (0 until files.length()).map {
            val row = files.getJSONObject(it)
            val source = row.getString("source")
            val name = source.substringAfterLast('/')
            val ext = name.substringAfterLast('.', "bin").lowercase()
            LaptopFile(MediaRef(name, source, ext in setOf("png","jpg","jpeg","webp","gif","heic","heif","avif"), ext),
                row.optLong("size"), row.optString("chat"))
        }
    }

    suspend fun cancelDownload(base: String, token: String, id: String): Boolean =
        executeJson(authReq(base, "/api/downloads/$id/cancel", token)
            .post("{}".toRequestBody(jsonType)).build()).optBoolean("cancelled")

    // --- Desktop Antigravity Conversations (Read-Only + Safe Continue Handoff) ---

    suspend fun listDesktopThreads(baseUrl: String, token: String, limit: Int = 40): List<DesktopThreadItem> {
        val root = executeJson(authReq(baseUrl, "/api/desktop/threads?limit=$limit", token).get().build())
        val arr = root.optJSONArray("threads") ?: JSONArray()
        return (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            DesktopThreadItem(
                id = o.optString("id"),
                title = o.optString("title", "Desktop Chat"),
                model = o.optString("model"),
                turnCount = o.optInt("turn_count", 0),
                artifactCount = o.optInt("artifact_count", 0),
                updatedAt = o.optString("updated_at")
            )
        }
    }

    suspend fun getDesktopThreadMessages(baseUrl: String, token: String, convId: String, limit: Int = 80): List<ChatMessage> {
        val root = executeJson(authReq(baseUrl, "/api/desktop/threads/$convId/messages?limit=$limit", token).get().build())
        val arr = root.optJSONArray("messages") ?: JSONArray()
        return (0 until arr.length()).map { parseMessage(arr.getJSONObject(it)) }
    }

    suspend fun continueDesktopThread(baseUrl: String, token: String, convId: String): Pair<ChatItem, List<ChatMessage>> {
        val root = executeJson(
            authReq(baseUrl, "/api/desktop/threads/$convId/continue", token)
                .post("{}".toRequestBody(jsonType))
                .build()
        )
        val chat = parseChat(root.getJSONObject("chat"))
        val arr = root.optJSONArray("messages") ?: JSONArray()
        val msgs = (0 until arr.length()).map { parseMessage(arr.getJSONObject(it)) }
        return chat to msgs
    }

    private fun readSseFlow(req: Request): Flow<StreamEvent> = callbackFlow {
        val call = streamClient.newCall(req)
        val worker = Thread {
            try {
                call.execute().use { resp ->
                    if (!resp.isSuccessful) {
                        val errBody = resp.body?.string().orEmpty()
                        trySend(StreamEvent.Error("HTTP ${resp.code}: ${errBody.take(200)}"))
                        close()
                        return@Thread
                    }
                    val stream = resp.body?.byteStream()
                    if (stream == null) {
                        trySend(StreamEvent.Error("Empty stream response"))
                        close()
                        return@Thread
                    }
                    BufferedReader(InputStreamReader(stream)).use { reader ->
                        var line: String?
                        while (reader.readLine().also { line = it } != null) {
                            val trimmed = line!!.trim()
                            if (!trimmed.startsWith("data:")) continue
                            val dataStr = trimmed.removePrefix("data:").trim()
                            if (dataStr.isEmpty()) continue
                            val obj = runCatching { JSONObject(dataStr) }.getOrNull() ?: continue
                            when (obj.optStr("type")) {
                                "status" -> {
                                    val startedSec = obj.optDouble("started_at", 0.0)
                                    val startedMs = if (startedSec > 1_000_000_000.0) (startedSec * 1000.0).toLong() else 0L
                                    trySend(StreamEvent.Status(obj.optString("status", "thinking"), startedMs))
                                }
                                "user_message" -> {
                                    trySend(StreamEvent.Status("accepted", 0L))
                                }
                                "step" -> trySend(StreamEvent.Step(obj.optString("label", "")))
                                "delta" -> trySend(StreamEvent.Delta(obj.optString("text", "")))
                                "idle" -> trySend(StreamEvent.Idle)
                                "done" -> {
                                    val msgObj = obj.optJSONObject("message")
                                    if (msgObj != null) trySend(StreamEvent.Done(parseMessage(msgObj)))
                                }
                                "error" -> trySend(StreamEvent.Error(obj.optString("message", "Unknown error")))
                            }
                        }
                    }
                    close()
                }
            } catch (e: Exception) {
                if (!call.isCanceled()) {
                    trySend(StreamEvent.Error(e.message ?: "Stream connection lost"))
                }
                close()
            }
        }
        worker.start()

        awaitClose {
            call.cancel()
        }
    }

    // --- Bots ---

    suspend fun listBots(baseUrl: String, token: String): List<BotItem> {
        val root = executeJson(authReq(baseUrl, "/api/bots", token).get().build())
        val arr = root.optJSONArray("bots") ?: JSONArray()
        return (0 until arr.length()).map { parseBot(arr.getJSONObject(it)) }
    }

    suspend fun createBot(
        baseUrl: String,
        token: String,
        name: String,
        role: String,
        avatar: String,
        accentColor: String,
        systemPrompt: String,
        model: String,
        skills: List<String>
    ): Pair<BotItem, ChatItem?> {
        val payload = JSONObject().apply {
            put("name", name)
            put("role", role)
            put("avatar", avatar)
            put("accent_color", accentColor)
            put("system_prompt", systemPrompt)
            put("model", model)
            put("skills", JSONArray(skills))
        }
        val req = authReq(baseUrl, "/api/bots", token).post(payload.toString().toRequestBody(jsonType)).build()
        val root = executeJson(req)
        val bot = parseBot(root.getJSONObject("bot"))
        val chat = root.optJSONObject("chat")?.let { parseChat(it) }
        return bot to chat
    }

    suspend fun updateBot(
        baseUrl: String,
        token: String,
        botId: String,
        name: String,
        role: String,
        avatar: String,
        accentColor: String,
        systemPrompt: String,
        model: String,
        skills: List<String>
    ): BotItem {
        val payload = JSONObject().apply {
            put("name", name)
            put("role", role)
            put("avatar", avatar)
            put("accent_color", accentColor)
            put("system_prompt", systemPrompt)
            put("model", model)
            put("skills", JSONArray(skills))
        }
        val req = authReq(baseUrl, "/api/bots/$botId", token).patch(payload.toString().toRequestBody(jsonType)).build()
        return parseBot(executeJson(req).getJSONObject("bot"))
    }

    suspend fun deleteBot(baseUrl: String, token: String, botId: String) {
        executeJson(authReq(baseUrl, "/api/bots/$botId", token).delete().build())
    }

    suspend fun listSkills(baseUrl: String, token: String): List<SkillItem> {
        val root = executeJson(authReq(baseUrl, "/api/skills", token).get().build())
        val arr = root.optJSONArray("skills") ?: JSONArray()
        return (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            SkillItem(o.optString("name"), o.optString("description"))
        }
    }

    suspend fun controls(base: String, token: String, chatId: String, action: String, id: String, content: String): JSONObject {
        val body = JSONObject().put("action", action).put("memory_id", id).put("content", content)
        return executeJson(authReq(base, "/api/chats/$chatId/controls", token)
            .post(body.toString().toRequestBody(jsonType)).build())
    }

    suspend fun listMemories(baseUrl: String, token: String, botId: String): List<MemoryItem> {
        val root = executeJson(authReq(baseUrl, "/api/bots/$botId/memories", token).get().build())
        val arr = root.optJSONArray("memories") ?: JSONArray()
        return (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            MemoryItem(o.optString("id"), o.optString("bot_id"), o.optString("content"), o.optString("created_at"))
        }
    }

    suspend fun addMemory(baseUrl: String, token: String, botId: String, content: String, scope: String, chatId: String) {
        val payload = JSONObject().put("chat_id",chatId).put("content", content).put("scope", scope)
        executeJson(authReq(baseUrl, "/api/bots/$botId/memories", token).post(payload.toString().toRequestBody(jsonType)).build())
    }

    suspend fun deleteMemory(baseUrl: String, token: String, memId: String, chatId: String) {
        executeJson(authReq(baseUrl, "/api/memories/$memId?chat_id=$chatId", token).delete().build())
    }

    suspend fun listRoutines(baseUrl: String, token: String, botId: String? = null): List<RoutineItem> {
        val path = if (botId != null) "/api/routines?bot_id=$botId" else "/api/routines"
        val root = executeJson(authReq(baseUrl, path, token).get().build())
        val arr = root.optJSONArray("routines") ?: JSONArray()
        return (0 until arr.length()).map { parseRoutine(arr.getJSONObject(it)) }
    }

    suspend fun createRoutine(baseUrl: String, token: String, botId: String, name: String, prompt: String, cron: String): RoutineItem {
        val payload = JSONObject().put("bot_id", botId).put("name", name).put("prompt", prompt).put("cron", cron).put("enabled", true)
        val req = authReq(baseUrl, "/api/routines", token).post(payload.toString().toRequestBody(jsonType)).build()
        return parseRoutine(executeJson(req).getJSONObject("routine"))
    }

    suspend fun toggleRoutine(baseUrl: String, token: String, routineId: String, enabled: Boolean) {
        val payload = JSONObject().put("enabled", enabled)
        executeJson(authReq(baseUrl, "/api/routines/$routineId", token).patch(payload.toString().toRequestBody(jsonType)).build())
    }

    suspend fun deleteRoutine(baseUrl: String, token: String, routineId: String) {
        executeJson(authReq(baseUrl, "/api/routines/$routineId", token).delete().build())
    }

    suspend fun runRoutineNow(baseUrl: String, token: String, routineId: String) {
        executeJson(authReq(baseUrl, "/api/routines/$routineId/run", token).post("{}".toRequestBody(jsonType)).build())
    }

    suspend fun listBriefs(baseUrl: String, token: String): List<BriefItem> {
        val root = executeJson(authReq(baseUrl, "/api/briefs", token).get().build())
        val arr = root.optJSONArray("briefs") ?: JSONArray()
        return (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            BriefItem(
                id = o.optString("id"),
                botId = o.optString("bot_id"),
                botName = o.optString("bot_name", "rjnish"),
                botAvatar = o.optString("bot_avatar", "✦"),
                botColor = o.optString("bot_color", "#D6684E"),
                title = o.optString("title"),
                body = o.optString("body"),
                isRead = o.optBoolean("is_read", false),
                createdAt = o.optString("created_at")
            )
        }
    }

    suspend fun markBriefRead(baseUrl: String, token: String, briefId: String) {
        executeJson(authReq(baseUrl, "/api/briefs/$briefId/read", token).post("{}".toRequestBody(jsonType)).build())
    }

    private fun parseBot(o: JSONObject): BotItem {
        val skillsArr = o.optJSONArray("skills") ?: JSONArray()
        val skills = (0 until skillsArr.length()).map { skillsArr.getString(it) }
        return BotItem(
            id = o.optString("id"),
            name = o.optString("name"),
            role = o.optString("role"),
            avatar = o.optString("avatar", "⚡"),
            accentColor = o.optString("accent_color", "#D6684E"),
            systemPrompt = o.optString("system_prompt"),
            model = o.optString("model"),
            workspace = o.optString("workspace"),
            skills = skills,
            isMain = o.optBoolean("is_main", false),
            isRunning = o.optBoolean("is_running", false),
            lastMessage = if (o.isNull("last_message")) null else o.optString("last_message"),
            lastMessageAt = if (o.isNull("last_message_at")) null else o.optString("last_message_at")
        )
    }

    private fun parseSwarm(o: JSONObject?): SwarmConfig {
        if (o == null) return SwarmConfig()
        val arr = o.optJSONArray("agents") ?: JSONArray()
        val agents = (0 until arr.length()).mapNotNull { i ->
            val a = arr.optJSONObject(i) ?: return@mapNotNull null
            SwarmAgentSpec(
                id = a.optStr("id", "a${i + 1}"),
                name = a.optStr("name", ""),
                model = a.optStr("model", ""),
                role = a.optStr("role", ""),
                effort = a.optStr("effort", ""),
                fast = a.optBoolean("fast", false)
            )
        }
        return SwarmConfig(
            enabled = o.optBoolean("enabled", false),
            mode = o.optStr("mode", "debate").ifBlank { "debate" },
            rounds = o.optInt("rounds", 2),
            agents = agents,
            moderatorId = o.optStr("moderator_id", "")
        )
    }

    private fun encodeSwarm(s: SwarmConfig): JSONObject = JSONObject().apply {
        put("enabled", s.enabled)
        put("mode", s.mode)
        put("rounds", s.rounds)
        put("moderator_id", s.moderatorId)
        val arr = JSONArray()
        s.agents.forEach { a ->
            arr.put(JSONObject().apply {
                put("id", a.id)
                put("name", a.name)
                put("model", a.model)
                put("role", a.role)
                put("effort", a.effort)
                put("fast", a.fast)
            })
        }
        put("agents", arr)
    }

    // Older servers only supply a shortened first prompt for Codex threads.
    private fun parseChat(o: JSONObject): ChatItem {
        val lastMsg = if (o.isNull("last_message")) null else o.optString("last_message")
        val rawTitle = o.optStr("title", "New Chat")
        return ChatItem(
            id = o.optStr("id"),
            botId = o.optStr("bot_id", "main"),
            sourceTitle = rawTitle,
            title = ConversationText.title(rawTitle, o.optBoolean("title_locked"), lastMsg),
            liveStep = o.optStr("live_step"),
            liveStartedAtMs = (o.optDouble("live_started_at", 0.0) * 1000).toLong(),
            effort = o.optStr("effort"), fast = o.optBoolean("fast"), temporary = o.optLong("expires") > 0,
            model = o.optStr("model"),
            starred = o.optBoolean("starred", false),
            isRunning = o.optBoolean("is_running", false),
            queuedCount = o.optInt("queued_count", 0),
            workspace = o.optStr("workspace"),
            worktreePath = o.optStr("worktree_path"),
            gitBranch = o.optStr("git_branch"),
            botName = o.optStr("bot_name", "rjnish"),
            botAvatar = o.optStr("bot_avatar", "✦"),
            botColor = o.optStr("bot_color", "#D6684E"),
            lastMessage = lastMsg,
            messageCount = o.optInt("message_count", 0),
            updatedAt = o.optStr("updated_at"),
            swarm = parseSwarm(o.optJSONObject("swarm"))
        )
    }

    private fun parseMessage(o: JSONObject): ChatMessage {
        val stepsArr = o.optJSONArray("steps") ?: JSONArray()
        val steps = (0 until stepsArr.length()).map { stepsArr.getString(it) }
        return ChatMessage(
            id = o.optString("id"),
            botId = o.optString("bot_id"),
            chatId = o.optString("chat_id"),
            role = o.optString("role"),
            content = o.optString("content"),
            steps = steps,
            durationSeconds = if (o.isNull("duration_seconds")) null else o.optDouble("duration_seconds"),
            status = o.optString("status", "done"),
            reaction = o.optString("reaction", ""),
            modelUsed = o.optStr("model_used", ""),
            createdAt = o.optString("created_at")
        )
    }

    private fun parseRoutine(o: JSONObject): RoutineItem {
        return RoutineItem(
            id = o.optString("id"),
            botId = o.optString("bot_id"),
            name = o.optString("name"),
            prompt = o.optString("prompt"),
            cron = o.optString("cron"),
            timezone = o.optString("timezone", "UTC"),
            enabled = o.optBoolean("enabled", true),
            lastRunAt = if (o.isNull("last_run_at")) null else o.optString("last_run_at"),
            lastSummary = if (o.isNull("last_summary")) null else o.optString("last_summary")
        )
    }
}
