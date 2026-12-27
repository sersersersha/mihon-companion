package app.mihon.companion.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.mihon.companion.CompanionApplication
import app.mihon.companion.data.MangaDto
import app.mihon.companion.data.MihonApi
import app.mihon.companion.data.ServerConfig
import app.mihon.companion.data.SettingsStore
import app.mihon.companion.data.UnauthorizedException
import app.mihon.companion.data.UnreachableException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class SearchUiState(
    val query: String = "",
    val results: List<MangaDto> = emptyList(),
    val selectedKeys: Set<String> = emptySet(),
    val searching: Boolean = false,
    val adding: Boolean = false,
    val connected: Boolean? = null,
    val sourceCount: Int = 0,
    val libraryCount: Int = 0,
    val banner: String? = null,
    val bannerIsError: Boolean = false,
    val hasSearched: Boolean = false,
)

class SearchViewModel(application: Application) : AndroidViewModel(application) {
    private val settingsStore: SettingsStore =
        (application as CompanionApplication).settingsStore
    private val api = MihonApi()

    private val _state = MutableStateFlow(SearchUiState())
    val state: StateFlow<SearchUiState> = _state

    init {
        refreshConnection()
    }

    fun onQueryChange(value: String) {
        _state.update { it.copy(query = value) }
    }

    fun refreshConnection() {
        viewModelScope.launch {
            val config = settingsStore.load()
            try {
                val sources = withContext(Dispatchers.IO) { api.testConnection(config) }
                val libraryCount = try {
                    withContext(Dispatchers.IO) { api.library(config).items.size }
                } catch (_: Exception) {
                    0
                }
                _state.update {
                    it.copy(
                        connected = true,
                        sourceCount = sources.sources.size,
                        libraryCount = libraryCount,
                        banner = connectionBanner(sources.sources.size, libraryCount),
                        bannerIsError = false,
                    )
                }
            } catch (e: Exception) {
                _state.update {
                    it.copy(
                        connected = false,
                        sourceCount = 0,
                        libraryCount = 0,
                        banner = friendlyError(e),
                        bannerIsError = true,
                    )
                }
            }
        }
    }

    fun search() {
        val query = _state.value.query.trim()
        if (query.isEmpty()) {
            _state.update {
                it.copy(
                    banner = "Type a series name, then tap Search.",
                    bannerIsError = true,
                )
            }
            return
        }
        viewModelScope.launch {
            _state.update {
                it.copy(
                    searching = true,
                    banner = "Searching your enabled sources…",
                    bannerIsError = false,
                    hasSearched = true,
                )
            }
            val config = settingsStore.load()
            try {
                val response = withContext(Dispatchers.IO) { api.search(config, query) }
                val selectable = response.results.filterNot { it.inLibrary }.map { it.key }.toSet()
                _state.update {
                    it.copy(
                        searching = false,
                        connected = true,
                        results = response.results,
                        selectedKeys = selectable,
                        banner = if (response.results.isEmpty()) {
                            "No matching series found."
                        } else {
                            "${response.results.size} result${if (response.results.size == 1) "" else "s"}"
                        },
                        bannerIsError = false,
                    )
                }
            } catch (e: Exception) {
                _state.update {
                    it.copy(
                        searching = false,
                        connected = e !is UnreachableException,
                        results = emptyList(),
                        selectedKeys = emptySet(),
                        banner = friendlyError(e),
                        bannerIsError = true,
                    )
                }
            }
        }
    }

    fun toggle(key: String) {
        _state.update { current ->
            val next = current.selectedKeys.toMutableSet()
            if (!next.add(key)) next.remove(key)
            current.copy(selectedKeys = next)
        }
    }

    fun selectAll() {
        _state.update { current ->
            current.copy(selectedKeys = current.results.map { it.key }.toSet())
        }
    }

    fun clearSelection() {
        _state.update { it.copy(selectedKeys = emptySet()) }
    }

    fun addAll() {
        addItems(_state.value.results)
    }

    fun addSelected() {
        val selected = _state.value.selectedKeys
        addItems(_state.value.results.filter { it.key in selected })
    }

    private fun addItems(items: List<MangaDto>) {
        if (items.isEmpty()) {
            _state.update {
                it.copy(
                    banner = "Select at least one series to add.",
                    bannerIsError = true,
                )
            }
            return
        }
        viewModelScope.launch {
            _state.update {
                it.copy(
                    adding = true,
                    banner = "Adding to your library…",
                    bannerIsError = false,
                )
            }
            val config = settingsStore.load()
            try {
                val summary = withContext(Dispatchers.IO) { api.add(config, items) }
                val addedKeys = summary.results
                    .filter { it.success }
                    .map { "${it.source}|${it.url}" }
                    .toSet()
                _state.update { current ->
                    current.copy(
                        adding = false,
                        connected = true,
                        results = current.results.map { manga ->
                            if (manga.key in addedKeys) manga.copy(inLibrary = true) else manga
                        },
                        selectedKeys = current.selectedKeys - addedKeys,
                        libraryCount = current.libraryCount + summary.added,
                        banner = summary.message,
                        bannerIsError = summary.failed > 0 && summary.added == 0 && summary.alreadyInLibrary == 0,
                    )
                }
            } catch (e: Exception) {
                _state.update {
                    it.copy(
                        adding = false,
                        connected = e !is UnreachableException,
                        banner = friendlyError(e),
                        bannerIsError = true,
                    )
                }
            }
        }
    }

    private fun connectionBanner(sourceCount: Int, libraryCount: Int): String {
        val sources = "$sourceCount enabled source${if (sourceCount == 1) "" else "s"}"
        val library = "$libraryCount in library"
        return "Connected to Mihon Suite · $sources · $library"
    }

    private fun friendlyError(error: Exception): String {
        return when (error) {
            is UnreachableException -> "Turn on Local control server in Mihon Suite settings"
            is UnauthorizedException -> error.message ?: "The token does not match Mihon Suite. Check Settings."
            else -> error.message ?: "Something went wrong. Try again."
        }
    }
}

data class SettingsUiState(
    val token: String = "",
    val portText: String = ServerConfig.DEFAULT_PORT.toString(),
    val testing: Boolean = false,
    val message: String? = null,
    val messageIsError: Boolean = false,
)
