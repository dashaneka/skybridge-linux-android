package lol.bestai.rjnish.data

internal data class QuestionText(val prompt: String, val options: List<String>)

private val choiceLine = Regex("""^(?:[-*•]|\d{1,2}[.)]|[A-Ha-h][.)])\s+(.+)$""")

// Model-independent fallback for ordinary assistant messages. Never infer an approval.
internal fun parseQuestion(text: String): QuestionText? {
    val body = text.trimEnd()
    if (body.isEmpty() || body.count { it == 96.toChar() } % 2 != 0) return null
    val lines = body.lines()
    var i = lines.lastIndex
    val options = mutableListOf<String>()
    while (i >= 0) {
        val line = lines[i].trim()
        if (line.isEmpty()) { i--; continue }
        val match = choiceLine.matchEntire(line) ?: break
        val label = match.groupValues[1].trim()
            .replace(Regex("""(\*\*|__|`)"""), "")
            .replace(Regex("""(?<!\w)\*(?!\s)|(?<!\s)\*(?!\w)"""), "")
            .trim()
        if (label.length !in 1..240 || label.contains("](") || options.size == 8) return null
        options.add(label)
        i--
    }
    if (i < 0 || options.size == 1) return null
    val rawEnd = lines[i].trim()
    if (rawEnd.startsWith("#")) return null
    val end = rawEnd.trimEnd('*', '_')
    if (!end.endsWith("?") && !end.endsWith("？") && !(options.isNotEmpty() && end.endsWith("?:"))) return null
    return QuestionText(lines.take(i + 1).joinToString("\n"), options.reversed())
}
