package app.scpdossier.ui

import androidx.activity.compose.LocalActivity
import androidx.compose.animation.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.scpdossier.AppModel
import app.scpdossier.R
import app.scpdossier.TextHits
import app.scpdossier.data.*
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CatalogScreen(m: AppModel) {
    val sections by m.sections.collectAsStateWithLifecycle()
    val searching by m.searching.collectAsStateWithLifecycle()
    val update by m.app.update.collectAsStateWithLifecycle()
    val scroll = TopAppBarDefaults.enterAlwaysScrollBehavior()
    Scaffold(
        Modifier.nestedScroll(scroll.nestedScrollConnection), contentWindowInsets = SideInsets,
        topBar = {
            AnimatedVisibility(!searching, enter = expandVertically(), exit = shrinkVertically()) {
                SiteBar({
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (!LocalDark.current) Image(painterResource(R.drawable.scp_logo), null, Modifier.padding(end = 12.dp).size(56.dp))
                        Column {
                            HeaderTitle("SCP Dossier")
                            Text("Обезопасить. Удержать. Сохранить.", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold,
                                color = if (LocalDark.current) MaterialTheme.colorScheme.onSurfaceVariant else Color(0xFFF0F0C0))
                        }
                    }
                }, scroll, height = 88.dp)
            }
        },
    ) { pad ->
        val s = sections
        if (s == null || s.all.all { it.size == 0 }) { FirstLoad(update, Modifier.padding(pad)) { m.app.refresh() }; return@Scaffold }
        Box(Modifier.padding(pad).consumeWindowInsets(pad).fillMaxSize()) {
            Contents(m, s)
            Box(Modifier.fillMaxWidth().height(SEARCH_HEIGHT).background(MaterialTheme.colorScheme.background))
            WideSearch(m, searching, Modifier.align(Alignment.TopCenter))
        }
    }
}

