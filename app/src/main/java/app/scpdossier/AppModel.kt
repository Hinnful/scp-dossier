package app.scpdossier

import android.app.Application
import android.net.Uri
import androidx.compose.foundation.lazy.LazyListState
import androidx.core.content.edit
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import app.scpdossier.data.*
import java.io.IOException

enum class Tab { Catalog, Rating, Mine }
enum class MinePage(val label: String) { History("История"), Bookmarks("Закладки"), Downloads("Скачанные"), Settings("Настройки") }

/** A message at the bottom of the screen, with an optional way back. */
class Notice(val text: String, val undo: (() -> Unit)? = null)

sealed interface TextHits {
    data object None : TextHits
    data object Loading : TextHits
    data object Offline : TextHits
    data class Failed(val code: Int) : TextHits
    data class Found(val query: String, val ids: List<String>) : TextHits
}

data class Listing(val found: List<Article>, val inText: List<Article>, val read: Set<String>, val text: TextHits, val key: Any) {
    val all get() = found + inText
}

/**
 * One opened article; the anchor is the part of the address after '#'.
 * [part] is for articles in parts, null opens the one where the reader stopped.
 */
data class Opened(val id: String, val anchor: String? = null, val part: Int? = null)

@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
class AppModel(application: Application, private val saved: SavedStateHandle) : AndroidViewModel(application) {
    val app = application as App

    val tab = MutableStateFlow(Tab.entries[saved["tab"] ?: 0])
    val section = MutableStateFlow(saved.get<String>("section"))
    val mine = MutableStateFlow(saved.get<String>("mine")?.let { n -> MinePage.entries.find { it.name == n } })
    val query = MutableStateFlow(saved["query"] ?: "")

    /** Search over everything, opened from the catalog. */
    val searching = MutableStateFlow(saved["searching"] ?: false)
    val wideQuery = MutableStateFlow(saved["wideQuery"] ?: "")
    /** The article whose actions are shown at the bottom. */
    val actions = MutableStateFlow<Article?>(null)
    val notices = MutableSharedFlow<Notice>(extraBufferCapacity = 4)
    val filters = MutableStateFlow(readFilters())
    val listState = LazyListState(app.prefs.getInt("listIndex", 0), app.prefs.getInt("listOffset", 0))
    val opened = MutableStateFlow(saved.get<ArrayList<String>>("opened").orEmpty().map { s -> Opened(s.substringBefore('|'), part = s.substringAfter('|', "").toIntOrNull()) })
    val states = app.dao.states().map { l -> l.associateBy { it.id } }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    private fun textHits(query: Flow<String>) = query.map { it.trim() }.distinctUntilChanged().flatMapLatest { q ->
        flow {
            if (SearchQuery(q).isEmpty || q.length < 3) { emit(TextHits.None); return@flow }
            emit(TextHits.Loading)
            delay(500)
            emit(try { TextHits.Found(q, Net.searchText(q)) }
            catch (e: HttpCode) { TextHits.Failed(e.code) }
            catch (e: IOException) { TextHits.Offline }
            catch (e: org.json.JSONException) { TextHits.Failed(200) })
        }
    }

    // Read straight from the database: a first list built without it would shift the saved place.
    private val read = app.dao.states().map { l -> l.filter { it.read }.map { it.id }.toSet() }.distinctUntilChanged()

    private fun listing(query: Flow<String>, filters: Flow<Filters>) = combine(app.catalog.filterNotNull(), query, filters, read, textHits(query)) { c, q, f, read, text ->
        val order = comparator(f.sort, f.descending)
        val pass = c.articles.filter { f.matches(it, c, read) }
        val found = search(pass, q, order)
        val ids = found.mapTo(HashSet()) { it.id }
        val passIds = pass.mapTo(HashSet()) { it.id }
        val inText = (text as? TextHits.Found)?.ids.orEmpty().filter { it !in ids && it in passIds }.distinct().mapNotNull { c.byId[it] }
        Listing(found, inText, read, text, q to f)
    }.flowOn(Dispatchers.Default)

