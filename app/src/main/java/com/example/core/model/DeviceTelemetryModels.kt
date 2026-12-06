package com.example.core.model

import androidx.compose.runtime.Immutable

enum class ThermalStateLevel(val label: String) {
    NOMINAL("Normal"),
    LIGHT("Tibio"),
    MODERATE("Moderado"),
    SEVERE("Alto"),
    CRITICAL("Crítico"),
    UNKNOWN("Sin sensor"),
}

@Immutable
data class DeviceLiveTelemetry(
    val sampledAtMs: Long = 0L,
    val cpuCores: Int = 0,
    val appCpuLoadFraction: Float = 0f,
    val cpuCurrentMhz: Int? = null,
    val cpuMaxMhz: Int? = null,
    val systemRamUsedMb: Long = 0L,
    val systemRamTotalMb: Long = 0L,
    val systemRamFraction: Float = 0f,
    val appRamUsedMb: Long = 0L,
    val isLowMemory: Boolean = false,
    val batteryPercent: Int? = null,
    val batteryTempCelsius: Float? = null,
    val isCharging: Boolean = false,
    val thermalLevel: ThermalStateLevel = ThermalStateLevel.UNKNOWN,
    val displayRefreshHz: Int = 60,
    val displaySupportedMaxHz: Int = 60,
)
