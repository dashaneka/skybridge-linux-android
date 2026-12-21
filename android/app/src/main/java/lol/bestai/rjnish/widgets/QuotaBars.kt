package lol.bestai.rjnish.widgets

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

internal data class LimitBar(
    val family: String, val window: String, val left: Int, val epoch: Long, val fallback: String
) {
    val percent get() = left.coerceIn(0,100)
    val label get() = when (window.lowercase().replace(" ", "")) {
        "5h","5hr","5hours","fivehour","300m" -> "5 hr"
        "weekly","week","168h","7d","10080m" -> "Weekly"
        else -> window
    }

    fun reset(zone: ZoneId = ZoneId.systemDefault()): String {
        if (epoch !in 1..253402300799L) return fallback.takeIf { it.isNotBlank() && it != "null" }
            ?.let { "Resets $it" } ?: "Reset unavailable"
        val date = Instant.ofEpochSecond(epoch).atZone(zone)
        return "Resets " + DateTimeFormatter.ofPattern("d MMM · HH:mm", Locale.getDefault()).format(date)
    }
}

internal fun List<LimitBar>.panels(): List<List<LimitBar>> =
    groupBy { it.family }.values.flatMap { family ->
        family.sortedBy { when (it.label) { "5 hr" -> 0; "Weekly" -> 1; else -> 2 } }.chunked(2)
    }
