package app.scpdossier.data

import android.util.JsonReader
import app.scpdossier.model.BuildConfig
import android.util.JsonToken
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

const val SITE = "https://scpfoundation.net"
const val MEDIA = "https://files.scpfoundation.net"
/** Sent with every request, so the site can tell what this client is. */
val USER_AGENT = "SCPDossier/${BuildConfig.VERSION_NAME} (Android; +https://github.com/Hinnful/scp-dossier)"

const val PART = "fragment:"

class HttpCode(val code: Int) : IOException("HTTP $code")

object Net {
    val http = OkHttpClient.Builder().connectTimeout(15, TimeUnit.SECONDS).readTimeout(60, TimeUnit.SECONDS).build()

    fun get(url: String): Response {
        val r = http.newCall(Request.Builder().url(url).header("User-Agent", USER_AGENT).build()).execute()
        if (!r.isSuccessful) { r.close(); throw HttpCode(r.code) }
        return r
    }

    /** Streams the catalog and keeps objects, tales and pages about the Foundation. */
    suspend fun catalog(): List<ArticleRow> = runInterruptible(Dispatchers.IO) {
        get("$SITE/api/articles").use { r ->
            val rows = ArrayList<ArticleRow>(7000)
            JsonReader(r.body.charStream()).use { j ->
                j.beginArray()
                while (j.hasNext()) entry(j)?.let(rows::add)
                j.endArray()
            }
            if (rows.size < 1000) throw IOException("Каталог пришёл неполным")
            rows
        }
    }

    private fun entry(j: JsonReader): ArticleRow? {
        var id = ""; var title = ""; var created = ""; var updated = ""
        var stars = 0.0; var votes = 0; var hidden = false
        val tags = ArrayList<String>()
        j.beginObject()
        while (j.hasNext()) {
            val name = j.nextName()
            if (j.peek() == JsonToken.NULL) { j.skipValue(); continue }
            when (name) {
                "pageId" -> id = j.nextString()
                "title" -> title = j.nextString()
                "createdAt" -> created = j.nextString()
                "updatedAt" -> updated = j.nextString()
                "tags" -> { j.beginArray(); while (j.hasNext()) tags += j.nextString(); j.endArray() }
                "rating" -> {
                    j.beginObject()
                    while (j.hasNext()) {
                        val k = j.nextName()
                        if (j.peek() == JsonToken.NULL) { j.skipValue(); continue }
                        when (k) {
                            "value" -> stars = j.nextDouble()
                            "votes" -> votes = j.nextInt()
                            "hidden" -> hidden = j.nextBoolean()
                            else -> j.skipValue()
                        }
                    }
                    j.endObject()
                }
                else -> j.skipValue()
            }
        }
        j.endObject()
        val tale = "структура:рассказ" in tags
        // Parts of articles are not listed, but their dates give the order of the parts.
        if (id.startsWith(PART)) return ArticleRow(id, title, false, "", created, updated, 0.0, 0, true)
        if (id.isEmpty() || ':' in id || !(tale || "структура:объект" in tags || isInfo(id, tags))) return null
        return ArticleRow(id, title.trim(), tale && "структура:объект" !in tags, tags.joinToString("|"), created, updated, stars, votes, hidden)
    }

    /** Ids of pages whose text contains [text]. */
    suspend fun searchText(text: String): List<String> = runInterruptible(Dispatchers.IO) {
        val q = java.net.URLEncoder.encode(text, "UTF-8")
        get("$SITE/api/search?text=$q&limit=25").use { r ->
            val a = JSONObject(r.body.string()).getJSONArray("results")
            List(a.length()) { a.getJSONObject(it).getString("pageId") }
        }
    }
}
