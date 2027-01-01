package app.scpdossier.screens

import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.scpdossier.AppModel
import app.scpdossier.TextHits
import app.scpdossier.Update
import app.scpdossier.data.*
import app.library.*

@Composable
fun CatalogScreen(m: AppModel) {
    val sections by m.sections.collectAsStateWithLifecycle()
    val searching by m.searching.collectAsStateWithLifecycle()
    val query by m.wideQuery.collectAsStateWithLifecycle()
    val s = sections?.takeIf { s -> s.all.any { it.size > 0 } }
    val wide = Wide(searching, query, HINT, { m.wideQuery.value = it }, { m.searching.value = true }, m::closeSearch) { Found(m, query) }
    FirstPage("SCP Dossier", "Обезопасить. Удержать. Сохранить.", wide.takeIf { s != null }) { if (s == null) FirstLoad(m) else Contents(m, s) }
}
const val HINT = "Номер, название или текст"

@Composable
fun FirstLoad(m: AppModel) {
    val update by m.app.update.collectAsStateWithLifecycle()
    val u = update
    if (u is Update.Failed) Message("Каталог не загрузился. ${u.message}.", main = Act("Повторить") { m.app.refresh() }) else Waiting("Загружаю каталог")
}

@Composable
private fun Found(m: AppModel, query: String) {
    val listing by m.wideListing.collectAsStateWithLifecycle()
    val states by m.states.collectAsStateWithLifecycle()
    val l = listing
    when {
        query.isBlank() -> {}
        l == null -> Searched()
        l.nothing -> Searched("Ничего не найдено", OFFLINE.takeIf { l.text is TextHits.Offline })
        else -> Rows(reset = query) { results(m, l, states) }
    }
}

@Composable
private fun Contents(m: AppModel, s: Sections) {
    fun open(x: Section) { m.section.value = x.id }
    fun BlockScope.row(x: Section) = row(x.label, grouped(x.size)) { open(x) }
    Blocks {
        block("Объекты по сериям") { cells(s.series.map { it.label }, 5) { open(s.series[it]) }; row(s.ru) }
        block("Объекты других филиалов") { cells(s.branches.map { it.label }, 6) { open(s.branches[it]) } }
        block("О Фонде") { s.taskForces?.let { t -> row("Мобильные опергруппы") { m.open(t.id) } }; s.about.forEach { row(it) } }
        for ((title, list) in listOf("Рассказы" to s.tales, "Особые списки" to s.special)) if (list.isNotEmpty()) block(title) { list.forEach { row(it) } }
        block { row("Случайный объект", pic = Pic.Random, press = m::randomObject) }
    }
}

@Composable
fun SectionScreen(m: AppModel, id: String) {
    val sections by m.sections.collectAsStateWithLifecycle()
    val states by m.states.collectAsStateWithLifecycle()
    val s = sections?.byId?.get(id)
    var find by rememberSaveable { mutableStateOf<String?>(null) }
    val f = find
    OnBack(f != null) { find = null }
    Page(
        s?.title.orEmpty(), back = { if (f != null) find = null else m.section.value = null }, find = f?.let { Find(it, "Найти в разделе") { x -> find = x } },
        tools = when (f) { null -> listOf(Tool(Pic.Search, "Найти в разделе") { find = "" }); "" -> emptyList(); else -> listOf(Tool(Pic.Clear, "Очистить") { find = "" }) },
    ) {
        if (s == null) return@Page
        val look = @Composable { a: Article -> a.look(states[a.id]) }
        if (f.isNullOrBlank()) {
            val groups = remember(s) { s.groups.map { TabGroup(it.tab, it.label, it.articles) } }
            GroupedRows(groups, { it.id }, look, { m.actions.value = it }) { m.open(it.id) }
        } else {
            val found = remember(f, s) { search(s.groups.flatMap { it.articles }, f, comparator(SortBy.Number, false)) }
            if (found.isEmpty()) Searched("Ничего не найдено") else Rows(series = true, reset = f) { articles(found, { it.id }, look, { m.actions.value = it }) { m.open(it.id) } }
        }
    }
}
