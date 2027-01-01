package app.library

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import kotlinx.coroutines.launch

/** Nothing to show, or a failure: one line, what it means and up to two ways on. */
@Composable
fun Message(text: String, note: String? = null, main: Act? = null, other: Act? = null, dim: Boolean = false) = Middle {
    Stack(gap = Space.m, side = androidx.compose.ui.Alignment.CenterHorizontally) {
        Words(text, ink = if (dim) Ink.Dim else null, middle = true)
        if (note != null) Words(note, ink = Ink.Dim, middle = true)
        if (main != null) MainButton(main)
        if (other != null) WordButton(other)
    }
}

@Composable
fun Waiting(text: String? = null) = Middle { Stack(gap = Space.l, side = androidx.compose.ui.Alignment.CenterHorizontally) { Spin(); if (text != null) Words(text) } }

/** What a search being typed has come to, at the top, clear of the keyboard: a wheel, or one line and what it means. */
@Composable
fun Searched(text: String? = null, note: String? = null) = Stack(Modifier.fillMaxWidth().padding(Space.xxl), Space.s, androidx.compose.ui.Alignment.CenterHorizontally) {
    if (text == null) Spin() else Words(text, middle = true)
    if (note != null) Words(note, ink = Ink.Dim, middle = true)
}

/** A question or a note over the page. [yes] stands last, [no] before it. */
@Composable
fun Question(title: String, lines: List<String>, yes: Act, no: Act? = null, close: () -> Unit) = AlertDialog(
    close, confirmButton = { WordButton(yes) }, dismissButton = no?.let { n -> { WordButton(n) } },
    title = { Text(title) }, text = { Stack(gap = Space.s) { for (l in lines) Text(l) } },
)

/** What a sheet holds, in order. */
class SheetScope internal constructor(private val list: LazyListScope) {
    fun heading(text: String) = list.item { Words(text, Say.SheetTitle, modifier = Modifier.padding(horizontal = Space.xl, vertical = Space.m)) }
    fun <T> ticks(items: List<T>, key: (T) -> String, label: (T) -> String, note: (T) -> String? = { null }, count: (T) -> String, on: (T) -> Boolean, press: (T) -> Unit) = list.items(items, key = { key(it) }) { x ->
        Item(Modifier.clickable { press(x) }, null, before = { Checkbox(on(x), null) }, after = { Text(count(x)) }, note = note(x)?.let { n -> { Text(n) } }) { Text(label(x)) }
    }
    fun chips(chips: List<Chip>) = list.item { FlowRow(Modifier.padding(horizontal = Space.xl), Arrangement.spacedBy(Space.s)) { for (c in chips) ChipView(c) } }
    fun field(value: String, hint: String, set: (String) -> Unit) = list.item {
        OutlinedTextField(value, set, Modifier.fillMaxWidth().padding(horizontal = Space.xl, vertical = Space.xs), placeholder = { Text(hint) }, singleLine = true)
    }
    fun button(p: Act) = list.item { WordButton(p, Modifier.padding(Space.s)) }
}

/** Filters and lists that come up from the bottom. [tall] opens it whole at once. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Sheet(tall: Boolean = false, close: () -> Unit, content: SheetScope.() -> Unit) =
    ModalBottomSheet(close, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = tall)) { LazyColumn(Modifier.fillMaxWidth()) { SheetScope(this).content() } }

/** One thing to do with an article. */
class Deed(val pic: Pic, val label: String, val press: () -> Unit)

/** What can be done with an article, under its own row. A press does it and closes the sheet. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Deeds(article: ArticleLook, deeds: List<Deed>, close: () -> Unit) {
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    ModalBottomSheet(close, sheetState = sheet) {
        Stack(Modifier.verticalScroll(rememberScrollState())) {
            ArticleView(article, null, null, null)
            Rule()
            for (d in deeds) Item(Modifier.clickable { d.press(); scope.launch { sheet.hide() }.invokeOnCompletion { close() } }, null, before = { Glyph(d.pic) }) { Text(d.label) }
        }
    }
}
