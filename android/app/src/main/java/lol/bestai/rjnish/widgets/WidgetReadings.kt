package lol.bestai.rjnish.widgets

import android.content.Context
import android.os.Build
import lol.bestai.rjnish.data.EngineStatus
import lol.bestai.rjnish.data.QuotaItem
import java.text.SimpleDateFormat
import java.util.*

internal val dashboardKeys = setOf("codex","gemini","cursor","linux")
private fun Context.samples() = getSharedPreferences("widget_readings", Context.MODE_PRIVATE)

// Only successful readings carry a timestamp. A failed poll cannot replace another source.
internal fun Context.publishDashboard(engine: EngineStatus? = null, quotas: List<QuotaItem>? = null,
                                      attempted: Set<String> = emptySet(), started: Long = System.currentTimeMillis(),
                                      error: String = "Offline") {
    val prefs = samples()
    val edit = prefs.edit()
    val now = System.currentTimeMillis()
    val values = mutableMapOf<String, FeedSample>()
    if (engine?.online == true) {
        val battery = engine.batteryPct?.let { "$it%" } ?: "Online"
        values["linux"] = FeedSample(now,"Linux  ·  " + battery +
            (if (engine.batteryCharging) " charging" else "") + "  ·  " + engine.routeLabel)
    }
    if (quotas != null) for (key in listOf("codex","gemini","cursor")) {
        val bars = quotas.filter { it.family.contains(key,true) }.map {
            LimitBar(it.family,it.window,it.remainingPct,it.resetEpoch,it.resetAt)
        }
        if (bars.isNotEmpty()) values[key] = FeedSample(now,bars=bars)
    }
    for (key in (attempted + values.keys).intersect(dashboardKeys)) {
        if (prefs.getLong("at.$key",0) > started) continue
        val sample = values[key]
        if (sample == null) {
            edit.putLong("failed.$key",now).putString("reason.$key",error)
        } else {
            edit.putLong("at.$key",now).putString("text.$key",sample.text)
                .putString("bars.$key",sample.bars.pack()).remove("failed.$key").remove("reason.$key")
        }
    }
    edit.apply()
    ids().forEach { id ->
        if (spec(id)?.feeds?.any { it in dashboardKeys } == true) applyReadings(id)
    }
}

internal fun Context.applyReadings(id: Int) {
    val keys = spec(id)?.feeds?.filter { it in liveSources } ?: return
    val prefs = samples()
    val saved = keys.associateWith { key ->
        FeedSample(prefs.getLong("at.$key",0),prefs.getString("text.$key","").orEmpty(),
            readBars(prefs.getString("bars.$key",null)))
    }
    val failures = keys.associateWith { prefs.getLong("failed.$it",0) }
    val state = resolveFeeds(keys,saved,failures,System.currentTimeMillis())
    val panels = state.readings.values.flatMap { it.bars }
    val lines = mutableListOf<String>()
    if (Build.VERSION.SDK_INT < 31) panels.forEach {
        lines.add(it.family + " " + it.label + " · " + it.percent + "% left · " + it.reset())
    }
    lines.addAll(state.readings.values.map { it.text }.filter { it.isNotBlank() })
    val reason = state.missing.firstNotNullOfOrNull { prefs.getString("reason.$it",null) }
    if (state.readings.isEmpty()) {
        lines.add(when (reason) {
            "Invalid token" -> "Check your connection settings in rjnish."
            "Locked out (15m)" -> "Connection locked. Retry in 15 minutes."
            "Offline" -> "Can’t reach Linux. Tap Open to reconnect."
            "Usage" -> "Waiting for usage data. Tap Open to retry."
            else -> "Connecting to Linux…"
        })
    } else if (state.missing.isNotEmpty()) {
        lines.add(state.missing.joinToString(" · ") { sources[it] ?: it } + " pending")
    }
    val time = SimpleDateFormat("EEE HH:mm",Locale.getDefault()).format(Date(state.oldest))
    val stamp = when {
        state.readings.isEmpty() -> if (reason == null) "Updating…" else "No data yet"
        state.stale -> "Last sync · $time"
        else -> "Updated · $time"
    }
    storage().edit().putString("stamp$id",stamp).putString("data$id",lines.joinToString("\n"))
        .putString("meters$id",if (Build.VERSION.SDK_INT >= 31) panels.pack() else "[]").apply()
    render(id)
}

internal fun Context.publishBriefs(id: Int, text: String?, started: Long, error: String = "Offline") {
    val prefs = samples()
    if (prefs.getLong("at.briefs", 0) > started) {
        applyReadings(id)
        return
    }
    val edit = prefs.edit()
    if (text != null) edit.putLong("at.briefs",System.currentTimeMillis()).putString("text.briefs",text)
        .remove("failed.briefs").remove("reason.briefs")
    else edit.putLong("failed.briefs",started).putString("reason.briefs",error)
    edit.apply()
    applyReadings(id)
}

internal fun Context.clearReadings() {
    samples().edit().clear().apply()
    ids().forEach { id ->
        if (spec(id)?.feeds?.any { it in dashboardKeys || it == "briefs" } == true) applyReadings(id)
    }
}
