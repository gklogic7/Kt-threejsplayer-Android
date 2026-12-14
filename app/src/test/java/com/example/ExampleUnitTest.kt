package com.example

import com.example.project.ProjectImporter
import com.example.project.ProjectImporter
import com.example.runtime.ActiveRuntimeProject
import com.example.runtime.CameraOrientation
import com.example.runtime.ModuleResolver
import com.example.runtime.ProjectServer
import com.example.runtime.ProjectStorageMode
import com.example.ui.viewport.GizmoAxisId
import com.example.ui.viewport.OrientationGizmoMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.sqrt

class ExampleUnitTest {
    @Test
    fun moduleResolver_injectsOfflineImportMapAndRewritesCdn() {
        val raw = """
            <!DOCTYPE html>
            <html><head><title>Test</title></head>
            <body><script type="module">
              import * as THREE from 'https://unpkg.com/three@0.170.0/build/three.module.js';
              import { OrbitControls } from 'https://unpkg.com/three@0.170.0/examples/jsm/controls/OrbitControls.js';
            </script></body></html>
        """.trimIndent()
        val instrumented = ModuleResolver.instrumentHtml(raw, "v0.170.0")
        assertTrue(instrumented.contains("type=\"importmap\""))
        assertTrue(instrumented.contains("https://project.threejsplayer.local/__studio_libs__/v0.170.0/build/three.module.js"))
        assertTrue(instrumented.contains("https://project.threejsplayer.local/__studio_libs__/v0.170.0/addons/controls/OrbitControls.js"))
        assertTrue(instrumented.contains("runtime_harness.js"))
    }

    @Test
    fun moduleResolver_returnsExpectedMimeTypes() {
        assertEquals("application/javascript", ModuleResolver.mimeTypeForPath("main.mjs"))
        assertEquals("application/javascript", ModuleResolver.mimeTypeForPath("App.jsx"))
        assertEquals("application/javascript", ModuleResolver.mimeTypeForPath("Scene.tsx"))
        assertEquals("application/javascript", ModuleResolver.mimeTypeForPath("utils.ts"))
        assertEquals("application/wasm", ModuleResolver.mimeTypeForPath("draco_decoder.wasm"))
        assertEquals("model/gltf-binary", ModuleResolver.mimeTypeForPath("scene.glb"))
    }

    @Test
    fun moduleResolver_supportsReactThreeFiberAndJsxEntrypoints() {
        val raw = """
            <!DOCTYPE html>
            <html><head><title>R3F App</title></head>
            <body>
              <div id="root"></div>
              <script src="./src/main.tsx" type="module"></script>
            </body></html>
        """.trimIndent()
        val instrumented = ModuleResolver.instrumentHtml(raw, "v0.170.0")
        assertTrue(instrumented.contains("\"react\": \"https://project.threejsplayer.local/__studio_libs__/react/react.mjs\""))
        assertTrue(instrumented.contains("\"react-dom/client\": \"https://project.threejsplayer.local/__studio_libs__/react/react-dom-client.mjs\""))
        assertTrue(instrumented.contains("\"@react-three/fiber\": \"https://project.threejsplayer.local/__studio_libs__/react/r3f.mjs\""))
        assertTrue(instrumented.contains("\"@react-three/drei\": \"https://project.threejsplayer.local/__studio_libs__/react/drei.mjs\""))
        assertTrue(instrumented.contains("r3f_jsx_loader.js"))
        assertTrue(instrumented.contains("loadJsxEntry(\"./src/main.tsx\", false)"))
    }

    @Test
    fun moduleResolver_rewritesReactThreeFiberCdnImportsAndHostsStandaloneJsx() {
        val source = """
            import React from 'https://esm.sh/react@18.3.1';
            import { Canvas } from "https://esm.sh/@react-three/fiber@8.17.10";
            import { OrbitControls } from 'https://cdn.jsdelivr.net/npm/@react-three/drei@9.114.0';
        """.trimIndent()
        val rewritten = ModuleResolver.rewriteExternalCdnReferences(source, "v0.170.0")
        assertTrue(rewritten.contains("from 'react'"))
        assertTrue(rewritten.contains("from \"@react-three/fiber\""))
        assertTrue(rewritten.contains("from '@react-three/drei'"))

        val standalone = ModuleResolver.generateReactJsxHostHtml("Scene.jsx", "Scene")
        assertTrue(standalone.contains("<div id=\"root\"></div>"))
        assertTrue(standalone.contains("r3f_jsx_loader.js"))
        assertTrue(standalone.contains("loadJsxEntry(\"./Scene.jsx\", true)"))
    }

