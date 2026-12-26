package app.scpdossier

import android.app.Activity
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.PixelCopy
import android.view.WindowManager
import android.widget.FrameLayout
import app.scpdossier.data.Page
import app.scpdossier.ui.ArticleEvents
import app.scpdossier.ui.ArticleView
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import kotlin.coroutines.resume

private const val SCREENS = 6

/** Opens the given articles in both themes and writes what looks broken to check.jsonl. Debug builds only. */
class CheckActivity : Activity() {
    private val scope = MainScope()
    private lateinit var box: FrameLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        box = FrameLayout(this)
        setContentView(box)
        val app = application as App
        val ids = intent.getStringExtra("ids").orEmpty().split(',').filter { it.isNotEmpty() }
        val out = File(filesDir, "check.jsonl").apply { if (!intent.getBooleanExtra("append", false)) delete() }
        scope.launch {
            app.catalog.first { !it?.articles.isNullOrEmpty() }
            for (id in ids) {
                val page = try { app.pages.load(id) } catch (e: java.io.IOException) {
                    out.appendText(JSONObject().put("id", id).put("failed", "$e").toString() + "\n"); delay(3000); continue
                }
                for (dark in listOf(false, true)) out.appendText(check(app, page, dark).put("id", id).put("dark", dark).toString() + "\n")
                delay(3000)
            }
            out.appendText("{\"done\":true}\n")
            Log.i("Check", "done")
        }
    }

    override fun onDestroy() { scope.cancel(); super.onDestroy() }

    private suspend fun check(app: App, page: Page, dark: Boolean): JSONObject {
        val loaded = CompletableDeferred<Unit>()
        val v = ArticleView(this, app.pages, page, dark, siteStyle = !dark, object : ArticleEvents {
            override fun loaded() { loaded.complete(Unit) }
            override fun link(uri: Uri) {}
        })
        v.setBackgroundColor(if (dark) 0xFF121212.toInt() else 0xFFFFFFFF.toInt())
        box.addView(v)
        try {
            v.open(null)
            val inTime = withTimeoutOrNull(40_000) { loaded.await() } != null
            delay(1200)
            val r = JSONObject(v.js(PAGE)).put("inTime", inTime)
            val faint = JSONArray()
            val height = r.getInt("height"); val view = r.getInt("view")
            for (i in 0 until SCREENS) {
                val y = (height - view).coerceAtLeast(0) * i / (SCREENS - 1)
                if (i > 0 && height <= view) break
                val rects = JSONArray(v.js("scrollTo(0,$y);$RECTS"))
                delay(350)
                val shot = shot() ?: continue
                val scale = shot.width / r.getDouble("width")
                for (k in 0 until rects.length()) {
                    val t = rects.getJSONObject(k)
                    val c = contrast(shot, (t.getDouble("x") * scale).toInt(), (t.getDouble("y") * scale).toInt(), (t.getDouble("w") * scale).toInt(), (t.getDouble("h") * scale).toInt())
                    if (c != null && c < 2.2) faint.put(JSONObject().put("text", t.getString("t")).put("contrast", c).put("screen", i).put("y", t.getDouble("y")))
                }
                if (i == 0 || faint.length() > 0 && !File(filesDir, "shots/${name(page.id, dark, i)}").exists() && faint.getJSONObject(faint.length() - 1).getInt("screen") == i) save(shot, name(page.id, dark, i))
            }
            return r.put("faint", faint)
        } finally { box.removeView(v); v.destroy() }
    }

    private fun name(id: String, dark: Boolean, i: Int) = "$id-${if (dark) "dark" else "site"}-$i.jpg"
    private fun save(b: Bitmap, name: String) {
        val small = Bitmap.createScaledBitmap(b, b.width / 2, b.height / 2, true)
        File(filesDir, "shots").apply { mkdirs() }.resolve(name).outputStream().use { small.compress(Bitmap.CompressFormat.JPEG, 80, it) }
    }

    private suspend fun ArticleView.js(code: String): String = suspendCancellableCoroutine { c ->
        evaluateJavascript(code) { c.resume(org.json.JSONTokener(it).nextValue().toString()) }
    }

    private suspend fun shot(): Bitmap? = suspendCancellableCoroutine { c ->
        val b = Bitmap.createBitmap(box.width, box.height, Bitmap.Config.ARGB_8888)
        val at = IntArray(2).also(box::getLocationInWindow)
        PixelCopy.request(window, android.graphics.Rect(at[0], at[1], at[0] + box.width, at[1] + box.height), b, { c.resume(b.takeIf { _ -> it == PixelCopy.SUCCESS }) }, Handler(Looper.getMainLooper()))
    }

    /** Contrast between the lightest and the darkest pixel around a piece of text. */
    private fun contrast(b: Bitmap, x: Int, y: Int, w: Int, h: Int): Double? {
        val x1 = x.coerceIn(0, b.width - 1); val x2 = (x + w).coerceIn(0, b.width); val y1 = y.coerceIn(0, b.height - 1); val y2 = (y + h).coerceIn(0, b.height)
        if (x2 - x1 < 12 || y2 - y1 < 12) return null
        var lo = 1.0; var hi = 0.0
        for (py in y1 until y2 step 2) for (px in x1 until x2 step 2) {
            val l = android.graphics.Color.luminance(b.getPixel(px, py)).toDouble()
            if (l < lo) lo = l; if (l > hi) hi = l
        }
        return Math.round((hi + .05) / (lo + .05) * 100) / 100.0
    }
}

