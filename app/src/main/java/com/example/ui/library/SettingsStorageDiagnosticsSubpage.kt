package com.example.ui.library

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.HealthAndSafety
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.VideoFile
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.model.SettingRuleKey
import com.example.core.model.SortOption
import com.example.core.sandbox.SandboxId
import com.example.core.sandbox.SandboxStatus
import com.example.core.util.FormatUtils
import com.example.ui.theme.LocalLumaVisualConfig

@Composable
internal fun StorageLibrarySubpage(
    state: LibraryUiState,
    viewModel: LibraryViewModel,
    onBack: () -> Unit,
    onAddFolder: () -> Unit,
    onPickVideos: () -> Unit,
) {
    val resolved = state.resolvedSettings
    val raw = resolved.raw
    val effective = resolved.effective
    val visualConfig = LocalLumaVisualConfig.current
    val accent = visualConfig.accentColor

    SubpageHeader(title = "Biblioteca y almacenamiento", onBack = onBack)

    SettingsSectionCard(title = "Orígenes locales") {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Button(
                onClick = onAddFolder,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("settings_add_folder_button"),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = visualConfig.onAccentColor),
            ) {
                Icon(Icons.Rounded.CreateNewFolder, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.action_add_folder), style = MaterialTheme.typography.labelLarge)
            }
            OutlinedButton(
                onClick = onPickVideos,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("settings_pick_videos_button"),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, visualConfig.subtleBorderColor),
            ) {
                Icon(Icons.Rounded.VideoFile, contentDescription = null, tint = visualConfig.inkPrimary, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.action_pick_videos), color = visualConfig.inkPrimary)
            }
        }

        OutlinedButton(
            onClick = viewModel::rescanAll,
            enabled = !state.isScanning,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("settings_rescan_all_button"),
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, visualConfig.subtleBorderColor),
        ) {
            Icon(Icons.Rounded.Refresh, contentDescription = null, tint = visualConfig.inkPrimary, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(stringResource(R.string.action_rescan), color = visualConfig.inkPrimary)
        }

        OutlinedButton(
            onClick = viewModel::restoreDevelopmentDemoVideo,
            enabled = !state.isScanning,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("settings_restore_demo_video_button"),
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, visualConfig.subtleBorderColor),
        ) {
            Icon(Icons.Rounded.VideoFile, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(stringResource(R.string.action_restore_demo_video), color = visualConfig.inkPrimary)
        }
    }

    SettingsSectionCard(title = "Indexación y organización") {
        Text("Orden predeterminado del catálogo", style = MaterialTheme.typography.bodySmall, color = visualConfig.inkSecondary)
        SegmentedOptionRow(
            options = SortOption.entries,
            selected = raw.defaultCatalogSort,
            labelOf = { it.label },
            onSelect = viewModel::updateDefaultCatalogSort,
            tagPrefix = "catalog_sort",
        )

        Text("Filtrar clips menores a", style = MaterialTheme.typography.bodySmall, color = visualConfig.inkSecondary)
        SegmentedOptionRow(
            options = listOf(0, 15, 30, 60),
            selected = raw.minVideoDurationSeconds,
            labelOf = { if (it == 0) "Sin filtro" else "${it}s" },
            onSelect = viewModel::updateMinVideoDurationSeconds,
            tagPrefix = "min_duration",
        )

        SettingSwitchRow(
            title = "Detectar videos de galería (MediaStore)",
            subtitle = "Incluye automáticamente videos públicos de Descargas, DCIM y Películas",
            checked = effective.scanMediaStoreVideos,
            accent = accent,
            onCheckedChange = viewModel::updateScanMediaStoreVideos,
            testTag = "switch_scan_mediastore",
        )

        SettingSwitchRow(
            title = "Escaneo automático al abrir LumaCine",
            subtitle = "Actualiza carpetas SAF y nuevos archivos al iniciar la aplicación",
            checked = effective.autoScanOnLaunch,
            accent = accent,
            onCheckedChange = viewModel::updateAutoScanOnLaunch,
            testTag = "switch_auto_scan_launch",
        )

        resolved.reason(SettingRuleKey.AUTO_SCAN_NOTICE)?.let { notice ->
            RuleNoticeBanner(text = notice, isLockNotice = false)
        }
    }

    if (state.linkedFolders.isNotEmpty()) {
        SettingsSectionCard(title = "Carpetas vinculadas (${state.linkedFolders.size})") {
            state.linkedFolders.forEach { folder ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(visualConfig.subtleSurfaceFill)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = if (folder.isAccessible) Icons.Rounded.FolderOpen else Icons.Rounded.WarningAmber,
                        contentDescription = folder.displayName,
                        tint = if (folder.isAccessible) accent else visualConfig.amberAccent,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = folder.displayName,
                            style = MaterialTheme.typography.bodyMedium,
                            color = visualConfig.inkPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = if (folder.isAccessible) {
                                "${folder.videoCount} archivos • ${FormatUtils.formatFileSize(folder.totalSizeBytes)}"
                            } else {
                                stringResource(R.string.error_folder_access)
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (folder.isAccessible) visualConfig.inkSecondary else visualConfig.amberAccent,
                        )
                    }
                    IconButton(
                        onClick = { viewModel.unlinkFolder(folder.treeUri) },
                        modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp),
                    ) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Quitar carpeta", tint = visualConfig.inkTertiary)
                    }
                }
            }
        }
    }
}

