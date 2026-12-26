package app.scpdossier.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.scpdossier.AppModel
import app.scpdossier.MinePage
import app.scpdossier.TRIP_SIZE
import app.scpdossier.data.grouped
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private const val SHORT = 3

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MineScreen(m: AppModel) {
    val unfinished by m.unfinished.collectAsStateWithLifecycle()
    val bookmarks by m.bookmarks.collectAsStateWithLifecycle()
    val history by m.history.collectAsStateWithLifecycle()
    val downloads by m.downloads.collectAsStateWithLifecycle()
    val states by m.states.collectAsStateWithLifecycle()
    val update by m.app.updater.available.collectAsStateWithLifecycle()
    var all by rememberSaveable { mutableStateOf(false) }
    val scroll = TopAppBarDefaults.enterAlwaysScrollBehavior()
    Scaffold(Modifier.nestedScroll(scroll.nestedScrollConnection), contentWindowInsets = SideInsets, topBar = { SiteBar({ HeaderTitle("Моё") }, scroll) }) { pad ->
        LazyColumn(Modifier.padding(pad).fillMaxSize(), contentPadding = PaddingValues(vertical = 10.dp)) {
            item {
                Block("Продолжить чтение") {
                    val list = unfinished.orEmpty()
                    if (list.isEmpty()) Text("Здесь появятся начатые статьи", Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    val shown = if (all) list else list.take(SHORT)
                    shown.forEachIndexed { i, a ->
                        key(a.id) {
                            if (i > 0) HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                            Removable({ m.removeUnfinished(a.id) }) { ArticleRow(a, states[a.id], m, progress = true, container = blockColor) }
                        }
                    }
                    if (list.size > SHORT) TextButton({ all = !all }, Modifier.padding(horizontal = 4.dp)) { Text(if (all) "Свернуть" else "Показать все: ${list.size}") }
                }
            }
            item {
                Block(null) {
                    BlockRow(MinePage.History.label, grouped(history.orEmpty().size), { Icon(Icons.Filled.History, null) }) { m.mine.value = MinePage.History }
                    HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                    BlockRow(MinePage.Bookmarks.label, grouped(bookmarks.orEmpty().size), { Icon(Icons.Filled.Bookmark, null) }) { m.mine.value = MinePage.Bookmarks }
                    HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                    BlockRow(MinePage.Downloads.label, grouped(downloads.orEmpty().size), { Icon(Icons.Filled.Download, null) }) { m.mine.value = MinePage.Downloads }
                }
            }
            item {
                Block(null) {
                    BlockRow(MinePage.Settings.label, update?.let { "Доступна ${it.release.version}" }, {
                        BadgedBox({ if (update != null) Badge(containerColor = dotColor) }) { Icon(Icons.Filled.Settings, null) }
                    }) { m.mine.value = MinePage.Settings }
                }
            }
        }
    }
}

/** Swipe to the left takes the row out of the list. */
@Composable
private fun Removable(remove: () -> Unit, row: @Composable () -> Unit) = SwipeToDismissBox(
    rememberSwipeToDismissBoxState(),
    backgroundContent = {
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.secondaryContainer).padding(horizontal = 24.dp), Alignment.CenterEnd) {
            Icon(Icons.Filled.Delete, "Убрать", tint = MaterialTheme.colorScheme.onSecondaryContainer)
        }
    },
    enableDismissFromStartToEnd = false,
    onDismiss = { remove() },
) { row() }

