package com.example.core.model

import androidx.compose.runtime.Immutable

enum class SettingRuleKey {
    GLASS_BLUR,
    AMBIENT_GLOW,
    TRANSITION_STYLE,
    ANIMATION_CURVE,
    ANIMATION_SPEED,
    REFRESH_RATE,
    FRAME_RATE_MATCH,
    BUFFER_PROFILE,
    SOFTWARE_DECODER_FALLBACK,
    VIDEO_TUNNELING,
    AUDIO_OFFLOAD,
    AUDIO_OFFLOAD_SPEED_NOTE,
    PAUSE_THUMBS_PLAYBACK,
    SEEK_GESTURE_SENSITIVITY,
    SEEK_NAVIGATION_WARNING,
    CENTER_DOUBLE_TAP_PLAY_PAUSE,
    HOLD_SPEED_MULTIPLIER,
    HOLD_SPEED_OFFLOAD_NOTE,
    PINCH_ZOOM_TUNNELING_NOTE,
    GEMINI_MODEL,
    VISUAL_FRAME_FALLBACK,
    ONLINE_CATALOGS,
    METADATA_LANGUAGE_PREF,
    METADATA_NETWORK_PROFILE,
    METADATA_CONFIDENCE_THRESHOLD,
    METADATA_MAX_AI_BATCH,
    AUTO_IDENTIFY_ON_SCAN,
    AUTO_SCAN_NOTICE,
}

@Immutable
data class SettingRuleNotice(
    val isEnabled: Boolean = true,
    val isOverrideActive: Boolean = false,
    val reason: String? = null,
)

@Immutable
data class ResolvedPlayerSettings(
    val raw: UserPlayerSettings = UserPlayerSettings(),
    val effective: UserPlayerSettings = UserPlayerSettings(),
    val notices: Map<SettingRuleKey, SettingRuleNotice> = emptyMap(),
) {
    fun isEnabled(key: SettingRuleKey): Boolean = notices[key]?.isEnabled ?: true

    fun reason(key: SettingRuleKey): String? = notices[key]?.reason

    fun isOverridden(key: SettingRuleKey): Boolean = notices[key]?.isOverrideActive == true

    val activeRuleSummaries: List<String>
        get() = notices.values.mapNotNull { notice ->
            if (!notice.isEnabled || notice.isOverrideActive) notice.reason else null
        }.distinct()
}

/**
 * Pure deterministic policy resolver that audits dependencies and conflicts across
 * Appearance, Animations, Engine/Resources, Player/Gestures, Library, and AI Metadata
 * without destructively overwriting the user's saved preferences.
 */
object SettingsPolicyResolver {

