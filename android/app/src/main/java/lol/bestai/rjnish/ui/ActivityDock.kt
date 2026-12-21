package lol.bestai.rjnish.ui

import android.content.Intent
import android.text.format.Formatter
import android.widget.Toast
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.*
import lol.bestai.rjnish.data.*

@Composable
internal fun TransferBar(percent: Int) {
    val fraction by animateFloatAsState(percent.coerceIn(0,100) / 100f, label = "Download")
    val bar = Modifier.fillMaxWidth().padding(top = 7.dp).height(4.dp)
    if (percent < 0) LinearProgressIndicator(modifier = bar, color = DuetTerracotta)
    else LinearProgressIndicator(progress = { fraction }, modifier = bar, color = DuetTerracotta,
        trackColor = DuetBorder)
}

@Composable
private fun Action(label: String, color: Color = GlassAction, click: () -> Unit) {
    Text(label, fontFamily = AnthropicSans, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
        color = color, modifier = Modifier.clickable(onClick = click).padding(10.dp))
}

@Composable
internal fun SaveControl(ref: MediaRef, ink: Color, withLabel: Boolean = false) {
    val context = LocalContext.current
    val source = ref.source
    when {
        source in PhoneSaves.saved -> Text("Saved ✓", color = if (ink == Color.White) ink else
            if (DuetIsDark) Color(0xff89d8a6) else Color(0xff247348), fontFamily = AnthropicSans,
            fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(8.dp))
        source in PhoneSaves.active -> Action("Cancel", ink) { PhoneSaves.cancel(context, source) }
        source in PhoneSaves.failed -> Action("Retry", ink) { PhoneSaves.start(context, ref) }
        withLabel -> Action("Save", ink) { PhoneSaves.start(context, ref) }
        else -> IconButton(onClick = { PhoneSaves.start(context, ref) }) {
            Icon(Icons.Rounded.Download, "Save to phone", tint = ink, modifier = Modifier.size(20.dp))
        }
    }
}

@Composable
private fun Entry(title: String, detail: String, badge: String, percent: Int? = null,
                  open: (() -> Unit)? = null, action: @Composable () -> Unit) {
    Surface(color = DuetCard, shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f).then(if (open != null) Modifier.clickable(onClick = open) else Modifier)
                .padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(40.dp).background(DuetTerracotta.copy(.11f), RoundedCornerShape(13.dp)),
                    contentAlignment = Alignment.Center) {
                    if (badge == "✦") SkyBloom(SkyBlue, Modifier.size(31.dp)) else Text(badge.take(4), fontFamily = AnthropicSans, fontSize = if (badge.length == 1) 19.sp else 10.sp,
                        color = GlassAction, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.width(10.dp))
                Column {
                    Text(title, fontFamily = AnthropicSans, fontWeight = FontWeight.SemiBold, color = DuetInk,
                        fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(detail, fontFamily = AnthropicSans, color = DuetInkSecondary, fontSize = 12.sp,
                        lineHeight = 17.sp, maxLines = 6, overflow = TextOverflow.Ellipsis)
                    if (percent != null) TransferBar(percent)
                }
            }
            action()
        }
    }
}

@Composable
private fun Section(text: String) {
    Text(text, fontFamily = RjnishEditorialDisplay, color = DuetInk, fontSize = 23.sp,
        fontWeight = FontWeight.Normal, modifier = Modifier.padding(start = 6.dp, top = 10.dp))
}

