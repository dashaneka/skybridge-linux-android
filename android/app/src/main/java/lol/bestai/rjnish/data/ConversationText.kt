package lol.bestai.rjnish.data

/** Local display copy only. Keep original prompts searchable and never rewrite a user's rename. */
object ConversationText {
    private val secret = Regex("""(?i)(\b(?:password|passphrase|passwd|api[ _-]?key|access[ _-]?token)\b(?:\s*(?:[:=]|\bis\b\s*[:=]?)\s*|\s+))("[^"\n]*"|'[^'\n]*'|\S+)""")
    fun masked(text: String) = secret.replace(text) { match ->
        val value = match.groupValues[2]
        val explicit = match.groupValues[1].trimEnd().let { it.endsWith(":") || it.endsWith("=") || it.endsWith(" is", true) }
        if (!explicit && value.lowercase().trimEnd('.', ',', '?') in setOf("reset", "manager", "you", "was", "isn't", "isn’t", "and", "to", "for", "has", "does", "change", "should", "will", "with", "in", "on", "from", "or", "required")) match.value
        else match.groupValues[1] + "●●●●●●"
    }

    private val sentenceBreak = Regex("""(?<=[.!?])\s+(?=[A-Z])""")
    private val whitespace = Regex("""\s+""")
    private val links = Regex("""!?\[([^]]*)]\([^)]+\)""")
    private val noise = Regex("""(?is)\[Attached file:[^]]*]|\[\[PHONE_ACTION:.*?]]|<mobile_app_context>.*?</mobile_app_context>|https?://\S+|file://\S+""")
    private val lead = Regex("""(?i)^(?:(?:hey|hi|please|ok|so|now|can you|could you|would you|i (?:want|wanr|need) you to|help me(?: with)?|tell me (?:all )?about|read (?:all )?(?:from|about)|find (?:my |the )?(?:thread|chat) about|what['’]s on my|show me|check my|look up)[ ,:]+)+""")
    private val progress = Regex("""(?i)^(?:i['’]ll\b|i will\b|i['’]m (?:going to|checking|looking|reading|building|running|searching|working|using|testing|opening|pulling|reviewing|updating|trying)\b|let me\b|first,? i\b|(?:running|using) (?:a |the )?tool|working…|tool (?:call|result)|got it\b|sure[,! ]|::)""")
    private val intro = Regex("""(?i)^(?:honestly,? |here(?:['’]s| is) (?:your|the) |done[.! —]+|absolutely[.! ]+|yes,? there[.! ]+)+""")
    private fun plain(text: String) = text.replace(links, "$1").replace(noise, " ")
        .filterNot { it in "#*_>|\u0060" }.replace(whitespace, " ").trim(' ', '-', '•', '—')
    // Older bridges concatenated public progress and answer blocks. Keep every
    // folded paragraph available in the timeline and never fold a lone answer.
    fun splitUpdates(text: String): Pair<List<String>, String> {
        val notes = mutableListOf<String>()
        var body = text
        while (notes.size < 12) {
            val end = body.indexOf("\n\n")
            if (end !in 1..800) break
            val part = body.substring(0, end).trim()
            if ('\n' in part || '[' in part || '\u0060' in part || part.startsWith("#")) break
            if (!progress.containsMatchIn(part) &&
                !Regex("""(?i)\bi(?:['’]m (?:building|checking|looking|running|testing)|['’]ll (?:check|use|verify|look|try))\b""").containsMatchIn(part)) break
            val rest = body.substring(end + 2).trimStart()
            if (rest.isEmpty()) break
            notes.add(part)
            body = rest
        }
        return notes to body
    }

    private val listPrefix = Regex("""^\s*(?:\d{1,4}[.)]|[-+*•])(?:\s+|$)""")
    private val divider = Regex("""^[:|\s-]+$""")

    fun preview(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        val excerpt = splitUpdates(masked(raw.take(12000))).second.replace(Regex("(?s)\u0060{3}.*?(?:\u0060{3}|$)"), "\n")
            .replace(Regex("""(?s)^\[Replying to .*?\n\n"""), "")
        var table = false
        var tableSummary = ""
        val lines = excerpt.lineSequence()
            .filter { row ->
                val trimmed = row.trim()
                val isTable = trimmed.count { it == '|' } >= 2 ||
                    (trimmed.contains(" | ") && excerpt.contains("---|"))
                if (isTable) {
                    if (!table && !divider.matches(trimmed)) {
                        val cells = trimmed.trim('|').split('|').map(::plain).filter { it.isNotBlank() }
                        if (cells.size >= 3) tableSummary = cells.drop(1).joinToString(" vs ")
                    }
                    table = true
                }
                !isTable && !divider.matches(trimmed)
            }
            .map { plain(it).replaceFirst(listPrefix, "") }
            .flatMap { sentenceBreak.splitToSequence(it) }
            .filter { it.isNotBlank() && !progress.containsMatchIn(it) }
            .map { it.replace(intro, "").trim() }
            .filter { it.isNotEmpty() && !it.endsWith(":") }
        val result = lines.firstOrNull() ?: return when {
            table -> tableSummary.ifBlank { "Table" }
            raw.contains("![") -> "Image"
            raw.contains("[Attached file:") -> "Attachment"
            raw.contains("\u0060\u0060\u0060") -> "Code snippet"
            else -> ""
        }
        return result
    }