@Composable
private fun Empty(text: String) = Box(Modifier.fillMaxSize().padding(24.dp), Alignment.Center) {
    Text(text, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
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

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun HistoryScreen(m: AppModel) {
    val list by m.history.collectAsStateWithLifecycle()
    val states by m.states.collectAsStateWithLifecycle()
    var menu by remember { mutableStateOf(false) }
    Scaffold(contentWindowInsets = SideInsets, topBar = {
        SiteBar({ HeaderTitle(MinePage.History.label) }, back = { m.mine.value = null }) {
            if (!list.isNullOrEmpty()) Box {
                IconButton({ menu = true }) { Icon(Icons.Filled.MoreVert, "Меню") }
                DropdownMenu(menu, { menu = false }) { DropdownMenuItem({ Text("Очистить историю") }, { menu = false; m.removeHistory(list.orEmpty().map { it.id }) }) }
            }
        }
    }) { pad ->
        val l = list ?: return@Scaffold
        Box(Modifier.padding(pad)) {
            if (l.isEmpty()) Empty("Здесь появятся статьи, которые ты открывал")
            else {
                val days = remember(l, states) { l.mapNotNull { a -> states[a.id]?.seenAt?.let { a to it } }.groupBy { day(it.second) } }
                LazyColumn(Modifier.fillMaxSize()) {
                    for ((d, rows) in days) {
                        stickyHeader(key = "day $d") { Text(d, Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(horizontal = 16.dp, vertical = 8.dp), style = MaterialTheme.typography.titleSmall) }
                        items(rows, key = { it.first.id }) { (a, at) ->
                            Column(Modifier.animateItem()) {
                                Removable({ m.removeHistory(listOf(a.id)) }) { ArticleRow(a, states[a.id], m, time = Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()).format(clock)) }
                                HorizontalDivider()
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BookmarksScreen(m: AppModel) {
    val list by m.bookmarks.collectAsStateWithLifecycle()
    val states by m.states.collectAsStateWithLifecycle()
    Scaffold(contentWindowInsets = SideInsets, topBar = { SiteBar({ HeaderTitle(MinePage.Bookmarks.label) }, back = { m.mine.value = null }) }) { pad ->
        val l = list ?: return@Scaffold
        Box(Modifier.padding(pad)) {
            if (l.isEmpty()) Empty("Закладок пока нет. Чтобы добавить, удерживай статью в любом списке")
            else LazyColumn(Modifier.fillMaxSize()) {
                items(l, key = { it.id }) { a -> Column(Modifier.animateItem()) { Removable({ m.toggleBookmark(a.id, a.name) }) { ArticleRow(a, states[a.id], m) }; HorizontalDivider() } }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DownloadsScreen(m: AppModel) {
    val list by m.downloads.collectAsStateWithLifecycle()
    val states by m.states.collectAsStateWithLifecycle()
    val trip by m.app.trip.collectAsStateWithLifecycle()
    var menu by remember { mutableStateOf(false) }
    Scaffold(contentWindowInsets = SideInsets, topBar = {
        SiteBar({ HeaderTitle(MinePage.Downloads.label) }, back = { m.mine.value = null }) {
            val ids = list.orEmpty().map { it.id }
            val read = ids.filter { states[it]?.read == true }
            if (ids.isNotEmpty()) Box {
                IconButton({ menu = true }) { Icon(Icons.Filled.MoreVert, "Меню") }
                DropdownMenu(menu, { menu = false }) {
                    DropdownMenuItem({ Text("Убрать прочитанные") }, { menu = false; m.removeDownloads(read) }, enabled = read.isNotEmpty())
                    DropdownMenuItem({ Text("Убрать все") }, { menu = false; m.removeDownloads(ids) })
                }
            }
        }
    }) { pad ->
        val l = list ?: return@Scaffold
        LazyColumn(Modifier.padding(pad).fillMaxSize()) {
            item(key = "trip") {
                val t = trip
                Column(Modifier.background(MaterialTheme.colorScheme.surfaceContainerHigh)) {
                    ListItem(
                        { Text("Скачать в дорогу") },
                        supportingContent = {
                            Text(when {
                                t == null -> "$TRIP_SIZE первых непрочитанных из рейтинга, с его фильтрами и порядком"
                                t.running -> "Готово ${t.done} из ${t.total}. Не закрывай приложение"
                                else -> "Скачано ${t.done} из ${t.total}" + t.note?.let { ". $it" }.orEmpty()
                            })
                        },
                        trailingContent = {
                            if (t?.running == true) OutlinedButton(m.app::stopTrip) { Text("Стоп") } else Button({ m.startTrip() }) { Text("Скачать") }
                        },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    )
                    if (t?.running == true) LinearProgressIndicator({ t.done / t.total.toFloat() }, Modifier.fillMaxWidth(), trackColor = MaterialTheme.colorScheme.outlineVariant)
                }
                HorizontalDivider()
            }
            if (l.isEmpty()) item(key = "empty") { Text("Скачанные статьи открываются без интернета", Modifier.fillMaxWidth().padding(32.dp), textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            items(l, key = { it.id }) { a -> Column(Modifier.animateItem()) { Removable({ m.removeDownloads(listOf(a.id)) }) { ArticleRow(a, states[a.id], m) }; HorizontalDivider() } }
        }
    }
}
