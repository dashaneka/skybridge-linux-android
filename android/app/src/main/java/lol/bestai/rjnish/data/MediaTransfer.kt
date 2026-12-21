package lol.bestai.rjnish.data

import java.io.File
import java.io.IOException
import java.io.FileOutputStream
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.Request
import okhttp3.Response

internal class TransferFailure(message: String) : Exception(message)

internal object MediaTransfer {
    private const val chunk = 16L * 1024 * 1024
    private val locks = Array(64) { Mutex() }
    private val range = Regex("""bytes (\d+)-(\d+)/(\d+)""")

    suspend fun fetch(target: File, request: Request, fresh: Boolean,
                      progress: (Long, Long) -> Unit,
                      execute: (Request) -> Response): File =
        locks[target.hashCode().and(63)].withLock {
            if (!fresh && target.length() > 0) return@withLock target
            val dir = File(target.parentFile, "partial").apply { mkdirs() }
            val part = File(dir, target.name + ".part")
            val stamp = File(dir, target.name + ".validator")
            fun reset() {
                for (f in listOf(part, stamp)) if (f.exists() && !f.delete())
                    throw TransferFailure("Cannot clear incomplete file")
            }
            if (fresh || !stamp.isFile || stamp.length() == 0L) reset()
            var failures = 0
            var whole = false
            var expected = -1L
            val buffer = ByteArray(64 * 1024)
            while (true) {
                currentCoroutineContext().ensureActive()
                val start = part.length()
                val validator = if (start > 0 && stamp.isFile) stamp.readText() else ""
                val builder = request.newBuilder().header("Accept-Encoding", "identity")
                if (!whole) builder.header("Range", "bytes=$start-" + (start + chunk - 1))
                if (validator.isNotBlank()) builder.header("If-Range", validator)
                try {
                    execute(builder.build()).use { response ->
                        val code = response.code
                        if (code == 416 && !whole) {
                            reset()
                            whole = true
                            return@use
                        }
                        if (code in listOf(408, 429, 500, 502, 503, 504)) throw IOException("HTTP $code")
                        if (code != 200 && code != 206) throw TransferFailure("Download failed (HTTP $code)")
                        val body = response.body ?: throw IOException("Missing response")
                        val tag = response.header("ETag")?.takeUnless { it.startsWith("W/") }
                            ?: response.header("Last-Modified").orEmpty()
                        val append = code == 206
                        val end: Long
                        if (append) {
                            val fields = range.matchEntire(response.header("Content-Range").orEmpty())
                                ?.groupValues ?: throw TransferFailure("Missing file range")
                            val first = fields[1].toLong()
                            end = fields[2].toLong() + 1
                            val total = fields[3].toLong()
                            if (first != start || end <= start || end > total ||
                                (expected >= 0 && expected != total) || (start > 0 && validator != tag) ||
                                (tag.isBlank() && end < total)) {
                                reset()
                                if (whole) throw TransferFailure("File changed or invalid range. Retry the download.")
                                whole = true
                                expected = -1
                                return@use
                            }
                            expected = total
                        } else {
                            // If-Range mismatch or a host without range support.
                            reset()
                            expected = body.contentLength()
                            end = expected
                        }
                        var done = if (append) start else 0L
                        if (expected - done > dir.usableSpace) throw TransferFailure("Free some phone storage and retry")
                        if (done == 0L) stamp.writeText(tag)
                        progress(done, expected)
                        var last = System.nanoTime()
                        FileOutputStream(part, append).use { out ->
                            val input = body.byteStream()
                            while (true) {
                                currentCoroutineContext().ensureActive()
                                val n = input.read(buffer)
                                if (n < 0) break
                                if (end >= 0 && done + n > end) {
                                    reset()
                                    throw TransferFailure("Unexpected file length")
                                }
                                out.write(buffer, 0, n)
                                done += n
                                if (System.nanoTime() - last > 250_000_000L) {
                                    progress(done, expected)
                                    last = System.nanoTime()
                                }
                            }
                        }
                        if ((end >= 0 && done != end) || done != part.length()) throw IOException("Short transfer")
                        if (expected < 0 || done == expected) {
                            if (!part.renameTo(target)) throw TransferFailure("Cannot finalize download")
                            stamp.delete()
                            progress(done, done)
                            return@withLock target
                        }
                        failures = 0
                    }
                } catch (e: IOException) {
                    currentCoroutineContext().ensureActive()
                    if (stamp.length() == 0L) { reset(); whole = true }
                    if (e.message?.contains("ENOSPC") == true) throw TransferFailure("Phone storage is full")
                    if (++failures > 6) throw TransferFailure("Connection interrupted. Tap again to retry.")
                    delay(500L shl (failures - 1))
                }
            }
            @Suppress("UNREACHABLE_CODE")
            target
        }
}