    fun title(raw: String, locked: Boolean, last: String?): String {
        if (locked || raw.isBlank()) return masked(raw)
        val clean = plain(masked(raw.take(512))).trimEnd('…', '.', '?', '!', ',', ':', ' ')
        val genericMedia = clean.isEmpty() || clean.lowercase() in setOf("shared media", "shared photos", "attachment")
        if (genericMedia || clean.lowercase() in setOf("create", "make", "edit", "read this tweet", "read this")) {
            val summary = preview(last).trim().take(180)
            val heading = summary.substringBefore(" — ").substringBefore(" | ").trimEnd('?', '!', '.')
            val handle = Regex("""(?:^|\s)@[\w.]+""").find(heading)?.value?.trim()?.trimEnd('.')?.takeIf { it.length > 1 }
            val named = Regex("""(?i)\b(?:built|created|made|named|called)\s+([A-Z][\w-]{1,24})\b""")
                .find(heading)?.groupValues?.get(1)
                ?.takeIf { it.first().isUpperCase() && it.lowercase() !in setOf("the", "this", "that", "it", "i", "a", "an", "my", "our", "your", "their", "we", "you") }
            when {
                handle != null -> return "$handle · discussion"
                named != null -> return "$named project"
                heading.length in 8..66 && heading.split(' ').size in 2..10 &&
                    (summary.contains(" — ") ||
                        heading.split(' ').count { it.firstOrNull()?.isUpperCase() == true } >= 3) ->
                    return heading
                Regex("""(?i)\b(background|wallpaper|landscape|portrait|typography)\b""").containsMatchIn(summary)
                    && summary.contains("edit", true) ->
                    return Regex("""(?i)\b(background|wallpaper|landscape|portrait|typography)\b""").find(summary)!!.value
                        .lowercase().replaceFirstChar { it.titlecase() } + " edit"
                clean.lowercase() in setOf("create","make","edit") && heading.isNotBlank() ->
                    return heading.split(' ').take(5).joinToString(" ").take(48)
            }
        }
        if (genericMedia) {
            return when {
                Regex("""(?i)\b(portraits?|headshots?)\b""").containsMatchIn(last.orEmpty()) -> "Portraits"
                Regex("""(?i)\b(photo|image|landscape|photos|images|jpg|png)\b""").containsMatchIn(last.orEmpty()) -> "Shared photos"
                else -> "Shared media"
            }
        }
        val topic = clean.replace(lead, "").trim()
        if (Regex("""(?i)\bMCPs?\b""").containsMatchIn(topic)) {
            val recent = last.orEmpty().take(800)
            if (Regex("""(?i)\b(igmcp|instagram)\b""").containsMatchIn(recent)) return "Instagram MCP"
            if (Regex("""(?i)\bCodex\b""").containsMatchIn(topic)) return "Codex MCP paths"
        }
        val lower = topic.lowercase()
        val generic = Regex("""find (?:my |the )?(?:thread|chat)(?: about)?""").matches(lower)
        if (generic) {
            val hint = last.orEmpty().take(600)
            val episode = Regex("""(?i)\b(?:episode|chapter|part|lesson)\s+\d+""").find(hint)?.value
            val author = Regex("""\b([A-Z][\p{L}-]{2,})['’]s\b""").find(hint)?.groupValues?.get(1)
            return when {
                episode != null && author != null -> "$author · $episode"
                episode != null -> "$episode discussion"
                else -> "Conversation search"
            }
        }
        if (lower == "pins" || lower.startsWith("pins and ") || lower.startsWith("pinterest and ")) return "Pinterest inspiration"
        val subject = topic.substringBefore(" and show").substringBefore(" and tell").substringBefore(" and let").trim()
        val platform = when (subject.lowercase()) {
            "x", "twitter" -> "X"
            "pin", "pinterest" -> "Pinterest"
            "youtube" -> "YouTube"
            "instagram" -> "Instagram"
            else -> null
        }
        if (platform != null) {
            val hint = last.orEmpty().take(500)
            return when {
                hint.contains("usage", true) -> "$platform usage analysis"
                hint.contains("feed", true) -> "$platform feed digest"
                platform == "Pinterest" -> "$platform inspiration"
                else -> "$platform activity"
            }
        }
        if (Regex("""(?i)^edit (this|my|the) (image|photo|picture)\b""").containsMatchIn(topic)) {
            val hint = last.orEmpty().take(500)
            return when {
                Regex("""(?i)\b(typography|font|lettering|text|headline)\b""").containsMatchIn(hint) -> "Image typography edit"
                hint.contains("background",true) -> "Image background edit"
                else -> "Photo edit"
            }
        }
        if (lower.endsWith(" feed") && lower.split(' ').size == 2) return subject.replaceFirstChar { it.titlecase() } + " digest"
        val words = subject.ifBlank { clean }.split(" ").take(5)
            .dropLastWhile { it.lowercase() in setOf("the","a","an","on","in","of","to","my","and","for","with","&","about","this","me","you","tell","all","show","that","it","-","—") }
        return words.joinToString(" ").ifBlank { clean.split(" ").take(5).joinToString(" ") }.replaceFirstChar { it.titlecase() }
    }
}
