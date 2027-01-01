package app.scpdossier.screens

import androidx.compose.runtime.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.scpdossier.*
import app.library.*
import kotlinx.coroutines.flow.map

@Composable
fun Root(m: AppModel, dark: Boolean) {
    val tab by m.tab.collectAsStateWithLifecycle()
    val section by m.section.collectAsStateWithLifecycle()
    val mine by m.mine.collectAsStateWithLifecycle()
    val searching by m.searching.collectAsStateWithLifecycle()
    val opened by m.opened.collectAsStateWithLifecycle()
    val update by m.app.updater.available.collectAsStateWithLifecycle()
    val notes = remember { m.notices.map { Note(it.text, it.undo) } }
    opened.lastOrNull()?.let { top -> key(opened.size, top) { ReaderScreen(m, top, dark, notes) }; return }
    val inner = when (tab) { Tab.Catalog -> section; Tab.Rating -> null; Tab.Mine -> mine?.name }
    OnBack(tab != Tab.Catalog || inner != null) {
        if (inner == null) m.tab.value = Tab.Catalog else if (tab == Tab.Catalog) m.section.value = null else m.mine.value = null
    }
    Actions(m)
    Frame(
        listOf(TabLook(Pic.Catalog, "Каталог"), TabLook(Pic.Star, "Рейтинг"), TabLook(Pic.Bookmark, "Моё", "Есть обновление".takeIf { update != null })),
        tab.ordinal, inner, notes, bar = !(searching && tab == Tab.Catalog),
        press = { i ->
            // A second press on the current tab returns to its first page.
            val t = Tab.entries[i]
            if (t == tab) { if (t == Tab.Catalog) m.section.value = null else if (t == Tab.Mine) m.mine.value = null }
            m.tab.value = t
        },
    ) { t, page ->
        when (Tab.entries[t]) {
            Tab.Catalog -> if (page == null) CatalogScreen(m) else SectionScreen(m, page)
            Tab.Rating -> RatingScreen(m)
            Tab.Mine -> when (page?.let(MinePage::valueOf)) {
                null -> MineScreen(m)
                MinePage.History -> HistoryScreen(m)
                MinePage.Bookmarks -> BookmarksScreen(m)
                MinePage.Downloads -> DownloadsScreen(m)
                MinePage.Settings -> SettingsScreen(m)
            }
        }
    }
}

/** What can be done with the article held in any list. */
@Composable
private fun Actions(m: AppModel) {
    val a = m.actions.collectAsStateWithLifecycle().value ?: return
    val states by m.states.collectAsStateWithLifecycle()
    val s = states[a.id]
    val marked = s?.bookmarkedAt != null
    val read = s?.read == true
    Deeds(a.look(s), listOfNotNull(
        Deed(if (marked) Pic.BookmarkRemove else Pic.BookmarkAdd, if (marked) "Убрать из закладок" else "В закладки") { m.toggleBookmark(a.id, a.name) },
        Deed(if (read) Pic.Unread else Pic.Read, if (read) "Снять отметку о прочтении" else "Отметить прочитанным") { m.setRead(a.id, a.name, !read) },
        Deed(Pic.Share, "Поделиться") { share(m.app, a.id, a.number?.let { "SCP-$it - ${a.name}" } ?: a.name) },
        if (s?.openedAt != null && !read) Deed(Pic.Unlist, "Убрать из начатых") { m.removeUnfinished(a.id) } else null,
        if (s?.downloadedAt != null) Deed(Pic.Delete, "Убрать из скачанных") { m.removeDownloads(listOf(a.id)) } else null,
    )) { m.actions.value = null }
}
