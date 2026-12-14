package com.example.runtime

import android.os.Handler
import android.os.Looper
import android.webkit.JavascriptInterface
import android.webkit.WebView
import org.json.JSONArray
import org.json.JSONObject

class RuntimeBridge(
    private val onEvent: (RuntimeEvent) -> Unit
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var webView: WebView? = null

    private val maxPayloadBytes = 25 * 1024 * 1024 // Allow GLB/screenshot base64 transfer up to 25MB

    private val allowedInboundTypes = setOf(
        "harness_ready",
        "hierarchy",
        "object_details",
        "telemetry",
        "gpu_info",
        "console",
        "animations_state",
        "animation_tick",
        "context_lost",
        "context_restored",
        "context_menu",
        "screenshot_result",
        "export_scene_result",
        "camera_orientation"
    )

    fun attach(view: WebView) {
        webView = view
    }

    fun detach() {
        webView = null
    }

    @JavascriptInterface
    fun postMessage(rawJson: String?) {
        if (rawJson.isNullOrBlank() || rawJson.length > maxPayloadBytes) return
        try {
            val root = JSONObject(rawJson)
            val type = root.optString("type", "")
            if (type !in allowedInboundTypes) return
            val payload = root.opt("payload")
            val event = parseEvent(type, payload) ?: return
            mainHandler.post { onEvent(event) }
        } catch (_: Exception) {
            // Drop malformed untrusted messages cleanly
        }
    }

    fun sendCommand(action: String, payload: JSONObject = JSONObject()) {
        val view = webView ?: return
        val envelope = JSONObject().apply {
            put("action", action)
            put("payload", payload)
        }
        val escaped = JSONObject.quote(envelope.toString())
        val js = "if(window.__THREE_STUDIO_DISPATCH__){window.__THREE_STUDIO_DISPATCH__(JSON.parse($escaped));}"
        mainHandler.post {
            view.evaluateJavascript(js, null)
        }
    }

    private fun parseEvent(type: String, payloadObj: Any?): RuntimeEvent? {
        return when (type) {
            "harness_ready" -> {
                val p = payloadObj as? JSONObject ?: return null
                RuntimeEvent.HarnessReady(p.optString("threeRevision", "170"))
            }
            "hierarchy" -> {
                val p = payloadObj as? JSONObject ?: return null
                val arr = p.optJSONArray("nodes") ?: JSONArray()
                val nodes = buildList {
                    for (i in 0 until arr.length()) {
                        val n = arr.optJSONObject(i) ?: continue
                        add(
                            SceneNode(
                                uuid = n.optString("uuid"),
                                name = n.optString("name", "Node"),
                                type = n.optString("type", "Object3D"),
                                depth = n.optInt("depth", 0),
                                parentUuid = n.optString("parentUuid", ""),
                                visible = n.optBoolean("visible", true),
                                childCount = n.optInt("childCount", 0),
                                modified = n.optBoolean("modified", false)
                            )
                        )
                    }
                }
                val envJson = p.optJSONObject("environment")
                val env = envJson?.let {
                    EnvironmentDetails(
                        backgroundColor = it.optString("backgroundColor", "#141619"),
                        environmentIntensity = it.optDouble("environmentIntensity", 1.0).toFloat(),
                        hasEnvironment = it.optBoolean("hasEnvironment", false),
                        fogType = it.optString("fogType", "NONE"),
                        fogColor = it.optString("fogColor", "#141619"),
                        fogNear = it.optDouble("fogNear", 5.0).toFloat(),
                        fogFar = it.optDouble("fogFar", 40.0).toFloat(),
                        fogDensity = it.optDouble("fogDensity", 0.03).toFloat()
                    )
                }
                RuntimeEvent.HierarchyUpdated(nodes, env)
            }
            "object_details" -> {
                if (payloadObj == null || payloadObj == JSONObject.NULL) {
                    return RuntimeEvent.ObjectSelected(null)
                }
                val p = payloadObj as? JSONObject ?: return null
                val pos = p.optJSONArray("position")
                val rot = p.optJSONArray("rotation")
                val scl = p.optJSONArray("scale")
                val matJson = p.optJSONObject("material")
                val mat = matJson?.let {
                    MaterialDetails(
                        uuid = it.optString("uuid"),
                        name = it.optString("name"),
                        type = it.optString("type"),
                        color = it.optString("color", "#ffffff"),
                        roughness = it.optDouble("roughness", 0.5).toFloat(),
                        metalness = it.optDouble("metalness", 0.0).toFloat(),
                        opacity = it.optDouble("opacity", 1.0).toFloat(),
                        transparent = it.optBoolean("transparent", false),
                        emissive = it.optString("emissive", "#000000"),
                        emissiveIntensity = it.optDouble("emissiveIntensity", 1.0).toFloat(),
                        wireframe = it.optBoolean("wireframe", false),
                        hasMap = it.optBoolean("hasMap", false),
                        hasNormalMap = it.optBoolean("hasNormalMap", false),
                        hasAoMap = it.optBoolean("hasAoMap", false),
                        hasBumpMap = it.optBoolean("hasBumpMap", false),
                        hasDisplacementMap = it.optBoolean("hasDisplacementMap", false),
                        hasEnvMap = it.optBoolean("hasEnvMap", false)
                    )
                }
                val lightJson = p.optJSONObject("light")
                val light = lightJson?.let {
                    LightDetails(
                        type = it.optString("type"),
                        color = it.optString("color", "#ffffff"),
                        intensity = it.optDouble("intensity", 1.0).toFloat(),
                        castShadow = it.optBoolean("castShadow", false),
                        shadowMapSize = it.optInt("shadowMapSize", 1024)
                    )
                }
                RuntimeEvent.ObjectSelected(
                    ObjectDetails(
                        uuid = p.optString("uuid"),
                        name = p.optString("name"),
                        type = p.optString("type"),
                        visible = p.optBoolean("visible", true),
                        castShadow = p.optBoolean("castShadow", false),
                        receiveShadow = p.optBoolean("receiveShadow", false),
                        renderOrder = p.optInt("renderOrder", 0),
                        frustumCulled = p.optBoolean("frustumCulled", true),
                        layersMask = p.optInt("layersMask", 1),
                        modified = p.optBoolean("modified", false),
                        posX = pos?.optDouble(0, 0.0)?.toFloat() ?: 0f,
                        posY = pos?.optDouble(1, 0.0)?.toFloat() ?: 0f,
                        posZ = pos?.optDouble(2, 0.0)?.toFloat() ?: 0f,
                        rotX = rot?.optDouble(0, 0.0)?.toFloat() ?: 0f,
                        rotY = rot?.optDouble(1, 0.0)?.toFloat() ?: 0f,
                        rotZ = rot?.optDouble(2, 0.0)?.toFloat() ?: 0f,
                        scaleX = scl?.optDouble(0, 1.0)?.toFloat() ?: 1f,
                        scaleY = scl?.optDouble(1, 1.0)?.toFloat() ?: 1f,
                        scaleZ = scl?.optDouble(2, 1.0)?.toFloat() ?: 1f,
                        material = mat,
                        light = light
                    )
                )
            }
            "telemetry" -> {
                val p = payloadObj as? JSONObject ?: return null
                RuntimeEvent.TelemetryUpdated(
                    TelemetryStats(
                        fps = p.optInt("fps", 0),
                        drawCalls = p.optInt("drawCalls", 0),
                        triangles = p.optInt("triangles", 0),
                        geometries = p.optInt("geometries", 0),
                        textures = p.optInt("textures", 0),
                        memoryMb = p.optInt("memoryMb", 0)
                    )
                )
            }
            "gpu_info" -> {
                val p = payloadObj as? JSONObject ?: return null
                RuntimeEvent.GpuInfoDetected(
                    GpuCapabilities(
                        renderer = p.optString("renderer", "Android GPU"),
                        vendor = p.optString("vendor", ""),
                        webglVersion = p.optString("webglVersion", "WebGL 2.0"),
                        maxTextureSize = p.optInt("maxTextureSize", 4096),
                        maxAnisotropy = p.optInt("maxAnisotropy", 4)
                    )
                )
            }
            "console" -> {
                val p = payloadObj as? JSONObject ?: return null
                val lvlStr = p.optString("level", "LOG").uppercase()
                val lvl = when (lvlStr) {
                    "ERROR" -> ConsoleLevel.ERROR
                    "WARN", "WARNING" -> ConsoleLevel.WARN
                    "INFO" -> ConsoleLevel.INFO
                    else -> ConsoleLevel.LOG
                }
                RuntimeEvent.ConsoleLogged(
                    ConsoleEntry(
                        level = lvl,
                        message = p.optString("message", "").take(2000),
                        source = p.optString("source", "").take(256),
                        stack = p.optString("stack", "").take(2000)
                    )
                )
            }
            "animations_state" -> {
                val p = payloadObj as? JSONObject ?: return null
                val arr = p.optJSONArray("clips") ?: JSONArray()
                val clips = buildList {
                    for (i in 0 until arr.length()) {
                        val c = arr.optJSONObject(i) ?: continue
                        add(
                            AnimationClipInfo(
                                name = c.optString("name", "Clip"),
                                duration = c.optDouble("duration", 1.0).toFloat(),
                                time = c.optDouble("time", 0.0).toFloat(),
                                playing = c.optBoolean("playing", false)
                            )
                        )
                    }
                }
                RuntimeEvent.AnimationsUpdated(
                    AnimationState(
                        clips = clips,
                        activeClip = p.optString("activeClip", "").ifBlank { null },
                        paused = p.optBoolean("paused", false),
                        loop = p.optBoolean("loop", true),
                        speed = p.optDouble("speed", 1.0).toFloat()
                    )
                )
            }
            "animation_tick" -> {
                val p = payloadObj as? JSONObject ?: return null
                RuntimeEvent.AnimationTick(
                    activeClip = p.optString("activeClip", "").ifBlank { null },
                    time = p.optDouble("time", 0.0).toFloat(),
                    duration = p.optDouble("duration", 1.0).toFloat()
                )
            }
            "context_lost" -> {
                val p = payloadObj as? JSONObject
                RuntimeEvent.ContextLost(p?.optString("message") ?: "WebGL context lost.")
            }
            "context_restored" -> RuntimeEvent.ContextRestored
            "context_menu" -> {
                val p = payloadObj as? JSONObject ?: return null
                RuntimeEvent.ContextMenuRequested(
                    x = p.optDouble("x", 0.0).toFloat(),
                    y = p.optDouble("y", 0.0).toFloat(),
                    selectedUuid = p.optString("selectedUuid", "").ifBlank { null }
                )
            }
            "screenshot_result" -> {
                val p = payloadObj as? JSONObject ?: return null
                RuntimeEvent.ScreenshotCaptured(
                    dataUrl = p.optString("dataUrl", ""),
                    purpose = p.optString("purpose", "save")
                )
            }
            "export_scene_result" -> {
                val p = payloadObj as? JSONObject ?: return null
                RuntimeEvent.SceneExported(
                    format = p.optString("format", "GLB"),
                    base64Data = p.optString("base64Data", "").ifBlank { null },
                    textData = p.optString("textData", "").ifBlank { null },
                    error = p.optString("error", "").ifBlank { null }
                )
            }
            "camera_orientation" -> {
                val p = payloadObj as? JSONObject ?: return null
                RuntimeEvent.CameraOrientationChanged(
                    CameraOrientation(
                        qx = p.optDouble("qx", 0.0).toFloat(),
                        qy = p.optDouble("qy", 0.0).toFloat(),
                        qz = p.optDouble("qz", 0.0).toFloat(),
                        qw = p.optDouble("qw", 1.0).toFloat()
                    )
                )
            }
            else -> null
        }
    }
}
