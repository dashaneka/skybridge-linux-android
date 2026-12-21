package lol.bestai.rjnish.widgets

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import lol.bestai.rjnish.data.*
import lol.bestai.rjnish.ui.*
import androidx.compose.ui.draw.clip

private val coral = Color(0xFFB5C9FF)
private val paper = Color(0xFFEDF1FF)

class WidgetStudio : ComponentActivity() {
    override fun onCreate(state: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        super.onCreate(state)
        val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,-1)
        val request = intent.getStringExtra("request").orEmpty().take(1200)
        val initial = spec(id) ?: intent.getStringExtra("draft")?.let(WidgetSpec::decode)
            ?: if (request.isBlank()) WidgetSpec("My morning",listOf("codex","gemini","linux"),style = "ocean") else WidgetSpec.describe(request)
        setContent {
            val prefs = remember { PrefsStore(this) }
            RjnishTheme(prefs.loadThemeMode(),prefs.loadFontPreset()) {
                val dark = DuetIsDark
                LaunchedEffect(dark) {
                    val bars = if (dark) SystemBarStyle.dark(0) else SystemBarStyle.light(0,0)
                    enableEdgeToEdge(statusBarStyle=bars,navigationBarStyle=bars)
                }
                Studio(id,initial,request)
            }
        }
    }

    private suspend fun design(description: String): WidgetSpec {
        val client = RjnishClient.shared
        val config = PrefsStore(this).load()
        val engine = client.detectEngine(config)
        check(engine.online)
        val base = engine.activeBaseUrl
        val chat = client.createChat(base,config.authToken,title = "Widget design")
        val prompt = """
            Design an Android home screen widget. Do not use tools, execute code, or make changes.
            Return just one fenced rjnish-widget JSON block like
            {"title":"My day","feeds":"linux,codex","style":"ember","text":""}
            feeds is a comma separated string of supported sources only: linux for laptop status, codex, gemini, or cursor for usage, briefs for existing routines, chat for a shortcut, tasks for a checklist, score for two scores, note for custom static content, pins alone for cached Pinterest images.
            Choose style ember, ocean or moss. Use newline-separated text for tasks, two team names for score, or short note content. No invented live data. Return UNSUPPORTED for unavailable sources.
            User request
            $description
        """.trimIndent()
        val result = client.streamChat(base,config.authToken,chat.id,prompt).first {
            it is StreamEvent.Done || it is StreamEvent.Error
        }
        val body = (result as? StreamEvent.Done)?.message?.content.orEmpty()
        val fenced = Regex("```(?:rjnish-widget|json)?\\s*(\\{[\\s\\S]*?\\})\\s*```", RegexOption.IGNORE_CASE)
            .find(body)?.groupValues?.getOrNull(1)
        val candidate = fenced ?: run {
            val start = body.indexOf('{')
            val end = body.lastIndexOf('}')
            if (start in 0 until end) body.substring(start, end + 1) else ""
        }
        return WidgetSpec.decode(candidate) ?: error("Unsupported")
    }

    @OptIn(ExperimentalLayoutApi::class)
    @Composable
    private fun Studio(id: Int, initial: WidgetSpec, request: String) {
        var encoded by rememberSaveable { mutableStateOf(initial.encode()) }
        val w = remember(encoded) { WidgetSpec.decode(encoded) ?: initial }
        var title by rememberSaveable { mutableStateOf(initial.title) }
        var prompt by rememberSaveable { mutableStateOf(request) }
        var busy by remember { mutableStateOf(false) }
        var error by remember { mutableStateOf("") }
        val scope = rememberCoroutineScope()
        fun replace(spec: WidgetSpec) { encoded = spec.encode(); title = spec.title; error = "" }
        Column(Modifier.fillMaxSize().background(DuetCanvas).safeDrawingPadding().imePadding()
            .verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Widget Studio", fontFamily = RjnishEditorialDisplay, color = DuetInk, fontSize = 30.sp)
                TextButton(onClick = { finish() }) { Text("Close") }
            }
            Text("Preview  ·  sample data",color = GlassAction)
            val shape = RoundedCornerShape(26.dp)
            Box(Modifier.fillMaxWidth().clip(shape)) {
            SkyArt(Modifier.matchParentSize())
            Column(Modifier.fillMaxWidth().padding(16.dp).background(when(w.style) {
                "ocean" -> Color(0xFF324573)
                "moss" -> Color(0xFF2B422F)
                else -> Color(0xFF4B3027)
            }.copy(alpha=.88f),shape).padding(18.dp),verticalArrangement = Arrangement.spacedBy(9.dp)) {
                Row {
                    Text(title,Modifier.weight(1f),color = paper,fontWeight = FontWeight.Bold,fontSize = 19.sp)
                    Text(if (w.live) "↻     •••" else "•••",color = paper)
                }
                w.feeds.forEach { key ->
                    if (key == "codex" || key == "gemini" || key == "cursor") {
                        SampleLimits(sources.getValue(key))
                    } else Text(when(key) {
                        "linux" -> "Linux  ·  78%  ·  LAN"
                        "briefs" -> "Your latest morning briefing"
                        "tasks" -> w.items.take(4).joinToString("\n") { if (it.startsWith("✓ ")) it else "○  $it" }.ifBlank { "Add your first task" }
                        "score" -> w.items.getOrNull(0).orEmpty().ifBlank { "A" } + "   " + w.a + "  —  " + w.b + "   " + w.items.getOrNull(1).orEmpty().ifBlank { "B" }
                        "note" -> w.text.take(240).ifBlank { "Your note" }
                        "pins" -> "A rotating image from cached Pinterest chats"
                        else -> "Ask rjnish  ↗"
                    },color = paper,fontSize = 15.sp)
                }
            }
            }
            OutlinedTextField(prompt,{ prompt = it.take(1200) }, Modifier.fillMaxWidth(), enabled = !busy,
                label = { Text("Describe your widget") }, placeholder = { Text("Linux battery and Gemini limits") },
                shape = RoundedCornerShape(16.dp), maxLines = 5)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(onClick = { replace(WidgetSpec.describe(prompt)) },enabled = prompt.isNotBlank() && !busy) {
                    Text("Try locally")
                }
                Button(onClick = {
                    busy = true
                    error = ""
                    scope.launch {
                        try { replace(design(prompt)) }
                        catch (e: CancellationException) { throw e }
                        catch (_: Exception) { error = "No usable design returned. Check your connection or choose sources below." }
                        finally { busy = false }
                    }
                },enabled = prompt.isNotBlank() && !busy) { Text(if (busy) "Designing…" else "Design with AI") }
            }
            Text("AI sends the description to a new rjnish chat. Local design stays on this phone.",color = DuetInkSecondary,fontSize = 13.sp)
            if (error.isNotEmpty()) Text(error,color = GlassAction)
            OutlinedTextField(title,{ title = it.take(42) },Modifier.fillMaxWidth(),label = { Text("Title") },singleLine = true)
            Text("Sources",color = DuetInk,fontWeight = FontWeight.Bold)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                sources.forEach { (key,name) ->
                    FilterChip(key in w.feeds, onClick = {
                        val next = when {
                            key in w.feeds -> w.feeds - key
                            key == "pins" -> listOf(key)
                            else -> w.feeds.filterNot { it == "pins" || (key in textFeeds && it in textFeeds) } + key
                        }
                        if (next.isNotEmpty()) encoded = w.copy(feeds = next).encode()
                    }, label = { Text(name) })
                }
            }
            if (w.feeds.any { it in textFeeds }) {
                OutlinedTextField(w.text,{ encoded = w.copy(text = it.take(1800)).encode() },Modifier.fillMaxWidth(),
                    label = { Text(when {
                        "tasks" in w.feeds -> "One task per line · up to 30"
                        "score" in w.feeds -> "Team A and B · one per line"
                        else -> "Note"
                    }) },minLines = 2,maxLines = 8)
            }
            if ("score" in w.feeds) TextButton(onClick = { encoded = w.copy(a=0,b=0).encode() }) { Text("Reset scores") }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                styles.forEach { style -> FilterChip(w.style == style, { encoded = w.copy(style = style).encode() },
                    label = { Text(style.replaceFirstChar { it.uppercase() }) }) }
            }
            Text("Anyone who can see your home screen can read this widget.",color = DuetInkSecondary,fontSize = 13.sp)
            Button(onClick = {
                val final = w.copy(title = title.trim())
                if (id > 0) { save(id,final); finish() }
                else if (runCatching { pin(final) }.getOrDefault(false)) finish()
                else error = "Long-press the home screen, choose Widgets → rjnish, then tap Set up."
            }, enabled = title.isNotBlank() && !busy && ("tasks" !in w.feeds || w.text.lines().count { it.isNotBlank() } <= 30),
                modifier = Modifier.fillMaxWidth().height(52.dp)) { Text(if (id>0) "Save widget" else "Add to home screen") }
        }
    }
}

