package com.example.ui.plugins

import android.os.Build
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.repository.InstalledKinoPlugin
import com.example.sandbox.plugins.KinoPluginListing
import com.example.sandbox.plugins.KinoPluginListingSource
import com.example.sandbox.plugins.KinoPluginEpisode
import com.example.sandbox.plugins.KinoPluginMovie

private enum class PluginShelf(val label: String) {
    KINO("De Kino"),
    COMMUNITY("Comunidad"),
    INSTALLED("Instalados"),
}

@Composable
fun KinoPluginsScreen(
    viewModel: KinoPluginsViewModel,
    onOpenMovie: (pluginId: String, ref: String, title: String) -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var shelf by remember { mutableStateOf(PluginShelf.KINO) }
    var storeQuery by remember { mutableStateOf("") }
    var configuringPluginId by remember { mutableStateOf<String?>(null) }
    val preview = state.installPreview
    val approvedHosts = remember(state.previewGeneration) { mutableStateListOf<String>() }
    LaunchedEffect(state.selectedPluginId) {
        if (state.selectedPluginId != null) shelf = PluginShelf.INSTALLED
    }
    val selectedPlugin = state.installedPlugins.firstOrNull {
        it.manifest.id == state.selectedPluginId
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Text(
            text = "Plugins Kino",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
        )
        TabRow(selectedTabIndex = shelf.ordinal) {
            PluginShelf.entries.forEach { option ->
                Tab(
                    selected = shelf == option,
                    onClick = { shelf = option },
                    text = { Text(option.label) },
                )
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 14.dp,
                bottom = 132.dp,
            ),
        ) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
                item {
                    NoticeCard(
                        text = "La reproducción segura de plugins requiere Android 10 o superior. " +
                            "La biblioteca local sigue funcionando en este dispositivo.",
                    )
                }
            }
            if (state.errorMessage != null) {
                item { NoticeCard(text = state.errorMessage!!, isError = true) }
            }
            if (state.statusMessage != null) {
                item { NoticeCard(text = state.statusMessage!!) }
            }

            if (shelf != PluginShelf.INSTALLED) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = state.installAddress,
                            onValueChange = viewModel::updateInstallAddress,
                            label = { Text("owner/repo o URL de kino-plugin.json") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Button(
                            onClick = viewModel::prepareInstall,
                            enabled = !state.isPreparingInstall && state.installAddress.isNotBlank(),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            if (state.isPreparingInstall) {
                                CircularProgressIndicator()
                            } else {
                                Text("Validar e instalar plugin")
                            }
                        }
                    }
                }
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedTextField(
                            value = storeQuery,
                            onValueChange = { storeQuery = it },
                            label = { Text("Buscar plugins de video") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(
                            onClick = {
                                viewModel.refreshStore(
                                    if (shelf == PluginShelf.KINO) {
                                        KinoPluginListingSource.KINO
                                    } else {
                                        KinoPluginListingSource.COMMUNITY
                                    },
                                )
                            },
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Actualizar catálogo")
                        }
                    }
                }
                val source = if (shelf == PluginShelf.KINO) {
                    KinoPluginListingSource.KINO
                } else {
                    KinoPluginListingSource.COMMUNITY
                }
                val listings = (if (source == KinoPluginListingSource.KINO) {
                    state.kinoListings
                } else {
                    state.communityListings
                }).filter {
                    storeQuery.isBlank() ||
                        it.name.contains(storeQuery, ignoreCase = true) ||
                        it.description.contains(storeQuery, ignoreCase = true)
                }
                if (listings.isEmpty() && source in state.loadingSources) {
                    item { CircularProgressIndicator(modifier = Modifier.padding(24.dp)) }
                } else if (listings.isEmpty()) {
                    item { Text("No hay plugins de video para mostrar.") }
                } else {
                    items(listings, key = { "${source.name}:${it.id}" }) { listing ->
                        StoreListingCard(
                            listing = listing,
                            alreadyInstalled = state.installedPlugins.any {
                                it.manifest.id == listing.id || it.address == listing.address
                            },
                            onInstall = { viewModel.prepareInstall(listing.address) },
                        )
                    }
                }
            } else {
                if (state.installedPlugins.isEmpty()) {
                    item { Text("Todavía no has instalado plugins.") }
                }
                items(state.installedPlugins, key = { it.manifest.id }) { plugin ->
                    InstalledPluginCard(
                        plugin = plugin,
                        selected = state.selectedPluginId == plugin.manifest.id,
                        onSelect = { viewModel.selectPlugin(plugin.manifest.id) },
                        onToggle = { enabled -> viewModel.setPluginEnabled(plugin.manifest.id, enabled) },
                        onRemove = { viewModel.removePlugin(plugin.manifest.id) },
                        onConfigure = { configuringPluginId = plugin.manifest.id },
                    )
                }
                if (selectedPlugin != null) {
                    if (state.selectedSeries == null) {
                        item {
                            SearchPanel(
                                query = state.searchQuery,
                                searchType = state.searchType,
                                isLoading = state.isLoadingMovies,
                                hasSearch = "search" in selectedPlugin.manifest.capabilities,
                                onQueryChange = viewModel::updateSearchQuery,
                                onSearchTypeChange = viewModel::updateSearchType,
                                onSearch = viewModel::searchMovies,
                            )
                        }
                        if (state.movies.isEmpty() && !state.isLoadingMovies) {
                            item { Text("No hay videos en Inicio; intenta una búsqueda.") }
                        }
                        items(state.movies, key = { "${it.pluginId}:${it.id}" }) { video ->
                            MovieCard(movie = video, onClick = {
                                if (video.kind == "series") {
                                    viewModel.openSeries(video.pluginId, video.ref, video.title)
                                } else {
                                    onOpenMovie(video.pluginId, video.ref, video.title)
                                }
                            })
                        }
                    } else {
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = viewModel::closeSeries) {
                                    Text("Volver al catálogo")
                                }
                                Text(
                                    state.selectedSeries?.second.orEmpty(),
                                    style = MaterialTheme.typography.titleLarge,
                                )
                                if (state.isLoadingMovies) CircularProgressIndicator()
                                if (state.episodes.isEmpty() && !state.isLoadingMovies) {
                                    Text("No hay episodios disponibles.")
                                }
                            }
                        }
                        items(state.episodes, key = { "${selectedPlugin.manifest.id}:${it.id}" }) { episode ->
                            EpisodeCard(episode) {
                                onOpenMovie(selectedPlugin.manifest.id, episode.ref, episode.title)
                            }
                        }
                    }
                }
            }
        }
    }

    if (preview != null) {
        AlertDialog(
            onDismissRequest = viewModel::dismissInstallPreview,
            title = { Text("Permisos de ${preview.manifest.name}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(preview.manifest.description.ifBlank { "Plugin de video Kino." })
                    Text("Versión ${preview.manifest.version} • API ${preview.manifest.apiVersion}")
                    Text(
                        "El código del plugin es de terceros. Solo podrá conectarse a los hosts " +
                            "que marques y aceptes. No se habilita el acceso a hosts ilimitados ni " +
                            "el navegador oculto.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Text("Hosts solicitados", fontWeight = FontWeight.SemiBold)
                    preview.manifest.hosts.forEach { host ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = host in approvedHosts,
                                onCheckedChange = { checked ->
                                    if (checked) approvedHosts.add(host) else approvedHosts.remove(host)
                                },
                            )
                            Text(host, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    Text("Capacidades: ${preview.manifest.capabilities.sorted().joinToString()}")
                }
            },
            confirmButton = {
                Button(
                    onClick = { viewModel.approveAndInstall(approvedHosts.toSet()) },
                    enabled = approvedHosts.isNotEmpty() && !state.isInstalling,
                ) {
                    Text(if (state.isInstalling) "Instalando…" else "Aprobar e instalar")
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissInstallPreview) { Text("Cancelar") }
            },
        )
    }

    state.installedPlugins.firstOrNull { it.manifest.id == configuringPluginId }?.let { plugin ->
        PluginSettingsDialog(
            plugin = plugin,
            onDismiss = { configuringPluginId = null },
            onSave = { settings ->
                viewModel.savePluginSettings(plugin.manifest.id, settings)
                configuringPluginId = null
            },
        )
    }
}

@Composable
private fun StoreListingCard(
    listing: KinoPluginListing,
    alreadyInstalled: Boolean,
    onInstall: () -> Unit,
) {
    Card(shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(listing.name, fontWeight = FontWeight.SemiBold)
                Text(
                    listing.description.ifBlank { "Plugin de video Kino" },
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(listing.address, style = MaterialTheme.typography.labelSmall)
            }
            OutlinedButton(onClick = onInstall, enabled = !alreadyInstalled) {
                Text(if (alreadyInstalled) "Instalado" else "Agregar")
            }
        }
    }
}

