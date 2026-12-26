package app.scpdossier.ui

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.view.ContextThemeWrapper
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewFeature
import app.scpdossier.R
import app.scpdossier.data.Page
import app.scpdossier.data.Pages
import app.scpdossier.data.SITE
import app.scpdossier.data.USER_AGENT

/** What the page script reports. Called on a background thread. */
interface ArticleEvents {
    fun shown() {}
    fun tap() {}
    fun end() {}
    fun position(json: String) {}
    fun link(uri: Uri) {}
    fun loaded() {}
    /** Colour of the page itself, for the strips above and below it. */
    fun background(color: Int) {}
}

@SuppressLint("SetJavaScriptEnabled", "ViewConstructor")
class ArticleView(
    context: Context, private val pages: Pages, private val page: Page,
    private val dark: Boolean, private val siteStyle: Boolean, private val events: ArticleEvents,
    /** Line under the title: class and rating. */
    private val note: Pair<String, String>? = null,
) : WebView(ContextThemeWrapper(context, if (dark) R.style.ArticleDark else R.style.ArticleLight)) {

    init {
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        settings.userAgentString = USER_AGENT
        settings.useWideViewPort = true
        settings.mediaPlaybackRequiresUserGesture = true
        // Pictures with an http address reach Pages.intercept, which asks for them over https.
        settings.mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
        settings.allowFileAccess = false
        settings.allowContentAccess = false
        settings.setSupportMultipleWindows(false)
        if (WebViewFeature.isFeatureSupported(WebViewFeature.ALGORITHMIC_DARKENING))
            WebSettingsCompat.setAlgorithmicDarkeningAllowed(settings, dark && !siteStyle)
        isVerticalScrollBarEnabled = false
        isHorizontalScrollBarEnabled = false
        overScrollMode = OVER_SCROLL_NEVER
        addJavascriptInterface(Bridge(), "App")
        webViewClient = Client()
    }

    private inner class Bridge {
        @JavascriptInterface fun shown() = events.shown()
        @JavascriptInterface fun tap() = events.tap()
        @JavascriptInterface fun end() = events.end()
        @JavascriptInterface fun back(r: Int, g: Int, b: Int) = events.background(android.graphics.Color.rgb(r, g, b))
        @JavascriptInterface fun pos(json: String) = events.position(json)
    }

    private var html = ""

    /** [top] is the height of the bar over the page, in dp. */
    fun open(position: String?, anchor: String? = null, top: Int = 0) {
        html = document(context, page, siteStyle, position, note, top, dark && !siteStyle)
        loadUrl("$SITE/${page.id}" + (anchor?.let { "#$it" } ?: ""))
    }

    private inner class Client : WebViewClient() {
        override fun shouldInterceptRequest(v: WebView, r: WebResourceRequest): WebResourceResponse? =
            pages.intercept(page, html, r)

        override fun shouldOverrideUrlLoading(v: WebView, r: WebResourceRequest): Boolean {
            // Frames may show a player from another site; everything else is a link.
            if (!r.isForMainFrame && !r.hasGesture()) return false
            events.link(r.url)
            return true
        }
        override fun onPageFinished(v: WebView, url: String) = events.loaded()
        override fun onRenderProcessGone(v: WebView, d: android.webkit.RenderProcessGoneDetail): Boolean = true
    }
}

fun openInBrowser(c: Context, uri: Uri) {
    if (uri.scheme !in setOf("http", "https", "mailto")) return
    val i = Intent(Intent.ACTION_VIEW, uri).addCategory(Intent.CATEGORY_BROWSABLE).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { c.startActivity(i) }
}

private fun document(c: Context, p: Page, siteStyle: Boolean, position: String?, note: Pair<String, String>?, top: Int, dark: Boolean): String {
    fun asset(n: String) = c.assets.open(n).bufferedReader().use { it.readText() }
    val title = android.text.TextUtils.htmlEncode(p.title)
    val saved = position?.replace("<", "\\u003c") ?: "null"
    val css = asset("reader.css")
    return """<!DOCTYPE html>
<html lang="ru" class="${if (siteStyle) "site" else "app"}" style="--app-bar:${top}px"><head><meta charset="UTF-8">
<meta name="viewport" content="width=device-width, initial-scale=1.0"><title>$title</title>
<link rel="stylesheet" href="/-/static/fontawesome/css/all.min.css">
<link rel="stylesheet" href="/-/static/wikidot-base.css">
<link rel="stylesheet" href="/-/static/scp-base.css">
<link rel="stylesheet" href="/-/static/app.css">
<style>$css</style>
<style>body{background:#fff none}div#container-wrap{background:none}body,html{background-image:none!important}
/* The site sets 11.5px for phones. Styles inside an article come later and still win. */
body,#page-content{font-size:16px}</style>
<script>window.savedPosition=$saved;window.darkPage=$dark;</script>
<script defer src="/-/static/app.js"></script></head>
<body id="html-body"><div id="container-wrap-wrap"><div id="container-wrap"><div id="container"><div id="content-wrap"><div id="main-content">
<div id="page-title">$title</div>${note?.let { (color, text) -> "<div class=\"app-note\"><i style=\"background:$color\"></i>${android.text.TextUtils.htmlEncode(text)}</div>" }.orEmpty()}<div id="page-content">${p.body}</div>
</div></div></div></div></div><style>$css</style><script>${asset("reader.js")}</script></body></html>"""
}