    val listing: StateFlow<Listing?> = listing(query, filters).stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val wideListing: StateFlow<Listing?> = searching.flatMapLatest { on ->
        if (on) listing(wideQuery, flowOf(Filters(kind = Kind.All))) else flowOf(null)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val sections: StateFlow<Sections?> = app.catalog.filterNotNull().map { Sections(it) }
        .flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private fun list(time: (StateRow) -> Long?) = combine(app.catalog.filterNotNull(), app.dao.states()) { c, s ->
        s.filter { time(it) != null }.sortedByDescending { time(it) }.map {
            c.byId[it.id] ?: Article(ArticleRow(it.id, it.title ?: it.id, true, "", "", "", 0.0, 0, false), null)
        }
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val bookmarks = list { it.bookmarkedAt }
    val history = list { it.seenAt }
    val downloads = list { it.downloadedAt }
    val unfinished = list { s -> s.openedAt.takeIf { !s.read } }

    init {
        // A changed query or filter starts the list from the top; the saved place belongs to the old one.
        viewModelScope.launch {
            listing.filterNotNull().map { it.key }.distinctUntilChanged().drop(1).collect { listState.scrollToItem(0) }
        }
        viewModelScope.launch { opened.collect { saved["opened"] = ArrayList(it.map { o -> o.id + (o.part?.let { n -> "|$n" } ?: "") }) } }
        viewModelScope.launch { tab.collect { saved["tab"] = it.ordinal } }
        viewModelScope.launch { query.collect { saved["query"] = it } }
        viewModelScope.launch { section.collect { saved["section"] = it } }
        viewModelScope.launch { mine.collect { saved["mine"] = it?.name } }
        viewModelScope.launch { searching.collect { saved["searching"] = it } }
        viewModelScope.launch { wideQuery.collect { saved["wideQuery"] = it } }
    }

    fun saveListPlace() = app.prefs.edit {
        putInt("listIndex", if (query.value.isBlank()) listState.firstVisibleItemIndex else 0)
        putInt("listOffset", if (query.value.isBlank()) listState.firstVisibleItemScrollOffset else 0)
    }

    fun set(f: Filters) {
        filters.value = f
        app.prefs.edit {
            putStringSet("classes", f.classes); putInt("threshold", f.threshold ?: 0); putBoolean("unread", f.unread)
            putString("kind", f.kind.name); putStringSet("branches", f.branches); putStringSet("tags", f.tags)
            putString("sort", f.sort.name); putBoolean("descending", f.descending)
        }
    }

    private fun readFilters() = app.prefs.run {
        Filters(
            getStringSet("classes", null).orEmpty().toSet(), getInt("threshold", 0).takeIf { it > 0 }, getBoolean("unread", false),
            Kind.entries.find { it.name == getString("kind", null) } ?: Kind.Objects,
            getStringSet("branches", null).orEmpty().toSet(), getStringSet("tags", null).orEmpty().toSet(),
            SortBy.entries.find { it.name == getString("sort", null) } ?: SortBy.Rating, getBoolean("descending", true),
        )
    }

    fun reset() { query.value = ""; set(Filters()) }
    fun closeSearch() { searching.value = false; wideQuery.value = "" }
    fun random() { listing.value?.all?.randomOrNull()?.let { open(it.id) } }
    fun randomObject() { app.catalog.value?.articles?.filter { !it.tale }?.randomOrNull()?.let { open(it.id) } }

    /** First unread articles of the rating list with its filters, without those already on the phone. */
    fun startTrip() = viewModelScope.launch(Dispatchers.Default) {
        val c = app.catalog.value ?: return@launch
        val s = states.value
        val f = filters.value.copy(unread = true)
        val read = s.values.filter { it.read }.mapTo(HashSet()) { it.id }
        val list = c.articles.filter { f.matches(it, c, read) && s[it.id]?.downloadedAt == null && s[it.id]?.bookmarkedAt == null }
            .sortedWith(comparator(f.sort, f.descending)).take(TRIP_SIZE)
        if (list.isEmpty()) notices.emit(Notice("С этими фильтрами всё уже скачано или прочитано")) else app.startTrip(list)
    }

    fun toggleBookmark(id: String, title: String) {
        val on = states.value[id]?.bookmarkedAt == null
        app.toggleBookmark(id, title)
        notices.tryEmit(if (on) Notice("Добавлено в закладки") else Notice("Убрано из закладок") { app.toggleBookmark(id, title) })
    }
    fun removeUnfinished(id: String) = change(listOf(id), "Убрано из начатых") { it.copy(openedAt = null) }
    fun removeDownloads(ids: List<String>) = change(ids, if (ids.size == 1) "Убрано из скачанных" else "Убрано из скачанных: ${ids.size}") { it.copy(downloadedAt = null) }

    fun removeHistory(ids: List<String>) = change(ids, if (ids.size == 1) "Убрано из истории" else "История очищена") { it.copy(seenAt = null) }
    /** An article marked as unread is not an unfinished one. */
    fun setRead(id: String, title: String, on: Boolean) =
        change(listOf(id), if (on) "Отмечено прочитанным" else "Отметка снята") { it.copy(read = on, openedAt = if (on) it.openedAt else null, title = it.title ?: title) }

    private fun change(ids: List<String>, text: String, f: (StateRow) -> StateRow) {
        val old = ids.map { states.value[it] ?: StateRow(it) }
        app.scope.launch { ids.forEach { app.dao.edit(it, f) } }
        notices.tryEmit(Notice(text) { app.scope.launch { old.forEach { o -> app.dao.edit(o.id) { it.copy(read = o.read, openedAt = o.openedAt, downloadedAt = o.downloadedAt, seenAt = o.seenAt) } } } })
    }
    fun open(id: String, anchor: String? = null, part: Int? = null) { opened.value += Opened(id, anchor, part) }
    fun replaceTop(id: String) { opened.value = opened.value.dropLast(1) + Opened(id) }
    fun back() { opened.value = opened.value.dropLast(1) }

    fun export(to: Uri) = viewModelScope.launch(Dispatchers.IO) {
        val ok = runCatching {
            val text = Backup.write(app.dao.allStates())
            app.contentResolver.openOutputStream(to, "wt")!!.use { it.write(text.toByteArray()) }
        }.isSuccess
        notices.emit(Notice(if (ok) "Сохранено в файл" else "Не удалось записать файл"))
    }

    fun import(from: Uri) = viewModelScope.launch(Dispatchers.IO) {
        val rows = try {
            Backup.read(app.contentResolver.openInputStream(from)!!.use { it.readBytes() }.decodeToString())
        } catch (e: org.json.JSONException) {
            notices.emit(Notice("Это не файл SCP Dossier")); return@launch
        } catch (e: Exception) {
            notices.emit(Notice("Не удалось прочитать файл")); return@launch
        }
        app.dao.merge(rows)
        notices.emit(Notice("Восстановлено статей: ${rows.size}"))
        app.keepBookmarks()
    }

    // These writes must finish even when the screen closes right away.
    fun markSeen(id: String, title: String) = app.scope.launch { app.dao.edit(id) { it.copy(seenAt = System.currentTimeMillis(), title = it.title ?: title) } }
    fun markRead(id: String) = app.scope.launch { app.dao.edit(id) { it.copy(read = true) } }
    fun markReady(id: String) = app.scope.launch { app.pages.markReady(id) }
    fun savePosition(page: Page, json: String) = app.scope.launch {
        val id = page.id; val title = page.title
        val j = org.json.JSONObject(json)
        val percent = (page.part * 100 + j.optInt("percent")) / page.parts
        if (page.parts > 1) j.put("part", page.part)
        app.dao.edit(id) {
            it.copy(position = j.toString(), percent = percent, title = it.title ?: title, openedAt = if (percent > 0) System.currentTimeMillis() else it.openedAt)
        }
    }
    fun setSiteStyle(id: String, on: Boolean) = app.scope.launch { app.dao.edit(id) { it.copy(siteStyle = on) } }
}
