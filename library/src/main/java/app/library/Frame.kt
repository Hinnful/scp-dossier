package app.library

import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.*
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.core.view.WindowCompat
import app.scpdossier.library.R
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest

/** The whole app in its theme: [dark] true, false, or null for the phone's own. */
fun ComponentActivity.start(dark: @Composable () -> Boolean?, content: @Composable (dark: Boolean) -> Unit) = setContent {
    LaunchedEffect(Unit) {
        // The header and the bottom bar are dark in both themes.
        val style = SystemBarStyle.dark(Color.Transparent.toArgb())
        enableEdgeToEdge(style, style)
        window.isNavigationBarContrastEnforced = false
    }
    val d = dark() ?: isSystemInDarkTheme()
    Themed(d) { content(d) }
}

/** The bottom bar and the header take care of the other sides. */
private val SideInsets @Composable get() = WindowInsets.systemBars.union(WindowInsets.displayCutout).only(WindowInsetsSides.Horizontal)

@Composable
internal fun HeaderTitle(text: String) = Text(text, maxLines = 1, overflow = TextOverflow.Ellipsis, style = headerStyle)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun Header(title: @Composable () -> Unit, back: (() -> Unit)?, tools: List<Tool>, scroll: TopAppBarScrollBehavior? = null, brand: Boolean = false, insets: WindowInsets = TopAppBarDefaults.windowInsets) = TopAppBar(
    title, Modifier.siteHeader(), { if (back != null) PicButton(Pic.Back, "Назад", press = back) }, { for (a in tools) ToolButton(a) },
    if (brand) Measure.brand else TopAppBarDefaults.TopAppBarExpandedHeight, insets, headerColors(), scroll,
)

/** Words typed in a header, in place of its title. */
class Find(val value: String, val hint: String, val set: (String) -> Unit)

@Composable
private fun FindField(f: Find) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    TextField(
        f.value, f.set, Modifier.fillMaxWidth().focusRequester(focus), singleLine = true, placeholder = { Text(f.hint) },
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), colors = bareField(Color.Transparent, LocalContentColor.current),
    )
}

/** A page under the site's header. [hides] lets the header go away with the scroll; [find] stands in place of the title. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Page(title: String, back: (() -> Unit)? = null, tools: List<Tool> = emptyList(), hides: Boolean = false, find: Find? = null, content: @Composable () -> Unit) {
    val scroll = if (hides) TopAppBarDefaults.enterAlwaysScrollBehavior() else null
    Scaffold(if (scroll == null) Modifier else Modifier.nestedScroll(scroll.nestedScrollConnection), contentWindowInsets = SideInsets, topBar = { Header({ if (find == null) HeaderTitle(title) else FindField(find) }, back, tools, scroll) }) { pad ->
        Stack(Modifier.padding(pad).fillMaxSize()) { content() }
    }
}

/** A search over everything: a bar on the first page that opens over the whole screen with its [found]. */
class Wide(val on: Boolean, val value: String, val hint: String, val set: (String) -> Unit, val open: () -> Unit, val close: () -> Unit, val found: @Composable () -> Unit)

/** The first page: the app's name and motto under its emblem, the search over everything, the page itself. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FirstPage(title: String, motto: String, wide: Wide?, content: @Composable () -> Unit) {
    val scroll = TopAppBarDefaults.enterAlwaysScrollBehavior()
    Scaffold(
        Modifier.nestedScroll(scroll.nestedScrollConnection), contentWindowInsets = SideInsets,
        topBar = {
            AnimatedVisibility(wide?.on != true, enter = expandVertically(), exit = shrinkVertically()) {
                Header({
                    Line {
                        if (!LocalDark.current) Image(painterResource(R.drawable.scp_logo), null, Modifier.padding(end = Space.m).size(Measure.logo))
                        Stack { HeaderTitle(title); Words(motto, Say.Motto) }
                    }
                }, null, emptyList(), scroll, brand = true)
            }
        },
    ) { pad ->
        Box(Modifier.padding(pad).consumeWindowInsets(pad).fillMaxSize()) {
            if (wide == null) content() else {
                Box(Modifier.padding(top = Measure.search - Space.l)) { content() }
                Box(Modifier.fillMaxWidth().height(Measure.search).background(MaterialTheme.colorScheme.background))
                WideSearch(wide, Modifier.align(Alignment.TopCenter))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WideSearch(w: Wide, modifier: Modifier) {
    val focus = LocalFocusManager.current
    val window = LocalActivity.current?.window
    val light = w.on && !LocalDark.current
    DisposableEffect(light) {
        // The open search is white up to the top edge.
        val bars = window?.let { WindowCompat.getInsetsController(it, it.decorView) }
        fun set(x: Boolean) { bars?.isAppearanceLightStatusBars = x; bars?.isAppearanceLightNavigationBars = x }
        if (light) set(true)
        onDispose { if (light) set(false) }
    }
    val expand = { x: Boolean -> if (x) w.open() else w.close() }
    SearchBar(
        inputField = {
            SearchBarDefaults.InputField(
                w.value, w.set, { focus.clearFocus() }, w.on, expand, placeholder = { Text(w.hint, maxLines = 1) },
                leadingIcon = { if (w.on) PicButton(Pic.Back, "Назад", press = w.close) else Glyph(Pic.Search) },
                trailingIcon = if (w.value.isEmpty()) null else ({ PicButton(Pic.Clear, "Очистить") { w.set("") } }),
            )
        },
        expanded = w.on, onExpandedChange = expand, modifier = modifier.padding(horizontal = if (w.on) Space.none else Space.l),
        colors = SearchBarDefaults.colors(containerColor = if (w.on) Ground.Page.color else Ground.Raised.color), tonalElevation = Space.none,
    ) { w.found() }
}

/** A tab of the bottom bar; [news] puts a dot on it, said by these words. */
class TabLook(val pic: Pic, val label: String, val news: String? = null)

