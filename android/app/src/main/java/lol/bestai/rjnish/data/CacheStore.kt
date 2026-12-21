package lol.bestai.rjnish.data

import android.content.Context
import android.graphics.Bitmap
import android.util.LruCache
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest

data class CachedAppState(
    val bots: List<BotItem> = emptyList(),
    val chats: List<ChatItem> = emptyList(),
    val messagesByChat: Map<String, List<ChatMessage>> = emptyMap(),
    val models: List<ModelOption> = emptyList(),
    val defaultModel: String = "",
    val skills: List<SkillItem> = emptyList(),
    val briefs: List<BriefItem> = emptyList()
)

class CacheStore(private val context: Context) {
    private val cacheFile: File get() = File(context.filesDir, "rjnish_cache_v2.json")
    val mediaDir: File get() = File(context.cacheDir, "media_cache").apply { mkdirs() }

    fun load(): CachedAppState {
        return try {
            if (!cacheFile.exists()) return CachedAppState()
            val root = JSONObject(cacheFile.readText(Charsets.UTF_8))

            val botsArr = root.optJSONArray("bots") ?: JSONArray()
            val bots = (0 until botsArr.length()).map { idx ->
                val o = botsArr.getJSONObject(idx)
                val skArr = o.optJSONArray("skills") ?: JSONArray()
                BotItem(
                    id = o.optString("id"),
                    name = o.optString("name"),
                    role = o.optString("role"),
                    avatar = o.optString("avatar", "✦"),
                    accentColor = o.optString("accentColor", "#D6684E"),
                    systemPrompt = o.optString("systemPrompt"),
                    model = o.optString("model"),
                    workspace = o.optString("workspace"),
                    skills = (0 until skArr.length()).map { skArr.getString(it) },
                    isMain = o.optBoolean("isMain", false),
                    isRunning = false,
                    lastMessage = o.optString("lastMessage").ifBlank { null },
                    lastMessageAt = o.optString("lastMessageAt").ifBlank { null }
                )
            }

            val chatsArr = root.optJSONArray("chats") ?: JSONArray()
            val chats = (0 until chatsArr.length()).map { i ->
                val o = chatsArr.getJSONObject(i)
                ChatItem(
                    id = o.optString("id"),
                    botId = o.optString("botId", "main"),
                    title = o.optString("title", "New Chat"),
                    sourceTitle = o.optString("sourceTitle"),
                    effort = o.optString("effort"), fast = o.optBoolean("fast"),
                    model = o.optString("model"),
                    starred = o.optBoolean("starred", false),
                    isRunning = false,
                    workspace = o.optString("workspace"),
                    worktreePath = o.optString("worktreePath"),
                    gitBranch = o.optString("gitBranch"),
                    botName = o.optString("botName", "rjnish"),
                    botAvatar = o.optString("botAvatar", "✦"),
                    botColor = o.optString("botColor", "#D6684E"),
                    lastMessage = o.optString("lastMessage").ifBlank { null },
                    messageCount = o.optInt("messageCount", 0),
                    updatedAt = o.optString("updatedAt"),
                    swarm = o.optJSONObject("swarm")?.let { parseCachedSwarm(it) } ?: SwarmConfig()
                )
            }

            val msgsObj = root.optJSONObject("messages") ?: JSONObject()
            val messagesByChat = mutableMapOf<String, List<ChatMessage>>()
            val keys = msgsObj.keys()
            while (keys.hasNext()) {
                val cid = keys.next()
                val arr = msgsObj.optJSONArray(cid) ?: JSONArray()
                messagesByChat[cid] = (0 until arr.length()).map { i ->
                    val m = arr.getJSONObject(i)
                    val stArr = m.optJSONArray("steps") ?: JSONArray()
                    ChatMessage(
                        id = m.optString("id"),
                        botId = m.optString("botId", "main"),
                        chatId = m.optString("chatId", cid),
                        role = m.optString("role"),
                        content = m.optString("content"),
                        steps = (0 until stArr.length()).map { stArr.getString(it) },
                        durationSeconds = if (m.isNull("durationSeconds")) null else m.optDouble("durationSeconds"),
                        status = m.optString("status", "done"),
                        reaction = m.optString("reaction", ""),
                        modelUsed = m.optString("modelUsed", ""),
                        createdAt = m.optString("createdAt")
                    )
                }
            }

            val modelsArr = root.optJSONArray("models") ?: JSONArray()
            val models = (0 until modelsArr.length()).map { i ->
                val m = modelsArr.getJSONObject(i)
                val efforts = m.optJSONArray("efforts") ?: JSONArray()
                ModelOption(
                    m.optString("id"), m.optString("label"),
                    List(efforts.length()) { efforts.getString(it) }, m.optBoolean("fastAvailable"),
                    m.optString("defaultEffort", "medium"),
                    subtitle = m.optString("subtitle", ""),
                    badge = m.optString("badge", ""),
                    available = m.optBoolean("available", true)
                )
            }

            val skArr = root.optJSONArray("skills") ?: JSONArray()
            val skills = (0 until skArr.length()).map {
                val s = skArr.getJSONObject(it)
                SkillItem(s.optString("name"), s.optString("description"))
            }

            val brArr = root.optJSONArray("briefs") ?: JSONArray()
            val briefs = (0 until brArr.length()).map {
                val b = brArr.getJSONObject(it)
                BriefItem(
                    id = b.optString("id"),
                    botId = b.optString("botId"),
                    botName = b.optString("botName", "rjnish"),
                    botAvatar = b.optString("botAvatar", "✦"),
                    botColor = b.optString("botColor", "#D6684E"),
                    title = b.optString("title"),
                    body = b.optString("body"),
                    isRead = b.optBoolean("isRead", false),
                    createdAt = b.optString("createdAt")
                )
            }

            CachedAppState(
                bots = bots,
                chats = chats,
                messagesByChat = messagesByChat,
                models = models,
                defaultModel = root.optString("defaultModel"),
                skills = skills,
                briefs = briefs
            )
        } catch (_: Exception) {
            CachedAppState()
        }
    }

