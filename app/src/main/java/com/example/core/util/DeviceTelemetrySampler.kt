package com.example.core.util

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.display.DisplayManager
import android.os.BatteryManager
import android.os.Build
import android.os.Debug
import android.os.PowerManager
import android.os.Process
import android.os.SystemClock
import android.view.Display
import com.example.core.model.DeviceLiveTelemetry
import com.example.core.model.ThermalStateLevel
import java.io.File
import kotlin.math.roundToInt

/**
 * Samples real Android device hardware metrics (CPU deltas & clock, system/app RAM,
 * battery percentage/temperature/thermal state, and active display refresh rate in Hz).
 */
class DeviceTelemetrySampler(context: Context) {

    private val appContext = context.applicationContext
    private var lastCpuTimeMs: Long = Process.getElapsedCpuTime()
    private var lastWallTimeMs: Long = SystemClock.elapsedRealtime()

    fun sample(): DeviceLiveTelemetry {
        val nowWall = SystemClock.elapsedRealtime()
        val nowCpu = Process.getElapsedCpuTime()
        val cores = Runtime.getRuntime().availableProcessors().coerceAtLeast(1)

        val wallDelta = (nowWall - lastWallTimeMs).coerceAtLeast(1L)
        val cpuDelta = (nowCpu - lastCpuTimeMs).coerceAtLeast(0L)
        val cpuLoad = if (nowWall > lastWallTimeMs && wallDelta >= 120L) {
            (cpuDelta.toFloat() / (wallDelta * cores).toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }
        lastCpuTimeMs = nowCpu
        lastWallTimeMs = nowWall

        val curMhz = readCpuFreqMhz("/sys/devices/system/cpu/cpu0/cpufreq/scaling_cur_freq")
        val maxMhz = readCpuFreqMhz("/sys/devices/system/cpu/cpu0/cpufreq/cpuinfo_max_freq")

        val (sysUsedMb, sysTotalMb, sysRamFrac, isLowMem, appRamMb) = readRealMemoryInfo()
        val (batteryPct, batteryTemp, isCharging) = readRealBatteryInfo()
        val thermalLevel = readRealThermalStatus()
        val (activeHz, maxHz) = readRealDisplayHz()

        return DeviceLiveTelemetry(
            sampledAtMs = System.currentTimeMillis(),
            cpuCores = cores,
            appCpuLoadFraction = cpuLoad,
            cpuCurrentMhz = curMhz,
            cpuMaxMhz = maxMhz,
            systemRamUsedMb = sysUsedMb,
            systemRamTotalMb = sysTotalMb,
            systemRamFraction = sysRamFrac,
            appRamUsedMb = appRamMb,
            isLowMemory = isLowMem,
            batteryPercent = batteryPct,
            batteryTempCelsius = batteryTemp,
            isCharging = isCharging,
            thermalLevel = thermalLevel,
            displayRefreshHz = activeHz,
            displaySupportedMaxHz = maxHz,
        )
    }

    private fun readCpuFreqMhz(path: String): Int? {
        return runCatching {
            val file = File(path)
            if (!file.canRead()) return null
            val khz = file.readText().trim().toLongOrNull() ?: return null
            if (khz > 0L) (khz / 1000L).toInt() else null
        }.getOrNull()
    }

    private data class RamSnapshot(
        val sysUsedMb: Long,
        val sysTotalMb: Long,
        val sysFrac: Float,
        val isLowMem: Boolean,
        val appRamMb: Long,
    )

    private fun readRealMemoryInfo(): RamSnapshot {
        val mb = 1024L * 1024L
        var sysUsed = 0L
        var sysTotal = 0L
        var sysFrac = 0f
        var lowMem = false
        var appMb = 0L

        runCatching {
            val am = appContext.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            if (am != null) {
                val info = ActivityManager.MemoryInfo()
                am.getMemoryInfo(info)
                sysTotal = (info.totalMem / mb).coerceAtLeast(1L)
                val avail = (info.availMem / mb).coerceIn(0L, sysTotal)
                sysUsed = (sysTotal - avail).coerceAtLeast(0L)
                sysFrac = (sysUsed.toFloat() / sysTotal.toFloat()).coerceIn(0f, 1f)
                lowMem = info.lowMemory

                val pssKb = runCatching {
                    am.getProcessMemoryInfo(intArrayOf(Process.myPid()))?.firstOrNull()?.totalPss
                }.getOrNull()
                if (pssKb != null && pssKb > 0) {
                    appMb = (pssKb / 1024L).coerceAtLeast(1L)
                }
            }
        }

        if (appMb == 0L) {
            val rt = Runtime.getRuntime()
            val jvmUsed = (rt.totalMemory() - rt.freeMemory()).coerceAtLeast(0L)
            val nativeUsed = runCatching { Debug.getNativeHeapAllocatedSize() }.getOrDefault(0L)
            appMb = ((jvmUsed + nativeUsed) / mb).coerceAtLeast(1L)
        }

        return RamSnapshot(sysUsed, sysTotal, sysFrac, lowMem, appMb)
    }

    private data class BatterySnapshot(
        val percent: Int?,
        val tempCelsius: Float?,
        val charging: Boolean,
    )

    private fun readRealBatteryInfo(): BatterySnapshot {
        val intent = runCatching {
            appContext.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        }.getOrNull()

        val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        var pct = if (level >= 0 && scale > 0) ((level * 100f) / scale.toFloat()).roundToInt().coerceIn(0, 100) else null
        if (pct == null) {
            pct = runCatching {
                val bm = appContext.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
                bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)?.takeIf { it in 0..100 }
            }.getOrNull()
        }

        val tempTenths = intent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE) ?: Int.MIN_VALUE
        val tempC = if (tempTenths > 0 && tempTenths < 1500) tempTenths / 10f else null

        val status = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL

        return BatterySnapshot(pct, tempC, isCharging)
    }

    private fun readRealThermalStatus(): ThermalStateLevel {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return ThermalStateLevel.UNKNOWN
        return runCatching {
            val pm = appContext.getSystemService(Context.POWER_SERVICE) as? PowerManager
                ?: return ThermalStateLevel.UNKNOWN
            when (pm.currentThermalStatus) {
                PowerManager.THERMAL_STATUS_NONE -> ThermalStateLevel.NOMINAL
                PowerManager.THERMAL_STATUS_LIGHT -> ThermalStateLevel.LIGHT
                PowerManager.THERMAL_STATUS_MODERATE -> ThermalStateLevel.MODERATE
                PowerManager.THERMAL_STATUS_SEVERE -> ThermalStateLevel.SEVERE
                PowerManager.THERMAL_STATUS_CRITICAL,
                PowerManager.THERMAL_STATUS_EMERGENCY,
                PowerManager.THERMAL_STATUS_SHUTDOWN,
                -> ThermalStateLevel.CRITICAL
                else -> ThermalStateLevel.UNKNOWN
            }
        }.getOrDefault(ThermalStateLevel.UNKNOWN)
    }

    private fun readRealDisplayHz(): Pair<Int, Int> {
        return runCatching {
            val dm = appContext.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager
            val display = dm?.getDisplay(Display.DEFAULT_DISPLAY)
            if (display != null) {
                val active = display.mode.refreshRate.roundToInt().coerceAtLeast(30)
                val max = display.supportedModes.maxOfOrNull { it.refreshRate.roundToInt() }
                    ?.coerceAtLeast(active)
                    ?: active
                active to max
            } else {
                60 to 60
            }
        }.getOrDefault(60 to 60)
    }
}
