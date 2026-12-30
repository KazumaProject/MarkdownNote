package com.kazumaproject.markdownnote.ui.components

import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import com.kazumaproject.markdownnote.other.VerticalMarkdownHtmlBuilder
import com.kazumaproject.markdownnote.other.VerticalStyleConfig

/**
 * Isolated Javascript bridge with explicit clear() so detached WebViews can never retain
 * Compose lambdas, Activity references, or ViewModels.
 */
interface BridgeMainDispatcher {
    fun post(action: () -> Unit)
    fun clear()
}

private class AndroidBridgeMainDispatcher : BridgeMainDispatcher {
    private val mainHandler = Handler(Looper.getMainLooper())

    override fun post(action: () -> Unit) {
        mainHandler.post(action)
    }

    override fun clear() {
        mainHandler.removeCallbacksAndMessages(null)
    }
}

class VerticalWebBridge(
    private val mainDispatcher: BridgeMainDispatcher = AndroidBridgeMainDispatcher()
) {
    @Volatile
    private var cleared = false

    @Volatile
    var onToggleTask: ((Int) -> Unit)? = null

    @Volatile
    var onOpenUrl: ((String) -> Unit)? = null

    @JavascriptInterface
    fun onToggleTask(lineIndex: Int) {
        if (cleared || lineIndex < 0) return
        val callback = onToggleTask ?: return
        mainDispatcher.post {
            if (!cleared) callback(lineIndex)
        }
    }

    @JavascriptInterface
    fun onOpenUrl(url: String) {
        if (cleared) return
        if (!url.startsWith("https://", ignoreCase = true) &&
            !url.startsWith("http://", ignoreCase = true)
        ) return
        val callback = onOpenUrl ?: return
        mainDispatcher.post {
            if (!cleared) callback(url)
        }
    }

    fun clear() {
        cleared = true
        onToggleTask = null
        onOpenUrl = null
        mainDispatcher.clear()
    }
}

private class VerticalWebViewState(
    val bridge: VerticalWebBridge,
    var lastStyle: VerticalStyleConfig? = null,
    var lastMarkdown: String? = null,
    var documentLoaded: Boolean = false,
    var loadInFlight: Boolean = false,
    var pendingMarkdown: String? = null,
    var pendingPreserveScroll: Boolean = true,
    var released: Boolean = false
)

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun VerticalMarkdownWebView(
    markdown: String,
    style: VerticalStyleConfig,
    modifier: Modifier = Modifier,
    preserveScrollOnEdit: Boolean = true,
    onToggleTaskLine: ((Int) -> Unit)? = null
) {
    val latestToggle = rememberUpdatedState(onToggleTaskLine)
    val stateHolder = remember { VerticalWebViewState(VerticalWebBridge()) }

    fun pushFragment(webView: WebView, md: String, preserve: Boolean) {
        val fragment = VerticalMarkdownHtmlBuilder.buildFragment(md)
        val quoted = VerticalMarkdownHtmlBuilder.quoteForJavaScript(fragment)
        val keep = if (preserve) "true" else "false"
        webView.evaluateJavascript("window.__updateContent && window.__updateContent($quoted, $keep);", null)
    }

    AndroidView(
        modifier = modifier,
        factory = { context ->
            WebView(context).apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
                setBackgroundColor(AndroidColor.TRANSPARENT)
                isVerticalScrollBarEnabled = false
                isHorizontalScrollBarEnabled = true
                settings.apply {
                    javaScriptEnabled = true
                    allowFileAccess = false
                    allowContentAccess = false
                    domStorageEnabled = false
                    @Suppress("DEPRECATION")
                    databaseEnabled = false
                    setSupportZoom(false)
                    builtInZoomControls = false
                    displayZoomControls = false
                }
                addJavascriptInterface(stateHolder.bridge, "VerticalBridge")
                webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(
                        view: WebView?,
                        request: WebResourceRequest?
                    ): Boolean {
                        val uri = request?.url ?: return true
                        val scheme = uri.scheme.orEmpty()
                        if (scheme.equals("http", true) || scheme.equals("https", true)) {
                            runCatching {
                                val intent = Intent(Intent.ACTION_VIEW, uri).apply {
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                }
                                context.startActivity(intent)
                            }
                        }
                        return true
                    }

                    override fun onPageFinished(view: WebView?, url: String?) {
                        // loadDataWithBaseURL(null, ...) reports url == "about:blank", so gate on
                        // released + loadInFlight instead of URL equality.
                        if (stateHolder.released || !stateHolder.loadInFlight) return
                        stateHolder.loadInFlight = false
                        stateHolder.documentLoaded = true
                        val pending = stateHolder.pendingMarkdown
                        if (pending != null && view != null) {
                            stateHolder.pendingMarkdown = null
                            stateHolder.lastMarkdown = pending
                            pushFragment(view, pending, stateHolder.pendingPreserveScroll)
                        }
                    }
                }
                stateHolder.bridge.onOpenUrl = { url ->
                    if (!stateHolder.released) {
                        runCatching {
                            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                            context.startActivity(intent)
                        }
                    }
                }
            }
        },
        update = { webView ->
            if (stateHolder.released) return@AndroidView
            stateHolder.bridge.onToggleTask = { lineIndex ->
                if (!stateHolder.released) {
                    latestToggle.value?.invoke(lineIndex)
                }
            }

            if (stateHolder.lastStyle != style || (!stateHolder.documentLoaded && !stateHolder.loadInFlight)) {
                stateHolder.lastStyle = style
                stateHolder.lastMarkdown = markdown
                stateHolder.pendingMarkdown = null
                stateHolder.documentLoaded = false
                stateHolder.loadInFlight = false
                webView.stopLoading()
                stateHolder.loadInFlight = true
                val html = VerticalMarkdownHtmlBuilder.buildDocument(markdown, style)
                webView.loadDataWithBaseURL(null, html, "text/html", "UTF-8", null)
            } else if (stateHolder.loadInFlight) {
                if (stateHolder.lastMarkdown != markdown) {
                    stateHolder.pendingMarkdown = markdown
                    stateHolder.pendingPreserveScroll = preserveScrollOnEdit
                }
            } else if (stateHolder.lastMarkdown != markdown) {
                stateHolder.lastMarkdown = markdown
                pushFragment(webView, markdown, preserveScrollOnEdit)
            }
        },
        onRelease = { webView ->
            stateHolder.released = true
            stateHolder.bridge.clear()
            stateHolder.lastStyle = null
            stateHolder.lastMarkdown = null
            stateHolder.pendingMarkdown = null
            stateHolder.documentLoaded = false
            stateHolder.loadInFlight = false
            runCatching {
                webView.stopLoading()
                webView.onPause()
                webView.removeJavascriptInterface("VerticalBridge")
                webView.webViewClient = WebViewClient()
                webView.loadUrl("about:blank")
                (webView.parent as? ViewGroup)?.removeView(webView)
                webView.clearHistory()
                webView.removeAllViews()
                webView.destroy()
            }
        }
    )
}
