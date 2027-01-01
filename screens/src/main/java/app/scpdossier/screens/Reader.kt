package app.scpdossier.screens

import android.net.Uri
import androidx.compose.runtime.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.scpdossier.*
import app.scpdossier.data.*
import app.scpdossier.data.Page
import app.library.*
import kotlinx.coroutines.flow.Flow
import java.io.IOException

private sealed interface Load {
    data object Wait : Load
    data class Ready(val page: Page, val state: StateRow) : Load
    data class Failed(val message: String) : Load
}

@Composable
fun ReaderScreen(m: AppModel, opened: Opened, dark: Boolean, notes: Flow<Note>) {
    val id = opened.id
    val settings by m.app.settings.collectAsStateWithLifecycle()
    val states by m.states.collectAsStateWithLifecycle()
    var load by remember { mutableStateOf<Load>(Load.Wait) }
    var attempt by remember { mutableIntStateOf(0) }
    var author by remember { mutableStateOf(false) }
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
    val l = load
    var siteStyle by remember(l) { mutableStateOf(!dark || (l as? Load.Ready)?.state?.siteStyle == true) }
    val article = m.app.catalog.value?.byId?.get(id)
    val browse = { address: String -> openInBrowser(m.app, Uri.parse(address)) }
    val reading = remember(l) {
        when (l) {
            Load.Wait -> Reading.Wait
            is Load.Failed -> Reading.Failed(l.message, Act("Повторить") { attempt++ }, Act("Открыть в браузере") { browse("$SITE/$id") })
            is Load.Ready -> Reading.Ready(
                m.app.pages.sitePage(l.page, article?.takeIf { !it.info && it.note.isNotEmpty() }?.let { PageNote(it.mark, it.note) }), l.state.position, opened.anchor,
                moved = { m.savePosition(l.page, it) }, end = { if (l.page.part == l.page.parts - 1) m.markRead(id) }, loaded = { if (l.page.parts == 1) m.markReady(id) },
                link = { uri ->
                    val to = Pages.articleId(uri)
                    if (to != null) m.open(to, uri.fragment, Pages.part(uri) ?: if (to == id && l.page.parts > 1) 0 else null) else browse(siteLink(uri).toString())
                },
            )
        }
    }
    Reader(
        if (l is Load.Failed) "" else article?.title ?: (l as? Load.Ready)?.page?.title.orEmpty(), m::back,
        if (l !is Load.Ready) emptyList() else readerTools(m, l.page, dark, states[id], settings, siteStyle, browse, { siteStyle = !siteStyle; m.setSiteStyle(id, siteStyle) }) { author = true },
        reading, siteStyle, settings.textPercent, notes,
    )
    if (author && l is Load.Ready) l.page.let { p ->
        Question("Автор и лицензия", listOf(
            p.title, (if (p.authors.size > 1) "Авторы страницы: " else "Автор страницы: ") + p.authors.joinToString().ifEmpty { "не указан" }, "Источник: $SITE/${p.id}", "Лицензия: CC BY-SA 3.0",
        ), Act("Закрыть") { author = false }, Act("Текст лицензии") { browse(LICENSE) }) { author = false }
    }
}

private fun readerTools(m: AppModel, p: Page, dark: Boolean, s: StateRow?, settings: Settings, siteStyle: Boolean, browse: (String) -> Unit, onSiteStyle: () -> Unit, onAuthor: () -> Unit): List<Tool> {
    val marked = s?.bookmarkedAt != null
    val read = s?.read == true
    val size = settings.textPercent
    fun resize(by: Int) = { m.app.set(settings.copy(textPercent = size + by)) }
    return listOf(
        Tool(if (marked) Pic.Bookmark else Pic.BookmarkOff, if (marked) "Убрать из закладок" else "В закладки") { m.toggleBookmark(p.id, p.title) },
        Tool(Pic.TextSize, "Размер текста", steps = Steps("$size%", "Мельче", "Крупнее", resize(-10).takeIf { size > TEXT_RANGE.first }, resize(10).takeIf { size < TEXT_RANGE.last })),
        Tool(Pic.Menu, "Меню", menu = listOfNotNull(
            Choice("Поделиться") { share(m.app, p.id, p.title) },
            Choice(if (read) "Снять отметку о прочтении" else "Отметить прочитанным") { m.setRead(p.id, p.title, !read) },
            if (dark) Choice("Оформление сайта", siteStyle, press = onSiteStyle) else null,
            if (p.part > 0) Choice("К первой части") { m.open(p.id, part = 0) } else null,
            Choice("Открыть в браузере") { browse("$SITE/${p.id}") },
            Choice("Автор и лицензия", press = onAuthor),
        )),
    )
}

/** Old addresses of the site lead to files or lists: show them on the current one. */
private fun siteLink(u: Uri) = if (u.host in Pages.SITE_HOSTS && u.scheme == "http") u.buildUpon().scheme("https").build() else u
