package com.example.ui.library

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.model.AiMetadataMode
import com.example.core.model.GeminiFreeModel
import com.example.core.model.MetadataLanguagePreference
import com.example.core.model.MetadataNetworkProfile
import com.example.core.model.ResolvedPlayerSettings
import com.example.core.model.SettingRuleKey
import com.example.core.model.SettingsPolicyResolver
import com.example.core.model.UserPlayerSettings
import com.example.sandbox.metadata.ProviderHealthSnapshot
import com.example.ui.theme.LocalLumaVisualConfig

@Composable
fun SettingsMetadataSubpage(
    state: LibraryUiState,
    viewModel: LibraryViewModel,
    onBack: () -> Unit,
) {
    SettingsMetadataContent(
        resolvedSettings = state.resolvedSettings,
        isTestingGemini = state.isTestingGemini,
        geminiTestStatus = state.geminiTestStatus,
        isBatchIdentifying = state.isBatchIdentifying,
        batchIdentifyStatus = state.batchIdentifyStatus,
        providerHealth = state.metadataProviders,
        cachedQueryCount = state.metadataCacheEntries,
        onBack = onBack,
        onSaveApiKey = viewModel::updateGeminiApiKey,
        onClearApiKey = viewModel::clearGeminiApiKey,
        onTestConnection = viewModel::testGeminiConnection,
        onSelectModelId = viewModel::updateGeminiModelId,
        onSelectAiMode = viewModel::updateAiMetadataMode,
        onToggleVisualFallback = viewModel::updateVisualFrameFallback,
        onSelectLanguagePref = viewModel::updateMetadataLanguagePreference,
        onSelectMinConfidence = viewModel::updateMetadataMinConfidence,
        onSelectNetworkProfile = viewModel::updateMetadataNetworkProfile,
        onSelectMaxAiPerBatch = viewModel::updateMaxAiCallsPerBatch,
        onToggleAniList = viewModel::updateAniListSource,
        onToggleJikan = viewModel::updateJikanSource,
        onToggleTvMaze = viewModel::updateTvMazeSource,
        onToggleOpenMovie = viewModel::updateOpenMovieSource,
        onToggleWikipediaEs = viewModel::updateWikipediaEsSource,
        onToggleProtectEdited = viewModel::updateProtectEditedMetadata,
        onToggleSyncNfo = viewModel::updateSyncNfoSidecarFiles,
        onToggleAutoIdentifyOnScan = viewModel::updateAutoIdentifyOnScan,
        onClearMetadataCache = viewModel::clearMetadataQueryCache,
        onBatchIdentify = viewModel::batchIdentifyPending,
    )
}

