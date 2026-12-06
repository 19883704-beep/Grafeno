package com.example.ui.library

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.model.MediaCategory
import com.example.core.model.MetadataLookupState
import com.example.core.model.MetadataSource
import com.example.core.model.UserPlayerSettings
import com.example.core.model.VideoItem
import com.example.core.model.VideoMetadataDraft
import com.example.core.util.FormatUtils
import com.example.ui.components.FrostedGlassSurface
import com.example.ui.theme.LocalLumaVisualConfig
import com.example.ui.theme.PearlSurface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MetadataEditorSheet(
    video: VideoItem,
    settings: UserPlayerSettings,
    hasSafWriteAccess: Boolean,
    lookupState: MetadataLookupState,
    onDismiss: () -> Unit,
    onLookup: (allowAi: Boolean) -> Unit,
    onResetLookup: () -> Unit,
    onSave: (VideoMetadataDraft) -> Unit,
    onRequestRelinkFolder: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val visualConfig = LocalLumaVisualConfig.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pickedPosterUrl by remember(video.uri) { mutableStateOf<String?>(null) }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val localUri = withContext(Dispatchers.IO) {
                    copyPickedPosterToAppStorage(context, video.uri, uri)
                }
                if (localUri != null) {
                    pickedPosterUrl = localUri
                }
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = if (visualConfig.isLight) PearlSurface else Color(0xFF0E1420),
        contentColor = visualConfig.inkPrimary,
    ) {
        MetadataEditorContent(
            video = video,
            settings = settings,
            hasSafWriteAccess = hasSafWriteAccess,
            lookupState = lookupState,
            externalPosterOverride = pickedPosterUrl,
            onPickPoster = {
                photoPicker.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                )
            },
            onDismiss = onDismiss,
            onLookup = onLookup,
            onResetLookup = onResetLookup,
            onSave = onSave,
            onRequestRelinkFolder = onRequestRelinkFolder,
        )
    }
}