@Composable
private fun InstalledPluginCard(
    plugin: InstalledKinoPlugin,
    selected: Boolean,
    onSelect: () -> Unit,
    onToggle: (Boolean) -> Unit,
    onRemove: () -> Unit,
    onConfigure: () -> Unit,
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (selected) {
                MaterialTheme.colorScheme.secondaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceVariant
            },
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(enabled = plugin.enabled, onClick = onSelect)
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(plugin.manifest.name, fontWeight = FontWeight.SemiBold)
                Text(
                    "${plugin.manifest.version} • ${plugin.approvedHosts.size} hosts aprobados",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            Switch(checked = plugin.enabled, onCheckedChange = onToggle)
            if (plugin.manifest.settings.isNotEmpty()) {
                OutlinedButton(onClick = onConfigure) { Text("Ajustes") }
            }
            IconButton(onClick = onRemove) {
                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Desinstalar ${plugin.manifest.name}")
            }
        }
    }
}

@Composable
private fun PluginSettingsDialog(
    plugin: InstalledKinoPlugin,
    onDismiss: () -> Unit,
    onSave: (Map<String, String>) -> Unit,
) {
    val values = remember(plugin.manifest.id) {
        mutableStateMapOf<String, String>().apply {
            plugin.manifest.settings.forEach { setting ->
                put(setting.key, plugin.settings[setting.key] ?: setting.defaultValue.orEmpty())
            }
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Ajustes de ${plugin.manifest.name}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                plugin.manifest.settings.forEach { setting ->
                    if (setting.type == "select") {
                        var expanded by remember(setting.key) { mutableStateOf(false) }
                        val selectedOption = setting.options.firstOrNull {
                            it.value == values[setting.key]
                        }
                        Box {
                            OutlinedButton(
                                onClick = { expanded = true },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text("${setting.label}: ${selectedOption?.label ?: setting.hint.orEmpty()}")
                            }
                            DropdownMenu(
                                expanded = expanded,
                                onDismissRequest = { expanded = false },
                            ) {
                                setting.options.forEach { option ->
                                    DropdownMenuItem(
                                        text = { Text(option.label) },
                                        onClick = {
                                            values[setting.key] = option.value
                                            expanded = false
                                        },
                                    )
                                }
                            }
                        }
                    } else {
                        OutlinedTextField(
                            value = values[setting.key].orEmpty(),
                            onValueChange = { values[setting.key] = it.take(4_096) },
                            label = { Text(setting.label) },
                            placeholder = { setting.hint?.let { Text(it) } },
                            visualTransformation = if (setting.type == "password") {
                                PasswordVisualTransformation()
                            } else {
                                androidx.compose.ui.text.input.VisualTransformation.None
                            },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
                Text(
                    "Estos valores se guardan solo en este dispositivo y se entregan al código de este plugin.",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        },
        confirmButton = {
            Button(onClick = { onSave(values.toMap()) }) { Text("Guardar") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        },
    )
}

@Composable
private fun SearchPanel(
    query: String,
    searchType: String,
    isLoading: Boolean,
    hasSearch: Boolean,
    onQueryChange: (String) -> Unit,
    onSearchTypeChange: (String) -> Unit,
    onSearch: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Videos", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = searchType == "movie",
                onClick = { onSearchTypeChange("movie") },
                label = { Text("Películas") },
            )
            FilterChip(
                selected = searchType == "series",
                onClick = { onSearchTypeChange("series") },
                label = { Text("Series / anime") },
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = query,
                onValueChange = onQueryChange,
                label = { Text("Buscar película o anime") },
                singleLine = true,
                enabled = hasSearch,
                modifier = Modifier.weight(1f),
            )
            Button(onClick = onSearch, enabled = hasSearch && query.isNotBlank() && !isLoading) {
                Text("Buscar")
            }
        }
        if (isLoading) CircularProgressIndicator()
        if (!hasSearch) Text("Este plugin solo muestra su catálogo de Inicio.")
    }
}

@Composable
private fun MovieCard(movie: KinoPluginMovie, onClick: () -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    movie.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                movie.year?.let { Text(it, style = MaterialTheme.typography.labelMedium) }
            }
            val details = listOfNotNull(
                if (movie.kind == "series") "Serie / anime" else null,
                movie.quality,
                movie.genres.takeIf { it.isNotEmpty() }?.joinToString(),
            )
            if (details.isNotEmpty()) {
                Text(details.joinToString(" • "), style = MaterialTheme.typography.labelSmall)
            }
            movie.overview?.let {
                Spacer(Modifier.height(4.dp))
                Text(
                    it,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                if (movie.kind == "series") "Toca para ver episodios" else "Toca para reproducir",
                style = MaterialTheme.typography.labelSmall,
            )
        }
    }
}

@Composable
private fun EpisodeCard(
    episode: KinoPluginEpisode,
    onClick: () -> Unit,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
    ) {
        Text(
            text = episode.title,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(16.dp),
        )
    }
}

@Composable
private fun NoticeCard(text: String, isError: Boolean = false) {
    Surface(
        color = if (isError) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.secondaryContainer,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            text,
            color = if (isError) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.padding(12.dp),
        )
    }
}
