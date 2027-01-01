package app.scpdossier.data

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** What the reader did, as a file: bookmarks, read marks, places and history. Saved articles are not in it. */
object Backup {
    private const val KIND = "scp-dossier"

    fun write(rows: List<StateRow>): String = JSONObject().put("kind", KIND).put("version", 1).put("articles", JSONArray().also { a ->
        for (s in rows) if (s.read || s.bookmarkedAt != null || s.position != null || s.seenAt != null) a.put(
            JSONObject().put("id", s.id).put("read", s.read).put("siteStyle", s.siteStyle).putOpt("title", s.title).putOpt("bookmarkedAt", s.bookmarkedAt)
                .putOpt("position", s.position).putOpt("percent", s.percent).putOpt("openedAt", s.openedAt).putOpt("seenAt", s.seenAt),
        )
    }).toString(1)

    /** Throws [JSONException] when the file is not ours. */
    fun read(text: String): List<StateRow> {
        val j = JSONObject(text)
        if (j.optString("kind") != KIND) throw JSONException("another file")
        val a = j.getJSONArray("articles")
        return List(a.length()) { i ->
            a.getJSONObject(i).run {
                fun time(k: String) = if (has(k)) getLong(k) else null
                StateRow(
                    getString("id"), optBoolean("read"), time("bookmarkedAt"), if (has("position")) getString("position") else null, optBoolean("siteStyle"),
                    if (has("title")) getString("title") else null, time("openedAt"), if (has("percent")) getInt("percent") else null, seenAt = time("seenAt"),
                )
            }
        }
    }

    /** Nothing on the phone is lost: marks add up, and the place comes from the later reading. */
    fun merge(here: StateRow?, file: StateRow): StateRow {
        if (here == null) return file
        val later = if ((file.seenAt ?: 0) > (here.seenAt ?: 0) && file.position != null || here.position == null) file else here
        return here.copy(
            read = here.read || file.read,
            bookmarkedAt = here.bookmarkedAt ?: file.bookmarkedAt,
            title = here.title ?: file.title,
            position = later.position, percent = later.percent, siteStyle = later.siteStyle, openedAt = later.openedAt,
            seenAt = listOfNotNull(here.seenAt, file.seenAt).maxOrNull(),
        )
    }
}
