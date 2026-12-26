package app.scpdossier.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.scpdossier.AppModel
import app.scpdossier.Listing
import app.scpdossier.TextHits
import app.scpdossier.Update
import app.scpdossier.data.*

@Composable
fun CatalogScreen(m: AppModel) {
    val query by m.query.collectAsStateWithLifecycle()
    val filters by m.filters.collectAsStateWithLifecycle()
    val listing by m.listing.collectAsStateWithLifecycle()
    val catalog by m.app.catalog.collectAsStateWithLifecycle()
    val update by m.app.update.collectAsStateWithLifecycle()

    if (catalog?.articles.isNullOrEmpty()) {
        FirstLoad(update) { m.app.refresh() }
        return
    }
    Column(Modifier.fillMaxSize()) {
        SearchField(query) { m.query.value = it }
        FilterChips(m, filters, catalog!!)
        SortRow(listing, filters, m::set)
        HorizontalDivider()
        val l = listing
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when {
                l == null -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                l.all.isEmpty() && l.text !is TextHits.Loading -> Column(Modifier.align(Alignment.Center).padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Ничего не найдено", style = MaterialTheme.typography.bodyLarge)
                    if (l.text is TextHits.Offline) Text("Поиск по тексту недоступен офлайн", Modifier.padding(top = 8.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    TextButton(m::reset, Modifier.padding(top = 8.dp)) { Text("Сбросить фильтры") }
                }
                else -> Results(m, l)
            }
        }
        HorizontalDivider()
        Button(m::random, Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp).heightIn(min = 48.dp), enabled = l != null && l.all.isNotEmpty()) {
            Icon(Icons.Filled.Shuffle, null, Modifier.size(ButtonDefaults.IconSize))
            Spacer(Modifier.width(ButtonDefaults.IconSpacing))
            Text("Случайная из списка")
        }
    }
}

@Composable
private fun FirstLoad(update: Update, retry: () -> Unit) = Box(Modifier.fillMaxSize().padding(24.dp), Alignment.Center) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        if (update is Update.Failed) {
            Text("Каталог не загрузился. ${update.message}.", textAlign = TextAlign.Center)
            Button(retry) { Text("Повторить") }
        } else {
            CircularProgressIndicator()
            Text("Загружаю каталог")
        }
    }
}

@Composable
private fun SearchField(value: String, set: (String) -> Unit) {
    val focus = LocalFocusManager.current
    TextField(
        value, set, Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp),
        placeholder = { Text("Номер, название или текст", maxLines = 1) },
        leadingIcon = { Icon(Icons.Filled.Search, null) },
        trailingIcon = if (value.isEmpty()) null else ({ IconButton({ set("") }) { Icon(Icons.Filled.Close, "Очистить") } }),
        singleLine = true,
        shape = MaterialTheme.shapes.medium,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
        colors = TextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh, unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
        ),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FilterChips(m: AppModel, f: Filters, c: Catalog) {
    var classes by remember { mutableStateOf(false) }
    var more by remember { mutableStateOf(false) }
    var threshold by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp), Arrangement.spacedBy(8.dp)) {
        FilterChip(f.classes.isNotEmpty(), { classes = true }, {
            Text(when (f.classes.size) { 0 -> "Все классы"; 1 -> tagLabel(f.classes.first()); else -> "Классы: ${f.classes.size}" })
        })
        Box {
            FilterChip(f.threshold != null, { threshold = true }, { Text(f.threshold?.let { "От +${grouped(it)}" } ?: "Любой рейтинг") })
            DropdownMenu(threshold, { threshold = false }) {
                for (n in listOf(null, 100, 250, 500, 1000)) DropdownMenuItem(
                    { Text(n?.let { "От +${grouped(it)}" } ?: "Любой") },
                    { threshold = false; m.set(f.copy(threshold = n)) },
                    trailingIcon = { if (f.threshold == n) Icon(Icons.Filled.Check, "Выбрано") },
                )
            }
        }
        FilterChip(f.unread, { m.set(f.copy(unread = !f.unread)) }, { Text("Не читал") })
        FilterChip(f.extra > 0, { more = true }, { Text(if (f.extra > 0) "Ещё: ${f.extra}" else "Ещё") })
    }
    if (classes) ModalBottomSheet({ classes = false }) {
        val counts = remember(c) { c.articles.flatMap { it.classes }.groupingBy { it }.eachCount().entries.sortedByDescending { it.value } }
        LazyColumn {
            item { SheetTitle("Класс") }
            items(counts) { (tag, n) ->
                CheckRow(tag in f.classes, { m.set(f.copy(classes = f.classes.toggle(tag))) }, n) { Text(tagLabel(tag), color = classColor(tag)) }
            }
            item { TextButton({ m.set(f.copy(classes = emptySet())) }, Modifier.padding(8.dp), enabled = f.classes.isNotEmpty()) { Text("Все классы") } }
        }
    }
    if (more) MoreSheet(f, c, m::set) { more = false }
}

