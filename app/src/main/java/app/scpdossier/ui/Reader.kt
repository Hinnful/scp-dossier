package app.scpdossier.ui

import android.net.Uri
import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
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
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Reader(m: AppModel, opened: Opened, dark: Boolean) {
    val id = opened.id
    val context = LocalContext.current
    val settings by m.app.settings.collectAsStateWithLifecycle()
    val states by m.states.collectAsStateWithLifecycle()
    var load by remember { mutableStateOf<Load>(Load.Wait) }
    var attempt by remember { mutableIntStateOf(0) }
    var bar by remember { mutableStateOf(false) }
    var shown by remember { mutableStateOf(false) }
    var view by remember { mutableStateOf<ArticleView?>(null) }
    var author by remember { mutableStateOf(false) }

    FullScreen()
    LaunchedEffect(attempt) {
        load = Load.Wait
        load = try {
            val p = m.app.pages.load(id)
            val to = p.redirect?.let { Pages.articleId(Uri.parse(SITE).buildUpon().path(it.substringAfter(".net")).build()) }
            if (to != null && to != id) { m.replaceTop(to); return@LaunchedEffect }
            Load.Ready(p, m.app.dao.state(id) ?: StateRow(id))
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

    Box(Modifier.fillMaxSize().background(if (dark) Color(0xFF121212) else Color.White)) {
        when (val l = load) {
            Load.Wait -> CircularProgressIndicator(Modifier.align(Alignment.Center))
            is Load.Failed -> {
                Column(Modifier.align(Alignment.Center).padding(24.dp), Arrangement.spacedBy(12.dp), Alignment.CenterHorizontally) {
                    Text(l.message, color = MaterialTheme.colorScheme.onBackground, textAlign = TextAlign.Center)
                    Button({ attempt++ }) { Text("Повторить") }
                    TextButton({ openInBrowser(context, Uri.parse("$SITE/$id")) }) { Text("Открыть в браузере") }
                    TextButton(m::back) { Text("Назад") }
                }
            }
            is Load.Ready -> {
                var siteStyle by remember { mutableStateOf(l.state.siteStyle) }
                var position by remember { mutableStateOf(l.state.position) }
                var anchor by remember { mutableStateOf(opened.anchor) }
                val zoom = (settings.textPercent * LocalConfiguration.current.fontScale).roundToInt()
                val back = if (siteStyle) Color.White else if (dark) Color(0xFF121212) else Color.White
                key(siteStyle, dark) {
                    AndroidView(
                        factory = { c ->
                            shown = false
                            lateinit var v: ArticleView
                            v = ArticleView(c, m.app.pages, l.page, dark, siteStyle, object : ArticleEvents {
                                override fun shown() { v.post { shown = true } }
                                override fun tap() { v.post { bar = !bar } }
                                override fun end() { m.markRead(id) }
                                override fun position(json: String) { v.post { position = json }; m.savePosition(id, json) }
                                override fun loaded() { m.markReady(id) }
                                override fun link(uri: Uri) {
                                    val to = Pages.articleId(uri)
                                    if (to != null) m.open(to, uri.fragment) else openInBrowser(context, siteLink(uri))
                                }
                            })
                            v.layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                            v.setBackgroundColor(back.toArgb())
                            v.settings.textZoom = zoom
                            v.setOnScrollChangeListener { _, _, y, _, old -> if (y != old) bar = false }
                            v.open(position, anchor)
                            anchor = null
                            view = v
                            v
                        },
                        modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.displayCutout).alpha(if (shown) 1f else 0f),
                        update = { if (it.settings.textZoom != zoom) it.settings.textZoom = zoom },
                        onRelease = { if (view === it) view = null; it.destroy() },
                    )
                }
                if (!shown) CircularProgressIndicator(Modifier.align(Alignment.Center))
                if (bar) ReaderBar(m, l.page, states[id]?.bookmarkedAt != null, siteStyle,
                    onSiteStyle = { siteStyle = !siteStyle; bar = false; m.setSiteStyle(id, siteStyle) },
                    onAuthor = { author = true })
                if (author) AuthorDialog(l.page) { author = false }
            }
        }
    }
}

/** Old addresses of the site lead to files or lists: show them on the current one. */
private fun siteLink(u: Uri) = if (u.host in Pages.SITE_HOSTS && u.scheme == "http") u.buildUpon().scheme("https").build() else u

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReaderBar(m: AppModel, page: Page, bookmarked: Boolean, siteStyle: Boolean, onSiteStyle: () -> Unit, onAuthor: () -> Unit) {
    val context = LocalContext.current
    val settings by m.app.settings.collectAsStateWithLifecycle()
    var size by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    TopAppBar(
        title = {},
        navigationIcon = { IconButton(m::back) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Назад") } },
        actions = {
            IconButton({ m.app.toggleBookmark(page.id, page.title) }) {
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
                    DropdownMenuItem({ Text("Оформление сайта") }, { menu = false; onSiteStyle() }, trailingIcon = { if (siteStyle) Icon(Icons.Filled.Check, "Включено") })
                    DropdownMenuItem({ Text("Открыть в браузере") }, { menu = false; openInBrowser(context, Uri.parse("$SITE/${page.id}")) })
                    DropdownMenuItem({ Text("Автор и лицензия") }, { menu = false; onAuthor() })
                }
            }
        },
        windowInsets = WindowInsets.displayCutout.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
        colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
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

@Composable
private fun FullScreen() {
    val window = LocalActivity.current?.window ?: return
    DisposableEffect(window) {
        val c = WindowCompat.getInsetsController(window, window.decorView)
        c.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        c.hide(WindowInsetsCompat.Type.systemBars())
        onDispose { c.show(WindowInsetsCompat.Type.systemBars()) }
    }
}
