package com.example.ui.library

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import com.example.core.model.PlayerOrientationMode
import com.example.core.model.ResumePolicy
import com.example.core.model.SettingRuleKey
import com.example.core.model.VideoAspectMode
import com.example.ui.theme.LocalLumaVisualConfig
import java.util.Locale

@Composable
internal fun PlayerBehaviorSubpage(
    state: LibraryUiState,
    viewModel: LibraryViewModel,
    onBack: () -> Unit,
) {
    val resolved = state.resolvedSettings
    val raw = resolved.raw
    val effective = resolved.effective
    val visualConfig = LocalLumaVisualConfig.current
    val accent = visualConfig.accentColor

    SubpageHeader(title = "Reproductor y gestos", onBack = onBack)

    SettingsSectionCard(title = "Navegación temporal y orientación") {
        Text("Salto de doble toque y botones", style = MaterialTheme.typography.bodySmall, color = visualConfig.inkSecondary)
        SegmentedOptionRow(
            options = listOf(5, 10, 15, 30),
            selected = raw.seekStepSeconds,
            labelOf = { "${it}s" },
            onSelect = viewModel::updateSeekStepSeconds,
            tagPrefix = "seek_step",
        )
        Text("Política de reanudación", style = MaterialTheme.typography.bodySmall, color = visualConfig.inkSecondary)
        SegmentedOptionRow(
            options = ResumePolicy.entries,
            selected = raw.resumePolicy,
            labelOf = { it.label },
            onSelect = viewModel::updateResumePolicy,
            tagPrefix = "resume_policy",
        )
        Text("Orientación inicial al abrir video", style = MaterialTheme.typography.bodySmall, color = visualConfig.inkSecondary)
        SegmentedOptionRow(
            options = PlayerOrientationMode.entries,
            selected = raw.orientationMode,
            labelOf = { it.label },
            onSelect = viewModel::updateOrientationMode,
            tagPrefix = "orientation_mode",
        )
        Text("Relación de aspecto predeterminada", style = MaterialTheme.typography.bodySmall, color = visualConfig.inkSecondary)
        SegmentedOptionRow(
            options = VideoAspectMode.entries,
            selected = raw.defaultAspectMode,
            labelOf = { it.label },
            onSelect = viewModel::updateDefaultAspectMode,
            tagPrefix = "default_aspect",
        )
    }

    SettingsSectionCard(title = "Comportamiento inteligente y brillo") {
        SettingSwitchRow(
            title = "Siguiente episodio automático",
            subtitle = "Continúa al próximo capítulo de la serie o anime al finalizar",
            checked = effective.autoPlayNextEpisode,
            accent = accent,
            onCheckedChange = viewModel::updateAutoPlayNextEpisode,
            testTag = "switch_auto_next_episode",
        )
        SettingSwitchRow(
            title = "Recordar velocidad por video",
            subtitle = "Mantiene la velocidad personalizada de cada archivo al reanudar",
            checked = effective.rememberSpeedPerVideo,
            accent = accent,
            onCheckedChange = viewModel::updateRememberSpeedPerVideo,
            testTag = "switch_remember_speed",
        )
        SettingSwitchRow(
            title = "Recordar último brillo",
            subtitle = "Conserva tu calibración manual de brillo al abrir otro video",
            checked = effective.rememberLastBrightness,
            accent = accent,
            onCheckedChange = viewModel::updateRememberLastBrightness,
            testTag = "switch_remember_brightness",
        )
        SettingSwitchRow(
            title = "Ventana flotante (PiP) automática",
            subtitle = "Entra en Picture-in-Picture al salir de la app durante la reproducción",
            checked = effective.autoEnterPipOnLeave,
            accent = accent,
            onCheckedChange = viewModel::updateAutoEnterPipOnLeave,
            testTag = "switch_auto_pip",
        )
    }

    SettingsSectionCard(title = "Gestos táctiles en pantalla") {
        SettingSwitchRow(
            title = "Doble toque lateral acumulativo",
            subtitle = "Encadena toques en izquierda/derecha para sumar saltos (+10s, +20s, +30s)",
            checked = effective.enableDoubleTapSeek,
            accent = accent,
            onCheckedChange = viewModel::updateDoubleTapSeek,
            testTag = "switch_double_tap_seek",
        )
        SettingSwitchRow(
            title = "Doble toque central para pausar",
            subtitle = "Toca dos veces el centro de la imagen para pausar o reanudar rápido",
            checked = effective.enableCenterDoubleTapPlayPause,
            accent = accent,
            enabled = resolved.isEnabled(SettingRuleKey.CENTER_DOUBLE_TAP_PLAY_PAUSE),
            ruleReason = resolved.reason(SettingRuleKey.CENTER_DOUBLE_TAP_PLAY_PAUSE),
            onCheckedChange = viewModel::updateCenterDoubleTapPlayPause,
            testTag = "switch_center_double_tap_pause",
        )
        SettingSwitchRow(
            title = "Mantener pulsado para acelerar",
            subtitle = "Sostén la pantalla para avanzar rápido y vuelve a tu velocidad al soltar",
            checked = effective.enableHoldSpeedGesture,
            accent = accent,
            onCheckedChange = viewModel::updateHoldSpeedGesture,
            testTag = "switch_hold_speed_gesture",
        )
        Text("Velocidad al mantener pulsado", style = MaterialTheme.typography.bodySmall, color = visualConfig.inkSecondary)
        SegmentedOptionRow(
            options = listOf(1.5f, 2.0f),
            selected = if (raw.holdSpeedMultiplier < 1.75f) 1.5f else 2.0f,
            labelOf = { String.format(Locale.US, "%.1fx", it) },
            onSelect = viewModel::updateHoldSpeedMultiplier,
            enabled = resolved.isEnabled(SettingRuleKey.HOLD_SPEED_MULTIPLIER),
            ruleReason = resolved.reason(SettingRuleKey.HOLD_SPEED_MULTIPLIER),
            tagPrefix = "hold_speed_multiplier",
        )
        resolved.reason(SettingRuleKey.HOLD_SPEED_OFFLOAD_NOTE)?.let { note ->
            RuleNoticeBanner(text = note, isLockNotice = false)
        }
        SettingSwitchRow(
            title = "Pellizco con dos dedos (Zoom libre)",
            subtitle = "Amplía o reduce suavemente la escena entre 100% y 250%",
            checked = effective.enablePinchToZoom,
            accent = accent,
            ruleReason = resolved.reason(SettingRuleKey.PINCH_ZOOM_TUNNELING_NOTE),
            onCheckedChange = viewModel::updatePinchToZoom,
            testTag = "switch_pinch_zoom",
        )
        SettingSwitchRow(
            title = "Gesto de brillo (lado izquierdo)",
            subtitle = "Deslizar arriba/abajo para ajustar brillo de pantalla",
            checked = effective.enableBrightnessGesture,
            accent = accent,
            onCheckedChange = viewModel::updateBrightnessGesture,
            testTag = "switch_brightness_gesture",
        )
        SettingSwitchRow(
            title = "Gesto de volumen (lado derecho)",
            subtitle = "Deslizar arriba/abajo para ajustar volumen multimedia",
            checked = effective.enableVolumeGesture,
            accent = accent,
            onCheckedChange = viewModel::updateVolumeGesture,
            testTag = "switch_volume_gesture",
        )
        SettingSwitchRow(
            title = "Arrastre horizontal para buscar",
            subtitle = "Deslizar izquierda/derecha sobre la imagen para avanzar",
            checked = effective.enableSeekDragGesture,
            accent = accent,
            onCheckedChange = viewModel::updateSeekDragGesture,
            testTag = "switch_seek_drag_gesture",
        )
        resolved.reason(SettingRuleKey.SEEK_NAVIGATION_WARNING)?.let { warning ->
            RuleNoticeBanner(text = warning, isLockNotice = false)
        }
        SettingSliderRow(
            label = "Sensibilidad de arrastre",
            valueText = String.format(Locale.US, "%.1fx", effective.seekGestureSensitivity),
            value = raw.seekGestureSensitivity,
            range = 0.5f..2.0f,
            accent = accent,
            enabled = resolved.isEnabled(SettingRuleKey.SEEK_GESTURE_SENSITIVITY),
            ruleReason = resolved.reason(SettingRuleKey.SEEK_GESTURE_SENSITIVITY),
            onValueChange = viewModel::updateSeekGestureSensitivity,
            testTag = "slider_seek_sensitivity",
        )
        SettingSwitchRow(
            title = "Zona segura en bordes del sistema",
            subtitle = "Reserva 28 dp arriba y abajo para no interferir con barras del sistema",
            checked = effective.enableGestureEdgeGuard,
            accent = accent,
            onCheckedChange = viewModel::updateGestureEdgeGuard,
            testTag = "switch_gesture_edge_guard",
        )
        SettingSwitchRow(
            title = "Vibración háptica en controles y gestos",
            subtitle = "Pulso sutil al acelerar, encadenar saltos o desbloquear",
            checked = effective.enablePlayerHaptics,
            accent = accent,
            onCheckedChange = viewModel::updatePlayerHaptics,
            testTag = "switch_player_haptics",
        )
    }

    SettingsSectionCard(title = "Protección, controles y subtítulos") {
        SettingSwitchRow(
            title = "Desbloqueo seguro por pulsación larga",
            subtitle = "Exige sostener el candado medio segundo para evitar desbloqueos por roce",
            checked = effective.requireLongPressToUnlock,
            accent = accent,
            onCheckedChange = viewModel::updateRequireLongPressToUnlock,
            testTag = "switch_safe_lock_hold",
        )
        SettingSwitchRow(
            title = "Auto-ocultar píldora de bloqueo",
            subtitle = "Oculta el botón de candado tras 2.2s sin toques sobre la escena",
            checked = effective.autoHideLockPill,
            accent = accent,
            onCheckedChange = viewModel::updateAutoHideLockPill,
            testTag = "switch_auto_hide_lock",
        )
        SettingSwitchRow(
            title = "Usar tu acento global en barra y controles",
            subtitle = "Sincroniza barra, deslizador y menús del reproductor con tu acento (o Rojo Cine si se apaga)",
            checked = effective.useGlobalAccentInPlayer,
            accent = accent,
            onCheckedChange = viewModel::updateUseGlobalAccentInPlayer,
            testTag = "switch_player_global_accent",
        )
        Text("Auto-ocultar controles", style = MaterialTheme.typography.bodySmall, color = visualConfig.inkSecondary)
        SegmentedOptionRow(
            options = listOf(2000L, 2500L, 3500L, 5000L),
            selected = raw.hudAutoHideMs,
            labelOf = { String.format(Locale.US, "%.1fs", it / 1000f) },
            onSelect = viewModel::updateHudAutoHideMs,
            tagPrefix = "hud_auto_hide",
        )
        SettingSliderRow(
            label = "Velocidad predeterminada",
            valueText = String.format(Locale.US, "%.2gx", effective.defaultSpeed),
            value = raw.defaultSpeed,
            range = 0.5f..2.0f,
            accent = accent,
            onValueChange = viewModel::updateDefaultSpeed,
            testTag = "slider_default_speed",
        )
        SettingSliderRow(
            label = "Tamaño de subtítulos",
            valueText = "${(effective.subtitleTextScale * 100).toInt()}%",
            value = raw.subtitleTextScale,
            range = 0.75f..1.6f,
            accent = accent,
            onValueChange = viewModel::updateSubtitleTextScale,
            testTag = "slider_sub_scale",
        )
        SettingSliderRow(
            label = "Fondo de subtítulos",
            valueText = "${(effective.subtitleBackdropOpacity * 100).toInt()}%",
            value = raw.subtitleBackdropOpacity,
            range = 0f..0.9f,
            accent = accent,
            onValueChange = viewModel::updateSubtitleBackdropOpacity,
            testTag = "slider_sub_backdrop",
        )
    }
}