private fun <T> Set<T>.toggle(x: T) = if (x in this) this - x else this + x

@Composable
private fun SheetTitle(s: String) = Text(s, Modifier.padding(horizontal = 24.dp, vertical = 12.dp), style = MaterialTheme.typography.titleMedium)

@Composable
private fun CheckRow(checked: Boolean, toggle: () -> Unit, count: Int, label: @Composable () -> Unit) = ListItem(
    label, Modifier.clickable(onClick = toggle), leadingContent = { Checkbox(checked, null) }, trailingContent = { Text(grouped(count)) },
    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun MoreSheet(f: Filters, c: Catalog, set: (Filters) -> Unit, close: () -> Unit) {
    val counts = remember(c) {
        c.articles.flatMap { it.tags }.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }
    }
    val branches = remember(counts) { counts.filter { it.key.startsWith("филиал:") } }
    val tags = remember(counts) {
        counts.filter { (t, _) ->
            !t.startsWith("филиал:") && !t.startsWith("класс:") && t != "структура:объект" && t != "структура:рассказ" && !t.substringAfter(':').startsWith("_")
        }
    }
    var find by remember { mutableStateOf("") }
    val shown = remember(tags, find, f.tags) {
        val q = fold(find.trim())
        tags.filter { fold(tagLabel(it.key)).contains(q) }.sortedByDescending { it.key in f.tags }
    }
    ModalBottomSheet(close, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        LazyColumn(Modifier.fillMaxWidth()) {
            item {
                SheetTitle("Тип")
                FlowRow(Modifier.padding(horizontal = 24.dp), Arrangement.spacedBy(8.dp)) {
                    for (k in Kind.entries) FilterChip(f.kind == k, { set(f.copy(kind = k)) }, { Text(k.label) })
                }
                SheetTitle("Филиал")
                FlowRow(Modifier.padding(horizontal = 24.dp), Arrangement.spacedBy(8.dp)) {
                    for ((b, _) in branches) FilterChip(b in f.branches, { set(f.copy(branches = f.branches.toggle(b))) }, { Text(b.substringAfter(':').uppercase()) })
                }
                SheetTitle("Теги")
                OutlinedTextField(find, { find = it }, Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 4.dp), placeholder = { Text("Найти тег") }, singleLine = true)
            }
            items(shown, key = { it.key }) { (tag, n) ->
                ListItem(
                    { Text(tagLabel(tag)) }, Modifier.clickable { set(f.copy(tags = f.tags.toggle(tag))) },
                    supportingContent = if (':' in tag) ({ Text(tag.substringBefore(':').replace('_', ' ').replaceFirstChar { it.uppercase() }) }) else null,
                    leadingContent = { Checkbox(tag in f.tags, null) }, trailingContent = { Text(grouped(n)) },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                )
            }
        }
    }
}

