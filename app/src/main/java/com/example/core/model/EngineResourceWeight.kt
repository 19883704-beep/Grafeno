package com.example.core.model

import androidx.compose.runtime.Immutable

enum class ImpactWeightLevel(val label: String) {
    LOW("Bajo"),
    MEDIUM("Medio"),
    HIGH("Alto"),
}

@Immutable
data class EngineResourceWeight(
    val cpuFraction: Float,
    val gpuFraction: Float,
    val ramFraction: Float,
    val batteryFraction: Float,
    val cpuLevel: ImpactWeightLevel,
    val gpuLevel: ImpactWeightLevel,
    val ramLevel: ImpactWeightLevel,
    val batteryLevel: ImpactWeightLevel,
    val activePermitCount: Int,
    val estimatedRamLabel: String,
    val summaryNote: String,
)

/**
 * Pure deterministic evaluator that quantifies the real CPU, GPU, RAM and Battery weight
 * of the active effective settings (Engine + active Visual Blur/Halo cost).
 */
object EngineResourceWeightEvaluator {

    fun evaluate(effective: UserPlayerSettings): EngineResourceWeight {
        // CPU weight: Decoder + SW fallback + Seek precision + Background thumbnail permits + Audio offload relief
        var cpu = when (effective.decoderPreference) {
            DecoderPreference.FFMPEG_PREFER -> 0.56f
            DecoderPreference.AUTO_HARDWARE_FIRST -> 0.24f
            DecoderPreference.HARDWARE_ONLY -> if (effective.enableSoftwareDecoderFallback) 0.20f else 0.14f
        }
        cpu += when (effective.seekPrecisionMode) {
            SeekPrecisionMode.EXACT_FRAME -> 0.16f
            SeekPrecisionMode.FAST_KEYFRAME -> 0.04f
        }
        cpu += when (effective.resourcePowerMode) {
            ResourcePowerMode.HIGH_PERFORMANCE -> 0.18f
            ResourcePowerMode.BALANCED -> 0.10f
            ResourcePowerMode.BATTERY_SAVER -> 0.03f
        }
        if (!effective.pauseThumbnailsDuringPlayback) {
            cpu += 0.10f
        }
        if (effective.enableAudioOffload) {
            cpu -= 0.06f
        }
        if (effective.enableVideoTunneling) {
            cpu -= 0.04f
        }

        // GPU weight: Display Hz + Frame-rate matching + Glass Blur + Ambient Halo + Specular + AMOLED relief
        var gpu = when (effective.refreshRatePolicy) {
            RefreshRatePolicy.MAX_120HZ -> 0.34f
            RefreshRatePolicy.SYSTEM_AUTO -> 0.26f
            RefreshRatePolicy.BATTERY_60HZ -> 0.16f
        }
        if (effective.frameRateMatchMode == FrameRateMatchMode.SEAMLESS_ONLY) {
            gpu += 0.06f
        }
        if (effective.backdropMode != AppBackdropMode.AMOLED_PURE) {
            gpu += (effective.glassBlurIntensity.coerceIn(0.3f, 1.4f) / 1.4f) * 0.28f
            gpu += (effective.ambientGlowIntensity.coerceIn(0f, 1.4f) / 1.4f) * 0.18f
        } else {
            gpu += 0.04f
        }
        if (effective.showGlassSpecularHighlight) {
            gpu += 0.05f
        }

        // RAM weight: Playback buffer + Thumbnail resolution + Max cache budget + Multi-thread extraction
        var ram = when (effective.bufferProfile) {
            BufferProfile.LOW_RAM -> 0.20f
            BufferProfile.BALANCED -> 0.48f
            BufferProfile.CINEMA_4K -> 0.80f
        }
        ram += when (effective.thumbnailQualityMode) {
            ThumbnailQualityMode.ECO_480P -> 0.03f
            ThumbnailQualityMode.STANDARD_720P -> 0.06f
            ThumbnailQualityMode.HIGH_960P -> 0.10f
            ThumbnailQualityMode.ULTRA_1440P -> 0.16f
        }
        ram += when {
            effective.resourcePowerMode == ResourcePowerMode.HIGH_PERFORMANCE -> 0.06f
            effective.resourcePowerMode == ResourcePowerMode.BALANCED -> 0.03f
            else -> 0f
        }

        // Battery impact: composite across CPU, GPU, Display Hz, OLED savings, Offload & Tunneling
        var battery = (cpu * 0.44f) + (gpu * 0.42f) + (ram * 0.14f)
        if (effective.backdropMode == AppBackdropMode.AMOLED_PURE) {
            battery -= 0.07f
        }
        if (effective.enableVideoTunneling) {
            battery -= 0.04f
        }
        if (effective.enableAudioOffload) {
            battery -= 0.05f
        }

        val cpuClamped = cpu.coerceIn(0.10f, 0.98f)
        val gpuClamped = gpu.coerceIn(0.10f, 0.98f)
        val ramClamped = ram.coerceIn(0.10f, 0.98f)
        val batteryClamped = battery.coerceIn(0.10f, 0.98f)

        val summaryNote = when {
            effective.resourcePowerMode == ResourcePowerMode.BATTERY_SAVER ->
                "Ahorro estricto: 60 Hz fijados, GPU atenuada y 1 hilo de fondo."
            effective.decoderPreference == DecoderPreference.FFMPEG_PREFER ->
                "FFmpeg priorizado: máxima compatibilidad de formatos con mayor uso de CPU."
            effective.bufferProfile == BufferProfile.CINEMA_4K && cpuClamped >= 0.55f ->
                "Perfil exigente para streaming/4K pesado: búfer máximo y alta respuesta."
            batteryClamped <= 0.36f ->
                "Configuración muy eficiente para maratones largos con baja temperatura."
            else ->
                "Equilibrio sólido entre aceleración hardware, RAM y fluidez 120 Hz."
        }

        return EngineResourceWeight(
            cpuFraction = cpuClamped,
            gpuFraction = gpuClamped,
            ramFraction = ramClamped,
            batteryFraction = batteryClamped,
            cpuLevel = levelOf(cpuClamped),
            gpuLevel = levelOf(gpuClamped),
            ramLevel = levelOf(ramClamped),
            batteryLevel = levelOf(batteryClamped),
            activePermitCount = effective.resourcePowerMode.maxThumbnailPermits,
            estimatedRamLabel = effective.bufferProfile.estimatedRamLabel,
            summaryNote = summaryNote,
        )
    }

    private fun levelOf(fraction: Float): ImpactWeightLevel = when {
        fraction < 0.38f -> ImpactWeightLevel.LOW
        fraction < 0.68f -> ImpactWeightLevel.MEDIUM
        else -> ImpactWeightLevel.HIGH
    }
}