private const val PAGE = """(function(){
const c=document.getElementById('page-content'), t=c.innerText;
const bad=[...c.querySelectorAll('img')].filter(i=>i.complete&&!i.naturalWidth&&i.getClientRects().length).map(i=>i.src.slice(0,160));
const wide=[...c.querySelectorAll('*')].filter(e=>{const r=e.getBoundingClientRect();return r.width>0&&r.right>innerWidth+8&&!e.closest('.app-table,pre,.code')&&getComputedStyle(e).position!=='absolute'}).slice(0,3).map(e=>e.tagName+'.'+e.className+' '+Math.round(e.getBoundingClientRect().right));
const thin=[...c.querySelectorAll('p,td,li')].filter(e=>{const r=e.getBoundingClientRect();return e.innerText.trim().length>40&&r.width>0&&r.width<60}).length;
return JSON.stringify({text:t.trim().length,imgs:c.querySelectorAll('img').length,bad,wide,thin,
 markup:(t.match(/\[\[\/?[a-z][^\]]{0,60}/gi)||[]).slice(0,5),errors:c.querySelectorAll('.error-block').length,siteOnly:c.querySelectorAll('.app-site-only').length,
 height:document.documentElement.scrollHeight,view:innerHeight,width:innerWidth});})()"""

private const val RECTS = """(function(){const o=[],w=document.createTreeWalker(document.getElementById('page-content'),NodeFilter.SHOW_TEXT);let n;
while((n=w.nextNode())&&o.length<60){const s=n.data.replace(/[\s█▇■]+/g,' ').trim();if(s.length<4)continue;const e=n.parentElement,cs=getComputedStyle(e);
if(cs.visibility==='hidden'||+cs.opacity<.3||parseFloat(cs.fontSize)<8)continue;const r=document.createRange();r.selectNodeContents(n);const q=r.getClientRects()[0];
if(!q||q.top<0||q.bottom>innerHeight||q.left<0||q.width<20||q.height<8)continue;
const hit=document.elementFromPoint(q.left+q.width/2,q.top+q.height/2);if(!hit||!(hit===e||e.contains(hit)||hit.contains(e)))continue;
o.push({t:s.slice(0,60),x:q.left,y:q.top,w:Math.min(q.width,innerWidth-q.left),h:q.height});}return JSON.stringify(o);})()"""
