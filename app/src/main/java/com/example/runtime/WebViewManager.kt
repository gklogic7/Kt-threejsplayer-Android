package com.example.runtime

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.view.View
import android.view.ViewGroup
import android.webkit.ConsoleMessage
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient

class WebViewManager(
    private val projectServer: ProjectServer,
    private val runtimeBridge: RuntimeBridge,
    private val onConsoleFallback: (ConsoleEntry) -> Unit
) {
    @SuppressLint("SetJavaScriptEnabled")
    fun createSandboxedWebView(context: Context): WebView {
        return WebView(context).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            setBackgroundColor(Color.parseColor("#141619"))
            setLayerType(View.LAYER_TYPE_HARDWARE, null)
            isFocusable = true
            isFocusableInTouchMode = true

            settings.apply {
                javaScriptEnabled = true
                // Strict offline & file-isolation sandboxing
                allowFileAccess = false
                allowContentAccess = false
                @Suppress("DEPRECATION")
                allowFileAccessFromFileURLs = false
                @Suppress("DEPRECATION")
                allowUniversalAccessFromFileURLs = false
                // Allow local in-sandbox DOM storage used safely by React/Three utilities
                domStorageEnabled = true
                databaseEnabled = false
                setGeolocationEnabled(false)
                mediaPlaybackRequiresUserGesture = false
                mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                cacheMode = WebSettings.LOAD_NO_CACHE
                useWideViewPort = true
                loadWithOverviewMode = true
                builtInZoomControls = false
                displayZoomControls = false
            }

            // Controlled bridge exposing ONLY allowlisted postMessage(json)
            addJavascriptInterface(runtimeBridge, "__ThreeStudioNative__")
            runtimeBridge.attach(this)

            webViewClient = object : WebViewClient() {
                override fun shouldInterceptRequest(
                    view: WebView?,
                    request: WebResourceRequest?
                ): WebResourceResponse? {
                    if (request == null) return null
                    return projectServer.intercept(request)
                }

                override fun shouldOverrideUrlLoading(
                    view: WebView?,
                    request: WebResourceRequest?
                ): Boolean {
                    val scheme = request?.url?.scheme?.lowercase() ?: ""
                    if (scheme == "about" || scheme == "blob" || scheme == "data") return false
                    val host = request?.url?.host?.lowercase() ?: ""
                    // Keep navigation strictly confined to the virtual project host
                    return host != ModuleResolver.PROJECT_HOST
                }

                override fun onReceivedError(
                    view: WebView?,
                    request: WebResourceRequest?,
                    error: WebResourceError?
                ) {
                    if (request?.isForMainFrame == true) {
                        onConsoleFallback(
                            ConsoleEntry(
                                level = ConsoleLevel.ERROR,
                                message = "WebView load error (${error?.errorCode}): ${error?.description}",
                                source = request.url?.toString() ?: ""
                            )
                        )
                    }
                }

                override fun onReceivedHttpError(
                    view: WebView?,
                    request: WebResourceRequest?,
                    errorResponse: WebResourceResponse?
                ) {
                    val code = errorResponse?.statusCode ?: 0
                    if (code >= 400 && code != 403) {
                        onConsoleFallback(
                            ConsoleEntry(
                                level = ConsoleLevel.WARN,
                                message = "HTTP $code loading ${request?.url}",
                                source = "WebView"
                            )
                        )
                    }
                }
            }

            webChromeClient = object : WebChromeClient() {
                override fun onConsoleMessage(consoleMessage: ConsoleMessage?): Boolean {
                    if (consoleMessage != null) {
                        val level = when (consoleMessage.messageLevel()) {
                            ConsoleMessage.MessageLevel.ERROR -> ConsoleLevel.ERROR
                            ConsoleMessage.MessageLevel.WARNING -> ConsoleLevel.WARN
                            ConsoleMessage.MessageLevel.TIP -> ConsoleLevel.INFO
                            else -> ConsoleLevel.LOG
                        }
                        if (level == ConsoleLevel.ERROR || level == ConsoleLevel.WARN) {
                            onConsoleFallback(
                                ConsoleEntry(
                                    level = level,
                                    message = consoleMessage.message() ?: "",
                                    source = "${consoleMessage.sourceId()}:${consoleMessage.lineNumber()}"
                                )
                            )
                        }
                    }
                    return true
                }
            }
        }
    }

    fun loadProject(webView: WebView, project: ActiveRuntimeProject, reloadToken: Int = 0) {
        projectServer.setProject(project)
        val url = ProjectServer.entryUrlForProject(project, reloadToken)
        webView.stopLoading()
        webView.clearCache(true)
        webView.loadUrl(url)
    }

    fun suspend(webView: WebView?) {
        webView?.onPause()
        webView?.pauseTimers()
    }

    fun resume(webView: WebView?) {
        webView?.resumeTimers()
        webView?.onResume()
    }

    fun release(webView: WebView?) {
        runtimeBridge.detach()
        webView?.apply {
            stopLoading()
            removeJavascriptInterface("__ThreeStudioNative__")
            clearCache(true)
            destroy()
        }
    }
}