    @Synchronized fun save(state: CachedAppState) {
        try {
            val root = JSONObject()

            val botsArr = JSONArray()
            state.bots.forEach { b ->
                botsArr.put(
                    JSONObject().apply {
                        put("id", b.id)
                        put("name", b.name)
                        put("role", b.role)
                        put("avatar", b.avatar)
                        put("accentColor", b.accentColor)
                        put("systemPrompt", b.systemPrompt)
                        put("model", b.model)
                        put("workspace", b.workspace)
                        put("skills", JSONArray(b.skills))
                        put("isMain", b.isMain)
                        put("lastMessage", b.lastMessage ?: "")
                        put("lastMessageAt", b.lastMessageAt ?: "")
                    }
                )
            }
            root.put("bots", botsArr)

            val chatsArr = JSONArray()
            state.chats.filterNot { it.temporary }.take(80).forEach { c ->
                chatsArr.put(
                    JSONObject().apply {
                        put("id", c.id)
                        put("botId", c.botId)
                        put("title", c.title)
                        put("sourceTitle", c.sourceTitle)
                        put("model", c.model)
                        put("effort", c.effort)
                        put("fast", c.fast)
                        put("starred", c.starred)
                        put("workspace", c.workspace)
                        put("worktreePath", c.worktreePath)
                        put("gitBranch", c.gitBranch)
                        put("botName", c.botName)
                        put("botAvatar", c.botAvatar)
                        put("botColor", c.botColor)
                        put("lastMessage", c.lastMessage ?: "")
                        put("messageCount", c.messageCount)
                        put("updatedAt", c.updatedAt)
                        if (c.swarm.agents.isNotEmpty() || c.swarm.enabled) {
                            put("swarm", encodeCachedSwarm(c.swarm))
                        }
                    }
                )
            }
            root.put("chats", chatsArr)

            val msgsObj = JSONObject()
            state.messagesByChat.filterKeys { id -> state.chats.any { it.id == id && !it.temporary } }.forEach { (cid, list) ->
                val arr = JSONArray()
                list.takeLast(120).forEach { m ->
                    arr.put(
                        JSONObject().apply {
                            put("id", m.id)
                            put("botId", m.botId)
                            put("chatId", m.chatId)
                            put("role", m.role)
                            put("content", m.content)
                            put("steps", JSONArray(m.steps))
                            if (m.durationSeconds != null) put("durationSeconds", m.durationSeconds)
                            put("status", m.status)
                            if (m.reaction.isNotBlank()) put("reaction", m.reaction)
                            if (m.modelUsed.isNotBlank()) put("modelUsed", m.modelUsed)
                            put("createdAt", m.createdAt)
                        }
                    )
                }
                msgsObj.put(cid, arr)
            }
            root.put("messages", msgsObj)

            val modelsArr = JSONArray()
            state.models.forEach { m ->
                modelsArr.put(JSONObject().put("id", m.id).put("label", m.label)
                    .put("efforts", JSONArray(m.efforts)).put("fastAvailable", m.fastAvailable)
                    .put("defaultEffort", m.defaultEffort)
                    .put("subtitle", m.subtitle).put("badge", m.badge).put("available", m.available))
            }
            root.put("models", modelsArr)
            root.put("defaultModel", state.defaultModel)

            val skArr = JSONArray()
            state.skills.forEach { sk ->
                skArr.put(JSONObject().put("name", sk.name).put("description", sk.description))
            }
            root.put("skills", skArr)

            val brArr = JSONArray()
            state.briefs.take(30).forEach { b ->
                brArr.put(
                    JSONObject().apply {
                        put("id", b.id)
                        put("botId", b.botId)
                        put("botName", b.botName)
                        put("botAvatar", b.botAvatar)
                        put("botColor", b.botColor)
                        put("title", b.title)
                        put("body", b.body)
                        put("isRead", b.isRead)
                        put("createdAt", b.createdAt)
                    }
                )
            }
            root.put("briefs", brArr)

            val tmp = File(context.filesDir, "rjnish_cache_v2.tmp")
            tmp.writeText(root.toString(), Charsets.UTF_8)
            tmp.renameTo(cacheFile)
        } catch (_: Exception) {
        }
    }