@Composable
fun MetadataEditorContent(
    video: VideoItem,
    settings: UserPlayerSettings,
    hasSafWriteAccess: Boolean,
    lookupState: MetadataLookupState,
    externalPosterOverride: String? = null,
    onPickPoster: () -> Unit = {},
    onDismiss: () -> Unit,
    onLookup: (Boolean) -> Unit,
    onResetLookup: () -> Unit,
    onSave: (VideoMetadataDraft) -> Unit,
    onRequestRelinkFolder: () -> Unit = {},
) {
    val visualConfig = LocalLumaVisualConfig.current
    val accent = visualConfig.accentColor

    var title by remember(video.uri) { mutableStateOf(video.title) }
    var category by remember(video.uri) { mutableStateOf(video.inferredCategory) }
    var seasonText by remember(video.uri) { mutableStateOf(video.seasonNumber?.toString().orEmpty()) }
    var episodeText by remember(video.uri) { mutableStateOf(video.episodeNumber?.toString().orEmpty()) }
    var yearText by remember(video.uri) { mutableStateOf(video.releaseYear?.toString().orEmpty()) }
    var genres by remember(video.uri) { mutableStateOf(video.genres.orEmpty()) }
    var studioOrAuthor by remember(video.uri) { mutableStateOf(video.studioOrAuthor.orEmpty()) }
    var synopsis by remember(video.uri) { mutableStateOf(video.synopsis.orEmpty()) }
    var customFileName by remember(video.uri) { mutableStateOf(video.fileName) }
    var posterRemoteUrl by remember(video.uri) { mutableStateOf(video.posterRemoteUrl) }
    var activeSource by remember(video.uri) { mutableStateOf(video.metadataSource) }
    var activeConfidence by remember(video.uri) { mutableStateOf(video.identificationConfidence) }
    var lockManualEdits by remember(video.uri) { mutableStateOf(true) }
    var dirtyManual by remember(video.uri) { mutableStateOf(false) }

    val effectivePosterUrl = externalPosterOverride ?: posterRemoteUrl

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = accent,
        unfocusedBorderColor = visualConfig.subtleBorderColor,
        focusedTextColor = visualConfig.inkPrimary,
        unfocusedTextColor = visualConfig.inkPrimary,
        focusedLabelColor = accent,
        unfocusedLabelColor = visualConfig.inkSecondary,
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .imePadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Header with poster preview + metadata summary
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .width(78.dp)
                    .aspectRatio(2f / 3f)
                    .clip(RoundedCornerShape(14.dp)),
            ) {
                PosterArtwork(
                    thumbnailPath = video.thumbnailPath,
                    posterRemoteUrl = effectivePosterUrl,
                    accentColorArgb = video.accentColorArgb,
                    contentDescription = title,
                    modifier = Modifier.fillMaxSize(),
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = "Editor de Metadatos",
                    style = MaterialTheme.typography.titleLarge,
                    color = visualConfig.inkPrimary,
                )
                Text(
                    text = "${video.fileName} • ${video.resolutionLabel} • ${FormatUtils.formatFileSize(video.sizeBytes)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = visualConfig.inkSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = accent.copy(alpha = 0.14f),
                    ) {
                        Text(
                            text = activeSource.label,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = accent,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                    TextButton(
                        onClick = onPickPoster,
                        modifier = Modifier.sizeIn(minHeight = 48.dp),
                    ) {
                        Icon(Icons.Rounded.Image, contentDescription = null, modifier = Modifier.size(16.dp), tint = accent)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Carátula", color = accent)
                    }
                }
            }
        }

        // Autocompletar (Web & Gemini) bar
        FrostedGlassSurface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            containerAlpha = 0.56f,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "Identificación automática",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = visualConfig.inkPrimary,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = { onLookup(false) },
                        enabled = lookupState !is MetadataLookupState.Resolving,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("metadata_web_lookup_button"),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, visualConfig.subtleBorderColor),
                    ) {
                        Icon(Icons.Rounded.Public, contentDescription = null, tint = accent, modifier = Modifier.size(17.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Web gratis", color = visualConfig.inkPrimary, maxLines = 1)
                    }

                    Button(
                        onClick = { onLookup(true) },
                        enabled = lookupState !is MetadataLookupState.Resolving,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("metadata_autocomplete_button"),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = accent,
                            contentColor = visualConfig.onAccentColor,
                        ),
                    ) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Web + Gemini", maxLines = 1)
                    }
                }

                when (lookupState) {
                    is MetadataLookupState.Idle -> Unit
                    is MetadataLookupState.Resolving -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = accent)
                            Text(
                                text = lookupState.stage,
                                style = MaterialTheme.typography.labelMedium,
                                color = visualConfig.inkSecondary,
                            )
                        }
                    }

                    is MetadataLookupState.PreviewReady -> {
                        val candidate = lookupState.candidate
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(visualConfig.emeraldAccent.copy(alpha = 0.12f))
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = "${candidate.title} (${candidate.category.label})",
                                style = MaterialTheme.typography.titleSmall,
                                color = visualConfig.inkPrimary,
                            )
                            Text(
                                text = lookupState.note,
                                style = MaterialTheme.typography.labelSmall,
                                color = visualConfig.emeraldAccent,
                            )
                            if (candidate.synopsis.isNotBlank()) {
                                Text(
                                    text = candidate.synopsis,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = visualConfig.inkSecondary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = {
                                        title = candidate.title
                                        category = candidate.category
                                        seasonText = candidate.seasonNumber?.toString().orEmpty()
                                        episodeText = candidate.episodeNumber?.toString().orEmpty()
                                        yearText = candidate.releaseYear?.toString().orEmpty()
                                        genres = candidate.genres
                                        studioOrAuthor = candidate.studioOrAuthor
                                        synopsis = candidate.synopsis
                                        if (!candidate.posterRemoteUrl.isNullOrBlank()) {
                                            posterRemoteUrl = candidate.posterRemoteUrl
                                        }
                                        if (candidate.customFileName.isNotBlank()) {
                                            customFileName = candidate.customFileName
                                        }
                                        activeSource = candidate.source
                                        activeConfidence = candidate.confidence
                                        dirtyManual = false
                                        onResetLookup()
                                    },
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("metadata_apply_suggestion_button"),
                                    shape = RoundedCornerShape(10.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = visualConfig.emeraldAccent,
                                        contentColor = Color.White,
                                    ),
                                ) {
                                    Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Aplicar sugerencia")
                                }
                                TextButton(
                                    onClick = onResetLookup,
                                    modifier = Modifier.height(48.dp),
                                ) {
                                    Text("Descartar", color = visualConfig.inkSecondary)
                                }
                            }
                        }
                    }

                    is MetadataLookupState.Error -> {
                        Text(
                            text = lookupState.message,
                            style = MaterialTheme.typography.labelMedium,
                            color = visualConfig.amberAccent,
                        )
                    }
                }
            }
        }

        // Core metadata form
        OutlinedTextField(
            value = title,
            onValueChange = {
                title = it
                dirtyManual = true
            },
            modifier = Modifier
                .fillMaxWidth()
                .testTag("metadata_title_input"),
            label = { Text("Título") },
            singleLine = true,
            colors = fieldColors,
            shape = RoundedCornerShape(14.dp),
        )

        Text(
            text = "Categoría",
            style = MaterialTheme.typography.labelMedium,
            color = visualConfig.inkSecondary,
        )
        val selectableCategories = listOf(MediaCategory.MOVIES, MediaCategory.SERIES, MediaCategory.ANIME)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            selectableCategories.forEach { cat ->
                val selected = category == cat
                Surface(
                    modifier = Modifier
                        .sizeIn(minHeight = 42.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            category = cat
                            dirtyManual = true
                        }
                        .testTag("metadata_category_${cat.name.lowercase()}"),
                    shape = RoundedCornerShape(12.dp),
                    color = if (selected) accent else visualConfig.subtleSurfaceFill,
                    border = if (selected) null else BorderStroke(1.dp, visualConfig.subtleBorderColor),
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = cat.label,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (selected) visualConfig.onAccentColor else visualConfig.inkPrimary,
                        )
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            OutlinedTextField(
                value = seasonText,
                onValueChange = { raw ->
                    seasonText = raw.filter { it.isDigit() }.take(3)
                    dirtyManual = true
                },
                modifier = Modifier
                    .weight(1f)
                    .testTag("metadata_season_input"),
                label = { Text("Temporada") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                colors = fieldColors,
                shape = RoundedCornerShape(14.dp),
            )
            OutlinedTextField(
                value = episodeText,
                onValueChange = { raw ->
                    episodeText = raw.filter { it.isDigit() }.take(4)
                    dirtyManual = true
                },
                modifier = Modifier
                    .weight(1f)
                    .testTag("metadata_episode_input"),
                label = { Text("Capítulo") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                colors = fieldColors,
                shape = RoundedCornerShape(14.dp),
            )
            OutlinedTextField(
                value = yearText,
                onValueChange = { raw ->
                    yearText = raw.filter { it.isDigit() }.take(4)
                    dirtyManual = true
                },
                modifier = Modifier
                    .weight(1f)
                    .testTag("metadata_year_input"),
                label = { Text("Año") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                colors = fieldColors,
                shape = RoundedCornerShape(14.dp),
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            OutlinedTextField(
                value = studioOrAuthor,
                onValueChange = {
                    studioOrAuthor = it
                    dirtyManual = true
                },
                modifier = Modifier
                    .weight(1f)
                    .testTag("metadata_studio_input"),
                label = { Text("Estudio / Autor") },
                singleLine = true,
                colors = fieldColors,
                shape = RoundedCornerShape(14.dp),
            )
            OutlinedTextField(
                value = genres,
                onValueChange = {
                    genres = it
                    dirtyManual = true
                },
                modifier = Modifier
                    .weight(1f)
                    .testTag("metadata_genres_input"),
                label = { Text("Géneros") },
                singleLine = true,
                colors = fieldColors,
                shape = RoundedCornerShape(14.dp),
            )
        }

        OutlinedTextField(
            value = synopsis,
            onValueChange = {
                synopsis = it
                dirtyManual = true
            },
            modifier = Modifier
                .fillMaxWidth()
                .testTag("metadata_synopsis_input"),
            label = { Text("Sinopsis / Descripción") },
            minLines = 3,
            maxLines = 5,
            colors = fieldColors,
            shape = RoundedCornerShape(14.dp),
        )

        // SAF file rename & NFO info
        OutlinedTextField(
            value = customFileName,
            onValueChange = {
                customFileName = it
                dirtyManual = true
            },
            modifier = Modifier
                .fillMaxWidth()
                .testTag("metadata_filename_input"),
            label = { Text("Nombre de archivo en almacenamiento") },
            singleLine = true,
            supportingText = {
                val nfoNote = if (settings.syncNfoSidecarFiles) " • Sincroniza .nfo" else ""
                Text(
                    text = if (hasSafWriteAccess) {
                        "Escritura SAF activa$nfoNote"
                    } else {
                        "Solo catálogo local (sin escritura SAF en esta carpeta)$nfoNote"
                    },
                )
            },
            colors = fieldColors,
            shape = RoundedCornerShape(14.dp),
        )

        if (!hasSafWriteAccess && video.folderUri.startsWith("content://")) {
            OutlinedButton(
                onClick = onRequestRelinkFolder,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, visualConfig.amberAccent.copy(alpha = 0.5f)),
            ) {
                Icon(Icons.Rounded.FolderOpen, contentDescription = null, tint = visualConfig.amberAccent, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Conceder escritura SAF en carpeta", color = visualConfig.amberAccent)
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .sizeIn(minHeight = 52.dp)
                .clip(RoundedCornerShape(12.dp))
                .clickable { lockManualEdits = !lockManualEdits }
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(Icons.Rounded.Lock, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
                Column {
                    Text("Proteger frente a reescaneos", style = MaterialTheme.typography.bodyMedium, color = visualConfig.inkPrimary)
                    Text(
                        "Evita que futuros escaneos sobrescriban tus cambios",
                        style = MaterialTheme.typography.labelSmall,
                        color = visualConfig.inkSecondary,
                    )
                }
            }
            Switch(
                checked = lockManualEdits,
                onCheckedChange = { lockManualEdits = it },
                modifier = Modifier.testTag("metadata_lock_switch"),
                colors = SwitchDefaults.colors(
                    checkedThumbColor = visualConfig.onAccentColor,
                    checkedTrackColor = accent,
                    uncheckedThumbColor = visualConfig.inkSecondary,
                    uncheckedTrackColor = visualConfig.trackSubtle,
                ),
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp, bottom = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            OutlinedButton(
                onClick = onDismiss,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, visualConfig.subtleBorderColor),
            ) {
                Text("Cancelar", color = visualConfig.inkSecondary)
            }

            Button(
                onClick = {
                    val finalSource = if (dirtyManual && activeSource == MetadataSource.LOCAL) {
                        MetadataSource.MANUAL
                    } else {
                        activeSource
                    }
                    onSave(
                        VideoMetadataDraft(
                            videoUri = video.uri,
                            title = title.trim().ifBlank { video.title },
                            category = category,
                            synopsis = synopsis,
                            studioOrAuthor = studioOrAuthor,
                            seasonNumber = seasonText.toIntOrNull()?.takeIf { it > 0 },
                            episodeNumber = episodeText.toIntOrNull()?.takeIf { it > 0 },
                            releaseYear = yearText.toIntOrNull()?.takeIf { it in 1920..2035 },
                            genres = genres,
                            posterRemoteUrl = effectivePosterUrl,
                            customFileName = customFileName,
                            source = finalSource,
                            confidence = if (finalSource == MetadataSource.MANUAL) 1.0f else activeConfidence,
                            lockManualEdits = lockManualEdits,
                        ),
                    )
                },
                modifier = Modifier
                    .weight(1.4f)
                    .height(48.dp)
                    .testTag("metadata_save_button"),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = accent,
                    contentColor = visualConfig.onAccentColor,
                ),
            ) {
                Text("Guardar cambios")
            }
        }
    }
}

private fun copyPickedPosterToAppStorage(
    context: Context,
    videoUri: String,
    sourceImageUri: Uri,
): String? {
    return runCatching {
        val dir = File(context.filesDir, "posters").apply { mkdirs() }
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(videoUri.toByteArray())
            .joinToString("") { "%02x".format(it) }
            .take(20)
        val destFile = File(dir, "poster_${digest}_${System.currentTimeMillis() % 10000}.jpg")
        context.contentResolver.openInputStream(sourceImageUri)?.use { input ->
            destFile.outputStream().use { output -> input.copyTo(output) }
        } ?: return null
        Uri.fromFile(destFile).toString()
    }.getOrNull()
}
