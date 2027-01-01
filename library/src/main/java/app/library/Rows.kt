package app.library

import kotlin.math.abs
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animate
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** What stands at the end of an article's row. */
sealed interface Side {
    data class Rating(val text: String, val strong: Boolean, val classes: String?) : Side
    /** How far it is read; [percent] is null for one only opened. */
    data class Progress(val percent: Int?, val words: String) : Side
    data class Time(val clock: String, val note: String) : Side
}

/** An article as any list shows it. A null [mark] is for what has no class. */
class ArticleLook(val number: String?, val name: String, val mark: Mark?, val classes: String, val read: Boolean, val bookmarked: Boolean, val side: Side? = null)

@Composable
internal fun Modifier.pressed(hold: (() -> Unit)?, press: () -> Unit): Modifier {
    val haptic = LocalHapticFeedback.current
    return if (hold == null) clickable(onClick = press) else combinedClickable(onLongClickLabel = "Действия", onLongClick = { haptic.performHapticFeedback(HapticFeedbackType.LongPress); hold() }, onClick = press)
}

@Composable
private fun Marks(a: ArticleLook) = Line {
    if (a.bookmarked) Glyph(Pic.Bookmark, "В закладках", Modifier.size(Measure.small), Ink.Dim)
    if (a.read) Glyph(Pic.Check, "Прочитано", Modifier.size(Measure.small), Ink.Visited)
}
private val ArticleLook.ink get() = if (read) Ink.Visited else Ink.Link
private fun ArticleLook.dot(): (@Composable () -> Unit)? = mark?.let { m -> { Dot(m, classes.ifEmpty { "Без класса" }) } }

/** Line of a series, as on the site: marker, number and name. */
@Composable
internal fun SeriesView(a: ArticleLook, hold: () -> Unit, press: () -> Unit) = Item(
    Modifier.pressed(hold, press), before = a.dot(), after = if (a.read || a.bookmarked) ({ Marks(a) }) else null,
) {
    val link = SpanStyle(a.ink.color, fontWeight = FontWeight.SemiBold)
    Text(buildAnnotatedString { if (a.number != null) { withStyle(link) { append(a.number) }; append(" - ${a.name}") } else withStyle(link) { append(a.name) } })
}

/** An article with its number over its name and its [ArticleLook.side] at the end. */
@Composable
internal fun ArticleView(a: ArticleLook, ground: Ground? = Ground.Page, hold: (() -> Unit)?, press: (() -> Unit)?) {
    val share = (a.side as? Side.Progress)?.percent
    Item(
        if (press == null) Modifier else Modifier.pressed(hold, press), ground, before = a.dot(),
        note = if (a.number == null && a.side !is Side.Progress) null else ({
            Stack {
                if (a.number != null) Words(a.name, ink = if (press == null) null else Ink.Main, lines = if (press == null) Int.MAX_VALUE else 2)
                if (share != null) Track(share / 100f, Modifier.padding(top = Space.s))
            }
        }),
        after = a.side?.let { s -> {
            when (s) {
                is Side.Time -> Stack(side = Alignment.End) { Words(s.clock, Say.Label); Words(s.note, Say.Small, Ink.Dim) }
                is Side.Progress -> Words(s.words, Say.Label)
                is Side.Rating -> Stack(Modifier.widthIn(max = Measure.side), side = Alignment.End) {
                    Words(s.text, Say.Medium, if (s.strong) Ink.Main else Ink.Dim, strong = s.strong)
                    Line { Marks(a); s.classes?.let { Words(it, Say.Small, Ink.Dim, Modifier.padding(start = Space.xs), 1) } }
                }
            }
        } },
    ) { Words(a.number ?: a.name, Say.Strong, a.ink, lines = if (press == null) Int.MAX_VALUE else 2) }
}

/** Swipe to the left takes the row out of the list. */
@Composable
internal fun Removable(remove: () -> Unit, row: @Composable () -> Unit) = SwipeToDismissBox(
    rememberSwipeToDismissBoxState(),
    backgroundContent = {
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.secondaryContainer).padding(horizontal = Space.xl), Alignment.CenterEnd) {
            Icon(Pic.Delete.image, "Убрать", tint = MaterialTheme.colorScheme.onSecondaryContainer)
        }
    },
    enableDismissFromStartToEnd = false,
    onDismiss = { remove() },
) { row() }

@Composable
internal fun GroupHead(label: String) = Words(label, Say.Title, modifier = Modifier.fillMaxWidth().background(Ground.Raised.color).padding(horizontal = Space.l, vertical = Space.s))

/** Where a list was left, kept by the app; [start] is asked once, [moved] tells of every scroll. */
class Place(val start: Pair<Int, Int>, val moved: (Int, Int) -> Unit)

