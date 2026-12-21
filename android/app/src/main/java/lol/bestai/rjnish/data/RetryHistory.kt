package lol.bestai.rjnish.data

// Older servers append both prompt and response. New ones reuse the prompt.
// Preserve successful turns, distinct attachments, and partial answers.
fun visibleTurns(history: List<ChatMessage>, running: Boolean): List<ChatMessage> {
    val out = ArrayList<ChatMessage>(history.size)
    for (row in history) {
        val failed = out.lastOrNull()
        val prompt = out.getOrNull(out.size - 2)
        if (failed?.status == "error" && failed.role != "user" && prompt?.role == "user" &&
            prompt.chatId == row.chatId && failed.content.trimStart().startsWith("Error:", true)) {
            if (row.role == "user" && row.content == prompt.content) {
                out.removeAt(out.lastIndex)
                continue
            }
            if (row.role == "assistant") out.removeAt(out.lastIndex)
        }
        out.add(row)
    }
    if (running && history.lastOrNull()?.status == "error" && out.lastOrNull()?.status == "error" &&
        out.last().content.trimStart().startsWith("Error:", true)) out.removeAt(out.lastIndex)
    return out
}
