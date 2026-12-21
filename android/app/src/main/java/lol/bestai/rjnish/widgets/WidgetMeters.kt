package lol.bestai.rjnish.widgets

import android.content.Context
import android.view.View
import android.widget.RemoteViews
import lol.bestai.rjnish.R
import org.json.JSONArray

// Cache numeric values separately so brief text can never become a progress bar.
internal fun List<LimitBar>.pack(): String = JSONArray().apply {
    for (bar in this@pack) put(JSONArray().put(bar.family).put(bar.window)
        .put(bar.percent).put(bar.epoch).put(bar.fallback))
}.toString()

internal fun readBars(raw: String?): List<LimitBar> = runCatching {
    val array = JSONArray(raw ?: "[]")
    List(array.length()) { i ->
        val row = array.getJSONArray(i)
        LimitBar(row.getString(0),row.getString(1),row.getInt(2),row.getLong(3),row.getString(4))
    }
}.getOrDefault(emptyList())

internal fun Context.meterRow(panel: List<LimitBar>, clickable: Boolean = false): RemoteViews =
    RemoteViews(packageName,R.layout.widget_quota).apply {
        if (clickable) setOnClickFillInIntent(R.id.quota_root, android.content.Intent())
        setTextViewText(R.id.quota_family,panel.first().family)
        setViewVisibility(R.id.second_cell, if (panel.size > 1) View.VISIBLE else View.GONE)
        panel.forEachIndexed { i, bar ->
            val title = if (i == 0) R.id.first_limit else R.id.second_limit
            val track = if (i == 0) R.id.first_bar else R.id.second_bar
            val reset = if (i == 0) R.id.first_reset else R.id.second_reset
            setTextViewText(title,bar.label + "  ·  " + bar.percent + "% left")
            setProgressBar(track,100,bar.percent,false)
            setTextViewText(reset,bar.reset())
        }
    }
