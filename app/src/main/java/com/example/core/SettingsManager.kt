package com.example.core

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.runtime.ProjectServer
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.studioDataStore by preferencesDataStore(name = "threejs_studio_settings")

enum class RenderingPreset(val label: String, val resolutionScale: Float, val fpsLimit: Int, val shadows: Boolean, val antialiasing: Boolean, val textureQuality: String) {
    BATTERY_SAVER("Battery Saver", 0.65f, 30, false, false, "Low (512px)"),
    BALANCED("Balanced", 1.0f, 60, true, true, "Medium (1024px)"),
    PERFORMANCE("Performance", 0.85f, 60, false, true, "Medium (1024px)"),
    HIGH_QUALITY("High Quality", 1.25f, 60, true, true, "High (2048px)"),
    CUSTOM("Custom", 1.0f, 60, true, true, "Medium (1024px)")
}

enum class StudioThemeMode(val label: String) {
    DARK("Blender Slate Dark"),
    LIGHT("Studio Light"),
    SYSTEM("Follow System")
}

enum class ViewportNavMode(val label: String) {
    HYBRID("Hybrid (Tap Select + Project Controls)"),
    STUDIO_ORBIT("Studio Orbit Override"),
    PROJECT_NATIVE("Project Native Touch Only")
}

enum class DefaultImportMode(val label: String) {
    ALWAYS_PROMPT("Always Prompt (Copy or Link)"),
    COPY_WORKSPACE("Copy to Managed Workspace"),
    LINK_SAF("Link Folder In-Place (SAF)")
}

enum class ExportFormatOption(val label: String, val extension: String, val mimeType: String) {
    ORIGINAL_ZIP("Original Project (ZIP)", "zip", "application/zip"),
    STANDALONE_ZIP("Standalone Offline Bundle (ZIP)", "zip", "application/zip"),
    GLB("3D Scene Binary (GLB)", "glb", "model/gltf-binary"),
    GLTF("3D Scene JSON (GLTF)", "gltf", "application/json"),
    THREE_JSON("Three.js Scene JSON", "json", "application/json")
}

enum class PhysicsEngineMode(val label: String, val jsValue: String) {
    AUTO("Auto (Rapier → Cannon)", "auto"),
    RAPIER("Rapier 3D (WASM)", "rapier"),
    CANNON("Cannon-es (JS)", "cannon")
}

data class StudioSettings(
    val renderingPreset: RenderingPreset = RenderingPreset.BALANCED,
    val resolutionScale: Float = 1.0f,
    val fpsLimit: Int = 60,
    val antialiasing: Boolean = true,
    val shadowsEnabled: Boolean = true,
    val textureQuality: String = "Medium (1024px)",
    val themeMode: StudioThemeMode = StudioThemeMode.DARK,
    val compactMode: Boolean = false,
    val navigationMode: ViewportNavMode = ViewportNavMode.HYBRID,
    val toolbarAtBottom: Boolean = true,
    val defaultImportMode: DefaultImportMode = DefaultImportMode.ALWAYS_PROMPT,
    val autoBackupEnabled: Boolean = true,
    val defaultThreeVersion: String = ProjectServer.DEFAULT_BUNDLED_VERSION,
    val defaultExportFormat: ExportFormatOption = ExportFormatOption.STANDALONE_ZIP,
    val physicsEngineMode: PhysicsEngineMode = PhysicsEngineMode.AUTO
)

class SettingsManager(private val context: Context) {

    private object Keys {
        val PRESET = stringPreferencesKey("rendering_preset")
        val RES_SCALE = floatPreferencesKey("resolution_scale")
        val FPS_LIMIT = intPreferencesKey("fps_limit")
        val AA = booleanPreferencesKey("antialiasing")
        val SHADOWS = booleanPreferencesKey("shadows_enabled")
        val TEX_QUALITY = stringPreferencesKey("texture_quality")
        val THEME = stringPreferencesKey("theme_mode")
        val COMPACT = booleanPreferencesKey("compact_mode")
        val NAV_MODE = stringPreferencesKey("navigation_mode")
        val TOOLBAR_BOTTOM = booleanPreferencesKey("toolbar_bottom")
        val IMPORT_MODE = stringPreferencesKey("default_import_mode")
        val AUTO_BACKUP = booleanPreferencesKey("auto_backup_enabled")
        val THREE_VER = stringPreferencesKey("default_three_version")
        val EXPORT_FMT = stringPreferencesKey("default_export_format")
        val PHYSICS_ENGINE = stringPreferencesKey("physics_engine_mode")
    }