    fun mediaCacheFile(key: String, ext: String): File {
        val hash = MessageDigest.getInstance("SHA-256")
            .digest(key.toByteArray())
            .joinToString("") { "%02x".format(it) }
            .take(24)
        val cleanExt = ext.lowercase().replace(Regex("[^a-z0-9]"), "").ifBlank { "bin" }
        return File(mediaDir, "${hash}.$cleanExt")
    }

    /** Keep disk media cache bounded (recently used files first). */
    fun pruneMediaCache(maxBytes: Long = 256L * 1024L * 1024L) {
        try {
            val expired = System.currentTimeMillis() - 7L * 86400000L
            File(mediaDir, "partial").listFiles()?.filter { it.isFile && it.lastModified() < expired }?.forEach { it.delete() }
            val files = mediaDir.listFiles()?.filter { it.isFile } ?: return
            // Always clean out old cached APKs first
            files.filter { it.extension.equals("apk", ignoreCase = true) || it.name.endsWith(".tmp") }
                .forEach { it.delete() }
            val remaining = mediaDir.listFiles()?.filter { it.isFile }?.sortedBy { it.lastModified() } ?: return
            var total = remaining.sumOf { it.length() }
            for (f in remaining) {
                if (total <= maxBytes) break
                val len = f.length()
                if (f.delete()) total -= len
            }
        } catch (_: Exception) {
        }
    }

    private fun parseCachedSwarm(o: JSONObject): SwarmConfig {
        val arr = o.optJSONArray("agents") ?: JSONArray()
        val agents = (0 until arr.length()).mapNotNull { i ->
            val a = arr.optJSONObject(i) ?: return@mapNotNull null
            SwarmAgentSpec(
                id = a.optString("id"),
                name = a.optString("name"),
                model = a.optString("model"),
                role = a.optString("role"),
                effort = a.optString("effort"),
                fast = a.optBoolean("fast", false)
            )
        }
        return SwarmConfig(
            enabled = o.optBoolean("enabled", false),
            mode = o.optString("mode", "debate").ifBlank { "debate" },
            rounds = o.optInt("rounds", 2),
            agents = agents,
            moderatorId = o.optString("moderator_id", "")
        )
    }

    private fun encodeCachedSwarm(s: SwarmConfig): JSONObject = JSONObject().apply {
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

    companion object {
        val bitmapCache: LruCache<String, Bitmap> = object : LruCache<String, Bitmap>(24 * 1024) {
            override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount / 1024
        }
    }
}