    fun resolve(raw: UserPlayerSettings): ResolvedPlayerSettings {
        val notices = mutableMapOf<SettingRuleKey, SettingRuleNotice>()
        var effective = raw

        // 1. AMOLED Pure vs Blur & Ambient Halo
        if (raw.backdropMode == AppBackdropMode.AMOLED_PURE) {
            effective = effective.copy(
                glassBlurIntensity = 0.3f,
                ambientGlowIntensity = 0f,
            )
            notices[SettingRuleKey.GLASS_BLUR] = SettingRuleNotice(
                isEnabled = false,
                isOverrideActive = true,
                reason = "Desactivado en AMOLED Puro para conservar negro absoluto y ahorrar OLED",
            )
            notices[SettingRuleKey.AMBIENT_GLOW] = SettingRuleNotice(
                isEnabled = false,
                isOverrideActive = true,
                reason = "Sin halo cromático ambiental en modo AMOLED Puro",
            )
        } else if (raw.resourcePowerMode == ResourcePowerMode.BATTERY_SAVER) {
            val cappedBlur = minOf(raw.glassBlurIntensity, 0.55f)
            val cappedGlow = minOf(raw.ambientGlowIntensity, 0.50f)
            if (cappedBlur < raw.glassBlurIntensity) {
                effective = effective.copy(glassBlurIntensity = cappedBlur)
                notices[SettingRuleKey.GLASS_BLUR] = SettingRuleNotice(
                    isEnabled = true,
                    isOverrideActive = true,
                    reason = "Limitado al ${(cappedBlur * 100).toInt()}% por Ahorro de Batería",
                )
            }
            if (cappedGlow < raw.ambientGlowIntensity) {
                effective = effective.copy(ambientGlowIntensity = cappedGlow)
                notices[SettingRuleKey.AMBIENT_GLOW] = SettingRuleNotice(
                    isEnabled = true,
                    isOverrideActive = true,
                    reason = "Atenuado al ${(cappedGlow * 100).toInt()}% por Ahorro de Batería",
                )
            }
        }

        // 2. MotionProfile vs TransitionStyle, AnimationCurve & SpeedScale
        when (raw.motionProfile) {
            MotionProfile.INSTANT -> {
                effective = effective.copy(animationSpeedScale = 0f)
                val msg = "Omitido en cadencia Instantánea (sin animaciones)"
                notices[SettingRuleKey.TRANSITION_STYLE] = SettingRuleNotice(
                    isEnabled = false,
                    isOverrideActive = true,
                    reason = msg,
                )
                notices[SettingRuleKey.ANIMATION_CURVE] = SettingRuleNotice(
                    isEnabled = false,
                    isOverrideActive = true,
                    reason = msg,
                )
                notices[SettingRuleKey.ANIMATION_SPEED] = SettingRuleNotice(
                    isEnabled = false,
                    isOverrideActive = true,
                    reason = msg,
                )
            }

            MotionProfile.REDUCED -> {
                val cappedSpeed = minOf(raw.animationSpeedScale, 0.75f)
                effective = effective.copy(animationSpeedScale = cappedSpeed)
                notices[SettingRuleKey.ANIMATION_SPEED] = SettingRuleNotice(
                    isEnabled = true,
                    isOverrideActive = cappedSpeed < raw.animationSpeedScale,
                    reason = "Ritmo suavizado automáticamente por modo Reducido",
                )
            }

            MotionProfile.FLUID_120HZ -> Unit
        }

        // 3. ResourcePowerMode.BATTERY_SAVER vs RefreshRate, FrameRateMatch, BufferProfile & Thumbs Pause
        if (raw.resourcePowerMode == ResourcePowerMode.BATTERY_SAVER) {
            if (raw.refreshRatePolicy != RefreshRatePolicy.BATTERY_60HZ) {
                effective = effective.copy(refreshRatePolicy = RefreshRatePolicy.BATTERY_60HZ)
            }
            notices[SettingRuleKey.REFRESH_RATE] = SettingRuleNotice(
                isEnabled = false,
                isOverrideActive = true,
                reason = "Fijado en 60 Hz por Ahorro de Batería",
            )
            effective = effective.copy(frameRateMatchMode = FrameRateMatchMode.OFF)
            notices[SettingRuleKey.FRAME_RATE_MATCH] = SettingRuleNotice(
                isEnabled = false,
                isOverrideActive = raw.frameRateMatchMode != FrameRateMatchMode.OFF,
                reason = "Desactivado en Ahorro de Batería (frecuencia fija en 60 Hz)",
            )
            if (raw.bufferProfile == BufferProfile.CINEMA_4K) {
                effective = effective.copy(bufferProfile = BufferProfile.BALANCED)
                notices[SettingRuleKey.BUFFER_PROFILE] = SettingRuleNotice(
                    isEnabled = true,
                    isOverrideActive = true,
                    reason = "Cine 4K reducido a Equilibrado por Ahorro de Batería",
                )
            }
            if (!raw.pauseThumbnailsDuringPlayback) {
                effective = effective.copy(pauseThumbnailsDuringPlayback = true)
            }
            notices[SettingRuleKey.PAUSE_THUMBS_PLAYBACK] = SettingRuleNotice(
                isEnabled = false,
                isOverrideActive = !raw.pauseThumbnailsDuringPlayback,
                reason = "Activado automáticamente para proteger batería y temperatura al reproducir",
            )
        } else if (raw.refreshRatePolicy == RefreshRatePolicy.BATTERY_60HZ) {
            effective = effective.copy(frameRateMatchMode = FrameRateMatchMode.OFF)
            notices[SettingRuleKey.FRAME_RATE_MATCH] = SettingRuleNotice(
                isEnabled = false,
                isOverrideActive = raw.frameRateMatchMode != FrameRateMatchMode.OFF,
                reason = "Requiere tasa 120 Hz o Nativa para adaptar Hz al flujo de video",
            )
        }

        // 4. DecoderPreference vs Software Fallback, Hardware Tunneling & DSP Audio Offload
        when (raw.decoderPreference) {
            DecoderPreference.FFMPEG_PREFER -> {
                effective = effective.copy(
                    enableSoftwareDecoderFallback = true,
                    enableVideoTunneling = false,
                    enableAudioOffload = false,
                )
                notices[SettingRuleKey.SOFTWARE_DECODER_FALLBACK] = SettingRuleNotice(
                    isEnabled = false,
                    isOverrideActive = !raw.enableSoftwareDecoderFallback,
                    reason = "Siempre activo cuando se prioriza software FFmpeg",
                )
                notices[SettingRuleKey.VIDEO_TUNNELING] = SettingRuleNotice(
                    isEnabled = false,
                    isOverrideActive = raw.enableVideoTunneling,
                    reason = "Incompatible con decodificación por software FFmpeg",
                )
                notices[SettingRuleKey.AUDIO_OFFLOAD] = SettingRuleNotice(
                    isEnabled = false,
                    isOverrideActive = raw.enableAudioOffload,
                    reason = "Requiere decodificador hardware MediaCodec",
                )
            }

            DecoderPreference.AUTO_HARDWARE_FIRST -> {
                if (!raw.enableSoftwareDecoderFallback) {
                    effective = effective.copy(enableSoftwareDecoderFallback = true)
                }
                notices[SettingRuleKey.SOFTWARE_DECODER_FALLBACK] = SettingRuleNotice(
                    isEnabled = false,
                    isOverrideActive = !raw.enableSoftwareDecoderFallback,
                    reason = "Habilitado automáticamente en modo Automático; cambia a Solo Hardware si deseas desactivarlo",
                )
            }

            DecoderPreference.HARDWARE_ONLY -> {
                if (!raw.enableSoftwareDecoderFallback) {
                    notices[SettingRuleKey.SOFTWARE_DECODER_FALLBACK] = SettingRuleNotice(
                        isEnabled = true,
                        isOverrideActive = false,
                        reason = "Modo estricto hardware: menor CPU y consumo, aunque códecs no nativos requerirán reintento manual",
                    )
                }
            }
        }

        if (effective.enableAudioOffload && kotlin.math.abs(raw.defaultSpeed - 1.0f) > 0.05f) {
            notices[SettingRuleKey.AUDIO_OFFLOAD_SPEED_NOTE] = SettingRuleNotice(
                isEnabled = true,
                isOverrideActive = false,
                reason = "Tu velocidad por defecto (${raw.defaultSpeed}x) es distinta de 1.0x: la descarga DSP opera de forma óptima a velocidad normal",
            )
        }

        // 5. Player gestures coherence
        if (!raw.enableSeekDragGesture) {
            notices[SettingRuleKey.SEEK_GESTURE_SENSITIVITY] = SettingRuleNotice(
                isEnabled = false,
                isOverrideActive = true,
                reason = "Activa el arrastre horizontal para calibrar la sensibilidad",
            )
        }
        if (!raw.enableSeekDragGesture && !raw.enableDoubleTapSeek) {
            notices[SettingRuleKey.SEEK_NAVIGATION_WARNING] = SettingRuleNotice(
                isEnabled = true,
                isOverrideActive = true,
                reason = "Doble toque y arrastre desactivados: la búsqueda en pantalla usará solo botones y barra inferior",
            )
        }
        if (!raw.enableDoubleTapSeek) {
            effective = effective.copy(enableCenterDoubleTapPlayPause = false)
            notices[SettingRuleKey.CENTER_DOUBLE_TAP_PLAY_PAUSE] = SettingRuleNotice(
                isEnabled = false,
                isOverrideActive = raw.enableCenterDoubleTapPlayPause,
                reason = "Activa el doble toque en pantalla para pausar/reproducir en el centro",
            )
        }
        if (!raw.enableHoldSpeedGesture) {
            notices[SettingRuleKey.HOLD_SPEED_MULTIPLIER] = SettingRuleNotice(
                isEnabled = false,
                isOverrideActive = true,
                reason = "Activa mantener pulsado para elegir el multiplicador 1.5x o 2.0x",
            )
        } else if (effective.enableAudioOffload) {
            notices[SettingRuleKey.HOLD_SPEED_OFFLOAD_NOTE] = SettingRuleNotice(
                isEnabled = true,
                isOverrideActive = false,
                reason = "Con Audio Offload DSP activo, cambiar a ${raw.holdSpeedMultiplier}x al mantener pulsado puede provocar un breve ajuste de audio",
            )
        }
        if (effective.enablePinchToZoom && effective.enableVideoTunneling) {
            notices[SettingRuleKey.PINCH_ZOOM_TUNNELING_NOTE] = SettingRuleNotice(
                isEnabled = true,
                isOverrideActive = false,
                reason = "Video Tunneling usa plano hardware fijo; el pellizco libre requiere desactivar Tunneling en Motor",
            )
        }

        // 6. Library scanning rule
        if (!raw.scanMediaStoreVideos && !raw.autoScanOnLaunch) {
            notices[SettingRuleKey.AUTO_SCAN_NOTICE] = SettingRuleNotice(
                isEnabled = true,
                isOverrideActive = true,
                reason = "Sin MediaStore ni escaneo al iniciar: solo se actualizarán carpetas SAF manualmente",
            )
        }

        // 7. AI & Metadata rules (Offline mode, Gemini API key, Confidence threshold & Batch Cap)
        if (raw.aiMetadataMode == AiMetadataMode.OFFLINE_ONLY) {
            effective = effective.copy(
                enableAniListSource = false,
                enableJikanSource = false,
                enableTvMazeSource = false,
                enableOpenMovieSource = false,
                enableWikipediaEsSource = false,
                enableVisualFrameFallback = false,
                autoIdentifyOnScan = false,
            )
            notices[SettingRuleKey.ONLINE_CATALOGS] = SettingRuleNotice(
                isEnabled = false,
                isOverrideActive = true,
                reason = "Suspendido mientras el modo esté en Solo offline",
            )
            notices[SettingRuleKey.METADATA_NETWORK_PROFILE] = SettingRuleNotice(
                isEnabled = false,
                isOverrideActive = true,
                reason = "Sin consultas de red en modo Solo offline",
            )
            notices[SettingRuleKey.GEMINI_MODEL] = SettingRuleNotice(
                isEnabled = false,
                isOverrideActive = true,
                reason = "Desactivado en modo Solo offline",
            )
            notices[SettingRuleKey.METADATA_MAX_AI_BATCH] = SettingRuleNotice(
                isEnabled = false,
                isOverrideActive = true,
                reason = "Desactivado en modo Solo offline",
            )
            notices[SettingRuleKey.VISUAL_FRAME_FALLBACK] = SettingRuleNotice(
                isEnabled = false,
                isOverrideActive = true,
                reason = "Desactivado en modo Solo offline",
            )
            notices[SettingRuleKey.AUTO_IDENTIFY_ON_SCAN] = SettingRuleNotice(
                isEnabled = false,
                isOverrideActive = true,
                reason = "No disponible en modo Solo offline",
            )
        } else {
            val hasKey = raw.geminiApiKey.isNotBlank()
            if (!hasKey) {
                effective = effective.copy(enableVisualFrameFallback = false)
                notices[SettingRuleKey.GEMINI_MODEL] = SettingRuleNotice(
                    isEnabled = false,
                    isOverrideActive = false,
                    reason = "Guarda una Gemini API Key para habilitar modelos IA",
                )
                notices[SettingRuleKey.METADATA_MAX_AI_BATCH] = SettingRuleNotice(
                    isEnabled = false,
                    isOverrideActive = false,
                    reason = "El tope IA por lote aplicará al configurar tu Gemini API Key",
                )
                notices[SettingRuleKey.VISUAL_FRAME_FALLBACK] = SettingRuleNotice(
                    isEnabled = false,
                    isOverrideActive = raw.enableVisualFrameFallback,
                    reason = "Requiere una Gemini API Key guardada",
                )
            } else if (raw.aiMetadataMode == AiMetadataMode.ON_DEMAND_ONLY && raw.maxAiCallsPerBatch > 0) {
                notices[SettingRuleKey.METADATA_MAX_AI_BATCH] = SettingRuleNotice(
                    isEnabled = true,
                    isOverrideActive = false,
                    reason = "En «Solo bajo demanda», los lotes usan únicamente bases gratuitas; Gemini solo responde al pulsar «Buscar con IA»",
                )
            }
            if (raw.metadataMinConfidence >= 0.85f && raw.autoIdentifyOnScan) {
                notices[SettingRuleKey.METADATA_CONFIDENCE_THRESHOLD] = SettingRuleNotice(
                    isEnabled = true,
                    isOverrideActive = false,
                    reason = "Umbral estricto (85%): máxima precisión en español, aunque omitirá nombres muy abreviados",
                )
            }
            val anyPublicCatalog = raw.enableAniListSource ||
                raw.enableJikanSource ||
                raw.enableTvMazeSource ||
                raw.enableOpenMovieSource ||
                raw.enableWikipediaEsSource
            if (!anyPublicCatalog && !hasKey) {
                effective = effective.copy(autoIdentifyOnScan = false)
                notices[SettingRuleKey.AUTO_IDENTIFY_ON_SCAN] = SettingRuleNotice(
                    isEnabled = false,
                    isOverrideActive = raw.autoIdentifyOnScan,
                    reason = "Activa un catálogo gratuito o guarda tu Gemini API Key",
                )
            }
        }

        return ResolvedPlayerSettings(
            raw = raw,
            effective = effective,
            notices = notices,
        )
    }
}
