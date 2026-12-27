package app.mihon.companion.data

import android.content.Context

class SettingsStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun load(): ServerConfig {
        val port = prefs.getInt(KEY_PORT, ServerConfig.DEFAULT_PORT).coerceIn(1, 65535)
        val token = prefs.getString(KEY_TOKEN, "").orEmpty()
        return ServerConfig(port = port, token = token)
    }

    fun save(config: ServerConfig) {
        prefs.edit()
            .putInt(KEY_PORT, config.port.coerceIn(1, 65535))
            .putString(KEY_TOKEN, config.token.trim())
            .apply()
    }

    companion object {
        private const val PREFS = "mihon_companion_settings"
        private const val KEY_PORT = "server_port"
        private const val KEY_TOKEN = "server_token"
    }
}
