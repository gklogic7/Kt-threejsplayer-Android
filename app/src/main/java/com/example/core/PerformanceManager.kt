package com.example.core

import android.app.ActivityManager
import android.content.Context
import org.json.JSONObject

data class DeviceMemorySnapshot(
    val totalRamMb: Long,
    val availableRamMb: Long,
    val isLowMemory: Boolean,
    val recommendedPreset: RenderingPreset
)

class PerformanceManager(private val context: Context) {

    fun snapshotMemory(): DeviceMemorySnapshot {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val info = ActivityManager.MemoryInfo()
        am?.getMemoryInfo(info)
        val totalMb = info.totalMem / (1024L * 1024L)
        val availMb = info.availMem / (1024L * 1024L)
        val recommended = when {
            info.lowMemory || totalMb <= 3072 -> RenderingPreset.BATTERY_SAVER
            totalMb <= 6144 -> RenderingPreset.BALANCED
            else -> RenderingPreset.HIGH_QUALITY
        }
        return DeviceMemorySnapshot(
            totalRamMb = totalMb,
            availableRamMb = availMb,
            isLowMemory = info.lowMemory,
            recommendedPreset = recommended
        )
    }

    fun toRuntimePayload(settings: StudioSettings): JSONObject {
        return JSONObject().apply {
            put("resolutionScale", settings.resolutionScale.toDouble())
            put("fpsLimit", settings.fpsLimit)
            put("shadowsEnabled", settings.shadowsEnabled)
            put("antialiasing", settings.antialiasing)
        }
    }
}
