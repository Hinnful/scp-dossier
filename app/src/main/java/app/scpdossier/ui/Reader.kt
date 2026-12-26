package app.scpdossier.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.scpdossier.AppModel
import app.scpdossier.Opened
import app.scpdossier.data.*
import java.io.IOException
import kotlin.math.roundToInt

private sealed interface Load {
    data object Wait : Load
    data class Ready(val page: Page, val state: StateRow) : Load
    data class Failed(val message: String) : Load
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun Reader(m: AppModel, opened: Opened, dark: Boolean) {
    val id = opened.id
    val context = LocalContext.current
    val settings by m.app.settings.collectAsStateWithLifecycle()
    val states by m.states.collectAsStateWithLifecycle()
    var load by remember { mutableStateOf<Load>(Load.Wait) }
    var attempt by remember { mutableIntStateOf(0) }
    var bar by remember { mutableStateOf(true) }
    var shown by remember { mutableStateOf(false) }
    var view by remember { mutableStateOf<ArticleView?>(null) }
    var author by remember { mutableStateOf(false) }

    val plain = if (dark) Color(0xFF121212) else Color.White
    var paper by remember { mutableStateOf(plain) }
    SystemBars(bar, paper.luminance() < .4f)
    val barHeight = barHeight()
    LaunchedEffect(attempt) {
        load = Load.Wait
        load = try {
            val state = m.app.dao.state(id) ?: StateRow(id)
            val saved = state.position?.let { org.json.JSONObject(it).optInt("part") } ?: 0
            val p = m.app.pages.load(id, opened.part ?: if (state.read) 0 else saved)
            val to = p.redirect?.let { Pages.articleId(Uri.parse(SITE).buildUpon().path(it.substringAfter(".net")).build()) }
            if (to != null && to != id) { m.replaceTop(to); return@LaunchedEffect }
            m.markSeen(id, p.title)
            Load.Ready(p, if (p.part == saved) state else state.copy(position = null))
        } catch (e: NoSuchPage) { Load.Failed("Такой страницы на сайте нет") }
        catch (e: HttpCode) { Load.Failed("Сайт ответил ошибкой ${e.code}") }
        catch (e: NotSaved) { Load.Failed("Статья не сохранена. Чтобы открыть её, нужен интернет.") }
        catch (e: IOException) { Load.Failed(e.message ?: "Статья не открылась") }
    }
    BackHandler {
        val v = view
        // Back from the footnotes to the place in the text.
        if (v != null && v.canGoBack()) v.goBack() else m.back()
    }

    Box(Modifier.fillMaxSize().background(paper)) {
        when (val l = load) {
            Load.Wait -> { SiteBar({ HeaderTitle(short(m, id, "")) }, back = m::back); CircularProgressIndicator(Modifier.align(Alignment.Center)) }
            is Load.Failed -> {
                LaunchedEffect(Unit) { bar = true }
                SiteBar({}, back = m::back)
                Column(Modifier.align(Alignment.Center).padding(24.dp), Arrangement.spacedBy(12.dp), Alignment.CenterHorizontally) {
                    Text(l.message, color = MaterialTheme.colorScheme.onBackground, textAlign = TextAlign.Center)
                    Button({ attempt++ }) { Text("Повторить") }
                    TextButton({ openInBrowser(context, Uri.parse("$SITE/$id")) }) { Text("Открыть в браузере") }
                }
            }
            is Load.Ready -> {
                var siteStyle by remember { mutableStateOf(!dark || l.state.siteStyle) }
                var position by remember { mutableStateOf(l.state.position) }
                var anchor by remember { mutableStateOf(opened.anchor) }
                val zoom = (settings.textPercent * LocalConfiguration.current.fontScale).roundToInt()
                val back = if (siteStyle) Color.White else if (dark) Color(0xFF121212) else Color.White
                val note = m.app.catalog.value?.byId?.get(id)?.takeIf { !it.info }?.let { a ->
                    val text = listOf(a.classText, "рейтинг ${a.ratingText}".takeIf { a.rated }.orEmpty()).filter { it.isNotEmpty() }.joinToString()
                    if (text.isEmpty()) null else String.format("#%06x", a.marker.color.toArgb() and 0xffffff) to text.replaceFirstChar { it.uppercase() }
                }
                key(siteStyle, dark) {
                    AndroidView(
                        factory = { c ->
                            shown = false
                            lateinit var v: ArticleView
                            v = ArticleView(c, m.app.pages, l.page, dark, siteStyle, object : ArticleEvents {
                                override fun shown() { v.post { shown = true } }
                                override fun tap() { v.post { bar = !bar } }
                                override fun end() { if (l.page.part == l.page.parts - 1) m.markRead(id) }
                                override fun position(json: String) { v.post { position = json }; m.savePosition(l.page, json) }
                                override fun background(color: Int) { v.post { if (siteStyle) { paper = Color(color); v.setBackgroundColor(color) } else paper = plain } }
                                override fun loaded() { if (l.page.parts == 1) m.markReady(id) }
                                override fun link(uri: Uri) {
                                    val to = Pages.articleId(uri)
                                    if (to != null) m.open(to, uri.fragment, Pages.part(uri) ?: if (to == id && l.page.parts > 1) 0 else null) else openInBrowser(context, siteLink(uri))
                                }
                            }, note)
                            v.layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                            v.setBackgroundColor(back.toArgb())
                            v.settings.textZoom = zoom
                            v.setOnScrollChangeListener { _, _, y, _, old -> if (y <= 0 || y < old - 6) bar = true else if (y > old + 2) bar = false }
                            v.open(position, anchor, barHeight)
                            anchor = null
                            view = v
                            v
                        },
                        modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.displayCutout.union(WindowInsets.navigationBarsIgnoringVisibility)).alpha(if (shown) 1f else 0f),
                        update = { if (it.settings.textZoom != zoom) it.settings.textZoom = zoom },
                        onRelease = { if (view === it) view = null; it.destroy() },
                    )
                }
                if (!shown) CircularProgressIndicator(Modifier.align(Alignment.Center))
                AnimatedVisibility(bar, enter = slideInVertically { -it }, exit = slideOutVertically { -it }) { ReaderBar(m, l.page, dark, states[id]?.bookmarkedAt != null, states[id]?.read == true, siteStyle,
                    onSiteStyle = { siteStyle = !siteStyle; bar = false; m.setSiteStyle(id, siteStyle) },
                    onAuthor = { author = true }) }
                if (author) AuthorDialog(l.page) { author = false }
            }
        }
    }
}

