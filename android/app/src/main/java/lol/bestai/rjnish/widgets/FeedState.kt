package lol.bestai.rjnish.widgets

internal data class FeedSample(val at: Long, val text: String = "", val bars: List<LimitBar> = emptyList()) {
    val valid get() = at > 0 && (text.isNotBlank() || bars.isNotEmpty())
}

internal data class FeedState(val readings: Map<String, FeedSample>, val missing: List<String>,
                              val stale: Boolean, val oldest: Long)

internal fun resolveFeeds(keys: List<String>, saved: Map<String, FeedSample>,
                          failed: Map<String, Long>, now: Long): FeedState {
    val readings = saved.filter { (key, value) -> key in keys && value.valid }
    val missing = keys.filterNot { it in readings }
    val oldest = readings.values.minOfOrNull { it.at } ?: 0L
    val stale = readings.any { (key, value) ->
        (failed[key] ?: 0L) > value.at || now - value.at > 45 * 60_000 ||
            value.bars.any { it.epoch > 0 && it.epoch <= now / 1000 }
    }
    return FeedState(readings, missing, stale, oldest)
}