private fun MediaRef.category() = when {
    isImage -> "Photos"
    ext in setOf("mp4","mov","webm","mkv","m4v","avi") -> "Videos"
    else -> "Files"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ActivityDock(chats: List<ChatItem>, current: String?, client: RjnishClient, cache: CacheStore,
                          base: String, token: String, foreground: Boolean, jump: (String) -> Unit,
                          stop: (String, String) -> Unit, showDownloads: String, consumed: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val running = remember(chats) { chats.filter { it.isRunning } }
    var page by remember { mutableStateOf("") }
    LaunchedEffect(showDownloads) {
        if (showDownloads.isNotEmpty() && current == null) {
            page = showDownloads
            consumed()
        }
    }
    var live by remember(base) { mutableStateOf(LiveWork()) }
    var files by remember(base) { mutableStateOf<List<LaptopFile>>(emptyList()) }
    var refreshing by remember { mutableStateOf(false) }
    var unavailable by remember { mutableStateOf(false) }
    var preview by remember { mutableStateOf<MediaRef?>(null) }
    var filter by remember { mutableStateOf("All") }
    var confirm by remember { mutableStateOf(false) }
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    LaunchedEffect(base, foreground, running.map { it.id }, page) {
        if (!foreground || base.isBlank()) return@LaunchedEffect
        while (isActive) {
            try {
                live = client.activity(base, token)
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { live = LiveWork(); break }
            if (running.isEmpty() && live.downloads.isEmpty() && page.isBlank()) break
            delay(if (live.downloads.isNotEmpty()) 950 else if (page.isEmpty()) 4500 else 2200)
        }
    }
    LaunchedEffect(base, page, live.downloads.keys, running.size) {
        if (page != "Downloads") return@LaunchedEffect
        unavailable = base.isBlank()
        if (unavailable) return@LaunchedEffect
        refreshing = true
        try { files = client.recentFiles(base, token) }
        catch (e: CancellationException) { throw e }
        catch (_: Exception) { unavailable = true }
        finally { refreshing = false }
    }
    val downloads = PhoneSaves.active.size + live.downloads.size
    val others = running.count { it.id != current }
    val helpers = live.jobs[current]?.helpers.orEmpty()
    val summary = listOfNotNull(
        when {
            others == 0 -> null
            current == null -> "$others working"
            others == 1 -> "1 other chat working"
            else -> "$others other chats working"
        },
        if (helpers.isNotEmpty()) "${helpers.size} helpers" else null,
        if (downloads > 0) "$downloads downloading" else null
    ).joinToString(" · ")
    if (summary.isNotEmpty()) {
        Surface(onClick = { page = "Activity" }, color = DuetSurfaceMuted, shape = RoundedCornerShape(22.dp),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 4.dp)) {
            Row(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                SkyBloom(Color(0xFFFF9962), Modifier.size(29.dp))
                if (others + helpers.size > 1) SkyBloom(Color(0xFFAD9AFA), Modifier.offset(x=(-6).dp).size(29.dp))
                Spacer(Modifier.width(6.dp))
                Text(summary, color = DuetInk, fontFamily = AnthropicSans, fontSize = 13.sp,
                    fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                if (downloads > 0) Icon(Icons.Rounded.Download,"Downloads",Modifier.size(21.dp),tint=GlassAction)
                Text("  ›",color = GlassAction,fontSize=20.sp)
            }
        }
    }
    if (current != null && helpers.isNotEmpty()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            helpers.entries.take(3).forEach { (name, label) ->
                val done = listOf("finished", "reviewed", "verified").any { label.startsWith(it) }
                Column(Modifier.weight(1f).background(DuetCard, RoundedCornerShape(13.dp)).padding(9.dp)) {
                    Text(name, color = DuetInk, fontFamily = AnthropicSans, fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(if (done) "Done ✓" else ConversationText.masked(label), color = DuetInkSecondary,
                        fontFamily = AnthropicSans, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
    if (page.isEmpty()) return
    val activity = page == "Activity"
    ModalBottomSheet(onDismissRequest = { page = "" }, sheetState = sheet, containerColor = DuetCanvas) {
        val saved = PhoneSaves.saved.values.sortedByDescending { it.time }
        val all = (PhoneSaves.active.values.map { it.ref } + PhoneSaves.failed.values +
            saved.map { it.ref } + files.map { it.ref }).distinctBy { it.source }
            .filter { filter == "All" || it.category() == filter }
        val pending = all.filter { it.source !in PhoneSaves.saved && it.source !in PhoneSaves.active }
        Column(Modifier.fillMaxWidth().fillMaxHeight(.82f).padding(horizontal = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(if (activity) "Happening now" else "Downloads", color = DuetInk,
                    fontFamily = AnthropicSerif, fontSize = 28.sp, modifier = Modifier.weight(1f))
                if (activity && running.size > 1) Action("Stop all") { confirm = true }
                if (!activity && pending.isNotEmpty()) Action("Save all") { pending.forEach { PhoneSaves.start(context, it) } }
            }
            val categories = listOf("All", "Photos", "Videos", "Files")
            if (activity) Action("Downloads ›") { page = "Downloads" }
            else SkyOptions(categories,categories.indexOf(filter)) { filter = categories[it] }
            Spacer(Modifier.height(8.dp))
            key(page, filter) {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 32.dp)) {
                    if (activity) {
                        if (running.isNotEmpty()) item { Section("Working (${running.size})") }
                        items(running, key = { it.id }) { chat ->
                            val job = live.jobs[chat.id]
                            val details = job?.helpers?.takeIf { it.isNotEmpty() }?.entries
                                ?.joinToString("\n") { (name, state) -> ConversationText.masked("$name · $state") }
                                ?: liveActivityLabel(job?.step ?: chat.liveStep)
                            Entry(chat.title, details, "✦", open = { page = ""; jump(chat.id) }) {
                                Action("Stop") { stop(chat.id, job?.id.orEmpty()) }
                            }
                        }
                        if (running.isEmpty() && downloads == 0) item { Section("All caught up") }
                        if (downloads > 0) item { Section("Downloading ($downloads)") }
                        items(PhoneSaves.active.values.toList(), key = { it.ref.source }) { task ->
                            Entry(task.ref.displayName, task.label + " · To phone", task.ref.ext.uppercase(), task.percent) {
                                SaveControl(task.ref, GlassAction)
                            }
                        }
                    }
                    if (activity || filter == "All") items(live.downloads.toList(), key = { "live:" + it.first }) { (id, pct) ->
                        Entry("Media download", if (pct < 0) "On laptop" else "$pct% · On laptop", "↓", pct) {
                            Action("Cancel") {
                                scope.launch {
                                    if (!runCatching { client.cancelDownload(base, token, id) }.getOrDefault(false))
                                        Toast.makeText(context, "Download no longer available", Toast.LENGTH_SHORT).show()
                                }
                            }
                        }
                    }
                    if (activity && saved.isNotEmpty()) {
                        item { Section("Recently saved") }
                        items(saved.take(3), key = { "saved:" + it.ref.source }) { file ->
                            Entry(file.ref.displayName, "On phone", file.ref.ext.uppercase(), open = {
                                try {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, file.uri)
                                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
                                } catch (_: Exception) { preview = file.ref }
                            }) { SaveControl(file.ref, GlassAction, true) }
                        }
                    }
                    if (!activity) {
                        if (refreshing) item { Section("Checking laptop…") }
                        if (unavailable) item { Section("Laptop files unavailable") }
                        if (!refreshing && all.isEmpty() && live.downloads.isEmpty()) item { Section("No downloads here yet") }
                        items(all, key = { it.source }) { ref ->
                            val local = PhoneSaves.saved[ref.source]
                            val task = PhoneSaves.active[ref.source]
                            val remote = files.firstOrNull { it.ref.source == ref.source }
                            val size = local?.bytes ?: remote?.size ?: 0L
                            val label = when {
                                local != null -> "Ready on phone"
                                task != null -> task.label
                                ref.source in PhoneSaves.failed -> "Save failed"
                                else -> "On laptop · " + remote?.chat.orEmpty()
                            }
                            Entry(ref.displayName, (if (size > 0) Formatter.formatShortFileSize(context, size) + " · " else "") + label,
                                ref.ext.uppercase(), task?.percent, open = {
                                    if (local == null) preview = ref
                                    else try {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, local.uri)
                                            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
                                    } catch (_: Exception) { preview = ref }
                                }) { SaveControl(ref, GlassAction, true) }
                        }
                    }
                }
            }
        }
    }
    if (confirm) AlertDialog(onDismissRequest = { confirm = false }, title = { Text("Stop all working chats?") },
        text = { Text("This also clears their queued messages.") },
        confirmButton = { TextButton(onClick = {
            confirm = false
            running.forEach { stop(it.id, live.jobs[it.id]?.id.orEmpty()) }
        }) { Text("Stop all") } },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text("Keep working") } })
    preview?.let { InAppFileViewerDialog(it, client, cache, base, token) { preview = null } }
}
