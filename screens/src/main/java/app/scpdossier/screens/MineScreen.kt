package app.scpdossier.screens

import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.scpdossier.AppModel
import app.scpdossier.MinePage
import app.scpdossier.TRIP_SIZE
import app.scpdossier.data.grouped
import app.library.*
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private const val SHORT = 3

@Composable
fun MineScreen(m: AppModel) {
    val unfinished by m.unfinished.collectAsStateWithLifecycle()
    val bookmarks by m.bookmarks.collectAsStateWithLifecycle()
    val history by m.history.collectAsStateWithLifecycle()
    val downloads by m.downloads.collectAsStateWithLifecycle()
    val states by m.states.collectAsStateWithLifecycle()
    val update by m.app.updater.available.collectAsStateWithLifecycle()
    var all by rememberSaveable { mutableStateOf(false) }
    fun BlockScope.page(p: MinePage, value: String?, pic: Pic, dot: Boolean = false) = row(p.label, value, pic, dot) { m.mine.value = p }
    Page("Моё", hides = true) {
        Blocks {
            block("Продолжить чтение") {
                val list = unfinished.orEmpty()
                if (list.isEmpty()) words("Здесь появятся начатые статьи")
                for (a in if (all) list else list.take(SHORT)) article(a.id, a.look(states[a.id], Shows.Progress), { m.actions.value = a }, { m.removeUnfinished(a.id) }) { m.open(a.id) }
                if (list.size > SHORT) button(Act(if (all) "Свернуть" else "Показать все: ${list.size}") { all = !all })
            }
            block {
                page(MinePage.History, grouped(history.orEmpty().size), Pic.History)
                page(MinePage.Bookmarks, grouped(bookmarks.orEmpty().size), Pic.Bookmark)
                page(MinePage.Downloads, grouped(downloads.orEmpty().size), Pic.Download)
            }
            block { page(MinePage.Settings, update?.let { "Доступна ${it.release.version}" }, Pic.Settings, dot = update != null) }
        }
    }
}

private fun day(at: Long): String {
    val d = Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()).toLocalDate(); val today = LocalDate.now()
    return when {
        d == today -> "Сегодня"
        d == today.minusDays(1) -> "Вчера"
        else -> d.format(DateTimeFormatter.ofPattern(if (d.year == today.year) "d MMMM" else "d MMMM yyyy", Locale.forLanguageTag("ru")))
    }
}
private val clock = DateTimeFormatter.ofPattern("HH:mm")

/** A page of "Моё", with its menu while there is something to act on. */
@Composable
private fun Inner(m: AppModel, page: MinePage, menu: List<Choice>, content: @Composable () -> Unit) =
    Page(page.label, back = { m.mine.value = null }, tools = if (menu.isEmpty()) emptyList() else listOf(Tool(Pic.Menu, "Меню", menu = menu)), content = content)

@Composable
fun HistoryScreen(m: AppModel) {
    val list by m.history.collectAsStateWithLifecycle()
    val states by m.states.collectAsStateWithLifecycle()
    val l = list
    Inner(m, MinePage.History, if (l.isNullOrEmpty()) emptyList() else listOf(Choice("Очистить историю") { m.removeHistory(l.map { it.id }) })) {
        if (l == null) return@Inner
        if (l.isEmpty()) { Message("Здесь появятся статьи, которые ты открывал", dim = true); return@Inner }
        val days = remember(l, states) { l.mapNotNull { a -> states[a.id]?.seenAt?.let { a to it } }.groupBy { day(it.second) } }
        Rows {
            for ((d, rows) in days) {
                group(d)
                articles(rows, { it.first.id }, { (a, at) -> a.look(states[a.id], time = Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()).format(clock)) },
                    { m.actions.value = it.first }, { m.removeHistory(listOf(it.first.id)) }) { m.open(it.first.id) }
            }
        }
    }
}

@Composable
fun BookmarksScreen(m: AppModel) {
    val list by m.bookmarks.collectAsStateWithLifecycle()
    val states by m.states.collectAsStateWithLifecycle()
    val l = list
    Inner(m, MinePage.Bookmarks, emptyList()) {
        if (l == null) return@Inner
        if (l.isEmpty()) Message("Закладок пока нет. Чтобы добавить, удерживай статью в любом списке", dim = true)
        else Rows { articles(l, { it.id }, { it.look(states[it.id], Shows.Rating) }, { m.actions.value = it }, { m.toggleBookmark(it.id, it.name) }) { m.open(it.id) } }
    }
}

@Composable
fun DownloadsScreen(m: AppModel) {
    val list by m.downloads.collectAsStateWithLifecycle()
    val states by m.states.collectAsStateWithLifecycle()
    val trip by m.app.trip.collectAsStateWithLifecycle()
    val l = list
    val ids = l.orEmpty().map { it.id }
    val read = ids.filter { states[it]?.read == true }
    Inner(m, MinePage.Downloads, if (ids.isEmpty()) emptyList() else listOf(
        Choice("Убрать прочитанные", enabled = read.isNotEmpty()) { m.removeDownloads(read) }, Choice("Убрать все") { m.removeDownloads(ids) },
    )) {
        if (l == null) return@Inner
        Rows {
            one("trip") {
                val t = trip
                val running = t?.running == true
                Work("Скачать в дорогу", when {
                    t == null -> "$TRIP_SIZE первых непрочитанных из рейтинга, с его фильтрами и порядком"
                    t.running -> "Готово ${t.done} из ${t.total}. Не закрывай приложение"
                    else -> "Скачано ${t.done} из ${t.total}" + t.note?.let { ". $it" }.orEmpty()
                }, if (running) t.done / t.total.toFloat() else null, if (running) Act("Стоп", press = m.app::stopTrip) else Act("Скачать") { m.startTrip() })
            }
            if (l.isEmpty()) one("empty") { Message("Скачанные статьи открываются без интернета", dim = true) }
            articles(l, { it.id }, { it.look(states[it.id], Shows.Rating) }, { m.actions.value = it }, { m.removeDownloads(listOf(it.id)) }) { m.open(it.id) }
        }
    }
}
