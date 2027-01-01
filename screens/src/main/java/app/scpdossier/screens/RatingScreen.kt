package app.scpdossier.screens

import androidx.compose.runtime.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.scpdossier.AppModel
import app.scpdossier.TextHits
import app.scpdossier.data.*
import app.library.*

@Composable
fun RatingScreen(m: AppModel) {
    val query by m.query.collectAsStateWithLifecycle()
    val filters by m.filters.collectAsStateWithLifecycle()
    val listing by m.listing.collectAsStateWithLifecycle()
    val catalog by m.app.catalog.collectAsStateWithLifecycle()
    val states by m.states.collectAsStateWithLifecycle()
    val l = listing
    val c = catalog
    Page("Рейтинг", tools = listOf(Tool(Pic.Random, "Случайная из списка", enabled = l != null && l.all.isNotEmpty(), press = m::random)), hides = true) {
        if (c == null || c.articles.isEmpty()) { FirstLoad(m); return@Page }
        SearchField(query, HINT) { m.query.value = it }
        FilterChips(filters, c, m::set)
        Summary(if (l == null) "" else "Найдено: ${grouped(l.all.size)}", "${filters.sort.label} ${if (filters.descending) "↓" else "↑"}",
            SortBy.entries.map { s -> Choice(s.label, filters.sort == s) { m.set(filters.copy(sort = s)) } } +
                listOf(true to "По убыванию", false to "По возрастанию").map { (d, label) -> Choice(label, filters.descending == d, apart = d) { m.set(filters.copy(descending = d)) } })
        when {
            l == null -> Waiting()
            l.nothing -> Message("Ничего не найдено", OFFLINE.takeIf { l.text is TextHits.Offline }, other = Act("Сбросить фильтры", press = m::reset))
            else -> Rows(place = remember { Place(m.listPlace) { i, o -> m.listPlace = i to o } }, reset = l.key) { results(m, l, states) }
        }
    }
}

private fun <T> Set<T>.toggle(x: T) = if (x in this) this - x else this + x
private fun counts(tags: List<String>) = tags.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }

@Composable
private fun FilterChips(f: Filters, c: Catalog, set: (Filters) -> Unit) {
    var classes by remember { mutableStateOf(false) }
    var more by remember { mutableStateOf(false) }
    Chips(listOf(
        Chip(when (f.classes.size) { 0 -> "Все классы"; 1 -> tagLabel(f.classes.first()); else -> "Классы: ${f.classes.size}" }, f.classes.isNotEmpty()) { classes = true },
        Chip(f.threshold?.let { "От +${grouped(it)}" } ?: "Любой рейтинг", f.threshold != null, listOf(null, 100, 250, 500, 1000).map { n ->
            Choice(n?.let { "От +${grouped(it)}" } ?: "Любой", f.threshold == n) { set(f.copy(threshold = n)) }
        }),
        Chip("Не читал", f.unread) { set(f.copy(unread = !f.unread)) },
        Chip(if (f.extra > 0) "Ещё: ${f.extra}" else "Ещё", f.extra > 0) { more = true },
    ))
    if (classes) {
        val all = remember(c) { counts(c.articles.flatMap { it.classes }) }
        Sheet(close = { classes = false }) {
            heading("Класс")
            ticks(all, { it.key }, { tagLabel(it.key) }, count = { grouped(it.value) }, on = { it.key in f.classes }) { set(f.copy(classes = f.classes.toggle(it.key))) }
            button(Act("Все классы", f.classes.isNotEmpty()) { set(f.copy(classes = emptySet())) })
        }
    }
    if (more) MoreSheet(f, c, set) { more = false }
}

@Composable
private fun MoreSheet(f: Filters, c: Catalog, set: (Filters) -> Unit, close: () -> Unit) {
    val all = remember(c) { counts(c.articles.flatMap { it.tags }) }
    val branches = remember(all) { all.map { it.key }.filter { it.startsWith("филиал:") } }
    val tags = remember(all) {
        all.filter { (t, _) -> !t.startsWith("филиал:") && !t.startsWith("класс:") && t != "структура:объект" && t != "структура:рассказ" && !t.substringAfter(':').startsWith("_") }
    }
    var find by remember { mutableStateOf("") }
    val shown = remember(tags, find, f.tags) {
        val q = fold(find.trim())
        tags.filter { fold(tagLabel(it.key)).contains(q) }.sortedByDescending { it.key in f.tags }
    }
    Sheet(tall = true, close = close) {
        heading("Тип")
        chips(Kind.entries.map { k -> Chip(k.label, f.kind == k) { set(f.copy(kind = k)) } })
        heading("Филиал")
        chips(branches.map { b -> Chip(b.substringAfter(':').uppercase(), b in f.branches) { set(f.copy(branches = f.branches.toggle(b))) } })
        heading("Теги")
        field(find, "Найти тег") { find = it }
        ticks(shown, { it.key }, { tagLabel(it.key) }, { e -> if (':' in e.key) e.key.substringBefore(':').replace('_', ' ').replaceFirstChar { it.uppercase() } else null },
            { grouped(it.value) }, { it.key in f.tags }) { set(f.copy(tags = f.tags.toggle(it.key))) }
    }
}
