package app.scpdossier.data

import android.content.Context
import android.net.Uri
import android.util.Log
import android.webkit.MimeTypeMap
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.security.MessageDigest

class NoSuchPage : IOException()
class NotSaved : IOException()

/** An article ready to be shown. */
class Page(
    val id: String,
    val title: String,
    val body: String,
    val frames: Map<String, String>,
    val authors: List<String>,
    val redirect: String?,
    /** For an article in parts: which one this is and how many there are. */
    val part: Int = 0,
    val parts: Int = 1,
    /** Page and text of the part: its own files lie at its own address. */
    val fragment: Pair<String, String>? = null,
)

private const val DAY = 86_400_000L

/** Downloads articles one at a time and keeps everything they need for offline reading. */
class Pages(context: Context, private val dao: Dao, private val titleOf: (String) -> Article?, private val everything: () -> Collection<Article>) {
    private val dir = File(context.filesDir, "blobs").apply { mkdirs() }

    private fun file(key: String): File {
        val sha = MessageDigest.getInstance("SHA-1").digest(key.toByteArray())
        return File(dir, sha.joinToString("") { "%02x".format(it) })
    }

    private suspend fun save(key: String, mime: String, bytes: ByteArray, stamp: String?) {
        val tmp = File.createTempFile("new", null, dir)
        tmp.writeBytes(bytes)
        if (!tmp.renameTo(file(key))) throw IOException("Не удалось сохранить файл")
        dao.put(BlobRow(key, mime, System.currentTimeMillis(), stamp))
    }

    private suspend fun saved(key: String): Pair<BlobRow, ByteArray>? {
        val row = dao.blob(key) ?: return null
        val f = file(key)
        return if (f.exists()) row to f.readBytes() else null
    }

    /** Page source as the API returns it; null when there is no such page. */
    private suspend fun source(id: String, owner: String, stamp: String?, maxAge: Long): JSONObject? {
        val key = "src:$id"
        dao.put(PageBlobRow(owner, key))
        val old = saved(key)
        val fresh = old != null && when {
            stamp != null -> old.first.stamp == stamp
            else -> System.currentTimeMillis() - old.first.savedAt < maxAge
        }
        if (!fresh) {
            try {
                val bytes = Net.get("$SITE/api/articles/" + Uri.encode(id, ":")).use { it.body.bytes() }
                val json = JSONObject(String(bytes))
                save(key, "application/json", bytes, stamp)
                return json
            } catch (e: HttpCode) {
                if (e.code == 404) { save(key, "none", ByteArray(0), stamp); return null }
                if (old == null) throw e
            } catch (e: IOException) {
                if (old == null) throw NotSaved()
            }
        }
        return if (old!!.first.mime == "none") null else JSONObject(String(old.second))
    }

    /** [part] chooses a part of an article in parts, [whole] saves the text of all of them. */
    suspend fun load(id: String, part: Int = 0, whole: Boolean = false): Page = withContext(Dispatchers.IO) {
        val src = source(id, id, titleOf(id)?.let { updated[id] }, DAY) ?: throw NoSuchPage()
        val title = src.optString("title", id)
        var raw = src.getString("source")
        var number = 0; var parts = 1; var fragment: Pair<String, String>? = null
        Fragments.order(raw)?.let { order ->
            val kids = src.optJSONArray("children") ?: JSONArray()
            val ids = Fragments.sort(List(kids.length()) { kids.getString(it) }, order) { created[it] }
            if (ids.isEmpty()) return@let
            if (whole) for (i in ids) source(i, id, null, 7 * DAY)
            val chosen = if (order == Fragments.Order.Random) ids.random() else { number = part.coerceIn(ids.indices); parts = ids.size; ids[number] }
            val piece = source(chosen, id, null, 7 * DAY)
            fragment = chosen to piece?.getString("source").orEmpty()
            raw = Fragments.fill(raw, piece?.optString("title").orEmpty(), piece?.getString("source").orEmpty())
        }
        val text = lists(raw)
        val includes = JSONObject()
        val input = JSONObject()
            .put("page", id).put("title", title).put("source", text)
            .put("tags", src.optJSONArray("tags") ?: JSONArray())
            .put("vars", JSONObject().put("title", title).put("fullname", id).put("name", id.substringAfter(':')).put("link", "$SITE/$id"))
        var out: JSONObject
        var rounds = 0
        while (true) {
            input.put("includes", includes).put("titles", titles(text, includes))
            out = JSONObject(String(Ftml.render(input.toString().toByteArray())))
            if (out.has("error")) throw IOException("Статья не разобралась: ${out.getString("error")}")
            val missing = out.getJSONArray("missing")
            if (missing.length() == 0 || rounds++ > 25) break
            for (i in 0 until missing.length()) {
                val name = missing.getString(i)
                val inc = source(name, id, null, 7 * DAY)
                includes.put(name, inc?.getString("source")?.let(::lists) ?: JSONObject.NULL)
            }
        }
        val frames = out.getJSONObject("html")
        val authors = src.optJSONArray("authors") ?: JSONArray()
        Page(
            id, title, out.getString("body"),
            frames.keys().asSequence().associateWith { frames.getString(it) },
            List(authors.length()) { authors.getJSONObject(it).optString("name") }.filter { it.isNotEmpty() },
            out.optString("redirect").takeIf { !out.isNull("redirect") && it.isNotEmpty() },
            number, parts, fragment,
        )
    }