/** Old addresses of the site lead to files or lists: show them on the current one. */
private fun siteLink(u: Uri) = if (u.host in Pages.SITE_HOSTS && u.scheme == "http") u.buildUpon().scheme("https").build() else u

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReaderBar(m: AppModel, page: Page, dark: Boolean, bookmarked: Boolean, read: Boolean, siteStyle: Boolean, onSiteStyle: () -> Unit, onAuthor: () -> Unit) {
    val context = LocalContext.current
    val settings by m.app.settings.collectAsStateWithLifecycle()
    var size by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    TopAppBar(
        title = { HeaderTitle(short(m, page.id, page.title)) },
        modifier = Modifier.siteHeader(),
        navigationIcon = { IconButton(m::back) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Назад") } },
        actions = {
            IconButton({ m.toggleBookmark(page.id, page.title) }) {
                if (bookmarked) Icon(Icons.Filled.Bookmark, "Убрать из закладок") else Icon(Icons.Outlined.BookmarkBorder, "В закладки")
            }
            Box {
                IconButton({ size = true }) { Icon(Icons.Filled.FormatSize, "Размер текста") }
                DropdownMenu(size, { size = false }) {
                    Row(Modifier.padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        val p = settings.textPercent
                        IconButton({ m.app.set(settings.copy(textPercent = p - 10)) }, enabled = p > TEXT_RANGE.first) { Icon(Icons.Filled.Remove, "Мельче") }
                        Text("$p%", Modifier.width(52.dp), textAlign = TextAlign.Center)
                        IconButton({ m.app.set(settings.copy(textPercent = p + 10)) }, enabled = p < TEXT_RANGE.last) { Icon(Icons.Filled.Add, "Крупнее") }
                    }
                }
            }
            Box {
                IconButton({ menu = true }) { Icon(Icons.Filled.MoreVert, "Меню") }
                DropdownMenu(menu, { menu = false }) {
                    DropdownMenuItem({ Text("Поделиться") }, { menu = false; share(context, page.id, page.title) })
                    DropdownMenuItem({ Text(if (read) "Снять отметку о прочтении" else "Отметить прочитанным") }, { menu = false; m.setRead(page.id, page.title, !read) })
                    if (dark) DropdownMenuItem({ Text("Оформление сайта") }, { menu = false; onSiteStyle() }, trailingIcon = { if (siteStyle) Icon(Icons.Filled.Check, "Включено") })
                    if (page.part > 0) DropdownMenuItem({ Text("К первой части") }, { menu = false; m.open(page.id, part = 0) })
                    DropdownMenuItem({ Text("Открыть в браузере") }, { menu = false; openInBrowser(context, Uri.parse("$SITE/${page.id}")) })
                    DropdownMenuItem({ Text("Автор и лицензия") }, { menu = false; onAuthor() })
                }
            }
        },
        windowInsets = BarInsets,
        colors = siteBarColors(),
    )
}

@Composable
private fun AuthorDialog(p: Page, close: () -> Unit) {
    val context = LocalContext.current
    AlertDialog(
        close,
        confirmButton = { TextButton(close) { Text("Закрыть") } },
        dismissButton = { TextButton({ openInBrowser(context, Uri.parse(LICENSE)) }) { Text("Текст лицензии") } },
        title = { Text("Автор и лицензия") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(p.title)
                Text((if (p.authors.size > 1) "Авторы страницы: " else "Автор страницы: ") + p.authors.joinToString().ifEmpty { "не указан" })
                Text("Источник: $SITE/${p.id}")
                Text("Лицензия: CC BY-SA 3.0")
            }
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
private val BarInsets
    @Composable get() = WindowInsets.displayCutout.union(WindowInsets.statusBarsIgnoringVisibility).only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)

/** Height of the bar over the page in dp. The page itself starts below the display cutout. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun barHeight(): Int {
    val d = LocalDensity.current
    val inset = BarInsets.getTop(d) - WindowInsets.displayCutout.getTop(d)
    return with(d) { inset.toDp() + TopAppBarDefaults.TopAppBarExpandedHeight }.value.roundToInt()
}

private fun short(m: AppModel, id: String, title: String) = m.app.catalog.value?.byId?.get(id)?.let { a -> a.number?.let { "SCP-$it" } ?: a.name } ?: title

fun share(c: Context, id: String, title: String) {
    val i = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_SUBJECT, title).putExtra(Intent.EXTRA_TEXT, "$title\n$SITE/$id")
    c.startActivity(Intent.createChooser(i, null))
}

/** The status bar comes and goes together with the bar of the article. */
@Composable
private fun SystemBars(bar: Boolean, dark: Boolean) {
    val window = LocalActivity.current?.window ?: return
    LaunchedEffect(bar) {
        val c = WindowCompat.getInsetsController(window, window.decorView)
        if (bar) c.show(WindowInsetsCompat.Type.statusBars()) else c.hide(WindowInsetsCompat.Type.statusBars())
    }
    DisposableEffect(window, dark) {
        val c = WindowCompat.getInsetsController(window, window.decorView)
        c.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        c.isAppearanceLightNavigationBars = !dark
        onDispose { c.isAppearanceLightNavigationBars = false; c.show(WindowInsetsCompat.Type.systemBars()) }
    }
}
