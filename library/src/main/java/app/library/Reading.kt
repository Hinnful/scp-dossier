package app.library

import android.net.Uri
import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import kotlinx.coroutines.flow.Flow
import kotlin.math.roundToInt

/** What the reader has to show. */
sealed interface Reading {
    data object Wait : Reading
    /** [main] and [other] are the ways on. */
    class Failed(val text: String, val main: Act, val other: Act) : Reading
    /**
     * An article. [place] is where it was left, in the words of [moved]; [anchor] is the part of it to open at. [end] is called at its last line,
     * [loaded] when all of it has come, [link] for a pressed link.
     */
    class Ready(
        val page: SitePage, val place: String?, val anchor: String?,
        val moved: (String) -> Unit, val end: () -> Unit, val loaded: () -> Unit, val link: (Uri) -> Unit,
    ) : Reading
}

/**
 * An article over the whole screen. Its header goes away on the way down and comes back on the way up or by a tap. [percent] is the size of the
 * text, [siteStyle] shows the page as the site does. Back from a footnote leads to its place in the text, then to [back].
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Reader(title: String, back: () -> Unit, tools: List<Tool>, reading: Reading, siteStyle: Boolean, percent: Int, notes: Flow<Note>) {
    val dark = LocalDark.current
    val plain = paper(dark)
    var ground by remember { mutableStateOf(plain) }
    var bar by remember { mutableStateOf(true) }
    var shown by remember { mutableStateOf(false) }
    var view by remember { mutableStateOf<PageView?>(null) }
    SystemBars(bar, ground.isDark)
    val barHeight = barHeight()
    val host = rememberNotes(notes)
    BackHandler { val v = view; if (v != null && v.canGoBack()) v.goBack() else back() }

    Box(Modifier.fillMaxSize().background(ground)) {
        when (reading) {
            Reading.Wait -> Middle { Spin() }
            is Reading.Failed -> {
                LaunchedEffect(Unit) { bar = true }
                Message(reading.text, main = reading.main, other = reading.other)
            }
            is Reading.Ready -> {
                var place by remember(reading) { mutableStateOf(reading.place) }
                var anchor by remember(reading) { mutableStateOf(reading.anchor) }
                var was by remember(reading) { mutableStateOf(siteStyle) }
                LaunchedEffect(siteStyle) { if (was != siteStyle) { was = siteStyle; bar = false } }
                val zoom = (percent * LocalConfiguration.current.fontScale).roundToInt()
                val first = if (siteStyle) paper(false) else plain
                key(reading, siteStyle, dark) {
                    AndroidView(
                        factory = { c ->
                            shown = false
                            lateinit var v: PageView
                            v = PageView(c, reading.page, dark, siteStyle, object : PageEvents {
                                override fun shown() { v.post { shown = true } }
                                override fun tap() { v.post { bar = !bar } }
                                override fun end() = reading.end()
                                override fun moved(place: String) { v.post { setPlace(place) }; reading.moved(place) }
                                override fun paper(argb: Int) { v.post { if (siteStyle) { ground = colorOf(argb); v.setBackgroundColor(argb) } else ground = plain } }
                                override fun loaded() = reading.loaded()
                                override fun link(uri: Uri) = reading.link(uri)
                                private fun setPlace(to: String) { place = to }
                            })
                            v.layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                            v.setBackgroundColor(first.toArgb())
                            v.settings.textZoom = zoom
                            v.setOnScrollChangeListener { _, _, y, _, old -> if (y <= 0 || y < old - 6) bar = true else if (y > old + 2) bar = false }
                            v.open(place, anchor, barHeight)
                            anchor = null
                            view = v
                            v
                        },
                        modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.displayCutout.union(WindowInsets.navigationBarsIgnoringVisibility)).alpha(if (shown) 1f else 0f),
                        update = { if (it.settings.textZoom != zoom) it.settings.textZoom = zoom },
                        onRelease = { if (view === it) view = null; it.destroy() },
                    )
                }
                if (!shown) Middle { Spin() }
            }
        }
        AnimatedVisibility(bar || reading !is Reading.Ready, enter = slideInVertically { -it }, exit = slideOutVertically { -it }) { Header({ HeaderTitle(title) }, back, tools, insets = BarInsets) }
        SnackbarHost(host, Modifier.align(Alignment.BottomCenter).navigationBarsPadding())
    }
}

@OptIn(ExperimentalLayoutApi::class)
private val BarInsets
    @Composable get() = WindowInsets.displayCutout.union(WindowInsets.statusBarsIgnoringVisibility).only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)

/** Height of the header over the page in dp. The page itself starts below the display cutout. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun barHeight(): Int {
    val d = LocalDensity.current
    val inset = BarInsets.getTop(d) - WindowInsets.displayCutout.getTop(d)
    return with(d) { inset.toDp() + TopAppBarDefaults.TopAppBarExpandedHeight }.value.roundToInt()
}

/** The status bar comes and goes together with the header of the article. */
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
