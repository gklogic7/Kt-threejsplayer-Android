package com.example.runtime

object ModuleResolver {
    const val PROJECT_HOST = "project.threejsplayer.local"
    const val LIBS_HOST = "libs.threejsplayer.local"
    const val PROJECT_ORIGIN = "https://$PROJECT_HOST"
    const val LIBS_ORIGIN = "https://$LIBS_HOST"
    const val SAME_ORIGIN_LIBS_PREFIX = "$PROJECT_ORIGIN/__studio_libs__"

    private val cdnThreeCoreRegex = Regex(
        """https?://(?:unpkg\.com|cdn\.jsdelivr\.net/npm|esm\.sh|cdn\.skypack\.dev)/three(?:@[^/"']+)?/build/three\.module(?:\.min)?\.js"""
    )
    private val cdnThreeAddonsRegex = Regex(
        """https?://(?:unpkg\.com|cdn\.jsdelivr\.net/npm|esm\.sh|cdn\.skypack\.dev)/three(?:@[^/"']+)?/examples/jsm/"""
    )
    private val cdnThreeBareRegex = Regex(
        """(["'])https?://(?:unpkg\.com|cdn\.jsdelivr\.net/npm|esm\.sh|cdn\.skypack\.dev)/three(?:@[^/"']+)?\1"""
    )
    private val cdnReactRegex = Regex(
        """(["'])https?://(?:unpkg\.com|cdn\.jsdelivr\.net/npm|esm\.sh|cdn\.skypack\.dev)/react(?:@[^/"']+)?\1"""
    )
    private val cdnReactDomClientRegex = Regex(
        """(["'])https?://(?:unpkg\.com|cdn\.jsdelivr\.net/npm|esm\.sh|cdn\.skypack\.dev)/react-dom(?:@[^/"']+)?/client\1"""
    )
    private val cdnR3fRegex = Regex(
        """(["'])https?://(?:unpkg\.com|cdn\.jsdelivr\.net/npm|esm\.sh|cdn\.skypack\.dev)/@react-three/fiber(?:@[^/"']+)?\1"""
    )
    private val cdnDreiRegex = Regex(
        """(["'])https?://(?:unpkg\.com|cdn\.jsdelivr\.net/npm|esm\.sh|cdn\.skypack\.dev)/@react-three/drei(?:@[^/"']+)?\1"""
    )
    private val cdnCannonRegex = Regex(
        """(["'])https?://(?:unpkg\.com|cdn\.jsdelivr\.net/npm|esm\.sh|cdn\.skypack\.dev)/cannon-es(?:@[^/"']+)?(?:/dist/cannon-es(?:\.min)?\.js)?\1"""
    )
    private val cdnRapierRegex = Regex(
        """(["'])https?://(?:unpkg\.com|cdn\.jsdelivr\.net/npm|esm\.sh|cdn\.skypack\.dev)/@dimforge/rapier3d(?:-compat)?(?:@[^/"']+)?(?:/rapier\.es\.js)?\1"""
    )
    private val jsxModuleScriptTagRegex = Regex(
        """<script\s+(?=[^>]*type=["']module["'])(?=[^>]*src=["']([^"']+\.(?:jsx|tsx|ts))["'])[^>]*>\s*</script>""",
        RegexOption.IGNORE_CASE
    )

    private fun quoteJsString(value: String): String {
        val sb = StringBuilder(value.length + 2)
        sb.append('"')
        for (c in value) {
            when (c) {
                '\\' -> sb.append("\\\\")
                '"' -> sb.append("\\\"")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                '<' -> sb.append("\\u003C")
                '>' -> sb.append("\\u003E")
                else -> sb.append(c)
            }
        }
        sb.append('"')
        return sb.toString()
    }

    fun buildImportMapJson(versionId: String): String {
        val base = "$SAME_ORIGIN_LIBS_PREFIX/$versionId"
        val reactBase = "$SAME_ORIGIN_LIBS_PREFIX/react"
        val physicsBase = "$SAME_ORIGIN_LIBS_PREFIX/physics"
        return """
        {
          "imports": {
            "three": "$base/build/three.module.js",
            "three/": "$base/",
            "three/addons/": "$base/addons/",
            "three/examples/jsm/": "$base/addons/",
            "three/jsm/": "$base/addons/",
            "three/build/three.core.js": "$base/build/three.module.js",
            "react": "$reactBase/react.mjs",
            "react/jsx-runtime": "$reactBase/jsx-runtime.mjs",
            "react/jsx-dev-runtime": "$reactBase/jsx-runtime.mjs",
            "react-dom": "$reactBase/react-dom.mjs",
            "react-dom/client": "$reactBase/react-dom-client.mjs",
            "@react-three/fiber": "$reactBase/r3f.mjs",
            "@react-three/drei": "$reactBase/drei.mjs",
            "cannon-es": "$physicsBase/cannon-es.mjs",
            "cannon": "$physicsBase/cannon-es.mjs",
            "@dimforge/rapier3d-compat": "$physicsBase/rapier3d-compat.mjs",
            "@dimforge/rapier3d": "$physicsBase/rapier3d-compat.mjs"
          }
        }
        """.trimIndent()
    }

