package app.scpdossier.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.scpdossier.AppModel
import app.scpdossier.MinePage
import app.scpdossier.Tab
import kotlinx.coroutines.flow.collectLatest

/** What the main screen shows: a tab and a page opened inside it. */
private data class Place(val tab: Tab, val inner: String?)

@Composable
fun Root(m: AppModel, dark: Boolean) {
    val tab by m.tab.collectAsStateWithLifecycle()
    val section by m.section.collectAsStateWithLifecycle()
    val mine by m.mine.collectAsStateWithLifecycle()
    val searching by m.searching.collectAsStateWithLifecycle()
    val opened by m.opened.collectAsStateWithLifecycle()
    val update by m.app.updater.available.collectAsStateWithLifecycle()
    val keeper = rememberSaveableStateHolder()
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(Unit) {
        m.notices.collectLatest {
            val r = snackbar.showSnackbar(it.text, it.undo?.let { "Вернуть" }, duration = SnackbarDuration.Short)
            if (r == SnackbarResult.ActionPerformed) it.undo?.invoke()
        }
    }
    val top = opened.lastOrNull()
    if (top != null) {
        Box(Modifier.fillMaxSize()) {
            key(opened.size, top) { Reader(m, top, dark) }
            SnackbarHost(snackbar, Modifier.align(androidx.compose.ui.Alignment.BottomCenter).navigationBarsPadding())
        }
        return
    }
    val place = Place(tab, when (tab) { Tab.Catalog -> section; Tab.Rating -> null; Tab.Mine -> mine?.name })
    BackHandler(place != Place(Tab.Catalog, null)) {
        when {
            place.inner == null -> m.tab.value = Tab.Catalog
            tab == Tab.Catalog -> m.section.value = null
            else -> m.mine.value = null
        }
    }
    // A second press on the current tab returns to its first page.
    fun press(t: Tab) {
        if (t == tab) { if (t == Tab.Catalog) m.section.value = null else if (t == Tab.Mine) m.mine.value = null }
        m.tab.value = t
    }
    ActionSheet(m)
    Scaffold(
        contentWindowInsets = WindowInsets(0),
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            AnimatedVisibility(!(searching && tab == Tab.Catalog), enter = expandVertically(), exit = shrinkVertically()) {
                val colors = if (dark) NavigationBarItemDefaults.colors() else NavigationBarItemDefaults.colors(
                    selectedIconColor = Color(0xFFAA0011), indicatorColor = Color(0xFFEEEEEE), selectedTextColor = Color.White,
                    unselectedIconColor = Color(0xFFDDDDDD), unselectedTextColor = Color(0xFFDDDDDD),
                )
                NavigationBar(Modifier.siteHeader(down = false), containerColor = Color.Transparent) {
                    for ((t, icon, label) in listOf(
                        Triple(Tab.Catalog, Icons.AutoMirrored.Filled.List, "Каталог"),
                        Triple(Tab.Rating, Icons.Filled.Star, "Рейтинг"),
                        Triple(Tab.Mine, Icons.Filled.Bookmark, "Моё"),
                    )) NavigationBarItem(tab == t, { press(t) }, {
                        BadgedBox({ if (t == Tab.Mine && update != null) Badge(Modifier.size(8.dp).semantics { contentDescription = "Есть обновление" }, containerColor = Color(0xFFFF5A4D)) }) { Icon(icon, null) }
                    }, label = { Text(label) }, colors = colors)
                }
            }
        },
    ) { pad ->
        AnimatedContent(place, Modifier.padding(pad).consumeWindowInsets(pad).fillMaxSize(), transitionSpec = {
            val from = initialState; val to = targetState
            when {
                from.tab != to.tab -> fadeIn(tween(210, 90)) togetherWith fadeOut(tween(90))
                to.inner != null -> slideInHorizontally { it / 5 } + fadeIn(tween(210, 60)) togetherWith slideOutHorizontally { -it / 5 } + fadeOut(tween(90))
                else -> slideInHorizontally { -it / 5 } + fadeIn(tween(210, 60)) togetherWith slideOutHorizontally { it / 5 } + fadeOut(tween(90))
            }
        }) { p ->
            keeper.SaveableStateProvider(p.toString()) {
                when (p.tab) {
                    Tab.Catalog -> if (p.inner == null) CatalogScreen(m) else SectionScreen(m, p.inner)
                    Tab.Rating -> RatingScreen(m)
                    Tab.Mine -> when (p.inner?.let(MinePage::valueOf)) {
                        null -> MineScreen(m)
                        MinePage.History -> HistoryScreen(m)
                        MinePage.Bookmarks -> BookmarksScreen(m)
                        MinePage.Downloads -> DownloadsScreen(m)
                        MinePage.Settings -> SettingsScreen(m)
                    }
                }
            }
        }
    }
}
