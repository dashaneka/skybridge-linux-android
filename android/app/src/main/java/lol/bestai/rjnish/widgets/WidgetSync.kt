package lol.bestai.rjnish.widgets

import android.app.job.*
import android.content.*
import android.graphics.Bitmap
import kotlinx.coroutines.*
import lol.bestai.rjnish.data.*
import lol.bestai.rjnish.ui.decodeSampledBitmap
import lol.bestai.rjnish.ui.extractMediaRefs
import java.text.SimpleDateFormat
import java.util.*

internal fun Context.refreshWidgets(immediate: Boolean = false) {
    val needsNetwork = ids().any { id -> spec(id)?.feeds?.any { it != "pins" && it in liveSources } == true }
    val info = JobInfo.Builder(46192, ComponentName(this, WidgetSync::class.java))
        .apply {
            if (needsNetwork) {
                setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                if (immediate) setOverrideDeadline(2500L)
            } else {
                setOverrideDeadline(1000L)
            }
        }.build()
    getSystemService(JobScheduler::class.java).schedule(info)
}

class WidgetSync : JobService() {
    private var task: Job? = null

    override fun onStartJob(params: JobParameters): Boolean {
        task?.cancel()
        task = CoroutineScope(Dispatchers.Main).launch {
            try {
                withContext(Dispatchers.IO) { update() }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Leave the last good snapshot in place until the next scheduled refresh.
            } finally {
                if (isActive) jobFinished(params,false)
            }
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        task?.cancel()
        task = null
        return false
    }

    override fun onDestroy() {
        task?.cancel()
        task = null
        super.onDestroy()
    }

    // Rotate only photos already cached from Pinterest conversations. Never fetch arbitrary URLs.
    private fun pinPhoto(): Bitmap? {
        val cache = CacheStore(this)
        val state = cache.load()
        return state.chats.asSequence().filter { !it.temporary &&
            Regex("(?i)pinterest|\\bpins?\\b").containsMatchIn(it.title + " " + it.botName) }
            .flatMap { state.messagesByChat[it.id].orEmpty().asReversed().asSequence() }
            .filter { it.role == "assistant" }
            .flatMap { extractMediaRefs(it.content, false).asSequence() }
            .filter { it.isImage }.distinctBy { it.source }
            .map { cache.mediaCacheFile(it.source,it.ext) }.filter { it.isFile }
            .take(40).toList().shuffled().firstNotNullOfOrNull { decodeSampledBitmap(it,360) }
    }

    private suspend fun update() {
        val widgets = ids().asList().mapNotNull { id -> spec(id)?.takeIf { it.live }?.let { id to it } }
        val feeds = widgets.flatMap { it.second.feeds }.toSet()
        if (feeds.isEmpty()) return
        val client = RjnishClient.shared
        val config = PrefsStore(this).load()
        val started = System.currentTimeMillis()
        val remote = feeds.filter { it in liveSources && it != "pins" }.toSet()
        if (remote.isNotEmpty()) {
            var status = client.detectEngine(config)
            if (!status.online && status.routeLabel == "Offline") {
                delay(1300)
                status = client.detectEngine(config)
            }
            val engine = status
            val needsQuota = "codex" in feeds || "gemini" in feeds || "cursor" in feeds
            val quotas = if (engine.online && needsQuota) runCatching {
                client.getUsageQuota(engine.activeBaseUrl,config.authToken,refresh = true)
            }.getOrNull() else null
            withContext(Dispatchers.Main) {
                if (PrefsStore(this@WidgetSync).load() == config) {
                    publishDashboard(engine,quotas,remote,started,if (engine.online) "Usage" else engine.routeLabel)
                }
            }
            if ("briefs" in remote) {
                val text = if (!engine.online) null else runCatching {
                    client.listBriefs(engine.activeBaseUrl,config.authToken).take(5).joinToString("\n") {
                        ConversationText.masked(it.title.take(60)) + "  ·  " + ConversationText.preview(it.body).take(160)
                    }.ifBlank { "No briefings yet" }
                }.getOrNull()
                withContext(Dispatchers.Main) {
                    if (PrefsStore(this@WidgetSync).load() == config) {
                        for ((id, specBefore) in widgets) {
                            if ("briefs" in specBefore.feeds && spec(id)?.feeds == specBefore.feeds)
                                publishBriefs(id,text,started,if (engine.online) "Usage" else engine.routeLabel)
                        }
                    }
                }
            }
        }
        if ("pins" !in feeds) return
        val picture = runCatching { pinPhoto() }.getOrNull()
        for ((id, initial) in widgets) {
            if ("pins" !in initial.feeds) continue
            currentCoroutineContext().ensureActive()
            if (picture != null) runCatching {
                fileStreamPathForPin(id).outputStream().use { picture.compress(Bitmap.CompressFormat.JPEG,88,it) }
            }
            withContext(Dispatchers.Main) {
                if (spec(id)?.feeds != initial.feeds) return@withContext
                storage().edit().putString("data$id","Open a Pinterest chat with images first")
                    .putString("stamp$id",SimpleDateFormat("EEE HH:mm",Locale.getDefault()).format(Date())).apply()
                render(id,picture)
            }
        }
    }
}