    private fun buildEarlyBootstrapScript(versionId: String, physicsEngine: String = "auto"): String {
        return """
        <script>
        (function(){
          window.__THREE_STUDIO_VERSION__ = ${quoteJsString(versionId)};
          window.__THREE_STUDIO_LIBS_BASE__ = ${quoteJsString(SAME_ORIGIN_LIBS_PREFIX)};
          window.__THREE_STUDIO_PHYSICS_ENGINE__ = ${quoteJsString(physicsEngine)};
          function send(level, msg, source, stack){
            try {
              if (window.__ThreeStudioNative__ && window.__ThreeStudioNative__.postMessage) {
                window.__ThreeStudioNative__.postMessage(JSON.stringify({
                  type: 'console',
                  payload: { level: level, message: String(msg), source: String(source || ''), stack: String(stack || '') }
                }));
              }
            } catch(_){}
          }
          ['log','info','warn','error'].forEach(function(fn){
            var orig = console[fn];
            console[fn] = function(){
              var text = Array.prototype.slice.call(arguments).map(function(a){
                if (typeof a === 'object') { try { return JSON.stringify(a); } catch(_) { return String(a); } }
                return String(a);
              }).join(' ');
              send(fn.toUpperCase(), text, '', '');
              return orig.apply(console, arguments);
            };
          });
          window.addEventListener('error', function(e){
            send('ERROR', e.message || 'Uncaught script error', (e.filename || '') + ':' + (e.lineno || 0), e.error && e.error.stack ? e.error.stack : '');
          });
          window.addEventListener('unhandledrejection', function(e){
            var r = e.reason;
            send('ERROR', 'Unhandled Promise Rejection: ' + (r && r.message ? r.message : String(r)), '', r && r.stack ? r.stack : '');
          });
        })();
        </script>
        """.trimIndent()
    }

    private const val INLINE_FAVICON_TAG =
        """<link rel="icon" type="image/svg+xml" href="data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' viewBox='0 0 64 64'%3E%3Crect width='64' height='64' rx='14' fill='%231A1D22'/%3E%3Cpolygon points='32,10 52,21 52,43 32,54 12,43 12,21' fill='none' stroke='%23E89B3C' stroke-width='4' stroke-linejoin='round'/%3E%3Cpolyline points='12,21 32,32 52,21' fill='none' stroke='%23E89B3C' stroke-width='3.5' stroke-linejoin='round'/%3E%3Cline x1='32' y1='32' x2='32' y2='54' stroke='%23E89B3C' stroke-width='3.5'/%3E%3C/svg%3E" />"""

    fun instrumentHtml(rawHtml: String, versionId: String, physicsEngine: String = "auto"): String {
        // Strip pre-existing CDN or Three/React importmaps BEFORE CDN rewriting so there is always a single valid importmap
        val withoutConflictingImportMap = rawHtml.replace(
            Regex("""<script\s+type=["']importmap["'][^>]*>[\s\S]*?</script>""", RegexOption.IGNORE_CASE)
        ) { match ->
            val body = match.value
            if (body.contains("unpkg.com") ||
                body.contains("jsdelivr.net") ||
                body.contains("esm.sh") ||
                body.contains("skypack.dev") ||
                body.contains("\"three\"") ||
                body.contains("\"three/addons/\"") ||
                body.contains("\"three/examples/jsm/\"") ||
                body.contains("\"@react-three/fiber\"") ||
                body.contains("\"cannon-es\"") ||
                body.contains("\"@dimforge/rapier3d")
            ) {
                "<!-- Replaced project importmap with offline Three.js + React Three Fiber + Physics importmap -->"
            } else {
                body
            }
        }

        val cleaned = rewriteExternalCdnReferences(withoutConflictingImportMap, versionId)

        val hasIconTag = Regex("""<link[^>]+rel=["'][^"']*icon[^"']*["']""", RegexOption.IGNORE_CASE).containsMatchIn(cleaned)
        val faviconLine = if (hasIconTag) "" else "$INLINE_FAVICON_TAG\n"

        val injection = """
            $faviconLine${buildEarlyBootstrapScript(versionId, physicsEngine)}
            <script type="importmap">
            ${buildImportMapJson(versionId)}
            </script>
            <script type="module" src="$SAME_ORIGIN_LIBS_PREFIX/runtime/runtime_harness.js"></script>
        """.trimIndent()

        // Convert <script type="module" src="./main.jsx"> (or .tsx/.ts) into deterministic ES module import of offline Sucrase loader
        val withJsxBoot = jsxModuleScriptTagRegex.replace(cleaned) { m ->
            val src = m.groupValues[1]
            """<script type="module">import { loadJsxEntry } from "$SAME_ORIGIN_LIBS_PREFIX/runtime/r3f_jsx_loader.js"; loadJsxEntry(${quoteJsString(src)}, false);</script>"""
        }

        val headMatch = Regex("""<head[^>]*>""", RegexOption.IGNORE_CASE).find(withJsxBoot)
        return if (headMatch != null) {
            withJsxBoot.replaceRange(headMatch.range, "${headMatch.value}\n$injection\n")
        } else {
            "<!DOCTYPE html><html><head><meta charset=\"UTF-8\">$injection</head><body>$withJsxBoot</body></html>"
        }
    }