    @Test
    fun projectServer_assignsDistinctUrlsPerDemoProject() {
        val pbr = ActiveRuntimeProject("starter_pbr_studio", "PBR", ProjectStorageMode.TEMPLATE, "templates/pbr_studio", "index.html", "HTML_PROJECT", "v0.170.0")
        val shader = ActiveRuntimeProject("starter_shader_lab", "Shader", ProjectStorageMode.TEMPLATE, "templates/shader_lab", "index.html", "HTML_PROJECT", "v0.170.0")
        val anim = ActiveRuntimeProject("starter_animation_rig", "Anim", ProjectStorageMode.TEMPLATE, "templates/animation_rig", "index.html", "HTML_PROJECT", "v0.170.0")
        val r3f = ActiveRuntimeProject("starter_r3f_showcase", "R3F", ProjectStorageMode.TEMPLATE, "templates/r3f_showcase", "index.html", "HTML_PROJECT", "v0.170.0")

        val urls = listOf(pbr, shader, anim, r3f).map { ProjectServer.entryUrlForProject(it, 1) }
        assertEquals(4, urls.toSet().size)
        assertNotEquals(urls[0], urls[1])
        assertTrue(urls[0].contains("/__p__/starter_pbr_studio/index.html"))
        assertTrue(urls[3].contains("/__p__/starter_r3f_showcase/index.html"))
    }

    @Test
    fun orientationGizmoMath_projectsIdentityAndRightViewCorrectly() {
        // Identity quaternion: camera at +Z looking toward origin (Front view)
        val frontProjected = OrientationGizmoMath.projectAxes(
            orientation = CameraOrientation(0f, 0f, 0f, 1f),
            centerX = 100f,
            centerY = 100f,
            armLength = 40f
        )
        assertEquals(6, frontProjected.size)
        // Sorted back-to-front: -Z should be first, +Z should be last
        assertEquals(GizmoAxisId.NEG_Z, frontProjected.first().id)
        assertEquals(GizmoAxisId.POS_Z, frontProjected.last().id)

        val posX = frontProjected.first { it.id == GizmoAxisId.POS_X }
        val posY = frontProjected.first { it.id == GizmoAxisId.POS_Y }
        assertEquals(140f, posX.screenX, 0.05f)
        assertEquals(100f, posX.screenY, 0.05f)
        assertEquals(100f, posY.screenX, 0.05f)
        assertEquals(60f, posY.screenY, 0.05f) // Canvas Y grows downward

        // Tapping +X on Front view snaps to RIGHT
        assertEquals(
            "RIGHT",
            OrientationGizmoMath.resolveTappedPreset(frontProjected, 140f, 100f, 20f)
        )
        // Tapping +Z (already facing camera with depthZ == 1.0) flips to BACK
        assertEquals(
            "BACK",
            OrientationGizmoMath.resolveTappedPreset(frontProjected, 100f, 100f, 20f)
        )

        // Camera rotated +90° around Y (Right view looking from +X toward origin)
        val halfSqrt2 = (sqrt(2.0) / 2.0).toFloat()
        val rightProjected = OrientationGizmoMath.projectAxes(
            orientation = CameraOrientation(0f, halfSqrt2, 0f, halfSqrt2),
            centerX = 100f,
            centerY = 100f,
            armLength = 40f
        )
        assertEquals(GizmoAxisId.POS_X, rightProjected.last().id)
        val posZInRightView = rightProjected.first { it.id == GizmoAxisId.POS_Z }
        assertEquals(60f, posZInRightView.screenX, 0.05f)
    }