private val textFeeds = setOf("tasks","note","score")

@Composable
internal fun WidgetOffer(request: String = "", draft: String? = null) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val parsed = remember(draft) { draft?.let(WidgetSpec::decode) }
    if (draft != null && parsed == null) {
        Text("Unsupported widget design",color = GlassAction)
        return
    }
    TextButton(onClick = {
        context.startActivity(Intent(context,WidgetStudio::class.java).putExtra("request",request.take(1200))
            .putExtra("draft",parsed?.encode()))
    }) { Text(if (parsed != null) "Preview widget · " + parsed.title else "Design home screen widget  ↗",color = lol.bestai.rjnish.ui.GlassAction) }
}

@Composable
private fun SampleLimits(name: String) {
    Text(name, color = paper, fontWeight = FontWeight.Bold, fontSize = 14.sp)
    Row(Modifier.fillMaxWidth(),horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        listOf("5 hr","Weekly").forEachIndexed { i, window ->
            val left = if (i == 0) 64 else 38
            Column(Modifier.weight(1f),verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("$window  ·  $left% left",color = paper,fontSize = 13.sp,fontWeight = FontWeight.Bold)
                val shape = RoundedCornerShape(4.dp)
                Box(Modifier.fillMaxWidth().height(6.dp).background(Color.White.copy(alpha=.2f),shape)) {
                    Box(Modifier.fillMaxWidth(left / 100f).height(6.dp)
                        .background(if (i == 0) Color(0xFF8CE4D4) else coral,shape))
                }
                Text(if (i == 0) "Resets 14 Dec · 19:30" else "Resets 18 Dec · 09:00",
                    color = Color(0xFFE4E3EA),fontSize = 11.sp)
            }
        }
    }
}
