package lol.bestai.rjnish.ui

import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.compose.runtime.*
import androidx.work.*
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import lol.bestai.rjnish.data.*
import org.json.JSONObject
import java.security.MessageDigest

private const val TAG = "phoneSave"
private val slots = Semaphore(2)
private fun Context.history() = getSharedPreferences("phoneDownloads", Context.MODE_PRIVATE)
private fun key(source: String) = MessageDigest.getInstance("SHA-256").digest(source.toByteArray())
    .joinToString("") { "%02x".format(it) }

internal data class Saved(val ref: MediaRef, val uri: Uri, val bytes: Long, val time: Long)
internal data class Transfer(val ref: MediaRef, val percent: Int, val label: String)

private fun JSONObject.ref() = MediaRef(getString("name"), getString("source"), getBoolean("image"), getString("ext"))

internal object PhoneSaves {
    val saved = mutableStateMapOf<String, Saved>()
    val active = mutableStateMapOf<String, Transfer>()
    val failed = mutableStateMapOf<String, MediaRef>()

    private fun manager(context: Context): WorkManager? = try {
        WorkManager.getInstance(context)
    } catch (_: RuntimeException) {
        null
    }

    fun start(context: Context, ref: MediaRef) {
        val queue = manager(context) ?: run {
            Toast.makeText(context, "Downloads are unavailable right now", Toast.LENGTH_SHORT).show()
            return
        }
        val source = ref.source
        if (source in saved || source in active) return
        val id = key(source)
        val data = JSONObject().put("source", source).put("name", ref.displayName)
            .put("image", ref.isImage).put("ext", ref.ext)
        context.history().edit().putString(id, data.toString()).apply()
        failed.remove(source)
        active[source] = Transfer(ref, -1, "Queued")
        val work = OneTimeWorkRequestBuilder<PhoneSaveWorker>()
            .setInputData(workDataOf("key" to id)).addTag(TAG).addTag("file:$id")
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        queue.enqueueUniqueWork(TAG + id, ExistingWorkPolicy.KEEP, work)
    }

    fun cancel(context: Context, source: String) {
        manager(context)?.cancelUniqueWork(TAG + key(source))
    }

    suspend fun observe(context: Context) {
        val prefs = context.history()
        val existing = withContext(Dispatchers.IO) {
            prefs.all.mapNotNull { (id, raw) ->
                runCatching {
                    val row = JSONObject(raw.toString())
                    if (!row.has("uri")) return@runCatching null
                    val uri = Uri.parse(row.getString("uri"))
                    try {
                        context.contentResolver.openFileDescriptor(uri, "r")?.close()
                    } catch (_: java.io.FileNotFoundException) {
                        prefs.edit().remove(id).apply()
                        return@runCatching null
                    }
                    Saved(row.ref(), uri, row.optLong("bytes"), row.optLong("time"))
                }.getOrNull()
            }
        }
        saved.clear()
        existing.forEach { saved[it.ref.source] = it }
        val queue = withContext(Dispatchers.IO) { manager(context) } ?: return
        queue.getWorkInfosByTagFlow(TAG).collect { infos ->
            val current = mutableMapOf<String, Transfer>()
            val errors = mutableMapOf<String, MediaRef>()
            for (info in infos) {
                val id = info.tags.firstOrNull { it.startsWith("file:") }?.substringAfter(':') ?: continue
                val row = runCatching { prefs.getString(id, null)?.let { JSONObject(it) } }.getOrNull() ?: continue
                val ref = runCatching { row.ref() }.getOrNull() ?: continue
                val source = ref.source
                if (row.has("uri")) {
                    saved[source] = Saved(ref, Uri.parse(row.getString("uri")), row.optLong("bytes"), row.optLong("time"))
                } else if (!info.state.isFinished) {
                    current[source] = Transfer(ref, info.progress.getInt("percent", -1),
                        info.progress.getString("label") ?: if (info.runAttemptCount > 0) "Connecting…" else "Queued")
                } else if (info.state == WorkInfo.State.FAILED) errors[source] = ref
            }
            active.keys.toList().filterNot { it in current }.forEach { active.remove(it) }
            active.putAll(current)
            failed.keys.toList().filterNot { it in errors }.forEach { failed.remove(it) }
            failed.putAll(errors - current.keys)
        }
    }
}

class PhoneSaveWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = slots.withPermit {
        val app = applicationContext
        val id = inputData.getString("key") ?: return Result.failure()
        val row = JSONObject(app.history().getString(id, null) ?: return Result.failure())
        if (row.has("uri")) return Result.success()
        val ref = row.ref()
        val client = RjnishClient.shared
        try {
            val config = PrefsStore(app).load()
            val base = if (ref.source.startsWith("http")) "" else client.detectEngine(config).activeBaseUrl
            if (base.isBlank() && !ref.source.startsWith("http") && runAttemptCount < 4) return Result.retry()
            val file = client.downloadMedia(CacheStore(app), base, config.authToken, ref.source, ref.ext) { done, total ->
                val pct = if (total > 0) (100L * done / total).toInt().coerceIn(0,100) else -1
                setProgressAsync(workDataOf("percent" to pct, "label" to transferLabel(done, total)))
            }
            setProgress(workDataOf("label" to "Saving to phone…"))
            withContext(Dispatchers.IO) {
                val job = currentCoroutineContext().job
                val uri = saveFileToPhoneStorage(app, file, ref.displayName, ref.ext) { job.ensureActive() }
                row.put("uri", uri.toString()).put("bytes", file.length()).put("time", System.currentTimeMillis())
                app.history().edit().putString(id, row.toString()).commit()
            }
            Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            currentCoroutineContext().ensureActive()
            if (runAttemptCount < 3 && (e is java.io.IOException || e.message?.contains("interrupted") == true))
                return Result.retry()
            withContext(Dispatchers.Main) { Toast.makeText(app, "Couldn’t save " + ref.displayName, Toast.LENGTH_SHORT).show() }
            Result.failure()
        }
    }
}