    val settingsFlow: Flow<StudioSettings> = context.studioDataStore.data.map { prefs ->
        StudioSettings(
            renderingPreset = prefs[Keys.PRESET]?.let { runCatching { RenderingPreset.valueOf(it) }.getOrNull() }
                ?: RenderingPreset.BALANCED,
            resolutionScale = prefs[Keys.RES_SCALE] ?: 1.0f,
            fpsLimit = prefs[Keys.FPS_LIMIT] ?: 60,
            antialiasing = prefs[Keys.AA] ?: true,
            shadowsEnabled = prefs[Keys.SHADOWS] ?: true,
            textureQuality = prefs[Keys.TEX_QUALITY] ?: "Medium (1024px)",
            themeMode = prefs[Keys.THEME]?.let { runCatching { StudioThemeMode.valueOf(it) }.getOrNull() }
                ?: StudioThemeMode.DARK,
            compactMode = prefs[Keys.COMPACT] ?: false,
            navigationMode = prefs[Keys.NAV_MODE]?.let { runCatching { ViewportNavMode.valueOf(it) }.getOrNull() }
                ?: ViewportNavMode.HYBRID,
            toolbarAtBottom = prefs[Keys.TOOLBAR_BOTTOM] ?: true,
            defaultImportMode = prefs[Keys.IMPORT_MODE]?.let { runCatching { DefaultImportMode.valueOf(it) }.getOrNull() }
                ?: DefaultImportMode.ALWAYS_PROMPT,
            autoBackupEnabled = prefs[Keys.AUTO_BACKUP] ?: true,
            defaultThreeVersion = prefs[Keys.THREE_VER] ?: ProjectServer.DEFAULT_BUNDLED_VERSION,
            defaultExportFormat = prefs[Keys.EXPORT_FMT]?.let { runCatching { ExportFormatOption.valueOf(it) }.getOrNull() }
                ?: ExportFormatOption.STANDALONE_ZIP,
            physicsEngineMode = prefs[Keys.PHYSICS_ENGINE]?.let { runCatching { PhysicsEngineMode.valueOf(it) }.getOrNull() }
                ?: PhysicsEngineMode.AUTO
        )
    }

    suspend fun applyPreset(preset: RenderingPreset) {
        context.studioDataStore.edit { p ->
            p[Keys.PRESET] = preset.name
            if (preset != RenderingPreset.CUSTOM) {
                p[Keys.RES_SCALE] = preset.resolutionScale
                p[Keys.FPS_LIMIT] = preset.fpsLimit
                p[Keys.SHADOWS] = preset.shadows
                p[Keys.AA] = preset.antialiasing
                p[Keys.TEX_QUALITY] = preset.textureQuality
            }
        }
    }

    suspend fun updateCustomRendering(
        resolutionScale: Float? = null,
        fpsLimit: Int? = null,
        antialiasing: Boolean? = null,
        shadowsEnabled: Boolean? = null,
        textureQuality: String? = null
    ) {
        context.studioDataStore.edit { p ->
            p[Keys.PRESET] = RenderingPreset.CUSTOM.name
            resolutionScale?.let { p[Keys.RES_SCALE] = it }
            fpsLimit?.let { p[Keys.FPS_LIMIT] = it }
            antialiasing?.let { p[Keys.AA] = it }
            shadowsEnabled?.let { p[Keys.SHADOWS] = it }
            textureQuality?.let { p[Keys.TEX_QUALITY] = it }
        }
    }

    suspend fun updateTheme(mode: StudioThemeMode) = context.studioDataStore.edit { it[Keys.THEME] = mode.name }
    suspend fun updateCompactMode(enabled: Boolean) = context.studioDataStore.edit { it[Keys.COMPACT] = enabled }
    suspend fun updateNavMode(mode: ViewportNavMode) = context.studioDataStore.edit { it[Keys.NAV_MODE] = mode.name }
    suspend fun updateToolbarBottom(bottom: Boolean) = context.studioDataStore.edit { it[Keys.TOOLBAR_BOTTOM] = bottom }
    suspend fun updateImportMode(mode: DefaultImportMode) = context.studioDataStore.edit { it[Keys.IMPORT_MODE] = mode.name }
    suspend fun updateAutoBackup(enabled: Boolean) = context.studioDataStore.edit { it[Keys.AUTO_BACKUP] = enabled }
    suspend fun updateDefaultThreeVersion(versionId: String) = context.studioDataStore.edit { it[Keys.THREE_VER] = versionId }
    suspend fun updateDefaultExportFormat(fmt: ExportFormatOption) = context.studioDataStore.edit { it[Keys.EXPORT_FMT] = fmt.name }
    suspend fun updatePhysicsEngine(mode: PhysicsEngineMode) = context.studioDataStore.edit { it[Keys.PHYSICS_ENGINE] = mode.name }
}
