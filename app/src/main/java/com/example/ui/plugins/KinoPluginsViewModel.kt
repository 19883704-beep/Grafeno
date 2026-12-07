package com.example.ui.plugins

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.repository.InstalledKinoPlugin
import com.example.data.repository.KinoPluginInstallPreview
import com.example.data.repository.KinoPluginRepository
import com.example.sandbox.plugins.KinoPluginListing
import com.example.sandbox.plugins.KinoPluginListingSource
import com.example.sandbox.plugins.KinoPluginEpisode
import com.example.sandbox.plugins.KinoPluginMovie
import com.example.sandbox.plugins.KinoPluginNetwork
import com.example.sandbox.plugins.KinoPluginResultParser
import com.example.sandbox.plugins.KinoPluginRuntime
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.JsonNull

data class KinoPluginsUiState(
    val kinoListings: List<KinoPluginListing> = emptyList(),
    val communityListings: List<KinoPluginListing> = emptyList(),
    val installedPlugins: List<InstalledKinoPlugin> = emptyList(),
    val selectedPluginId: String? = null,
    val movies: List<KinoPluginMovie> = emptyList(),
    val episodes: List<KinoPluginEpisode> = emptyList(),
    val selectedSeries: Pair<String, String>? = null,
    val searchQuery: String = "",
    val searchType: String = "movie",
    val installAddress: String = "",
    val installPreview: KinoPluginInstallPreview? = null,
    val previewGeneration: Long = 0L,
    val loadingSources: Set<KinoPluginListingSource> = emptySet(),
    val isPreparingInstall: Boolean = false,
    val isInstalling: Boolean = false,
    val isLoadingMovies: Boolean = false,
    val errorMessage: String? = null,
    val statusMessage: String? = null,
)

