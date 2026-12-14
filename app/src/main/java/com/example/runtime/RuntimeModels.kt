package com.example.runtime

enum class ConsoleLevel { INFO, LOG, WARN, ERROR }

data class ConsoleEntry(
    val id: Long = System.nanoTime(),
    val timestampMs: Long = System.currentTimeMillis(),
    val level: ConsoleLevel,
    val message: String,
    val source: String = "",
    val stack: String = ""
)

data class SceneNode(
    val uuid: String,
    val name: String,
    val type: String,
    val depth: Int,
    val parentUuid: String,
    val visible: Boolean,
    val childCount: Int,
    val modified: Boolean
)

data class MaterialDetails(
    val uuid: String,
    val name: String,
    val type: String,
    val color: String,
    val roughness: Float,
    val metalness: Float,
    val opacity: Float,
    val transparent: Boolean,
    val emissive: String,
    val emissiveIntensity: Float,
    val wireframe: Boolean,
    val hasMap: Boolean,
    val hasNormalMap: Boolean,
    val hasAoMap: Boolean,
    val hasBumpMap: Boolean,
    val hasDisplacementMap: Boolean,
    val hasEnvMap: Boolean
)

data class LightDetails(
    val type: String,
    val color: String,
    val intensity: Float,
    val castShadow: Boolean,
    val shadowMapSize: Int
)

data class ObjectDetails(
    val uuid: String,
    val name: String,
    val type: String,
    val visible: Boolean,
    val castShadow: Boolean,
    val receiveShadow: Boolean,
    val renderOrder: Int,
    val frustumCulled: Boolean,
    val layersMask: Int,
    val modified: Boolean,
    val posX: Float,
    val posY: Float,
    val posZ: Float,
    val rotX: Float,
    val rotY: Float,
    val rotZ: Float,
    val scaleX: Float,
    val scaleY: Float,
    val scaleZ: Float,
    val material: MaterialDetails?,
    val light: LightDetails?
)

data class EnvironmentDetails(
    val backgroundColor: String = "#141619",
    val environmentIntensity: Float = 1.0f,
    val hasEnvironment: Boolean = false,
    val fogType: String = "NONE",
    val fogColor: String = "#141619",
    val fogNear: Float = 5f,
    val fogFar: Float = 40f,
    val fogDensity: Float = 0.03f
)

data class AnimationClipInfo(
    val name: String,
    val duration: Float,
    val time: Float,
    val playing: Boolean
)

data class AnimationState(
    val clips: List<AnimationClipInfo> = emptyList(),
    val activeClip: String? = null,
    val paused: Boolean = false,
    val loop: Boolean = true,
    val speed: Float = 1.0f
)

data class TelemetryStats(
    val fps: Int = 0,
    val drawCalls: Int = 0,
    val triangles: Int = 0,
    val geometries: Int = 0,
    val textures: Int = 0,
    val memoryMb: Int = 0
)

data class GpuCapabilities(
    val renderer: String = "Detecting GPU...",
    val vendor: String = "",
    val webglVersion: String = "WebGL 2.0",
    val maxTextureSize: Int = 4096,
    val maxAnisotropy: Int = 4
)

data class CameraOrientation(
    val qx: Float = -0.22f,
    val qy: Float = 0.34f,
    val qz: Float = 0.08f,
    val qw: Float = 0.91f
)

sealed interface RuntimeEvent {
    data class HarnessReady(val threeRevision: String) : RuntimeEvent
    data class HierarchyUpdated(val nodes: List<SceneNode>, val environment: EnvironmentDetails?) : RuntimeEvent
    data class ObjectSelected(val details: ObjectDetails?) : RuntimeEvent
    data class TelemetryUpdated(val stats: TelemetryStats) : RuntimeEvent
    data class GpuInfoDetected(val gpu: GpuCapabilities) : RuntimeEvent
    data class ConsoleLogged(val entry: ConsoleEntry) : RuntimeEvent
    data class AnimationsUpdated(val state: AnimationState) : RuntimeEvent
    data class AnimationTick(val activeClip: String?, val time: Float, val duration: Float) : RuntimeEvent
    data class ContextLost(val message: String) : RuntimeEvent
    data object ContextRestored : RuntimeEvent
    data class ContextMenuRequested(val x: Float, val y: Float, val selectedUuid: String?) : RuntimeEvent
    data class ScreenshotCaptured(val dataUrl: String, val purpose: String) : RuntimeEvent
    data class SceneExported(val format: String, val base64Data: String?, val textData: String?, val error: String?) : RuntimeEvent
    data class CameraOrientationChanged(val orientation: CameraOrientation) : RuntimeEvent
}