    fun rewriteExternalCdnReferences(source: String, versionId: String): String {
        val base = "$SAME_ORIGIN_LIBS_PREFIX/$versionId"
        return source
            .replace(cdnThreeCoreRegex, "$base/build/three.module.js")
            .replace(cdnThreeAddonsRegex, "$base/addons/")
            .replace(cdnThreeBareRegex) { m -> "${m.groupValues[1]}three${m.groupValues[1]}" }
            .replace(cdnReactRegex) { m -> "${m.groupValues[1]}react${m.groupValues[1]}" }
            .replace(cdnReactDomClientRegex) { m -> "${m.groupValues[1]}react-dom/client${m.groupValues[1]}" }
            .replace(cdnR3fRegex) { m -> "${m.groupValues[1]}@react-three/fiber${m.groupValues[1]}" }
            .replace(cdnDreiRegex) { m -> "${m.groupValues[1]}@react-three/drei${m.groupValues[1]}" }
            .replace(cdnCannonRegex) { m -> "${m.groupValues[1]}cannon-es${m.groupValues[1]}" }
            .replace(cdnRapierRegex) { m -> "${m.groupValues[1]}@dimforge/rapier3d-compat${m.groupValues[1]}" }
    }

    fun generateScriptHostHtml(scriptRelPath: String, title: String): String {
        val safePath = "./" + scriptRelPath.trimStart('/')
        return """
        <!DOCTYPE html>
        <html lang="en">
        <head>
          <meta charset="UTF-8" />
          <meta name="viewport" content="width=device-width, initial-scale=1.0, user-scalable=no" />
          <title>$title</title>
          <style>
            html, body { margin: 0; padding: 0; width: 100%; height: 100%; overflow: hidden; background: #141619; }
            canvas { display: block; width: 100%; height: 100%; touch-action: none; }
          </style>
        </head>
        <body>
          <script type="module" src="$safePath"></script>
        </body>
        </html>
        """.trimIndent()
    }

    fun generateReactJsxHostHtml(jsxRelPath: String, title: String): String {
        val safePath = "./" + jsxRelPath.trimStart('/')
        return """
        <!DOCTYPE html>
        <html lang="en">
        <head>
          <meta charset="UTF-8" />
          <meta name="viewport" content="width=device-width, initial-scale=1.0, user-scalable=no" />
          <title>$title</title>
          <style>
            html, body, #root { margin: 0; padding: 0; width: 100%; height: 100%; overflow: hidden; background: #141619; }
            canvas { display: block; width: 100%; height: 100%; touch-action: none; }
          </style>
        </head>
        <body>
          <div id="root"></div>
          <script type="module">
            import { loadJsxEntry } from "$SAME_ORIGIN_LIBS_PREFIX/runtime/r3f_jsx_loader.js";
            loadJsxEntry(${quoteJsString(safePath)}, true);
          </script>
        </body>
        </html>
        """.trimIndent()
    }

    fun mimeTypeForPath(path: String): String {
        val ext = path.substringAfterLast('.', "").lowercase()
        return when (ext) {
            "html", "htm" -> "text/html"
            "js", "mjs", "jsx", "ts", "tsx" -> "application/javascript"
            "css" -> "text/css"
            "json", "gltf" -> "application/json"
            "glb" -> "model/gltf-binary"
            "wasm" -> "application/wasm"
            "png" -> "image/png"
            "jpg", "jpeg" -> "image/jpeg"
            "webp" -> "image/webp"
            "svg" -> "image/svg+xml"
            "gif" -> "image/gif"
            "hdr", "exr" -> "application/octet-stream"
            "ktx2" -> "image/ktx2"
            "obj", "mtl", "ply", "dae", "glsl", "vert", "frag", "txt" -> "text/plain"
            "fbx", "stl", "bin" -> "application/octet-stream"
            "mp3" -> "audio/mpeg"
            "wav" -> "audio/wav"
            "ogg" -> "audio/ogg"
            "ttf" -> "font/ttf"
            "otf" -> "font/otf"
            "woff" -> "font/woff"
            "woff2" -> "font/woff2"
            else -> "application/octet-stream"
        }
    }
}
