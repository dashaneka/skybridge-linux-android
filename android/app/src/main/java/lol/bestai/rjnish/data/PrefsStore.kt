package lol.bestai.rjnish.data

import android.content.Context

class PrefsStore(context: Context) {
    private val prefs = context.getSharedPreferences("rjnish_prefs", Context.MODE_PRIVATE)

    fun load(): ConnectionConfig {
        val defaults = ConnectionConfig()
        var storedToken = prefs.getString("auth_token", defaults.authToken) ?: defaults.authToken
        if (storedToken.isBlank() && defaults.authToken.isNotBlank()) {
            storedToken = defaults.authToken
            prefs.edit().putString("auth_token", storedToken).apply()
        }
        return ConnectionConfig(
            cloudflareUrl = prefs.getString("cf_url", defaults.cloudflareUrl) ?: defaults.cloudflareUrl,
            tailscaleUrl = prefs.getString("ts_url", defaults.tailscaleUrl) ?: defaults.tailscaleUrl,
            lanUrl = prefs.getString("lan_url", defaults.lanUrl) ?: defaults.lanUrl,
            authToken = storedToken
        )
    }

    fun save(config: ConnectionConfig) {
        prefs.edit()
            .putString("cf_url", config.cloudflareUrl.trim().trimEnd('/'))
            .putString("ts_url", config.tailscaleUrl.trim().trimEnd('/'))
            .putString("lan_url", config.lanUrl.trim().trimEnd('/'))
            .putString("auth_token", config.authToken.trim())
            .apply()
    }

    fun loadThemeMode(): String {
        return prefs.getString("theme_mode", "system") ?: "system"
    }

    fun saveThemeMode(mode: String) {
        prefs.edit().putString("theme_mode", mode).apply()
    }

    fun loadFontPreset(): String {
        return prefs.getString("font_preset", "editorial") ?: "editorial"
    }

    fun saveFontPreset(preset: String) {
        prefs.edit().putString("font_preset", preset).apply()
    }

    fun loadDotEmoji(botId: String = "main"): String {
        return prefs.getString("dot_emoji_$botId", "") ?: ""
    }

    fun saveDotEmoji(botId: String = "main", emoji: String) {
        prefs.edit().putString("dot_emoji_$botId", emoji.trim()).apply()
    }

    fun loadDotColorHex(botId: String = "main"): String {
        return prefs.getString("dot_color_$botId", "") ?: ""
    }

    fun saveDotColorHex(botId: String = "main", hex: String) {
        prefs.edit().putString("dot_color_$botId", hex.trim()).apply()
    }
}