private val SEARCH_HEIGHT = 72.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WideSearch(m: AppModel, on: Boolean, modifier: Modifier) {
    val query by m.wideQuery.collectAsStateWithLifecycle()
    val listing by m.wideListing.collectAsStateWithLifecycle()
    val focus = LocalFocusManager.current
    val window = LocalActivity.current?.window
    val light = on && !LocalDark.current
    DisposableEffect(light) {
        // The open search is white up to the top edge.
        val bars = window?.let { WindowCompat.getInsetsController(it, it.decorView) }
        fun set(x: Boolean) { bars?.isAppearanceLightStatusBars = x; bars?.isAppearanceLightNavigationBars = x }
        if (light) set(true)
        onDispose { if (light) set(false) }
    }
    val expand = { x: Boolean -> if (x) m.searching.value = true else m.closeSearch() }
    SearchBar(
        inputField = {
            SearchBarDefaults.InputField(
                query, { m.wideQuery.value = it }, { focus.clearFocus() }, on, expand,
                placeholder = { Text("Номер, название или текст", maxLines = 1) },
                leadingIcon = { if (on) IconButton(m::closeSearch) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Назад") } else Icon(Icons.Filled.Search, null) },
                trailingIcon = if (query.isEmpty()) null else ({ IconButton({ m.wideQuery.value = "" }) { Icon(Icons.Filled.Close, "Очистить") } }),
            )
        },
        expanded = on, onExpandedChange = expand, modifier = modifier.padding(horizontal = if (on) 0.dp else 16.dp),
        colors = SearchBarDefaults.colors(containerColor = if (on) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.surfaceContainerHigh),
        tonalElevation = 0.dp,
    ) {
        val l = listing
        when {
            query.isBlank() -> {}
            l == null -> Box(Modifier.fillMaxWidth().padding(32.dp), Alignment.Center) { CircularProgressIndicator() }
            l.all.isEmpty() && l.text !is TextHits.Loading -> Column(Modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Ничего не найдено")
                if (l.text is TextHits.Offline) Text("Поиск по тексту недоступен офлайн", Modifier.padding(top = 8.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            else -> {
                val state = rememberLazyListState()
                LaunchedEffect(query) { if (state.firstVisibleItemIndex > 0 && !state.isScrollInProgress) state.scrollToItem(0) }
                Results(m, l, state)
            }
        }
    }
}

val blockColor @Composable get() = MaterialTheme.colorScheme.run { if (LocalDark.current) surfaceContainerLow else surface }

@Composable
fun Block(title: String?, content: @Composable ColumnScope.() -> Unit) = OutlinedCard(
    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
    colors = CardDefaults.outlinedCardColors(containerColor = blockColor),
) {
    if (title != null) Text(title, Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    content()
}

@Composable
fun BlockRow(label: String, value: String? = null, icon: (@Composable () -> Unit)? = null, onClick: () -> Unit) = ListItem(
    { Text(label, color = linkColor(false), fontWeight = FontWeight.SemiBold) }, Modifier.clickable(onClick = onClick), leadingContent = icon,
    trailingContent = {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (value != null) Text(value, style = MaterialTheme.typography.bodyMedium)
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null)
        }
    },
    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
)

@Composable
private fun Contents(m: AppModel, s: Sections) {
    val open = { x: Section -> m.section.value = x.id }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = SEARCH_HEIGHT - 6.dp, bottom = 10.dp)) {
        item {
            Block("Объекты по сериям") {
                Cells(s.series, 5, open)
                BlockRow(s.ru.label, grouped(s.ru.size)) { open(s.ru) }
            }
        }
        item { Block("Объекты других филиалов") { Cells(s.branches, 6, open) } }
        item {
            Block("О Фонде") {
                val rows = listOfNotNull(s.taskForces?.let { t -> Triple("Мобильные опергруппы", null) { m.open(t.id) } }) + s.about.map { x -> Triple(x.label, grouped(x.size)) { open(x) } }
                rows.forEachIndexed { i, (label, n, act) ->
                    if (i > 0) HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                    BlockRow(label, n, onClick = act)
                }
            }
        }
        for ((title, list) in listOf("Рассказы" to s.tales, "Особые списки" to s.special)) if (list.isNotEmpty()) item {
            Block(title) {
                list.forEachIndexed { i, x ->
                    if (i > 0) HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                    BlockRow(x.label, grouped(x.size)) { open(x) }
                }
            }
        }
        item { Block(null) { BlockRow("Случайный объект", icon = { Icon(Icons.Filled.Shuffle, null) }, onClick = m::randomObject) } }
    }
}

@Composable
private fun Cells(list: List<Section>, columns: Int, open: (Section) -> Unit) = Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), Arrangement.spacedBy(6.dp)) {
    for (row in list.chunked(columns)) Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        for (x in row) FilledTonalButton(
            { open(x) }, Modifier.weight(1f).heightIn(min = 48.dp), shape = MaterialTheme.shapes.small, contentPadding = PaddingValues(0.dp),
            colors = ButtonDefaults.filledTonalButtonColors(MaterialTheme.colorScheme.surfaceContainerHighest, linkColor(false)),
        ) { Text(x.label, maxLines = 1, fontWeight = FontWeight.SemiBold) }
        repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun SectionScreen(m: AppModel, id: String) {
    val sections by m.sections.collectAsStateWithLifecycle()
    val states by m.states.collectAsStateWithLifecycle()
    val s = sections?.byId?.get(id)
    var find by rememberSaveable { mutableStateOf<String?>(null) }
    val list = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val leave = { if (find != null) find = null else m.section.value = null }
    androidx.activity.compose.BackHandler(find != null) { find = null }

    Scaffold(contentWindowInsets = SideInsets, topBar = {
        SiteBar({ find.let { f -> if (f == null) HeaderTitle(s?.title.orEmpty()) else FindField(f) { find = it } } }, back = leave) {
            if (find == null) IconButton({ find = "" }) { Icon(Icons.Filled.Search, "Найти в разделе") }
            else if (find != "") IconButton({ find = "" }) { Icon(Icons.Filled.Close, "Очистить") }
        }
    }) { pad ->
        if (s == null) return@Scaffold
        Column(Modifier.padding(pad).fillMaxSize()) {
            val q = find.orEmpty()
            if (q.isNotBlank()) {
                val found = remember(q, s) { search(s.groups.flatMap { it.articles }, q, comparator(SortBy.Number, false)) }
                if (found.isEmpty()) Text("Ничего не найдено", Modifier.padding(24.dp).align(Alignment.CenterHorizontally))
                LazyColumn(Modifier.fillMaxSize()) { items(found, key = { it.id }) { SeriesRow(it, states[it.id], m) } }
                return@Column
            }
            val starts = remember(s) { s.groups.runningFold(0) { n, g -> n + g.articles.size + 1 } }
            val current by remember(s) { derivedStateOf {
                if (!list.canScrollForward && list.canScrollBackward) s.groups.lastIndex
                else starts.indexOfLast { it <= list.firstVisibleItemIndex }.coerceIn(0, s.groups.lastIndex)
            } }
            if (s.groups.size > 1) PrimaryScrollableTabRow(current, edgePadding = 8.dp, minTabWidth = 56.dp) {
                s.groups.forEachIndexed { i, g ->
                    Tab(i == current, { scope.launch { list.scrollToItem(starts[i]) } }, text = { Text(g.tab) }, unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            LazyColumn(Modifier.fillMaxSize(), list) {
                for (g in s.groups) {
                    stickyHeader(key = "group " + g.label) {
                        Text(g.label, Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(horizontal = 16.dp, vertical = 8.dp), style = MaterialTheme.typography.titleSmall)
                    }
                    items(g.articles, key = { it.id }) { SeriesRow(it, states[it.id], m) }
                }
            }
        }
    }
}

@Composable
private fun FindField(value: String, set: (String) -> Unit) {
    val focus = remember { FocusRequester() }
    val color = LocalContentColor.current
    LaunchedEffect(Unit) { focus.requestFocus() }
    TextField(
        value, set, Modifier.fillMaxWidth().focusRequester(focus), singleLine = true, placeholder = { Text("Найти в разделе") },
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        colors = TextFieldDefaults.colors(
            focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent, focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
            focusedTextColor = color, unfocusedTextColor = color, cursorColor = color, focusedPlaceholderColor = color.copy(alpha = .7f), unfocusedPlaceholderColor = color.copy(alpha = .7f),
        ),
    )
}
