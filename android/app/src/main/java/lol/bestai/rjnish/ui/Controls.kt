package lol.bestai.rjnish.ui

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import lol.bestai.rjnish.data.*
import org.json.JSONObject
import java.util.Locale

@Composable
fun ControlLink(label: String, click: () -> Unit) {
    Text(label, color = DuetInk, fontFamily = AnthropicSans, fontSize = 14.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.fillMaxWidth().padding(bottom = 5.dp).clip(RoundedCornerShape(14.dp))
            .background(DuetActivePill).clickable(onClick = click).padding(12.dp))
}

@Composable
private fun Hint(text: String) {
    Text(text, color = DuetInkSecondary, fontFamily = AnthropicSans, fontSize = 13.sp, lineHeight = 19.sp)
}

@Composable
fun CodexOptions(option: ModelOption, active: ChatItem, dismiss: () -> Unit, apply: (String?, Boolean?) -> Unit) {
    val same = option.id == active.model
    var level by remember(option.id) { mutableStateOf(active.effort.takeIf { same && it in option.efforts }
        ?: option.defaultEffort.takeIf { it in option.efforts } ?: option.efforts.firstOrNull()) }
    var fast by remember(option.id) { mutableStateOf(same && active.fast && option.fastAvailable) }
    AlertDialog(onDismissRequest = dismiss, containerColor = DuetCanvas,
        title = { Text(option.label, color = DuetInk, fontFamily = AnthropicSerif) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (option.efforts.isEmpty()) {
                    Hint("Thinking controls unavailable. Reconnect after updating the Linux bridge.")
                } else {
                    Hint(if (active.id.isBlank()) "Thinking effort · new chats" else "Thinking effort · this chat")
                    option.efforts.chunked(2).forEach { pair ->
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            pair.forEach { e ->
                                val chosen = e == level
                                Text(when(e) { "xhigh" -> "Extra high"; else -> e.replaceFirstChar { it.titlecase() } },
                                    fontFamily = AnthropicSans, fontSize = 14.sp,
                                    color = if (chosen) DuetOnInk else DuetInk,
                                    modifier = Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                                        .background(if (chosen) DuetInk else DuetSurfaceMuted)
                                        .clickable { level = e }.padding(12.dp))
                            }
                        }
                    }
                    Hint(when (level) {
                        "persistent" -> "For long-running tasks."
                        "ultra" -> "Maximum reasoning with automatic delegation."
                        "low" -> "Quick answers with lighter reasoning."
                        "medium" -> "Balanced for everyday tasks."
                        else -> "More time and reasoning for complex work."
                    })
                    Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        Text(if (fast) "Fast" else "Standard", Modifier.weight(1f), color = DuetInk)
                        Switch(fast, { fast = it }, enabled = option.fastAvailable)
                    }
                    Hint(if (option.fastAvailable) "Fast can use more of your allowance. Applies from the next turn."
                        else "Fast is unavailable for this model.")
                }
            }
        },
        confirmButton = { TextButton(onClick = { apply(level, if (level == null) null else fast) }) { Text(if (level == null) "Use model only" else "Apply", color = DuetInk) } },
        dismissButton = { TextButton(onClick = dismiss) { Text("Cancel", color = DuetInkSecondary) } })
}

@Composable
fun resetCaption(q: QuotaItem): String {
    if (q.resetEpoch <= 0L) return "Resets ${q.resetAt}"
    val seconds by produceState(0L, q.resetEpoch) {
        do {
            value = q.resetEpoch - System.currentTimeMillis()/1000
            delay(1000)
        } while (value > 0)
    }
    if (seconds <= 0) return "Reset due · refreshing"
    val remaining = String.format(Locale.US, "%02d:%02d:%02d", seconds / 3600, seconds / 60 % 60, seconds % 60)
    return "Resets in $remaining  ·  ${q.resetAt}"
}