@Composable
private fun SortRow(l: Listing?, f: Filters, set: (Filters) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Text(if (l == null) "" else "Найдено: ${grouped(l.all.size)}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Box {
            TextButton({ open = true }) { Text("${f.sort.label} ${if (f.descending) "↓" else "↑"}") }
            DropdownMenu(open, { open = false }) {
                for (s in SortBy.entries) DropdownMenuItem({ Text(s.label) }, { open = false; set(f.copy(sort = s)) },
                    trailingIcon = { if (f.sort == s) Icon(Icons.Filled.Check, "Выбрано") })
                HorizontalDivider()
                for ((d, label) in listOf(true to "По убыванию", false to "По возрастанию")) DropdownMenuItem({ Text(label) }, { open = false; set(f.copy(descending = d)) },
                    trailingIcon = { if (f.descending == d) Icon(Icons.Filled.Check, "Выбрано") })
            }
        }
    }
}

@Composable
private fun Results(m: AppModel, l: Listing) {
    val states by m.states.collectAsStateWithLifecycle()
    LazyColumn(Modifier.fillMaxSize(), m.listState) {
        items(l.found, key = { it.id }) { ArticleRowView(it, it.id in l.read, states[it.id]?.bookmarkedAt != null, m) }
        if (l.text !is TextHits.None && !(l.text is TextHits.Found && l.inText.isEmpty())) {
            item(key = "text") {
                Text("В тексте", Modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 8.dp), style = MaterialTheme.typography.titleSmall)
                val note = when (l.text) {
                    is TextHits.Offline -> "Поиск по тексту недоступен офлайн"
                    is TextHits.Failed -> "Сайт не ответил на поиск по тексту"
                    is TextHits.Loading -> "Ищу"
                    else -> null
                }
                if (note != null) Text(note, Modifier.padding(horizontal = 16.dp, vertical = 8.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            items(l.inText, key = { it.id }) { ArticleRowView(it, it.id in l.read, states[it.id]?.bookmarkedAt != null, m) }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ArticleRowView(a: Article, read: Boolean, bookmarked: Boolean, m: AppModel) {
    val haptic = LocalHapticFeedback.current
    val dim = MaterialTheme.colorScheme.onSurfaceVariant
    Column(Modifier.combinedClickable(
        onLongClickLabel = if (bookmarked) "Убрать из закладок" else "В закладки",
        onLongClick = { haptic.performHapticFeedback(HapticFeedbackType.LongPress); m.app.toggleBookmark(a.id, a.name) },
        onClick = { m.open(a.id) },
    )) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            a.number?.let {
                Text(it, Modifier.width(64.dp), fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold,
                    fontSize = if (it.length <= 5) 18.sp else 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Column(Modifier.weight(1f)) {
                Text(a.name, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                val classes = a.classes.map { tagLabel(it) to classColor(it) }
                if (classes.isNotEmpty()) Text(buildAnnotatedString {
                    classes.forEachIndexed { i, (name, color) -> if (i > 0) append(", "); withStyle(SpanStyle(color = color)) { append(name) } }
                }, style = MaterialTheme.typography.bodyMedium, color = dim)
            }
            Column(horizontalAlignment = Alignment.End) {
                val rated = a.percentile != null
                Text(a.ratingText, style = MaterialTheme.typography.bodyMedium, fontWeight = if (rated) FontWeight.Bold else null, color = if (rated) Color.Unspecified else dim)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (bookmarked) Icon(Icons.Filled.Bookmark, "В закладках", Modifier.size(14.dp), dim)
                    Text(if (read) "прочитано" else "новая", Modifier.padding(start = 2.dp), style = MaterialTheme.typography.bodySmall, color = dim)
                }
            }
        }
        HorizontalDivider()
    }
}

@Composable
fun BookmarksScreen(m: AppModel) {
    val list by m.bookmarks.collectAsStateWithLifecycle()
    val states by m.states.collectAsStateWithLifecycle()
    val l = list ?: return
    if (l.isEmpty()) Box(Modifier.fillMaxSize().padding(24.dp), Alignment.Center) {
        Text("Закладок пока нет. Чтобы добавить, удерживай статью в каталоге.", textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
    } else LazyColumn(Modifier.fillMaxSize()) {
        items(l, key = { it.id }) { ArticleRowView(it, states[it.id]?.read == true, true, m) }
    }
}
