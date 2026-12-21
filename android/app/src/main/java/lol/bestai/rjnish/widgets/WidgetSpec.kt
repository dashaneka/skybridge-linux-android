package lol.bestai.rjnish.widgets

import org.json.JSONObject

internal val sources = linkedMapOf(
    "linux" to "Linux", "codex" to "Codex", "gemini" to "Gemini", "cursor" to "Cursor",
    "briefs" to "Briefings", "tasks" to "Checklist", "score" to "Scoreboard",
    "note" to "Note", "chat" to "Quick chat", "pins" to "Pinterest"
)
internal val styles = listOf("ember", "ocean", "moss")
internal val liveSources = setOf("linux", "codex", "gemini", "cursor", "briefs", "pins")

internal data class WidgetSpec(
    val title: String, val feeds: List<String>, val text: String = "",
    val style: String = "ember", val a: Int = 0, val b: Int = 0
) {
    val live get() = feeds.any { it in liveSources }
    val items get() = text.lines().filter { it.isNotBlank() }.take(30)
    fun toggle(index: Int): WidgetSpec {
        val lines = items.toMutableList()
        val item = lines.getOrNull(index) ?: return this
        lines[index] = if (item.startsWith("✓ ")) item.drop(2) else "✓ $item"
        return copy(text = lines.joinToString("\n"))
    }
    fun encode() = JSONObject().put("title", title).put("feeds", feeds.joinToString(","))
        .put("text", text).put("style", style).put("a", a).put("b", b).toString()

    companion object {
        fun decode(raw: String): WidgetSpec? = runCatching {
            require(raw.length <= 8192)
            val obj = JSONObject(raw)
            val feeds = obj.getString("feeds").split(',').map { it.trim() }.distinct()
            require(feeds.all { it in sources } && ("pins" !in feeds || feeds.size == 1))
            require(feeds.count { it in setOf("note","tasks","score") } <= 1)
            val title = obj.getString("title").trim().take(42)
            require(title.isNotBlank())
            WidgetSpec(title, feeds, obj.optString("text").take(1800),
                obj.optString("style").takeIf { it in styles } ?: "ember",
                obj.optInt("a").coerceIn(0,999), obj.optInt("b").coerceIn(0,999))
        }.getOrNull()

        fun describe(raw: String): WidgetSpec {
            val query = raw.lowercase().substringBefore(':')
            val feeds = buildList {
                if (Regex("linux|battery|laptop|system status").containsMatchIn(query)) add("linux")
                if ("codex" in query || "gpt" in query) add("codex")
                if ("gemini" in query) add("gemini")
                if ("cursor" in query) add("cursor")
                if (none { it == "codex" || it == "gemini" || it == "cursor" } &&
                    Regex("usage|quota|limits").containsMatchIn(query)) addAll(listOf("codex","gemini"))
                if (Regex("brief|routine|digest").containsMatchIn(query)) add("briefs")
                if (Regex("checklist|grocer|shopping|to.do|todo|task|reminder").containsMatchIn(query)) add("tasks")
                if ("tasks" !in this && Regex("score|counter|pickleball").containsMatchIn(query)) add("score")
                if ("chat" in query || "ask " in query) add("chat")
                if (isEmpty()) add(if ("pinterest" in query || "pins" in query) "pins" else "note")
            }
            val body = raw.substringAfter(':', if (feeds == listOf("note")) raw else "").trim()
            val style = when {
                Regex("blue|ocean|navy").containsMatchIn(query) -> "ocean"
                Regex("green|moss|sage").containsMatchIn(query) -> "moss"
                else -> "ember"
            }
            return WidgetSpec(if (feeds.size == 1) sources.getValue(feeds.first()) else "My dashboard",
                feeds, if ("tasks" in feeds || "score" in feeds) body.replace(Regex(",\\s*"), "\n") else body, style)
        }
    }
}
