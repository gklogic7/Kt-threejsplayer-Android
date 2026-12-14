package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.runtime.ModuleResolver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun `app name matches Three js Project Player`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("Three.js Project Player", appName)
    }

    @Test
    fun `module resolver injects offline importmap and rewrites cdn imports`() {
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
        assertTrue(instrumented.contains("https://libs.threejsplayer.local/v0.170.0/build/three.module.js"))
        assertTrue(instrumented.contains("https://libs.threejsplayer.local/v0.170.0/addons/controls/OrbitControls.js"))
        assertTrue(instrumented.contains("runtime_harness.js"))
    }
}
