package app.scpdossier

import app.scpdossier.model.BuildConfig
import android.content.Intent
import androidx.core.content.edit
import androidx.core.net.toUri
import app.scpdossier.data.Net
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException

const val REPO = "https://github.com/Hinnful/scp-dossier"
private const val LATEST = "https://api.github.com/repos/Hinnful/scp-dossier/releases/latest"
/** Pause between checks while the app stays open; every launch checks anyway. */
private const val CHECK_EVERY = 3_600_000L

data class Release(val version: String, val url: String, val size: Long, val sha256: String)

data class NewVersion(val release: Release)

fun isNewer(version: String, than: String): Boolean {
    fun parts(s: String) = s.split('.').map { it.toIntOrNull() ?: 0 }
    val a = parts(version); val b = parts(than)
    for (i in 0 until maxOf(a.size, b.size)) (a.getOrElse(i) { 0 } - b.getOrElse(i) { 0 }).let { if (it != 0) return it > 0 }
    return false
}

/** The newest release as GitHub describes it, or null when it has no usable APK. */
fun parseRelease(json: String): Release? {
    val j = JSONObject(json)
    val files = j.getJSONArray("assets")
    val apk = (0 until files.length()).map(files::getJSONObject).find { it.getString("name").endsWith(".apk") } ?: return null
    val sha = apk.optString("digest").takeIf { it.startsWith("sha256:") } ?: return null
    return Release(j.getString("tag_name").removePrefix("v"), apk.getString("browser_download_url"), apk.getLong("size"), sha.removePrefix("sha256:"))
}

/** Result of the check started from the settings. */
enum class Check(val label: String) { Idle(""), Running("Проверяю"), Latest("Стоит последняя версия"), Found(""), Failed("Не удалось проверить. Попробуй позже") }

/** Finds new versions by itself, opens the download only when asked. */
class Updater(private val app: App) {
    val available = MutableStateFlow(saved())

    private fun saved() = app.prefs.getString("release", null)
        ?.let { runCatching { parseRelease(it) }.getOrNull() }
        ?.takeIf { isNewer(it.version, BuildConfig.VERSION_NAME) }?.let { NewVersion(it) }

    val checked = MutableStateFlow(Check.Idle)

    @Volatile private var checkedAt = 0L
    fun launched() { checkedAt = 0 }

    /** [asked] skips the pause between checks and reports the result. */
    fun check(asked: Boolean = false) = app.scope.launch(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        if (!asked && now - checkedAt in 0 until CHECK_EVERY) return@launch
        if (asked) checked.value = Check.Running
        checkedAt = now
        val ok = try {
            val json = Net.get(LATEST).use { it.body.string() }
            parseRelease(json)
            app.prefs.edit { putString("release", json) }
            available.value = saved()
            true
        } catch (_: IOException) { // The next start tries again.
            checkedAt = 0
            false
        } catch (_: JSONException) {
            false
        }
        if (asked) checked.value = if (!ok) Check.Failed else if (available.value == null) Check.Latest else Check.Found
    }

    /** The download page the activity has to open in the browser. */
    val ask = MutableStateFlow<Intent?>(null)

    /** The browser downloads the file, and the reader opens it. The app itself installs nothing. */
    fun install() {
        val r = available.value?.release ?: return
        ask.value = Intent(Intent.ACTION_VIEW, r.url.toUri())
    }
}
