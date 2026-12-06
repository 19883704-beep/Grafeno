package com.example.ui.library

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.model.BufferProfile
import com.example.core.model.DecoderPreference
import com.example.core.model.DeviceLiveTelemetry
import com.example.core.model.EngineResourceWeight
import com.example.core.model.EngineResourceWeightEvaluator
import com.example.core.model.FrameRateMatchMode
import com.example.core.model.ImpactWeightLevel
import com.example.core.model.RefreshRatePolicy
import com.example.core.model.ResourcePowerMode
import com.example.core.model.SeekPrecisionMode
import com.example.core.model.SettingRuleKey
import com.example.core.model.ThermalStateLevel
import com.example.core.model.ThumbnailQualityMode
import com.example.core.util.DeviceTelemetrySampler
import com.example.core.util.FormatUtils
import com.example.ui.components.FrostedGlassSurface
import com.example.ui.theme.LocalLumaVisualConfig
import com.example.ui.theme.LumaTransitions
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.roundToInt

@Composable
internal fun EngineResourcesSubpage(
    state: LibraryUiState,
    viewModel: LibraryViewModel,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val telemetrySampler = remember(context) { DeviceTelemetrySampler(context) }
    val liveTelemetry by produceState(initialValue = remember { telemetrySampler.sample() }, key1 = telemetrySampler) {
        while (true) {
            delay(1500L)
            value = telemetrySampler.sample()
        }
    }

    val resolved = state.resolvedSettings
    val raw = resolved.raw
    val effective = resolved.effective
    val visualConfig = LocalLumaVisualConfig.current
    val accent = visualConfig.accentColor
    val weight = EngineResourceWeightEvaluator.evaluate(effective)

    SubpageHeader(title = "Motor de video y recursos", onBack = onBack)

    LiveDeviceResourcesCard(
        telemetry = liveTelemetry,
        weight = weight,
    )

    SettingsSectionCard(title = "Modo de energía y rendimiento") {
        EngineSectionWeightBadge(label = "Global • ${weight.activePermitCount} hilo(s) de extracción")
        ResourcePowerMode.entries.forEach { mode ->
            SelectableOptionTile(
                title = mode.label,
                subtitle = mode.subtitle,
                selected = raw.resourcePowerMode == mode,
                accent = accent,
                onClick = { viewModel.updateResourcePowerMode(mode) },
                testTag = "power_mode_${mode.name.lowercase()}",
            )
        }
    }

    SettingsSectionCard(title = "Decodificación y respaldo") {
        EngineSectionWeightBadge(label = "Impacto CPU: ${weight.cpuLevel.label}")
        DecoderPreference.entries.forEach { pref ->
            SelectableOptionTile(
                title = pref.label,
                subtitle = when (pref) {
                    DecoderPreference.AUTO_HARDWARE_FIRST -> "MediaCodec por hardware primero con respaldo automático FFmpeg"
                    DecoderPreference.FFMPEG_PREFER -> "Prioriza software FFmpeg (máxima compatibilidad, mayor CPU)"
                    DecoderPreference.HARDWARE_ONLY -> "Solo chips dedicados (mínimo consumo energético y calor)"
                },
                selected = raw.decoderPreference == pref,
                accent = accent,
                onClick = { viewModel.updateDecoderPreference(pref) },
                testTag = "decoder_pref_${pref.name.lowercase()}",
            )
        }
        SettingSwitchRow(
            title = "Permitir respaldo a software FFmpeg",
            subtitle = "Si el chip hardware no soporta un perfil HDR o códec, evita fallos delegando a CPU",
            checked = effective.enableSoftwareDecoderFallback,
            accent = accent,
            enabled = resolved.isEnabled(SettingRuleKey.SOFTWARE_DECODER_FALLBACK),
            ruleReason = resolved.reason(SettingRuleKey.SOFTWARE_DECODER_FALLBACK),
            onCheckedChange = viewModel::updateSoftwareDecoderFallback,
            testTag = "switch_sw_decoder_fallback",
        )
    }

    SettingsSectionCard(title = "Búfer de memoria RAM") {
        EngineSectionWeightBadge(label = "Impacto RAM: ${weight.ramLevel.label} (${weight.estimatedRamLabel})")
        BufferProfile.entries.forEach { profile ->
            val priorityTag = if (profile.prioritizeTimeOverSize) " • Prioridad 4K" else ""
            SelectableOptionTile(
                title = profile.label,
                subtitle = "Mín ${profile.minBufferMs / 1000}s • Máx ${profile.maxBufferMs / 1000}s • RAM ${profile.estimatedRamLabel}$priorityTag",
                selected = effective.bufferProfile == profile,
                accent = accent,
                onClick = { viewModel.updateBufferProfile(profile) },
                testTag = "buffer_profile_${profile.name.lowercase()}",
            )
        }
        resolved.reason(SettingRuleKey.BUFFER_PROFILE)?.let { reason ->
            RuleNoticeBanner(text = reason, isLockNotice = false)
        }
    }

    SettingsSectionCard(title = "Búsqueda, pantalla y hardware A/V") {
        EngineSectionWeightBadge(label = "Impacto GPU + Pantalla: ${weight.gpuLevel.label}")
        Text("Precisión de búsqueda (scrubbing)", style = MaterialTheme.typography.bodySmall, color = visualConfig.inkSecondary)
        SegmentedOptionRow(
            options = SeekPrecisionMode.entries,
            selected = effective.seekPrecisionMode,
            labelOf = { it.label },
            onSelect = viewModel::updateSeekPrecisionMode,
            tagPrefix = "seek_precision",
        )
        Text(
            text = effective.seekPrecisionMode.subtitle,
            style = MaterialTheme.typography.labelSmall,
            color = visualConfig.inkTertiary,
        )

        Text("Tasa de refresco", style = MaterialTheme.typography.bodySmall, color = visualConfig.inkSecondary)
        SegmentedOptionRow(
            options = RefreshRatePolicy.entries,
            selected = effective.refreshRatePolicy,
            labelOf = { it.label },
            onSelect = viewModel::updateRefreshRatePolicy,
            enabled = resolved.isEnabled(SettingRuleKey.REFRESH_RATE),
            ruleReason = resolved.reason(SettingRuleKey.REFRESH_RATE),
            tagPrefix = "refresh_rate",
        )

        Text("Sincronización de Hz al contenido", style = MaterialTheme.typography.bodySmall, color = visualConfig.inkSecondary)
        SegmentedOptionRow(
            options = FrameRateMatchMode.entries,
            selected = effective.frameRateMatchMode,
            labelOf = { it.label },
            onSelect = viewModel::updateFrameRateMatchMode,
            enabled = resolved.isEnabled(SettingRuleKey.FRAME_RATE_MATCH),
            ruleReason = resolved.reason(SettingRuleKey.FRAME_RATE_MATCH) ?: effective.frameRateMatchMode.subtitle,
            tagPrefix = "frame_rate_match",
        )

        SettingSwitchRow(
            title = "Túnel de video hardware",
            subtitle = "Sincronización directa A/V en SoC compatibles con menor uso de CPU",
            checked = effective.enableVideoTunneling,
            accent = accent,
            enabled = resolved.isEnabled(SettingRuleKey.VIDEO_TUNNELING),
            ruleReason = resolved.reason(SettingRuleKey.VIDEO_TUNNELING),
            onCheckedChange = viewModel::updateVideoTunneling,
            testTag = "switch_video_tunneling",
        )
        SettingSwitchRow(
            title = "Descarga de audio (DSP Offload)",
            subtitle = "Delega decodificación de audio al DSP dedicado para ahorrar batería",
            checked = effective.enableAudioOffload,
            accent = accent,
            enabled = resolved.isEnabled(SettingRuleKey.AUDIO_OFFLOAD),
            ruleReason = resolved.reason(SettingRuleKey.AUDIO_OFFLOAD)
                ?: resolved.reason(SettingRuleKey.AUDIO_OFFLOAD_SPEED_NOTE),
            onCheckedChange = viewModel::updateAudioOffload,
            testTag = "switch_audio_offload",
        )
    }

    SettingsSectionCard(title = "Caché y extracción de miniaturas") {
        EngineSectionWeightBadge(label = "Disco + CPU de fondo")
        Text("Resolución de miniaturas", style = MaterialTheme.typography.bodySmall, color = visualConfig.inkSecondary)
        SegmentedOptionRow(
            options = ThumbnailQualityMode.entries,
            selected = raw.thumbnailQualityMode,
            labelOf = { it.label },
            onSelect = viewModel::updateThumbnailQualityMode,
            tagPrefix = "thumb_quality",
        )

        Text("Límite máximo en disco", style = MaterialTheme.typography.bodySmall, color = visualConfig.inkSecondary)
        SegmentedOptionRow(
            options = listOf(100, 250, 500, 0),
            selected = raw.maxThumbnailCacheMb,
            labelOf = { if (it == 0) "Ilimitado" else "$it MB" },
            onSelect = viewModel::updateMaxThumbnailCacheMb,
            tagPrefix = "thumb_cache_limit",
        )

        SettingSwitchRow(
            title = "Pausar extracción al reproducir",
            subtitle = "Evita picos térmicos y micro-cortes pausando miniaturas mientras ves un video",
            checked = effective.pauseThumbnailsDuringPlayback,
            accent = accent,
            enabled = resolved.isEnabled(SettingRuleKey.PAUSE_THUMBS_PLAYBACK),
            ruleReason = resolved.reason(SettingRuleKey.PAUSE_THUMBS_PLAYBACK),
            onCheckedChange = viewModel::updatePauseThumbnailsDuringPlayback,
            testTag = "switch_pause_thumbs_playback",
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column {
                Text("Espacio ocupado", style = MaterialTheme.typography.bodyMedium, color = visualConfig.inkPrimary)
                Text(
                    text = "${state.thumbnailCacheFiles} archivos • ${FormatUtils.formatFileSize(state.thumbnailCacheBytes)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = accent,
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            OutlinedButton(
                onClick = viewModel::clearThumbnailCache,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("clear_thumb_cache_button"),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, visualConfig.subtleBorderColor),
            ) {
                Text("Vaciar caché", color = visualConfig.coralAccent)
            }
            Button(
                onClick = viewModel::regenerateAllThumbnails,
                enabled = !state.isScanning,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("regen_thumbs_button"),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = visualConfig.onAccentColor),
            ) {
                Text("Regenerar", style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
private fun LiveDeviceResourcesCard(
    telemetry: DeviceLiveTelemetry,
    weight: EngineResourceWeight,
) {
    val visualConfig = LocalLumaVisualConfig.current
    val accent = visualConfig.accentColor

    FrostedGlassSurface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("engine_resource_weight_card"),
        shape = RoundedCornerShape(20.dp),
        containerAlpha = 0.62f,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Recursos en vivo",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = visualConfig.inkPrimary,
                )
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = accent.copy(alpha = 0.14f),
                ) {
                    Text(
                        text = "${telemetry.displayRefreshHz} Hz • ${weight.activePermitCount} hilo(s)",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = accent,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }

            // Real Hardware Metrics Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val cpuHeadline = "${(telemetry.appCpuLoadFraction * 100f).roundToInt()}%"
                val cpuSub = buildString {
                    append("${telemetry.cpuCores} núcleos")
                    telemetry.cpuCurrentMhz?.let { append(" • $it MHz") }
                }
                LiveHardwareChip(
                    title = "CPU App",
                    value = cpuHeadline,
                    detail = cpuSub,
                    color = accent,
                    modifier = Modifier.weight(1f),
                )

                val ramUsedGb = telemetry.systemRamUsedMb / 1024f
                val ramTotalGb = (telemetry.systemRamTotalMb / 1024f).coerceAtLeast(0.1f)
                val ramHeadline = String.format(Locale.US, "%.1f/%.1f GB", ramUsedGb, ramTotalGb)
                LiveHardwareChip(
                    title = "RAM Real",
                    value = ramHeadline,
                    detail = "App ${telemetry.appRamUsedMb} MB",
                    color = if (telemetry.isLowMemory) visualConfig.coralAccent else visualConfig.emeraldAccent,
                    modifier = Modifier.weight(1f),
                )

                val batHeadline = telemetry.batteryPercent?.let {
                    if (telemetry.isCharging) "$it% ⚡" else "$it%"
                } ?: "—"
                val batTemp = telemetry.batteryTempCelsius?.let {
                    String.format(Locale.US, "%.1f °C", it)
                } ?: telemetry.thermalLevel.label
                val batColor = when {
                    (telemetry.batteryTempCelsius ?: 0f) >= 42f || telemetry.thermalLevel.ordinal >= ThermalStateLevel.SEVERE.ordinal ->
                        visualConfig.coralAccent
                    (telemetry.batteryTempCelsius ?: 0f) >= 37f -> visualConfig.amberAccent
                    else -> visualConfig.emeraldAccent
                }
                LiveHardwareChip(
                    title = "Batería / °C",
                    value = batHeadline,
                    detail = "$batTemp • ${telemetry.thermalLevel.label}",
                    color = batColor,
                    modifier = Modifier.weight(1f),
                )
            }

            val realCpuLevel = when {
                telemetry.appCpuLoadFraction >= 0.65f -> ImpactWeightLevel.HIGH
                telemetry.appCpuLoadFraction >= 0.30f -> ImpactWeightLevel.MEDIUM
                else -> ImpactWeightLevel.LOW
            }
            val realRamLevel = when {
                telemetry.isLowMemory || telemetry.systemRamFraction >= 0.82f -> ImpactWeightLevel.HIGH
                telemetry.systemRamFraction >= 0.62f -> ImpactWeightLevel.MEDIUM
                else -> ImpactWeightLevel.LOW
            }

            ResourceMeterRow(
                label = "CPU",
                fraction = telemetry.appCpuLoadFraction.coerceAtLeast(0.03f),
                level = realCpuLevel,
                rightLabel = "${(telemetry.appCpuLoadFraction * 100).roundToInt()}% • Perfil ${weight.cpuLevel.label}",
            )
            ResourceMeterRow(
                label = "RAM",
                fraction = telemetry.systemRamFraction.coerceAtLeast(0.08f),
                level = realRamLevel,
                rightLabel = "${(telemetry.systemRamFraction * 100).roundToInt()}% • Búfer ${weight.estimatedRamLabel}",
            )
            ResourceMeterRow(
                label = "GPU/Hz",
                fraction = weight.gpuFraction,
                level = weight.gpuLevel,
                rightLabel = "${telemetry.displayRefreshHz}/${telemetry.displaySupportedMaxHz} Hz • ${weight.gpuLevel.label}",
            )
            ResourceMeterRow(
                label = "Energía",
                fraction = weight.batteryFraction,
                level = weight.batteryLevel,
                rightLabel = "Impacto ${(weight.batteryFraction * 100).roundToInt()}% • ${weight.batteryLevel.label}",
            )

            Text(
                text = weight.summaryNote,
                style = MaterialTheme.typography.labelSmall,
                color = visualConfig.inkSecondary,
            )
        }
    }
}

@Composable
private fun LiveHardwareChip(
    title: String,
    value: String,
    detail: String,
    color: Color,
    modifier: Modifier = Modifier,
) {
    val visualConfig = LocalLumaVisualConfig.current
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = visualConfig.subtleSurfaceFill,
        border = BorderStroke(1.dp, visualConfig.subtleBorderColor),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelSmall,
                color = visualConfig.inkTertiary,
                maxLines = 1,
            )
            Text(
                text = value,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = color,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = detail,
                style = MaterialTheme.typography.labelSmall,
                color = visualConfig.inkSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun ResourceMeterRow(
    label: String,
    fraction: Float,
    level: ImpactWeightLevel,
    rightLabel: String,
) {
    val visualConfig = LocalLumaVisualConfig.current
    val animatedFraction by animateFloatAsState(
        targetValue = fraction.coerceIn(0.04f, 1f),
        animationSpec = LumaTransitions.floatSpec(visualConfig, baseMs = 240),
        label = "meter_$label",
    )
    val barColor: Color = when (level) {
        ImpactWeightLevel.LOW -> visualConfig.emeraldAccent
        ImpactWeightLevel.MEDIUM -> visualConfig.amberAccent
        ImpactWeightLevel.HIGH -> visualConfig.coralAccent
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            color = visualConfig.inkPrimary,
            modifier = Modifier.width(54.dp),
        )
        Box(
            modifier = Modifier
                .weight(1f)
                .height(7.dp)
                .clip(CircleShape)
                .background(visualConfig.trackSubtle),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(animatedFraction)
                    .fillMaxHeight()
                    .clip(CircleShape)
                    .background(barColor),
            )
        }
        Text(
            text = rightLabel,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
            color = barColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.width(138.dp),
        )
    }
}

@Composable
private fun EngineSectionWeightBadge(label: String) {
    val visualConfig = LocalLumaVisualConfig.current
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = visualConfig.subtleSurfaceFill,
        border = BorderStroke(1.dp, visualConfig.subtleBorderColor),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = visualConfig.inkSecondary,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
        )
    }
}