    private fun lists(source: String) = ListPages.expand(source, everything())

    /** Catalog's updatedAt for each page: a saved copy with the same stamp needs no request. */
    @Volatile var updated: Map<String, String> = emptyMap()
    @Volatile var created: Map<String, String> = emptyMap()

    /** Titles for links without their own text: [[[scp-173]]] and [[[scp-173|]]]. */
    private fun titles(text: String, includes: JSONObject): JSONObject {
        val r = JSONObject()
        val all = sequenceOf(text) + includes.keys().asSequence().filter { !includes.isNull(it) }.map { includes.getString(it) }
        for (t in all) for (m in linkRegex.findAll(t)) {
            val name = m.groupValues[1].trim().lowercase().replace(' ', '-')
            titleOf(name)?.let { a -> r.put(name, if (a.number != null) "SCP-${a.number} - ${a.name}" else a.name) }
        }
        return r
    }
    private val linkRegex = Regex("\\[\\[\\[([^|\\]#]+)\\|?]]]")

    suspend fun markReady(id: String) = dao.put(PageBlobRow(id, "ready:$id"))

    /** Serves every request of the article page: saved copy first, then the network. */
    fun intercept(page: Page, html: String, r: WebResourceRequest): WebResourceResponse? {
        val url = r.url
        if (url.scheme != "http" && url.scheme != "https") return null
        val host = url.host.orEmpty()
        val path = url.path.orEmpty()
        if (r.isForMainFrame) return ok("text/html", html.toByteArray())
        if (host.endsWith("googletagmanager.com") || host.endsWith("google-analytics.com")) return empty(204)
        val ours = host in SITE_HOSTS
        if (ours && path.startsWith("/local--html/")) {
            val (hash, id) = path.substringAfterLast('/').let { it.substringBefore('-') to it.substringAfter('-') }
            page.frames[hash]?.let { return ok("text/html", (frameScript(id) + it).toByteArray()) }
        }
        val own = page.fragment?.takeIf { (_, text) -> ours && path.startsWith("/local--files/${page.id}/") && text.contains(path.substringAfterLast('/')) }?.first
        val target = when {
            own != null -> "$MEDIA/local--files/$own/" + url.encodedPath.orEmpty().substringAfterLast('/')
            ours && path.startsWith("/local--") -> MEDIA + url.encodedPath + (url.encodedQuery?.let { "?$it" } ?: "")
            ours && path.startsWith("/-/static/") -> SITE + url.encodedPath
            ours -> return empty(404)
            r.method != "GET" || r.requestHeaders.keys.any { it.equals("Range", true) } -> return null
            r.requestHeaders["Accept"]?.startsWith("text/html") == true -> return null
            else -> "https://$host" + url.encodedPath + (url.encodedQuery?.let { "?$it" } ?: "")
        }
        if (r.requestHeaders.keys.any { it.equals("Range", true) } && ours) return ranged(target)
        return runBlocking { resource(page.id, target) }
    }

    /** Sound and video are streamed and not kept. */
    private fun ranged(url: String): WebResourceResponse? = try {
        val r = Net.get(url)
        WebResourceResponse(mime(url, r.header("content-type")), null, 200, "OK", CORS, r.body.byteStream())
    } catch (e: IOException) { empty(504) }

