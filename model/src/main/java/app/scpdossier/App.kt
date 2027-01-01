package app.scpdossier

import android.app.Application
import app.scpdossier.model.BuildConfig
import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.withLock
import app.scpdossier.data.*
import org.json.JSONObject

enum class Theme(val label: String, val note: String) {
    Site("SCP Foundation", "Цвета и страницы как на сайте"),
    Dark("Тёмная", "Простая тёмная тема, статьи без оформления сайта"),
    System("Как в системе", "Тёмная, когда в телефоне включена тёмная тема"),
}

data class Settings(val theme: Theme = Theme.Site, val textPercent: Int = 100)

/** Progress of "Скачать в дорогу". */
data class Trip(val done: Int, val total: Int, val running: Boolean, val note: String? = null)

const val TRIP_SIZE = 20

/** Raise it when the catalog starts to keep other pages: an updated app then reloads it at once. */
private const val CATALOG_SHAPE = 3

sealed interface Update {
    data object Idle : Update
    data object Running : Update
    data class Failed(val message: String) : Update
}

class App : Application() {
    val version get() = BuildConfig.VERSION_NAME
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val dao by lazy { Db.open(this).dao() }
    val pages by lazy { Pages(this, dao, { catalog.value?.byId?.get(it) }) { catalog.value?.articles.orEmpty() } }
    val prefs by lazy { getSharedPreferences("app", Context.MODE_PRIVATE) }

    /** null until the database is read. */
    val catalog = MutableStateFlow<Catalog?>(null)
    val update = MutableStateFlow<Update>(Update.Idle)
    val updatedAt by lazy { MutableStateFlow(prefs.getLong("updatedAt", 0)) }
    val settings by lazy {
        MutableStateFlow(Settings(
            Theme.entries.find { it.name == prefs.getString("look", null) } ?: Theme.Site,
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
            pages.forgetLost()
            show(dao.articles())
            if (System.currentTimeMillis() - updatedAt.value > 86_400_000L || prefs.getInt("catalogShape", 1) != CATALOG_SHAPE) refresh().join()
            saveBookmarks()
        }
    }

    private fun show(rows: List<ArticleRow>) {
        pages.updated = rows.associate { it.id to it.updated }
        pages.created = rows.filter { it.id.startsWith(PART) }.associate { it.id to it.created }
        catalog.value = Catalog(rows.filter { !it.id.startsWith(PART) }, ratings)
    }

    fun refresh(): Job = scope.launch {
        if (!update.compareAndSet(Update.Idle, Update.Running) && update.value !is Update.Failed) return@launch
        update.value = Update.Running
        update.value = try {
            val rows = Net.catalog()
            dao.replaceCatalog(rows)
            val now = System.currentTimeMillis()
            prefs.edit { putLong("updatedAt", now); putInt("catalogShape", CATALOG_SHAPE) }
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
        prefs.edit { putString("look", s.theme.name); putInt("text", s.textPercent) }
    }

    fun toggleBookmark(id: String, title: String?) = scope.launch {
        dao.edit(id) { it.copy(bookmarkedAt = if (it.bookmarkedAt == null) System.currentTimeMillis() else null, title = title) }
        saveBookmarks()
    }

    /** Bookmarks that came from a file have no saved articles yet. */
    fun keepBookmarks() = scope.launch { saveBookmarks() }

    /** Downloads bookmarked articles that were never opened, one at a time. */
    private val saving = kotlinx.coroutines.sync.Mutex()
    private suspend fun saveBookmarks() = saving.lock().let {
        try {
            val ready = dao.readyPages().toSet()
            for (id in dao.bookmarks()) if (id !in ready && !offline.save(id)) break
        } catch (e: java.io.IOException) {
            // Tried again at the next start.
        } finally { saving.unlock() }
    }

    val trip = MutableStateFlow<Trip?>(null)
    private var tripJob: Job? = null

    /** Saves the given articles one by one with pauses: the site is run by volunteers. */
    fun startTrip(articles: List<Article>) {
        if (tripJob?.isActive == true) return
        val list = articles.take(TRIP_SIZE)
        trip.value = Trip(0, list.size, true)
        tripJob = scope.launch {
            var done = 0
            var note: String? = null
            val ready = dao.readyPages().toSet()
            for (a in list) {
                try {
                    val here = a.id in ready
                    val ok = here || saving.withLock { offline.save(a.id) }
                    if (ok) {
                        dao.edit(a.id) { it.copy(downloadedAt = System.currentTimeMillis(), title = it.title ?: a.name) }
                        done++
                        trip.value = Trip(done, list.size, true)
                    }
                    if (!here && a !== list.last()) delay(TRIP_PAUSE)
                } catch (e: HttpCode) {
                    note = "Сайт ответил ошибкой ${e.code}"; break
                } catch (e: NotSaved) {
                    note = "Нет связи с сайтом"; break
                } catch (e: java.io.IOException) {
                    // This page is broken or gone; the next one may be fine.
                    continue
                }
            }
            if (note == null && done < list.size) note = "Часть статей не открылась"
            trip.value = Trip(done, list.size, false, note)
        }
    }

    fun stopTrip() {
        tripJob?.cancel()
        trip.value = trip.value?.copy(running = false, note = "Остановлено")
    }
}

private const val TRIP_PAUSE = 3000L
