package app.scpdossier

import android.app.Application
import androidx.compose.foundation.lazy.LazyListState
import androidx.core.content.edit
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import app.scpdossier.data.*
import java.io.IOException

enum class Tab { Catalog, Bookmarks, Settings }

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

/** One opened article; the anchor is the part of the address after '#'. */
data class Opened(val id: String, val anchor: String? = null)

@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
class AppModel(application: Application, private val saved: SavedStateHandle) : AndroidViewModel(application) {
    val app = application as App

    val tab = MutableStateFlow(Tab.entries[saved["tab"] ?: 0])
    val query = MutableStateFlow(saved["query"] ?: "")
    val filters = MutableStateFlow(readFilters())
    val listState = LazyListState(app.prefs.getInt("listIndex", 0), app.prefs.getInt("listOffset", 0))
    val opened = MutableStateFlow(saved.get<ArrayList<String>>("opened").orEmpty().map { Opened(it) })
    val states = app.dao.states().map { l -> l.associateBy { it.id } }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    private val textHits = query.map { it.trim() }.distinctUntilChanged().flatMapLatest { q ->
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

    val listing: StateFlow<Listing?> = combine(app.catalog.filterNotNull(), query, filters, read, textHits) { c, q, f, read, text ->
        val order = comparator(f.sort, f.descending)
        val pass = c.articles.filter { f.matches(it, c, read) }
        val found = search(pass, q, order)
        val ids = found.mapTo(HashSet()) { it.id }
        val passIds = pass.mapTo(HashSet()) { it.id }
        val inText = (text as? TextHits.Found)?.ids.orEmpty().filter { it !in ids && it in passIds }.distinct().mapNotNull { c.byId[it] }
        Listing(found, inText, read, text, q to f)
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val bookmarks: StateFlow<List<Article>?> = combine(app.catalog.filterNotNull(), states) { c, s ->
        s.values.filter { it.bookmarkedAt != null }.sortedByDescending { it.bookmarkedAt }.map {
            c.byId[it.id] ?: Article(ArticleRow(it.id, it.title ?: it.id, true, "", "", "", 0.0, 0, false), null)
        }
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.Eagerly, null)

    init {
        // A changed query or filter starts the list from the top; the saved place belongs to the old one.
        viewModelScope.launch {
            listing.filterNotNull().map { it.key }.distinctUntilChanged().drop(1).collect { listState.scrollToItem(0) }
        }
        viewModelScope.launch { opened.collect { saved["opened"] = ArrayList(it.map(Opened::id)) } }
        viewModelScope.launch { tab.collect { saved["tab"] = it.ordinal } }
        viewModelScope.launch { query.collect { saved["query"] = it } }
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
    fun random() { listing.value?.all?.randomOrNull()?.let { open(it.id) } }
    fun open(id: String, anchor: String? = null) { opened.value += Opened(id, anchor) }
    fun replaceTop(id: String) { opened.value = opened.value.dropLast(1) + Opened(id) }
    fun back() { opened.value = opened.value.dropLast(1) }

    // These writes must finish even when the screen closes right away.
    fun markRead(id: String) = app.scope.launch { app.dao.edit(id) { it.copy(read = true) } }
    fun markReady(id: String) = app.scope.launch { app.pages.markReady(id) }
    fun savePosition(id: String, json: String) = app.scope.launch { app.dao.edit(id) { it.copy(position = json) } }
    fun setSiteStyle(id: String, on: Boolean) = app.scope.launch { app.dao.edit(id) { it.copy(siteStyle = on) } }
}