@Composable
fun ControlPanel(chat: ChatItem, client: RjnishClient, base: String, token: String, initiallyExpanded: Boolean = false, onOpen: (String) -> Unit) {
    if (chat.id.isBlank()) { Hint("Open a chat to see its context and memory."); return }
    val scope = rememberCoroutineScope()
    var state by remember(chat.id) { mutableStateOf<JSONObject?>(null) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var dialog by remember(chat.id) { mutableStateOf("") }
    var id by remember { mutableStateOf("") }
    var draft by remember { mutableStateOf("") }
    var expanded by remember(chat.id) { mutableStateOf(initiallyExpanded) }
    suspend fun run(action: String, key: String = "", text: String = "") {
        if (busy) return
        busy = true
        try {
            val result = client.controls(base, token, chat.id, action, key, text)
            error = ""
            dialog = ""
            if (action == "temporary") onOpen(result.getJSONObject("new_chat").getString("id"))
            else state = result
        } catch (_: Exception) {
            error = if (action == "read") "Chat controls unavailable. Check the Linux bridge update."
                else "Could not apply changes. Check the connection, model and running tasks."
        } finally { busy = false }
    }
    LaunchedEffect(chat.id, chat.updatedAt, chat.isRunning, base) {
        if (base.isBlank()) return@LaunchedEffect
        run("read")
        while (chat.isRunning) {
            delay(7000)
            if (dialog.isEmpty()) run("read")
        }
    }
    if (error.isNotEmpty()) {
        Hint(error)
        ControlLink("Retry") { scope.launch { run("read") } }
    }
    val data = state ?: return
    val used = data.optLong("context")
    val capacity = data.optLong("capacity")
    val reported = data.optBoolean("reported")
    val editable = data.optBoolean("editable")
    val stats = data.optJSONArray("history") ?: org.json.JSONArray()
    val mem = data.optJSONArray("memories") ?: org.json.JSONArray()
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(DuetCard).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp)) {
        Text(if (initiallyExpanded) "This chat" else chat.title.ifBlank { "This chat" }, maxLines = 2, fontFamily = RjnishDisplay, color = DuetInk, fontWeight = FontWeight.Bold)
        if (data.optString("model").startsWith("codex/")) Hint("Thinking · ${chat.effort.ifBlank { "medium" }}   /   ${if (chat.fast) "Fast" else "Standard"}")
        if (reported) {
            Text("%,d tokens".format(data.optLong("tokens")), fontFamily = AnthropicMono, color = DuetInk, fontSize = 19.sp)
            Hint("Since tracking began or your last local reset. Provider quotas reset automatically.")
        } else Hint("No reported token data yet. Tracking starts with new replies on supported models.")
        if (capacity > 0 && used > 0) {
            val fraction = (used.toFloat()/capacity).coerceIn(0f, 1f)
            Hint("Last context · ${(100*fraction).toInt()}% used · ${(capacity-used).coerceAtLeast(0)} left")
            Box(Modifier.fillMaxWidth().height(5.dp).background(DuetBorder)) {
                Box(Modifier.fillMaxWidth(fraction).height(5.dp).background(DuetTerracotta))
            }
        } else Hint("Context window unavailable")
        ControlLink(if (expanded) "Hide chat controls" else "Memory & context  ·  ${mem.length()} saved") { expanded = !expanded }
        if (expanded) {
            if (stats.length() > 0) {
                Hint("Daily tokens · last 7 days")
                val max = (0 until stats.length()).maxOf { stats.optJSONObject(it)?.optLong("tokens") ?: 0L }.coerceAtLeast(1)
                for (i in 0 until stats.length()) {
                    val row = stats.optJSONObject(i) ?: continue
                    val n = row.optLong("tokens")
                    Hint("${row.optString("day")}   ·   $n")
                    Box(Modifier.fillMaxWidth(n.toFloat()/max).height(4.dp).background(DuetTerracotta))
                }
                ControlLink("Reset local counter") { dialog = "reset" }
            }
            if (data.optBoolean("compact")) Hint("Fresh context queued for the next message.")
            else ControlLink("Compact context") { dialog = "compact" }
            if (chat.temporary) Hint("Temporary · no saved memory. Expires ${java.util.Date(data.optLong("expires")*1000)}")
            else ControlLink("New temporary chat") { dialog = "temporary" }
            if (editable) ControlLink("Add memory") { draft = ""; id = ""; dialog = "add" }
            else if (!chat.temporary) Hint("Read only · select Gemini, Codex, or Cursor to edit.")
            for (i in 0 until mem.length()) {
                val item = mem.optJSONObject(i) ?: continue
                val key = item.optString("id")
                if (key.isBlank()) continue
                val contentText = item.optString("content")
                val pinned = item.optInt("pinned") == 1
                HorizontalDivider(color = DuetBorder)
                Hint((if (pinned) "Pinned · " else "") + if (item.optString("bot_id") == "global") "All companions" else "This companion")
                Text(contentText, color = DuetInk, fontSize = 14.sp)
                if (editable) Row {
                    TextButton(onClick = { scope.launch { run(if (pinned) "unpin" else "pin",key) } }) { Text(if (pinned) "Unpin" else "Pin", color = DuetInk) }
                    TextButton(onClick = { draft = contentText; id = key; dialog = "edit" }) { Text("Edit", color = DuetInk) }
                    TextButton(onClick = { id = key; dialog = "delete" }) { Text("Delete", color = DuetDanger) }
                }
            }
        }
    }
    if (dialog.isNotEmpty()) {
        val writing = dialog in listOf("edit","add")
        AlertDialog(onDismissRequest = { dialog = "" }, containerColor = DuetCanvas,
            title = { Text(when(dialog) {
                "reset" -> "Reset token count?"
                "compact" -> "Start fresh context?"
                "temporary" -> "Temporary chat?"
                else -> dialog.replaceFirstChar { it.titlecase() } + " memory"
            }, color = DuetInk) },
            text = { Column {
                if (writing) OutlinedTextField(draft, { draft = it.take(500) }, textStyle = androidx.compose.ui.text.TextStyle(color = DuetInk), maxLines = 6)
                else Hint(when(dialog) {
                    "compact" -> "Keep the chat visible. The next turn starts a new session with saved instructions and excerpts from the latest four messages."
                    "temporary" -> "Skip saved memory and auto-delete this new chat from rjnish on Linux after 24 hours. Provider logs and files may remain."
                    "reset" -> "Only this chat’s local counter resets. History, context and provider limits stay unchanged."
                    else -> "Remove this memory from its saved scope? This cannot be undone."
                })
                if (error.isNotEmpty()) Hint(error)
            } },
            confirmButton = { TextButton(onClick = { scope.launch { run(dialog,id,draft) } }, enabled = !busy && (!writing || draft.isNotBlank())) { Text("Confirm", color = DuetInk) } },
            dismissButton = { TextButton(onClick = { dialog = "" }) { Text("Cancel", color = DuetInk) } })
    }
}

class UsageAlarm : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val label = intent.getStringExtra("label") ?: return
        NotificationHelper.notifyAgentDone(context, "", "$label · reset due", "Open Usage & Models to check your refreshed quota.")
    }
    companion object {
        fun schedule(context: Context, quotas: List<QuotaItem>) {
            val alarms = context.getSystemService(AlarmManager::class.java)
            val prefs = context.getSharedPreferences("quota-events", Context.MODE_PRIVATE)
            for (q in quotas) {
                if (q.resetEpoch <= System.currentTimeMillis()/1000) continue
                val label = "${q.family} · ${q.window}"
                val intent = Intent(context, UsageAlarm::class.java).putExtra("label", label)
                val pi = PendingIntent.getBroadcast(context, label.hashCode(), intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
                alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, q.resetEpoch*1000, pi)
                if (q.remainingPct <= 10 && prefs.getLong(label,0) != q.resetEpoch && NotificationHelper.canPost(context)) {
                    NotificationHelper.notifyAgentDone(context, "", "$label · low quota", "${q.remainingPct}% remaining. Check Usage & Models.")
                    prefs.edit().putLong(label,q.resetEpoch).apply()
                }
            }
        }
    }
}
