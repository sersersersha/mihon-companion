package app.mihon.companion.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.mihon.companion.CompanionApplication
import app.mihon.companion.data.MihonApi
import app.mihon.companion.data.ServerConfig
import app.mihon.companion.data.UnauthorizedException
import app.mihon.companion.data.UnreachableException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class SettingsViewModel(application: Application) : AndroidViewModel(application) {
    private val settingsStore = (application as CompanionApplication).settingsStore
    private val api = MihonApi()

    private val _state = MutableStateFlow(loadState())
    val state: StateFlow<SettingsUiState> = _state

    fun onTokenChange(value: String) {
        _state.update { it.copy(token = value, message = null) }
    }

    fun onPortChange(value: String) {
        _state.update { it.copy(portText = value.filter { ch -> ch.isDigit() }.take(5), message = null) }
    }

    fun save(): Boolean {
        val config = currentConfig() ?: return false
        settingsStore.save(config)
        _state.update {
            it.copy(
                token = config.token,
                portText = config.port.toString(),
                message = "Settings saved.",
                messageIsError = false,
            )
        }
        return true
    }

    fun testConnection() {
        val config = currentConfig() ?: return
        settingsStore.save(config)
        viewModelScope.launch {
            _state.update { it.copy(testing = true, message = "Testing connection…", messageIsError = false) }
            try {
                val sources = withContext(Dispatchers.IO) { api.testConnection(config) }
                val libraryCount = try {
                    withContext(Dispatchers.IO) { api.library(config).items.size }
                } catch (_: Exception) {
                    0
                }
                _state.update {
                    it.copy(
                        testing = false,
                        message = "Connected. ${sources.sources.size} enabled sources, $libraryCount in library.",
                        messageIsError = false,
                    )
                }
            } catch (e: Exception) {
                _state.update {
                    it.copy(
                        testing = false,
                        message = friendlyError(e),
                        messageIsError = true,
                    )
                }
            }
        }
    }

    private fun loadState(): SettingsUiState {
        val config = settingsStore.load()
        return SettingsUiState(
            token = config.token,
            portText = config.port.toString(),
        )
    }

    private fun currentConfig(): ServerConfig? {
        val port = _state.value.portText.toIntOrNull()
        if (port == null || port !in 1..65535) {
            _state.update {
                it.copy(
                    message = "Enter a port between 1 and 65535.",
                    messageIsError = true,
                )
            }
            return null
        }
        return ServerConfig(port = port, token = _state.value.token.trim())
    }

    private fun friendlyError(error: Exception): String {
        return when (error) {
            is UnreachableException -> "Turn on Local control server in Mihon Suite settings"
            is UnauthorizedException -> error.message ?: "The token does not match Mihon Suite. Check Settings."
            else -> error.message ?: "Could not reach Mihon Suite."
        }
    }
}