/** What a long list holds, in order. */
@OptIn(ExperimentalFoundationApi::class)
class RowsScope internal constructor(private val list: LazyListScope, private val series: Boolean) {
    /** Articles, a line under each. [remove] lets a row be swept away. */
    fun <T> articles(items: List<T>, key: (T) -> String, look: @Composable (T) -> ArticleLook, hold: (T) -> Unit, remove: ((T) -> Unit)? = null, press: (T) -> Unit) = list.items(items, key = { key(it) }) { a ->
        val row = @Composable { val l = look(a); if (series) SeriesView(l, { hold(a) }) { press(a) } else ArticleView(l, hold = { hold(a) }) { press(a) } }
        Stack(if (remove == null) Modifier else Modifier.animateItem()) { if (remove == null) row() else Removable({ remove(a) }, row); Rule() }
    }
    /** A heading that stays on top while its rows go by. */
    fun group(label: String) = list.stickyHeader(key = "group $label") { GroupHead(label) }
    /** Anything else of the library as a row of its own. */
    fun one(key: String, content: @Composable () -> Unit) = list.item(key = key) { Stack { content() } }
}

/** A list that takes the room left. A new [reset] brings it back to its top. */
@Composable
fun Rows(series: Boolean = false, place: Place? = null, reset: Any? = null, rows: RowsScope.() -> Unit) {
    val state = rememberLazyListState(place?.start?.first ?: 0, place?.start?.second ?: 0)
    if (place != null) LaunchedEffect(state) { snapshotFlow { state.firstVisibleItemIndex to state.firstVisibleItemScrollOffset }.collect { (i, o) -> place.moved(i, o) } }
    var was by remember { mutableStateOf(reset) }
    LaunchedEffect(reset) { if (reset != was) { was = reset; state.scrollToItem(0) } }
    LazyColumn(Modifier.fillMaxSize(), state) { RowsScope(this, series).rows() }
}

/** A long list in named groups, with a tab for each that leads to it and follows the scroll. A swipe sideways leads to the next group or the one before. */
class TabGroup<T>(val tab: String, val label: String, val items: List<T>)

@Composable
fun <T> GroupedRows(groups: List<TabGroup<T>>, key: (T) -> String, look: @Composable (T) -> ArticleLook, hold: (T) -> Unit, press: (T) -> Unit) {
    val state = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val starts = remember(groups) { groups.runningFold(0) { n, g -> n + g.items.size + 1 } }
    // The last groups may be too short to reach the top, so the chosen one is kept until the list is dragged.
    var chosen by remember(groups) { mutableStateOf<Int?>(null) }
    val dragged by state.interactionSource.collectIsDraggedAsState()
    LaunchedEffect(dragged) { if (dragged) chosen = null }
    val current by remember(groups) { derivedStateOf {
        chosen ?: if (!state.canScrollForward && state.canScrollBackward) groups.lastIndex else starts.indexOfLast { it <= state.firstVisibleItemIndex }.coerceIn(0, maxOf(groups.lastIndex, 0))
    } }
    suspend fun go(i: Int) { chosen = i; state.scrollToItem(starts[i]) }
    var aside by remember { mutableFloatStateOf(0f) }
    var settling by remember { mutableStateOf<Job?>(null) }
    Stack(Modifier.fillMaxSize()) {
        if (groups.size > 1) PrimaryScrollableTabRow(current, edgePadding = Space.s, minTabWidth = Measure.tab) {
            groups.forEachIndexed { i, g -> Tab(i == current, { scope.launch { go(i) } }, text = { Text(g.tab) }, unselectedContentColor = Ink.Dim.color) }
        }
        BoxWithConstraints(Modifier.fillMaxSize().clipToBounds()) {
            val width = constraints.maxWidth.toFloat()
            fun beside(x: Float) = (if (x < 0) current + 1 else current - 1).takeIf { it in groups.indices }
            val swipe = rememberDraggableState { by ->
                val x = aside + by
                aside = if (beside(x) == null) 0f else x
            }
            LazyColumn(
                Modifier.fillMaxSize().draggable(swipe, Orientation.Horizontal, enabled = groups.size > 1, onDragStarted = { settling?.cancel() }, onDragStopped = { speed ->
                    val x = aside
                    val to = beside(x).takeIf { x != 0f && (abs(x) > width / 3 || abs(speed) > width && speed * x > 0) }
                    settling = scope.launch {
                        if (to != null) {
                            val out = if (x < 0) -width else width
                            animate(x, out, animationSpec = tween(120)) { v, _ -> aside = v }
                            go(to)
                            aside = -out
                        }
                        animate(aside, 0f, animationSpec = tween(180)) { v, _ -> aside = v }
                    }
                }).graphicsLayer { translationX = aside }, state,
            ) { with(RowsScope(this, true)) { for (g in groups) { group(g.label); articles(g.items, key, look, hold, press = press) } } }
        }
    }
}

/** A heading of a list's second half, with words under it. */
@Composable
fun ListHeading(text: String, note: String? = null) {
    Heading(text)
    if (note != null) Words(note, ink = Ink.Dim, modifier = Modifier.padding(horizontal = Space.l, vertical = Space.s))
}