@Composable
fun SettingsMetadataContent(
    settings: UserPlayerSettings,
    isTestingGemini: Boolean,
    geminiTestStatus: String?,
    isBatchIdentifying: Boolean,
    batchIdentifyStatus: String?,
    onBack: () -> Unit,
    onSaveApiKey: (String) -> Unit,
    onClearApiKey: () -> Unit,
    onTestConnection: (String, String) -> Unit,
    onSelectModelId: (String) -> Unit,
    onSelectAiMode: (AiMetadataMode) -> Unit,
    onToggleVisualFallback: (Boolean) -> Unit,
    onToggleAniList: (Boolean) -> Unit,
    onToggleTvMaze: (Boolean) -> Unit,
    onToggleOpenMovie: (Boolean) -> Unit,
    onToggleSyncNfo: (Boolean) -> Unit,
    onToggleAutoIdentifyOnScan: (Boolean) -> Unit = {},
    onBatchIdentify: () -> Unit,
) {
    val resolved = remember(settings) { SettingsPolicyResolver.resolve(settings) }
    SettingsMetadataContent(
        resolvedSettings = resolved,
        isTestingGemini = isTestingGemini,
        geminiTestStatus = geminiTestStatus,
        isBatchIdentifying = isBatchIdentifying,
        batchIdentifyStatus = batchIdentifyStatus,
        onBack = onBack,
        onSaveApiKey = onSaveApiKey,
        onClearApiKey = onClearApiKey,
        onTestConnection = onTestConnection,
        onSelectModelId = onSelectModelId,
        onSelectAiMode = onSelectAiMode,
        onToggleVisualFallback = onToggleVisualFallback,
        onToggleAniList = onToggleAniList,
        onToggleTvMaze = onToggleTvMaze,
        onToggleOpenMovie = onToggleOpenMovie,
        onToggleSyncNfo = onToggleSyncNfo,
        onToggleAutoIdentifyOnScan = onToggleAutoIdentifyOnScan,
        onBatchIdentify = onBatchIdentify,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsMetadataContent(
    resolvedSettings: ResolvedPlayerSettings,
    isTestingGemini: Boolean,
    geminiTestStatus: String?,
    isBatchIdentifying: Boolean,
    batchIdentifyStatus: String?,
    providerHealth: List<ProviderHealthSnapshot> = emptyList(),
    cachedQueryCount: Int = 0,
    onBack: () -> Unit,
    onSaveApiKey: (String) -> Unit,
    onClearApiKey: () -> Unit,
    onTestConnection: (String, String) -> Unit,
    onSelectModelId: (String) -> Unit,
    onSelectAiMode: (AiMetadataMode) -> Unit,
    onToggleVisualFallback: (Boolean) -> Unit,
    onSelectLanguagePref: (MetadataLanguagePreference) -> Unit = {},
    onSelectMinConfidence: (Float) -> Unit = {},
    onSelectNetworkProfile: (MetadataNetworkProfile) -> Unit = {},
    onSelectMaxAiPerBatch: (Int) -> Unit = {},
    onToggleAniList: (Boolean) -> Unit,
    onToggleJikan: (Boolean) -> Unit = {},
    onToggleTvMaze: (Boolean) -> Unit,
    onToggleOpenMovie: (Boolean) -> Unit,
    onToggleWikipediaEs: (Boolean) -> Unit = {},
    onToggleProtectEdited: (Boolean) -> Unit = {},
    onToggleSyncNfo: (Boolean) -> Unit,
    onToggleAutoIdentifyOnScan: (Boolean) -> Unit,
    onClearMetadataCache: () -> Unit = {},
    onBatchIdentify: () -> Unit,
) {
    val raw = resolvedSettings.raw
    val effective = resolvedSettings.effective
    val visualConfig = LocalLumaVisualConfig.current
    val accent = visualConfig.accentColor

    var keyDraft by remember { mutableStateOf(raw.geminiApiKey) }
    var showKey by remember { mutableStateOf(false) }

    LaunchedEffect(raw.geminiApiKey) {
        if (raw.geminiApiKey != keyDraft && raw.geminiApiKey.isNotBlank()) {
            keyDraft = raw.geminiApiKey
        }
    }

    SubpageHeader(title = stringResource(R.string.settings_ai_metadata_title), onBack = onBack)

    // Live provider health & cache control card
    if (providerHealth.isNotEmpty() || cachedQueryCount > 0) {
        SettingsSectionCard(title = "Estado de fuentes y caché de consultas") {
            if (providerHealth.isNotEmpty()) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    providerHealth.forEach { snap ->
                        val chipColor = if (snap.isAvailable) visualConfig.emeraldAccent else visualConfig.amberAccent
                        val statusLabel = if (snap.isAvailable) {
                            "${snap.provider.label} • Listo"
                        } else {
                            "${snap.provider.label} • Pausa ${snap.cooldownRemainingSec}s"
                        }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = chipColor.copy(alpha = 0.12f),
                            border = BorderStroke(1.dp, chipColor.copy(alpha = 0.35f)),
                        ) {
                            Text(
                                text = statusLabel,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                                color = chipColor,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            )
                        }
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Índice en caché: $cachedQueryCount consulta(s) guardadas",
                    style = MaterialTheme.typography.labelSmall,
                    color = visualConfig.inkSecondary,
                )
                OutlinedButton(
                    onClick = onClearMetadataCache,
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("clear_metadata_cache_button"),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, visualConfig.subtleBorderColor),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CleaningServices,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Reiniciar caché", color = visualConfig.inkPrimary)
                }
            }
        }
    }

    SettingsSectionCard(title = stringResource(R.string.settings_gemini_key_section)) {
        Text(
            text = stringResource(R.string.settings_gemini_free_guide),
            style = MaterialTheme.typography.bodySmall,
            color = visualConfig.inkSecondary,
        )

        OutlinedTextField(
            value = keyDraft,
            onValueChange = { keyDraft = it },
            modifier = Modifier
                .fillMaxWidth()
                .testTag("gemini_api_key_input"),
            label = { Text("Gemini API Key") },
            placeholder = { Text("AIzaSy...") },
            singleLine = true,
            leadingIcon = {
                Icon(Icons.Rounded.Key, contentDescription = null, tint = accent)
            },
            trailingIcon = {
                IconButton(
                    onClick = { showKey = !showKey },
                    modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp),
                ) {
                    Icon(
                        imageVector = if (showKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                        contentDescription = if (showKey) "Ocultar clave" else "Mostrar clave",
                        tint = visualConfig.inkSecondary,
                    )
                }
            },
            visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = accent,
                unfocusedBorderColor = visualConfig.subtleBorderColor,
                focusedTextColor = visualConfig.inkPrimary,
                unfocusedTextColor = visualConfig.inkPrimary,
                focusedLabelColor = accent,
                unfocusedLabelColor = visualConfig.inkSecondary,
            ),
            shape = RoundedCornerShape(14.dp),
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Button(
                onClick = { onSaveApiKey(keyDraft) },
                enabled = keyDraft.trim().isNotBlank(),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("gemini_save_key_button"),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = accent,
                    contentColor = visualConfig.onAccentColor,
                ),
            ) {
                Text("Guardar clave")
            }

            OutlinedButton(
                onClick = { onTestConnection(keyDraft, raw.geminiModelId) },
                enabled = !isTestingGemini && keyDraft.trim().isNotBlank(),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("gemini_test_key_button"),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, visualConfig.subtleBorderColor),
            ) {
                if (isTestingGemini) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = accent,
                    )
                } else {
                    Icon(
                        Icons.Rounded.NetworkCheck,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Probar", color = visualConfig.inkPrimary)
                }
            }

            if (raw.geminiApiKey.isNotBlank() || keyDraft.isNotBlank()) {
                IconButton(
                    onClick = {
                        keyDraft = ""
                        onClearApiKey()
                    },
                    modifier = Modifier
                        .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                        .testTag("gemini_clear_key_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "Borrar clave",
                        tint = visualConfig.coralAccent,
                    )
                }
            }
        }

        if (!geminiTestStatus.isNullOrBlank()) {
            val isSuccess = geminiTestStatus.startsWith("Conexión exitosa") || geminiTestStatus.startsWith("Clave guardada")
            val bannerColor = if (isSuccess) visualConfig.emeraldAccent else visualConfig.amberAccent
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(bannerColor.copy(alpha = 0.14f))
                    .padding(horizontal = 12.dp, vertical = 10.dp)
                    .testTag("gemini_test_status"),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = geminiTestStatus,
                    style = MaterialTheme.typography.labelMedium,
                    color = bannerColor,
                )
            }
        }
    }

    SettingsSectionCard(title = "Idioma, precisión y protección contra fallos") {
        Text(
            text = "Idioma preferido de fichas",
            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
            color = visualConfig.inkSecondary,
        )
        MetadataLanguagePreference.entries.forEach { pref ->
            SelectableOptionTile(
                title = pref.label,
                subtitle = pref.subtitle,
                selected = raw.metadataLanguagePreference == pref,
                accent = accent,
                onClick = { onSelectLanguagePref(pref) },
                testTag = "metadata_lang_${pref.name.lowercase()}",
            )
        }

        Text(
            text = "Umbral mínimo de coincidencia",
            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
            color = visualConfig.inkSecondary,
        )
        SegmentedOptionRow(
            options = listOf(0.55f, 0.70f, 0.85f),
            selected = raw.metadataMinConfidence,
            labelOf = {
                when {
                    it <= 0.60f -> "55% Amplio"
                    it >= 0.80f -> "85% Estricto"
                    else -> "70% Equilibrado"
                }
            },
            onSelect = onSelectMinConfidence,
            ruleReason = resolvedSettings.reason(SettingRuleKey.METADATA_CONFIDENCE_THRESHOLD),
            tagPrefix = "metadata_confidence",
        )

        Text(
            text = "Tolerancia de red y corte 429",
            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
            color = visualConfig.inkSecondary,
        )
        val networkEnabled = resolvedSettings.isEnabled(SettingRuleKey.METADATA_NETWORK_PROFILE)
        SegmentedOptionRow(
            options = MetadataNetworkProfile.entries,
            selected = effective.metadataNetworkProfile,
            labelOf = { it.label },
            onSelect = onSelectNetworkProfile,
            enabled = networkEnabled,
            ruleReason = resolvedSettings.reason(SettingRuleKey.METADATA_NETWORK_PROFILE)
                ?: effective.metadataNetworkProfile.subtitle,
            tagPrefix = "metadata_network_profile",
        )
    }

    SettingsSectionCard(title = "Modelo Gemini y ahorro de cuota gratuita") {
        val modelEnabled = resolvedSettings.isEnabled(SettingRuleKey.GEMINI_MODEL)
        GeminiFreeModel.entries.forEach { model ->
            SelectableOptionTile(
                title = model.label,
                subtitle = model.modelId,
                selected = raw.geminiModelId == model.modelId,
                accent = accent,
                enabled = modelEnabled,
                onClick = { onSelectModelId(model.modelId) },
                testTag = "gemini_model_${model.name.lowercase()}",
            )
        }
        resolvedSettings.reason(SettingRuleKey.GEMINI_MODEL)?.let { reason ->
            RuleNoticeBanner(text = reason, isLockNotice = !modelEnabled)
        }

        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "Modo de consulta IA",
            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
            color = visualConfig.inkSecondary,
        )
        AiMetadataMode.entries.forEach { mode ->
            SelectableOptionTile(
                title = mode.label,
                subtitle = mode.subtitle,
                selected = raw.aiMetadataMode == mode,
                accent = accent,
                onClick = { onSelectAiMode(mode) },
                testTag = "ai_mode_${mode.name.lowercase()}",
            )
        }

        Text(
            text = "Tope de consultas IA por lote",
            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
            color = visualConfig.inkSecondary,
        )
        val batchCapEnabled = resolvedSettings.isEnabled(SettingRuleKey.METADATA_MAX_AI_BATCH)
        SegmentedOptionRow(
            options = listOf(5, 15, 30, 0),
            selected = raw.maxAiCallsPerBatch,
            labelOf = { if (it == 0) "Sin límite" else "$it máx." },
            onSelect = onSelectMaxAiPerBatch,
            enabled = batchCapEnabled,
            ruleReason = resolvedSettings.reason(SettingRuleKey.METADATA_MAX_AI_BATCH),
            tagPrefix = "metadata_batch_cap",
        )

        SettingSwitchRow(
            title = "Análisis visual por fotogramas",
            subtitle = "Extrae 2 fotogramas comprimidos cuando el nombre es incoherente (ej. VID_20250101)",
            checked = effective.enableVisualFrameFallback,
            accent = accent,
            enabled = resolvedSettings.isEnabled(SettingRuleKey.VISUAL_FRAME_FALLBACK),
            ruleReason = resolvedSettings.reason(SettingRuleKey.VISUAL_FRAME_FALLBACK),
            onCheckedChange = onToggleVisualFallback,
            testTag = "switch_visual_frame_fallback",
        )
    }

    SettingsSectionCard(title = "Bases públicas gratuitas en español (sin API Key)") {
        val catalogsEnabled = resolvedSettings.isEnabled(SettingRuleKey.ONLINE_CATALOGS)
        SettingSwitchRow(
            title = "Wikipedia y Wikidata ES (Todo)",
            subtitle = "Fichas nativas en español para cine, series y anime + traducción de sinopsis",
            checked = effective.enableWikipediaEsSource,
            accent = accent,
            enabled = catalogsEnabled,
            onCheckedChange = onToggleWikipediaEs,
            testTag = "switch_source_wikipedia_es",
        )
        SettingSwitchRow(
            title = "iTunes ES (Películas)",
            subtitle = "Catálogo español con sinopsis, reparto, género y póster HD",
            checked = effective.enableOpenMovieSource,
            accent = accent,
            enabled = catalogsEnabled,
            onCheckedChange = onToggleOpenMovie,
            testTag = "switch_source_open_movie",
        )
        SettingSwitchRow(
            title = "TVMaze (Series y episodios)",
            subtitle = "Temporadas, episodios exactos, estudio y resumen",
            checked = effective.enableTvMazeSource,
            accent = accent,
            enabled = catalogsEnabled,
            onCheckedChange = onToggleTvMaze,
            testTag = "switch_source_tvmaze",
        )
        SettingSwitchRow(
            title = "Jikan / MyAnimeList (Anime)",
            subtitle = "Títulos en español, episodios, estudios y géneros sin API Key",
            checked = effective.enableJikanSource,
            accent = accent,
            enabled = catalogsEnabled,
            onCheckedChange = onToggleJikan,
            testTag = "switch_source_jikan",
        )
        SettingSwitchRow(
            title = "AniList (Anime HD)",
            subtitle = "Carátulas extra-grandes, sinopsis, año y estudios japoneses",
            checked = effective.enableAniListSource,
            accent = accent,
            enabled = catalogsEnabled,
            ruleReason = resolvedSettings.reason(SettingRuleKey.ONLINE_CATALOGS),
            onCheckedChange = onToggleAniList,
            testTag = "switch_source_anilist",
        )
    }

    SettingsSectionCard(title = "Archivos SAF, NFO y escaneo por lotes") {
        SettingSwitchRow(
            title = "Proteger fichas ya editadas",
            subtitle = "Impide sobrescribir títulos corregidos manualmente o bloqueados durante escaneos y lotes",
            checked = effective.protectEditedMetadata,
            accent = accent,
            onCheckedChange = onToggleProtectEdited,
            testTag = "switch_protect_edited_metadata",
        )

        SettingSwitchRow(
            title = "Sincronizar archivo .nfo junto al video",
            subtitle = "Guarda ficha XML estándar en carpetas vinculadas con permiso de escritura SAF",
            checked = effective.syncNfoSidecarFiles,
            accent = accent,
            onCheckedChange = onToggleSyncNfo,
            testTag = "switch_sync_nfo",
        )

        SettingSwitchRow(
            title = "Auto-identificar títulos nuevos al escanear",
            subtitle = "Enriquece nuevos archivos automáticamente tras cada sincronización",
            checked = effective.autoIdentifyOnScan,
            accent = accent,
            enabled = resolvedSettings.isEnabled(SettingRuleKey.AUTO_IDENTIFY_ON_SCAN),
            ruleReason = resolvedSettings.reason(SettingRuleKey.AUTO_IDENTIFY_ON_SCAN),
            onCheckedChange = onToggleAutoIdentifyOnScan,
            testTag = "switch_auto_identify_on_scan",
        )

        Button(
            onClick = onBatchIdentify,
            enabled = !isBatchIdentifying && effective.aiMetadataMode != AiMetadataMode.OFFLINE_ONLY,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("batch_identify_button"),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = accent.copy(alpha = 0.16f),
                contentColor = accent,
            ),
        ) {
            if (isBatchIdentifying) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = accent)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Identificando…")
            } else {
                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Identificar biblioteca pendiente")
            }
        }

        if (!batchIdentifyStatus.isNullOrBlank()) {
            Text(
                text = batchIdentifyStatus,
                style = MaterialTheme.typography.labelSmall,
                color = visualConfig.inkSecondary,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
    }
}
