package app.library

import android.annotation.SuppressLint
import android.content.Context
import android.net.Uri
import android.text.TextUtils
import android.view.ContextThemeWrapper
import android.view.View
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewFeature
import app.scpdossier.library.R
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.ByteArrayInputStream
import java.io.InputStream

// A page of the site: what it is made of, and the one view that shows it. The app answers every request the page makes.

/** What a page asks for. */
class Ask(val url: Uri, val method: String, val headers: Map<String, String>)

/** The answer: [type] of the file, its text [encoding] when it has one, and the file itself. */
class Reply(val type: String, val encoding: String?, val code: Int, val reason: String, val headers: Map<String, String>, val body: InputStream)

/** A line under the title of an article: its mark and words. */
class PageNote(val mark: Mark, val text: String)

/** An article, its [body] ready in HTML. [agent] is how the app names itself; [answer] runs on a background thread, null leaves the request to the network. */
class SitePage(val address: String, val title: String, val body: String, val agent: String, val note: PageNote? = null, val answer: (Ask) -> Reply?)

/** What the script of the page reports. Called on a background thread, but for [link] and [loaded]. */
internal interface PageEvents {
    fun shown() {}
    fun tap() {}
    fun end() {}
    fun moved(place: String) {}
    fun link(uri: Uri) {}
    fun loaded() {}
    /** Colour of the page itself, for the strips above and below it. */
    fun paper(argb: Int) {}
}

@SuppressLint("SetJavaScriptEnabled", "ViewConstructor")
internal class PageView(context: Context, private val page: SitePage, private val dark: Boolean, private val siteStyle: Boolean, private val events: PageEvents) :
    WebView(ContextThemeWrapper(context, if (dark) R.style.ArticleDark else R.style.ArticleLight)) {

    init {
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        settings.userAgentString = page.agent
        settings.useWideViewPort = true
        settings.mediaPlaybackRequiresUserGesture = true
        // Pictures with an http address reach SitePage.answer, which asks for them over https.
        settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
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
        @JavascriptInterface fun back(r: Int, g: Int, b: Int) = events.paper(android.graphics.Color.rgb(r, g, b))
        @JavascriptInterface fun pos(json: String) = events.moved(json)
    }

    private var html = ""

    /** [top] is the height of the bar over the page, in dp. */
    fun open(place: String?, anchor: String? = null, top: Int = 0) {
        html = document(context, page, siteStyle, place, top, dark)
        loadUrl(page.address + (anchor?.let { "#$it" } ?: ""))
    }

    private inner class Client : WebViewClient() {
        override fun shouldInterceptRequest(v: WebView, r: WebResourceRequest): WebResourceResponse? {
            if (r.url.scheme != "http" && r.url.scheme != "https") return null
            if (r.isForMainFrame) return WebResourceResponse("text/html", "utf-8", 200, "OK", mapOf("Access-Control-Allow-Origin" to "*"), ByteArrayInputStream(html.toByteArray()))
            return page.answer(Ask(r.url, r.method, r.requestHeaders))?.run { WebResourceResponse(type, encoding, code, reason, headers, body) }
        }

        override fun shouldOverrideUrlLoading(v: WebView, r: WebResourceRequest): Boolean {
            // Frames may show a player from another site; everything else is a link.
            if (!r.isForMainFrame && !r.hasGesture()) return false
            events.link(r.url)
            return true
        }
        override fun onPageFinished(v: WebView, url: String) = events.loaded()
        override fun onRenderProcessGone(v: WebView, d: RenderProcessGoneDetail): Boolean = true
    }
}

/** Loads a page without showing it, so that it asks for all its pictures and styles. False when it did not finish in time. */
suspend fun Context.loadUnseen(page: SitePage): Boolean = withContext(Dispatchers.Main) {
    val done = CompletableDeferred<Unit>()
    val view = PageView(this@loadUnseen, page, dark = false, siteStyle = true, object : PageEvents { override fun loaded() { done.complete(Unit) } })
    val m = resources.displayMetrics
    fun whole(px: Int) = View.MeasureSpec.makeMeasureSpec(px, View.MeasureSpec.EXACTLY)
    view.measure(whole(m.widthPixels), whole(m.heightPixels))
    view.layout(0, 0, m.widthPixels, m.heightPixels)
    try {
        view.open(null)
        val finished = withTimeoutOrNull(90_000) { done.await() } != null
        if (finished) delay(1500)
        finished
    } finally { view.destroy() }
}

private fun document(c: Context, p: SitePage, siteStyle: Boolean, place: String?, top: Int, dark: Boolean): String {
    fun asset(n: String) = c.assets.open(n).bufferedReader().use { it.readText() }
    val title = TextUtils.htmlEncode(p.title)
    val saved = place?.replace("<", "\\u003c") ?: "null"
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
<script>window.savedPosition=$saved;window.darkPage=${dark && !siteStyle};</script>
<script defer src="/-/static/app.js"></script></head>
<body id="html-body"><div id="container-wrap-wrap"><div id="container-wrap"><div id="container"><div id="content-wrap"><div id="main-content">
<div id="page-title">$title</div>${p.note?.let { "<div class=\"app-note\"><i style=\"background:${it.mark.css(dark)}\"></i>${TextUtils.htmlEncode(it.text)}</div>" }.orEmpty()}<div id="page-content">${p.body}</div>
</div></div></div></div></div><style>$css</style><script>${asset("reader.js")}</script></body></html>"""
}
