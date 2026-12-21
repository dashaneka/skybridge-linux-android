package lol.bestai.rjnish.data

/** Match lifecycle events before shortening their display labels. */
internal object ActivityTrace {
    private val noise = setOf("system message", "system_message", "system", "notification",
        "status", "internal", "user settings change", "user_settings_change")
    private fun key(raw: String) = raw.trim().removePrefix("✓").trim().removeSuffix("…").removeSuffix("...").trim()
    private fun visible(raw: String) = key(raw).let { it.isNotBlank() && it.lowercase() !in noise }

    fun rows(events: List<String>): List<String> {
        val result = mutableListOf<String>()
        val open = mutableMapOf<String, ArrayDeque<Int>>()
        for (event in events) {
            val raw = event.trim()
            if (!visible(raw)) continue
            val name = key(raw)
            if (raw.startsWith("✓")) {
                val queue = open[name]
                val start = queue?.removeFirstOrNull()
                if (queue != null && queue.isEmpty()) open.remove(name)
                if (start != null) {
                    result[start] = raw
                    continue
                }
            } else if (raw.endsWith("…") || raw.endsWith("...")) {
                if (result.lastOrNull() == raw) continue
                open.getOrPut(name) { ArrayDeque() }.addLast(result.size)
            }
            result.add(raw)
        }
        return result
    }

    fun current(events: List<String>): String {
        val last = events.lastOrNull { !it.startsWith("Update: ") && visible(it) } ?: return ""
        if (!last.startsWith("✓")) return last
        // When parallel tools finish out of order, any remaining open step is still active.
        val rows = rows(events)
        return rows.lastOrNull { !it.startsWith("✓") && !it.startsWith("Update: ") } ?: last
    }

    fun live(raw: String): String {
        if (raw.isBlank() || raw.startsWith("✓")) return "Preparing reply…"
        return when (val label = key(raw)) {
            "Update steps" -> "Updating the plan…"
            else -> "$label…"
        }
    }

    fun completed(raw: String): String {
        val label = key(raw)
        if (label == "Update steps") return "Updated the plan"
        val verb = when (label.substringBefore(' ')) {
            "Searching" -> "Searched"
            "Reading" -> "Read"
            "Saving" -> "Saved"
            "Writing" -> "Wrote"
            "Editing" -> "Edited"
            "Checking" -> "Checked"
            "Running" -> "Ran"
            "Updating" -> "Updated"
            "Browsing" -> "Browsed"
            "Inspecting" -> "Inspected"
            "Downloading" -> "Downloaded"
            "Generating" -> "Generated"
            "Thinking" -> "Thought"
            else -> return label
        }
        return verb + label.substringAfter(' ', "").let { if (it.isBlank()) "" else " $it" }
    }

    // The stream replays its prefix on attach. Skip only the matching snapshot positions.
    class Replay(private val snapshot: List<String>) {
        private var cursor = 0
        fun accept(raw: String): Boolean {
            if (snapshot.getOrNull(cursor) == raw) {
                cursor++
                return false
            }
            cursor = snapshot.size
            return raw.isNotBlank()
        }
    }
}
