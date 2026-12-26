package app.scpdossier

import android.app.Application
import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import app.scpdossier.data.*
import org.json.JSONObject

enum class Theme(val label: String) { Dark("Тёмная"), Light("Светлая"), System("Как в системе") }

data class Settings(val theme: Theme = Theme.Dark, val textPercent: Int = 100)

sealed interface Update {
    data object Idle : Update
    data object Running : Update
    data class Failed(val message: String) : Update
}

class App : Application() {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val dao by lazy { Db.open(this).dao() }
    val pages by lazy { Pages(this, dao) { catalog.value?.byId?.get(it) } }
    val prefs by lazy { getSharedPreferences("app", Context.MODE_PRIVATE) }

    /** null until the database is read. */
    val catalog = MutableStateFlow<Catalog?>(null)
    val update = MutableStateFlow<Update>(Update.Idle)
    val updatedAt by lazy { MutableStateFlow(prefs.getLong("updatedAt", 0)) }
    val settings by lazy {
        MutableStateFlow(Settings(
            Theme.entries.find { it.name == prefs.getString("theme", null) } ?: Theme.Dark,
            prefs.getInt("text", 100),
        ))
    }
    private val ratings by lazy {
        val j = JSONObject(assets.open("en-ratings.json").bufferedReader().use { it.readText() })
        j.keys().asSequence().associateWith { j.getInt(it) }
    }
    val updater by lazy { Updater(this) }
    private val offline by lazy { Offline(this) }

    override fun onCreate() {
        super.onCreate()
        scope.launch {
            show(dao.articles())
            if (System.currentTimeMillis() - updatedAt.value > 86_400_000L) refresh().join()
            saveBookmarks()
        }
    }

    private fun show(rows: List<ArticleRow>) {
        pages.updated = rows.associate { it.id to it.updated }
        catalog.value = Catalog(rows, ratings)
    }

    fun refresh(): Job = scope.launch {
        if (!update.compareAndSet(Update.Idle, Update.Running) && update.value !is Update.Failed) return@launch
        update.value = Update.Running
        update.value = try {
            val rows = Net.catalog()
            dao.replaceCatalog(rows)
            val now = System.currentTimeMillis()
            prefs.edit { putLong("updatedAt", now) }
            updatedAt.value = now
            show(rows)
            Update.Idle
        } catch (e: HttpCode) {
            Update.Failed("Сайт ответил ошибкой ${e.code}")
        } catch (e: java.io.IOException) {
            Update.Failed("Нет связи с сайтом")
        } catch (e: IllegalStateException) {
            Update.Failed("Сайт прислал каталог в незнакомом виде")
        }
    }

    fun set(s: Settings) {
        settings.value = s
        prefs.edit { putString("theme", s.theme.name); putInt("text", s.textPercent) }
    }

    fun toggleBookmark(id: String, title: String?) = scope.launch {
        dao.edit(id) { it.copy(bookmarkedAt = if (it.bookmarkedAt == null) System.currentTimeMillis() else null, title = title) }
        saveBookmarks()
    }

    /** Downloads bookmarked articles that were never opened, one at a time. */
    private val saving = kotlinx.coroutines.sync.Mutex()
    private suspend fun saveBookmarks() = saving.lock().let {
        try {
            val ready = dao.readyPages().toSet()
            for (id in dao.bookmarks()) if (id !in ready && !offline.save(id)) break
        } finally { saving.unlock() }
    }
}