class KinoPluginsViewModel(
    private val repository: KinoPluginRepository,
    private val runtime: KinoPluginRuntime,
) : ViewModel() {
    private val network = KinoPluginNetwork()
    private val _uiState = MutableStateFlow(KinoPluginsUiState())
    val uiState: StateFlow<KinoPluginsUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            repository.installedPlugins
                .catch { error ->
                    if (error is CancellationException) throw error
                    _uiState.update { it.copy(errorMessage = error.message ?: "No se pudieron leer los plugins instalados.") }
                }
                .collectLatest { installed ->
                    val selectedId = _uiState.value.selectedPluginId
                        ?.takeIf { id -> installed.any { it.manifest.id == id && it.enabled } }
                    _uiState.update { it.copy(installedPlugins = installed, selectedPluginId = selectedId) }
                }
        }
        refreshStore(KinoPluginListingSource.KINO)
        refreshStore(KinoPluginListingSource.COMMUNITY)
    }

    fun refreshStore(source: KinoPluginListingSource) {
        _uiState.update {
            it.copy(
                loadingSources = it.loadingSources + source,
                errorMessage = null,
            )
        }
        viewModelScope.launch {
            try {
                val listings = repository.getStoreListings(source)
                _uiState.update {
                    it.copy(
                        kinoListings = if (source == KinoPluginListingSource.KINO) listings else it.kinoListings,
                        communityListings = if (source == KinoPluginListingSource.COMMUNITY) listings else it.communityListings,
                        statusMessage = "Catálogo actualizado (${listings.size} plugins de video).",
                    )
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(errorMessage = "No se pudo actualizar el catálogo: ${e.message ?: "error desconocido"}")
                }
            } finally {
                _uiState.update { it.copy(loadingSources = it.loadingSources - source) }
            }
        }
    }

    fun updateInstallAddress(value: String) {
        _uiState.update { it.copy(installAddress = value, errorMessage = null) }
    }

    fun prepareInstall(address: String = _uiState.value.installAddress) {
        if (_uiState.value.isPreparingInstall) return
        _uiState.update { it.copy(isPreparingInstall = true, errorMessage = null, statusMessage = null) }
        viewModelScope.launch {
            try {
                val preview = repository.prepareInstall(address)
                _uiState.update {
                    it.copy(
                        installAddress = address,
                        installPreview = preview,
                        previewGeneration = it.previewGeneration + 1,
                        isPreparingInstall = false,
                    )
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isPreparingInstall = false,
                        errorMessage = e.message ?: "No se pudo validar el plugin.",
                    )
                }
            }
        }
    }

    fun approveAndInstall(hosts: Set<String>) {
        val preview = _uiState.value.installPreview ?: return
        if (_uiState.value.isInstalling) return
        _uiState.update { it.copy(isInstalling = true, errorMessage = null) }
        viewModelScope.launch {
            try {
                repository.install(preview, hosts)
                val installed = repository.getInstalled(preview.manifest.id)
                    ?: throw IllegalStateException("El plugin se guardó pero no aparece en la lista instalada.")
                _uiState.update {
                    it.copy(
                        isInstalling = false,
                        installPreview = null,
                        installAddress = "",
                        selectedPluginId = preview.manifest.id,
                        installedPlugins = (it.installedPlugins.filterNot {
                            plugin -> plugin.manifest.id == installed.manifest.id
                        } + installed),
                        statusMessage = "${preview.manifest.name} quedó instalado.",
                    )
                }
                loadHome(preview.manifest.id)
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(isInstalling = false, errorMessage = e.message ?: "No se pudo instalar el plugin.")
                }
            }
        }
    }

    fun dismissInstallPreview() {
        _uiState.update { it.copy(installPreview = null) }
    }

    fun selectPlugin(pluginId: String) {
        val plugin = _uiState.value.installedPlugins.firstOrNull {
            it.manifest.id == pluginId && it.enabled
        } ?: return
        _uiState.update {
            it.copy(
                selectedPluginId = pluginId,
                movies = emptyList(),
                episodes = emptyList(),
                selectedSeries = null,
                isLoadingMovies = false,
                errorMessage = null,
                statusMessage = null,
            )
        }
        loadHome(pluginId)
    }

    fun updateSearchQuery(value: String) {
        _uiState.update { it.copy(searchQuery = value) }
    }

    fun updateSearchType(value: String) {
        if (value !in setOf("movie", "series")) return
        _uiState.update { it.copy(searchType = value) }
    }

    fun openSeries(pluginId: String, ref: String, title: String) {
        val plugin = _uiState.value.installedPlugins.firstOrNull {
            it.manifest.id == pluginId && it.enabled
        } ?: return
        if ("episodes" !in plugin.manifest.capabilities) {
            _uiState.update { it.copy(errorMessage = "Este plugin no declara soporte de episodios.") }
            return
        }
        _uiState.update {
            it.copy(
                selectedSeries = ref to title,
                episodes = emptyList(),
                isLoadingMovies = true,
                errorMessage = null,
            )
        }
        viewModelScope.launch {
            try {
                val result = runtime.call(plugin, "episodes", JsonPrimitive(ref))
                _uiState.update {
                    it.copy(
                        episodes = KinoPluginResultParser.episodes(plugin, result, network),
                        isLoadingMovies = false,
                    )
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isLoadingMovies = false,
                        errorMessage = e.message ?: "No se pudieron cargar los episodios.",
                    )
                }
            } finally {
                _uiState.update { state ->
                    if (state.selectedPluginId == pluginId && state.selectedSeries?.first == ref) {
                        state.copy(isLoadingMovies = false)
                    } else {
                        state
                    }
                }
            }
        }
    }

    fun closeSeries() {
        _uiState.update {
            it.copy(
                selectedSeries = null,
                episodes = emptyList(),
                isLoadingMovies = false,
                errorMessage = null,
            )
        }
    }

    fun searchMovies() {
        val state = _uiState.value
        val plugin = state.installedPlugins.firstOrNull {
            it.manifest.id == state.selectedPluginId && it.enabled
        } ?: run {
            _uiState.update { it.copy(errorMessage = "Instala y selecciona un plugin de video primero.") }
            return
        }
        if ("search" !in plugin.manifest.capabilities) {
            _uiState.update { it.copy(errorMessage = "Este plugin no declara búsqueda.") }
            return
        }
        val query = state.searchQuery.trim()
        if (query.isBlank()) {
            loadHome(plugin.manifest.id)
            return
        }
        _uiState.update { it.copy(isLoadingMovies = true, errorMessage = null, movies = emptyList()) }
        viewModelScope.launch {
            try {
                val result = runtime.call(
                    plugin = plugin,
                    function = "search",
                    argument = JsonObject(
                        mapOf(
                            "q" to JsonPrimitive(query),
                            "type" to JsonPrimitive(state.searchType),
                            "season" to JsonPrimitive(0),
                            "episode" to JsonPrimitive(0),
                            "tmdbId" to JsonPrimitive(0),
                            "year" to JsonPrimitive(0),
                            "originalTitle" to JsonPrimitive(""),
                            "altTitles" to kotlinx.serialization.json.JsonArray(emptyList()),
                            "cursor" to JsonNull,
                        ),
                    ),
                )
                _uiState.update {
                    it.copy(
                        isLoadingMovies = false,
                        movies = KinoPluginResultParser.movies(plugin, result, network),
                        episodes = emptyList(),
                        selectedSeries = null,
                        statusMessage = null,
                    )
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(isLoadingMovies = false, errorMessage = e.message ?: "La búsqueda del plugin falló.")
                }
            } finally {
                _uiState.update { current ->
                    if (current.selectedPluginId == plugin.manifest.id && current.selectedSeries == null) {
                        current.copy(isLoadingMovies = false)
                    } else {
                        current
                    }
                }
            }
        }
    }

    fun setPluginEnabled(pluginId: String, enabled: Boolean) {
        viewModelScope.launch {
            try {
                repository.setEnabled(pluginId, enabled)
                val updated = repository.getInstalled(pluginId)
                    ?: throw IllegalStateException("El plugin ya no está instalado.")
                _uiState.update { state ->
                    val isSelected = state.selectedPluginId == pluginId
                    state.copy(
                        installedPlugins = state.installedPlugins.map {
                            if (it.manifest.id == pluginId) updated else it
                        },
                        selectedPluginId = when {
                            enabled -> pluginId
                            isSelected -> null
                            else -> state.selectedPluginId
                        },
                        movies = if (enabled || isSelected) emptyList() else state.movies,
                        episodes = if (enabled || isSelected) emptyList() else state.episodes,
                        selectedSeries = if (enabled || isSelected) null else state.selectedSeries,
                        isLoadingMovies = if (enabled || isSelected) false else state.isLoadingMovies,
                    )
                }
                if (enabled) {
                    loadHome(pluginId)
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                _uiState.update { it.copy(errorMessage = e.message ?: "No se pudo cambiar el plugin.") }
            }
        }
    }

    fun removePlugin(pluginId: String) {
        viewModelScope.launch {
            try {
                repository.remove(pluginId)
                if (_uiState.value.selectedPluginId == pluginId) {
                    _uiState.update {
                        it.copy(
                            selectedPluginId = null,
                            movies = emptyList(),
                            episodes = emptyList(),
                            selectedSeries = null,
                            isLoadingMovies = false,
                        )
                    }
                }
                _uiState.update { it.copy(statusMessage = "Plugin desinstalado.") }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                _uiState.update { it.copy(errorMessage = e.message ?: "No se pudo desinstalar el plugin.") }
            }
        }
    }

    fun savePluginSettings(pluginId: String, settings: Map<String, String>) {
        viewModelScope.launch {
            try {
                repository.setSettings(pluginId, settings)
                val updated = repository.getInstalled(pluginId)
                    ?: throw IllegalStateException("El plugin ya no está instalado.")
                _uiState.update { state ->
                    state.copy(
                        installedPlugins = state.installedPlugins.map {
                            if (it.manifest.id == pluginId) updated else it
                        },
                        statusMessage = "Ajustes del plugin guardados.",
                    )
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(errorMessage = e.message ?: "No se pudieron guardar los ajustes del plugin.")
                }
            }
        }
    }

    private fun loadHome(pluginId: String) {
        val plugin = _uiState.value.installedPlugins.firstOrNull {
            it.manifest.id == pluginId && it.enabled
        } ?: return
        if ("home" !in plugin.manifest.capabilities) {
            _uiState.update {
                it.copy(
                    movies = emptyList(),
                    episodes = emptyList(),
                    selectedSeries = null,
                    isLoadingMovies = false,
                )
            }
            return
        }
        _uiState.update { it.copy(isLoadingMovies = true, errorMessage = null) }
        viewModelScope.launch {
            try {
                val result = runtime.call(plugin, "home")
                _uiState.update {
                    it.copy(
                        isLoadingMovies = false,
                        movies = KinoPluginResultParser.movies(plugin, result, network),
                        episodes = emptyList(),
                        selectedSeries = null,
                    )
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(isLoadingMovies = false, errorMessage = e.message ?: "No se pudo cargar el inicio del plugin.")
                }
            } finally {
                _uiState.update { current ->
                    if (current.selectedPluginId == pluginId && current.selectedSeries == null) {
                        current.copy(isLoadingMovies = false)
                    } else {
                        current
                    }
                }
            }
        }
    }

    class Factory(
        private val repository: KinoPluginRepository,
        private val runtime: KinoPluginRuntime,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            KinoPluginsViewModel(repository, runtime) as T
    }
}