/** A message at the bottom, with a way back when there is one. */
class Note(val text: String, val undo: (() -> Unit)? = null)

@Composable
internal fun rememberNotes(notes: Flow<Note>): SnackbarHostState {
    val host = remember { SnackbarHostState() }
    LaunchedEffect(notes) { notes.collectLatest { if (host.showSnackbar(it.text, it.undo?.let { "Вернуть" }, duration = SnackbarDuration.Short) == SnackbarResult.ActionPerformed) it.undo?.invoke() } }
    return host
}

/** The app's frame: tabs at the bottom, and the page of the open one. [inner] names a page opened inside a tab; the pages move by where they stand. */
@Composable
fun Frame(tabs: List<TabLook>, tab: Int, inner: String?, notes: Flow<Note>, bar: Boolean, press: (Int) -> Unit, page: @Composable (tab: Int, inner: String?) -> Unit) {
    val keeper = rememberSaveableStateHolder()
    val host = rememberNotes(notes)
    Scaffold(
        contentWindowInsets = WindowInsets(0), snackbarHost = { SnackbarHost(host) },
        bottomBar = {
            AnimatedVisibility(bar, enter = expandVertically(), exit = shrinkVertically()) {
                NavigationBar(Modifier.siteHeader(down = false), containerColor = Color.Transparent) {
                    tabs.forEachIndexed { i, t -> NavigationBarItem(tab == i, { press(i) }, {
                        BadgedBox({ if (t.news != null) Badge(Modifier.size(Measure.dot).semantics { contentDescription = t.news }, containerColor = alertOnBar) }) { Glyph(t.pic) }
                    }, label = { Text(t.label) }, colors = tabColors()) }
                }
            }
        },
    ) { pad ->
        AnimatedContent(tab to inner, Modifier.padding(pad).consumeWindowInsets(pad).fillMaxSize(), transitionSpec = {
            val from = initialState; val to = targetState
            when {
                from.first != to.first -> fadeIn(tween(210, 90)) togetherWith fadeOut(tween(90))
                to.second != null -> slideInHorizontally { it / 5 } + fadeIn(tween(210, 60)) togetherWith slideOutHorizontally { -it / 5 } + fadeOut(tween(90))
                else -> slideInHorizontally { -it / 5 } + fadeIn(tween(210, 60)) togetherWith slideOutHorizontally { it / 5 } + fadeOut(tween(90))
            }
        }) { p -> keeper.SaveableStateProvider(p.toString()) { page(p.first, p.second) } }
    }
}

// ── What a screen asks of the phone ──

/** The phone's own Back. */
@Composable
fun OnBack(enabled: Boolean = true, back: () -> Unit) = BackHandler(enabled, back)

/** Asks where to save a file, and [then] hands the place on. Answers what opens the question, given the file's name. */
@Composable
fun askWhereToSave(type: String, then: (Uri) -> Unit): (String) -> Unit { val l = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(type)) { it?.let(then) }; return { l.launch(it) } }

@Composable
fun askForFile(types: List<String>, then: (Uri) -> Unit): () -> Unit { val l = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let(then) }; return { l.launch(types.toTypedArray()) } }
