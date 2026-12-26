package app.scpdossier.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.scpdossier.AppModel
import app.scpdossier.Tab

@Composable
fun Root(m: AppModel, dark: Boolean) {
    val tab by m.tab.collectAsStateWithLifecycle()
    val opened by m.opened.collectAsStateWithLifecycle()
    val update by m.app.updater.available.collectAsStateWithLifecycle()
    val top = opened.lastOrNull()
    if (top != null) {
        key(opened.size, top) { Reader(m, top, dark) }
        return
    }
    BackHandler(tab != Tab.Catalog) { m.tab.value = Tab.Catalog }
    Scaffold(
        contentWindowInsets = WindowInsets.systemBars.union(WindowInsets.displayCutout),
        bottomBar = {
            NavigationBar {
                for ((t, icon, label) in listOf(
                    Triple(Tab.Catalog, Icons.AutoMirrored.Filled.List, "Каталог"),
                    Triple(Tab.Bookmarks, Icons.Filled.Bookmark, "Закладки"),
                    Triple(Tab.Settings, Icons.Filled.Settings, "Настройки"),
                )) NavigationBarItem(tab == t, { m.tab.value = t }, {
                    BadgedBox({ if (t == Tab.Settings && update != null) Badge(Modifier.size(8.dp).semantics { contentDescription = "Есть обновление" }, containerColor = dotColor) }) { Icon(icon, null) }
                }, label = { Text(label) })
            }
        },
    ) { pad ->
        Box(Modifier.padding(pad).consumeWindowInsets(pad).fillMaxSize()) {
            when (tab) {
                Tab.Catalog -> CatalogScreen(m)
                Tab.Bookmarks -> BookmarksScreen(m)
                Tab.Settings -> SettingsScreen(m)
            }
        }
    }
}
