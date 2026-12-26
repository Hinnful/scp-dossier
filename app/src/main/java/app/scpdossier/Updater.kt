package app.scpdossier

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import android.provider.Settings
import androidx.core.content.IntentCompat
import androidx.core.content.edit
import androidx.core.net.toUri
import app.scpdossier.data.HttpCode
import app.scpdossier.data.Net
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import org.json.JSONException
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.security.MessageDigest

const val REPO = "https://github.com/Hinnful/scp-dossier"
private const val LATEST = "https://api.github.com/repos/Hinnful/scp-dossier/releases/latest"
/** Pause between checks while the app stays open; every launch checks anyway. */
private const val CHECK_EVERY = 3_600_000L

data class Release(val version: String, val url: String, val size: Long, val sha256: String)

/** [percent] is set while the file downloads, [error] after a failed try. */
data class NewVersion(val release: Release, val percent: Int? = null, val error: String? = null)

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

/** Finds new versions by itself, downloads and installs one only when asked. */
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
        if (available.value?.percent != null) return@launch
        if (!asked && now - checkedAt in 0 until CHECK_EVERY) return@launch
        if (asked) checked.value = Check.Running
        checkedAt = now
        val ok = try {
            val json = Net.get(LATEST).use { it.body.string() }
            parseRelease(json)
            app.prefs.edit { putString("release", json) }
            if (available.value?.percent == null) available.value = saved()
            true
        } catch (_: IOException) { // The next start tries again.
            checkedAt = 0
            false
        } catch (_: JSONException) {
            false
        }
        if (asked) checked.value = if (!ok) Check.Failed else if (available.value == null) Check.Latest else Check.Found
    }

    /** A system screen the activity has to open: the permission or the install question. */
    val ask = MutableStateFlow<Intent?>(null)
    private var waitsForPermission = false

    /** Goes on with the update after the reader allowed it in the system settings. */
    fun resume() {
        if (waitsForPermission && app.packageManager.canRequestPackageInstalls()) install()
        waitsForPermission = false
    }

    private var job: Job? = null
    fun install() {
        val r = available.value?.release ?: return
        if (job?.isActive == true) return
        if (!app.packageManager.canRequestPackageInstalls()) {
            waitsForPermission = true
            ask.value = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, "package:${app.packageName}".toUri())
            return
        }
        available.value = NewVersion(r, percent = 0)
        job = app.scope.launch(Dispatchers.IO) {
            try {
                commit(download(r))
            } catch (e: CancellationException) { throw e
            } catch (e: HttpCode) { fail("GitHub ответил ошибкой ${e.code}")
            } catch (e: DamagedFile) { fail("Файл скачался с ошибкой")
            } catch (e: IOException) { fail("Не скачалось. Проверь интернет и место на телефоне")
            }
        }
    }

    fun fail(message: String?) { available.value = available.value?.copy(percent = null, error = message) }

    private class DamagedFile : IOException()

    private fun download(r: Release): File {
        val file = File(app.cacheDir, "update.apk")
        if (file.length() == r.size && sha256(file) == r.sha256) return file
        Net.get(r.url).use { res ->
            file.outputStream().use { out ->
                val input = res.body.byteStream(); val buf = ByteArray(64 * 1024); var done = 0L
                while (true) {
                    val n = input.read(buf); if (n < 0) break
                    out.write(buf, 0, n); done += n
                    available.value = NewVersion(r, percent = (done * 100 / r.size).toInt().coerceIn(0, 100))
                }
            }
        }
        if (sha256(file) != r.sha256) { file.delete(); throw DamagedFile() }
        return file
    }

    private fun sha256(f: File): String {
        val d = MessageDigest.getInstance("SHA-256")
        f.inputStream().use { i -> val b = ByteArray(64 * 1024); while (true) { val n = i.read(b); if (n < 0) break; d.update(b, 0, n) } }
        return d.digest().joinToString("") { "%02x".format(it) }
    }

    /** Hands the file to Android, which checks the signature and asks the reader. */
    private fun commit(file: File) {
        val installer = app.packageManager.packageInstaller
        installer.mySessions.forEach { runCatching { installer.abandonSession(it.sessionId) } }
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
        params.setAppPackageName(app.packageName); params.setSize(file.length())
        installer.openSession(installer.createSession(params)).use { s ->
            s.openWrite("update", 0, file.length()).use { out -> file.inputStream().use { it.copyTo(out) }; s.fsync(out) }
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0
            s.commit(PendingIntent.getBroadcast(app, 0, Intent(app, InstallStatus::class.java), flags).intentSender)
        }
    }
}

class InstallStatus : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val updater = (context.applicationContext as App).updater
        when (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                updater.fail(null) // The button works again if the reader closes the question.
                updater.ask.value = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_INTENT, Intent::class.java)
            }
            PackageInstaller.STATUS_SUCCESS, PackageInstaller.STATUS_FAILURE_ABORTED -> updater.fail(null)
            PackageInstaller.STATUS_FAILURE_STORAGE -> updater.fail("На телефоне не хватает места")
            else -> updater.fail("Android не установил обновление")
        }
    }
}