@Composable
internal fun SystemDiagnosticsSubpage(
    state: LibraryUiState,
    viewModel: LibraryViewModel,
    onBack: () -> Unit,
) {
    val visualConfig = LocalLumaVisualConfig.current
    val accent = visualConfig.accentColor
    val report = state.diagnosticsReport
    val activeRules = state.resolvedSettings.activeRuleSummaries

    SubpageHeader(title = "Sistema y diagnóstico", onBack = onBack)

    SettingsSectionCard(title = "Auditoría en vivo: almacenamiento, códecs y caché") {
        Text(
            text = report.summaryMessage,
            style = MaterialTheme.typography.bodySmall,
            color = visualConfig.inkPrimary,
            modifier = Modifier.testTag("diagnostics_summary_text"),
        )

        if (report.checkedAtMs > 0L) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                DiagnosticMetricTile(
                    label = "Carpetas SAF",
                    value = "${report.accessibleFolders}/${report.totalFolders}",
                    sub = "${report.writableFolders} con escritura",
                    accent = if (report.revokedFolders > 0) visualConfig.amberAccent else visualConfig.emeraldAccent,
                    modifier = Modifier.weight(1f),
                )
                DiagnosticMetricTile(
                    label = "Códecs HW",
                    value = "${report.hardwareVideoDecoderCount}",
                    sub = if (report.ffmpegExtensionReady) "FFmpeg listo" else "FFmpeg no detectado",
                    accent = accent,
                    modifier = Modifier.weight(1f),
                )
                DiagnosticMetricTile(
                    label = "Caché activa",
                    value = "${report.cacheFilesCount}",
                    sub = FormatUtils.formatFileSize(report.cacheBytes),
                    accent = visualConfig.amberAccent,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Button(
                onClick = { viewModel.runSystemDiagnosticsCheck(cleanOrphans = false) },
                enabled = !state.isRunningDiagnostics,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("run_diagnostics_button"),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = visualConfig.onAccentColor),
            ) {
                if (state.isRunningDiagnostics) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = visualConfig.onAccentColor)
                } else {
                    Icon(Icons.Rounded.HealthAndSafety, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Comprobar", style = MaterialTheme.typography.labelLarge)
                }
            }
            OutlinedButton(
                onClick = viewModel::cleanOrphanedThumbnails,
                enabled = !state.isRunningDiagnostics,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("clean_orphan_cache_button"),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, visualConfig.subtleBorderColor),
            ) {
                Icon(Icons.Rounded.CleaningServices, contentDescription = null, tint = visualConfig.inkPrimary, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Limpiar huérfanas", color = visualConfig.inkPrimary, maxLines = 1)
            }
        }
    }

    SettingsSectionCard(title = "Reglas de coherencia activas (${activeRules.size})") {
        if (activeRules.isEmpty()) {
            Text(
                text = "No hay conflictos entre tus ajustes actuales: todas las funciones están desbloqueadas.",
                style = MaterialTheme.typography.bodySmall,
                color = visualConfig.emeraldAccent,
            )
        } else {
            activeRules.forEach { summary ->
                RuleNoticeBanner(text = summary, isLockNotice = false)
            }
        }
    }

    SettingsSectionCard(title = "Estado de módulos aislados") {
        SandboxId.entries.forEach { id ->
            val diag = state.sandboxDiagnostics[id]
            val healthy = diag == null || diag.status == SandboxStatus.HEALTHY
            val statusColor = if (healthy) visualConfig.emeraldAccent else visualConfig.coralAccent
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(visualConfig.subtleSurfaceFill)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(id.label, style = MaterialTheme.typography.titleSmall, color = visualConfig.inkPrimary)
                    Text(
                        text = diag?.message ?: "Operativo",
                        style = MaterialTheme.typography.labelSmall,
                        color = visualConfig.inkSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(statusColor.copy(alpha = 0.14f))
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                ) {
                    Text(
                        text = if (healthy) "OK" else "Alerta",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = statusColor,
                    )
                }
            }
        }
    }

    SettingsSectionCard(title = "Mantenimiento y restablecimiento") {
        OutlinedButton(
            onClick = viewModel::clearWatchStats,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("clear_stats_button"),
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, visualConfig.subtleBorderColor),
        ) {
            Text("Reiniciar estadísticas de tiempo", color = visualConfig.amberAccent)
        }

        OutlinedButton(
            onClick = viewModel::resetAllSettingsToDefaults,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("reset_defaults_button"),
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, visualConfig.subtleBorderColor),
        ) {
            Icon(Icons.Rounded.Restore, contentDescription = null, tint = visualConfig.coralAccent, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("Restablecer ajustes de fábrica", color = visualConfig.coralAccent)
        }
    }
}

@Composable
private fun DiagnosticMetricTile(
    label: String,
    value: String,
    sub: String,
    accent: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier,
) {
    val visualConfig = LocalLumaVisualConfig.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(visualConfig.subtleSurfaceFill)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = visualConfig.inkTertiary, maxLines = 1)
        Text(value, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = accent)
        Text(sub, style = MaterialTheme.typography.labelSmall, color = visualConfig.inkSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