    @Test
    fun moduleResolver_injectsInlineFaviconAndDeduplicatesCdnImportMap() {
        val raw = """
            <!DOCTYPE html>
            <html>
            <head>
              <script type="importmap">
                {
                  "imports": {
                    "three": "https://cdn.jsdelivr.net/npm/three@0.170.0/build/three.module.js",
                    "three/addons/": "https://cdn.jsdelivr.net/npm/three@0.170.0/examples/jsm/"
                  }
                }
              </script>
            </head>
            <body><script type="module" src="./main.js"></script></body>
            </html>
        """.trimIndent()
        val instrumented = ModuleResolver.instrumentHtml(raw, "v0.170.0")
        assertTrue(instrumented.contains("""rel="icon""""))
        val importMapCount = Regex("""<script\s+type=["']importmap["']""").findAll(instrumented).count()
        assertEquals(1, importMapCount)
    }

    @Test
    fun projectServer_resolvesOfflineLibraryAliasesAndValidFaviconBytes() {
        assertEquals(
            "v0.170.0/addons/controls/OrbitControls.js",
            ProjectServer.resolveLibraryVersionedPath("addons/controls/OrbitControls.js", "v0.170.0")
        )
        assertEquals(
            "v0.170.0/build/three.core.js",
            ProjectServer.resolveLibraryVersionedPath("three.core.js", "v0.170.0")
        )
        val jsmCandidates = ProjectServer.buildLibraryInnerPathCandidates("examples/jsm/controls/OrbitControls")
        assertTrue(jsmCandidates.contains("addons/controls/OrbitControls.js"))
        val coreCandidates = ProjectServer.buildLibraryInnerPathCandidates("build/three.core.js")
        assertTrue(coreCandidates.contains("build/three.module.js"))

        assertTrue(ProjectServer.isFaviconRequest("favicon.ico"))
        assertTrue(ProjectServer.isFaviconRequest("__p__/starter_pbr_studio/favicon.ico"))
        assertTrue(ProjectServer.isFaviconRequest("apple-touch-icon.png"))
        // Verify valid ICO header: 00 00 01 00 01 00
        val ico = ProjectServer.DEFAULT_FAVICON_ICO
        assertTrue(ico.size > 100)
        assertEquals(0, ico[0].toInt())
        assertEquals(0, ico[1].toInt())
        assertEquals(1, ico[2].toInt())
        assertEquals(0, ico[3].toInt())
        assertEquals(1, ico[4].toInt())
    }

    @Test
    fun moduleResolver_injectsPhysicsImportMapAndEnginePreference() {
        val raw = """
            <!DOCTYPE html>
            <html><head><title>Physics</title></head>
            <body><script type="module">
              import * as CANNON from 'https://unpkg.com/cannon-es@0.20.0/dist/cannon-es.js';
              import RAPIER from "https://esm.sh/@dimforge/rapier3d-compat@0.14.0";
            </script></body></html>
        """.trimIndent()
        val instrumented = ModuleResolver.instrumentHtml(raw, "v0.170.0", physicsEngine = "rapier")
        assertTrue(instrumented.contains("\"cannon-es\": \"https://project.threejsplayer.local/__studio_libs__/physics/cannon-es.mjs\""))
        assertTrue(instrumented.contains("\"@dimforge/rapier3d-compat\": \"https://project.threejsplayer.local/__studio_libs__/physics/rapier3d-compat.mjs\""))
        assertTrue(instrumented.contains("window.__THREE_STUDIO_PHYSICS_ENGINE__ = \"rapier\""))
        assertTrue(instrumented.contains("from 'cannon-es'"))
        assertTrue(instrumented.contains("from \"@dimforge/rapier3d-compat\""))
    }

    @Test
    fun projectImporter_detectsGlbAndOther3dFormatsFromMagicBytes() {
        // Extensionless binary GLB ("glTF" magic header)
        val glbHeader = byteArrayOf(0x67, 0x6C, 0x54, 0x46, 0x02, 0x00, 0x00, 0x00)
        assertEquals("glb", ProjectImporter.detectSingleFileExtension("document_1234", "application/octet-stream", glbHeader, 4096L))

        // Extensionless binary FBX
        val fbxHeader = "Kaydara FBX Binary  \u0000\u001a\u0000".toByteArray(Charsets.ISO_8859_1)
        assertEquals("fbx", ProjectImporter.detectSingleFileExtension("primary:991", null, fbxHeader, 8192L))

        // Extensionless PLY
        val plyHeader = "ply\nformat ascii 1.0\nelement vertex 8\n".toByteArray(Charsets.ISO_8859_1)
        assertEquals("ply", ProjectImporter.detectSingleFileExtension("scan_mesh", null, plyHeader, 1024L))

        // Extensionless glTF JSON
        val gltfHeader = """{"asset":{"version":"2.0"},"scenes":[{"nodes":[0]}]}""".toByteArray(Charsets.UTF_8)
        assertEquals("gltf", ProjectImporter.detectSingleFileExtension("model_upload", "application/json", gltfHeader, 512L))

        // Extensionless Binary STL (80-byte header + uint32LE triangle count = 2 -> 84 + 2*50 = 184 bytes)
        val stlHeader = ByteArray(84)
        stlHeader[80] = 2
        assertEquals("stl", ProjectImporter.detectSingleFileExtension("part_bin", null, stlHeader, 184L))

        // Extensionless Wavefront OBJ
        val objHeader = "# exported\nv 0.0 1.0 2.0\nf 1 2 3\n".toByteArray(Charsets.UTF_8)
        assertEquals("obj", ProjectImporter.detectSingleFileExtension("mesh_export", null, objHeader, 200L))

        // Extensionless ZIP archive
        val zipHeader = byteArrayOf(0x50, 0x4B, 0x03, 0x04, 0x14, 0x00)
        assertEquals("zip", ProjectImporter.detectSingleFileExtension("archive_download", null, zipHeader, 2048L))
    }
}