    private suspend fun resource(page: String, url: String): WebResourceResponse {
        val old = saved(url)
        val stale = old != null && "/-/static/" in url && System.currentTimeMillis() - old.first.savedAt > 7 * DAY
        if (old != null && !stale) {
            dao.put(PageBlobRow(page, url))
            return ok(old.first.mime, old.second)
        }
        return try {
            val (mime, bytes) = Net.get(url).use { mime(url, it.header("content-type")) to it.body.bytes() }
            save(url, mime, bytes, null)
            dao.put(PageBlobRow(page, url))
            ok(mime, bytes)
        } catch (e: IOException) {
            Log.w("Pages", "$url: $e")
            old?.let { ok(it.first.mime, it.second) } ?: empty((e as? HttpCode)?.code ?: 504)
        }
    }

    private fun mime(url: String, header: String?) = header?.substringBefore(';')?.trim()?.takeIf { it.isNotEmpty() }
        ?: MimeTypeMap.getSingleton().getMimeTypeFromExtension(url.substringBefore('?').substringAfterLast('.')) ?: "application/octet-stream"

    private fun ok(mime: String, bytes: ByteArray): WebResourceResponse {
        val text = mime.startsWith("text/") || "javascript" in mime || "json" in mime
        return WebResourceResponse(mime, if (text) "utf-8" else null, 200, "OK", CORS, ByteArrayInputStream(bytes))
    }

    private fun empty(code: Int) =
        WebResourceResponse("text/plain", "utf-8", code, "None", CORS, ByteArrayInputStream(ByteArray(0)))

    /** A restored backup knows about saved articles but has no files of them. */
    suspend fun forgetLost() = withContext(Dispatchers.IO) {
        for (id in dao.readyPages()) if (!file("src:$id").exists()) {
            dao.forgetPage(id)
            if (dao.state(id)?.downloadedAt != null) dao.edit(id) { it.copy(downloadedAt = null) }
        }
    }

    suspend fun cacheSize(): Long = withContext(Dispatchers.IO) {
        val keep = dao.keptKeys().toSet()
        dao.blobKeys().filter { it !in keep }.sumOf { file(it).length() }
    }

    suspend fun clearCache() = withContext(Dispatchers.IO) {
        dao.forgetPages()
        val keep = dao.keptKeys().toSet()
        dao.blobKeys().filter { it !in keep }.forEach { file(it).delete(); dao.deleteBlob(it) }
    }

    companion object {
        private val CORS = mapOf("Access-Control-Allow-Origin" to "*")
        val SITE_HOSTS = setOf(
            "scpfoundation.net", "www.scpfoundation.net", "files.scpfoundation.net",
            "scpfoundation.ru", "www.scpfoundation.ru", "scp-ru.wikidot.com", "scp-ru.wdfiles.com",
        )

        /** Number of the part in an address like /scp-6000/offset/2. */
        fun part(u: Uri): Int? = u.pathSegments.filter { it.isNotEmpty() }.let { if (it.size == 3 && it[1] == "offset") it[2].toIntOrNull() else null }

        /** Page id when the address leads to an article, null when it must open in the browser. */
        fun articleId(u: Uri): String? {
            if (u.host !in SITE_HOSTS || u.query != null) return null
            val p = u.pathSegments.filter { it.isNotEmpty() }
            if (p.isEmpty() || (p.size > 1 && p[1] != "noredirect" && part(u) == null)) return null
            val id = p[0].lowercase()
            if (id == "-" || id == "api" || id.startsWith("local--") || id.startsWith("forum") || id.startsWith("system:")) return null
            return id
        }

        /** Tells the article how tall an embedded frame is (site: renderer/html.py). */
        private fun frameScript(id: String) = """
            <script>(function(){let last=0;function f(){const b=document.body,h=document.documentElement;
            const height=Math.max(b&&b.scrollHeight,b&&b.offsetHeight,h.offsetHeight,b&&b.getBoundingClientRect().height);
            requestAnimationFrame(f);if(last!==height){parent.postMessage({type:'iframe-change-height',payload:{height,id:${JSONObject.quote(id)}}},'*');last=height;}}f();})();</script>
            <style>html,body{margin:0;padding:0;overflow-y:hidden;max-width:100%}img{max-width:100%;height:auto}</style>
        """.trimIndent()
    }
}
