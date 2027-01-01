package app.library

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import kotlin.math.roundToInt

/** A page of settings: headings, rows and values that scroll together. */
@Composable
fun Form(content: @Composable () -> Unit) = Stack(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) { content() }

/** Ends a group of a form or of a list. */
@Composable
fun Divider() = Rule()

@Composable
fun Heading(text: String) = Words(text, Say.Title, modifier = Modifier.padding(start = Space.l, end = Space.l, top = Space.l, bottom = Space.s))

/** One of several, picked by a press. */
@Composable
fun Option(label: String, note: String, picked: Boolean, press: () -> Unit) =
    Item(Modifier.selectable(picked, onClick = press), before = { RadioButton(picked, null) }, note = { Text(note) }) { Text(label) }

/** A row that does something. [busy] turns a wheel at its end. */
@Composable
fun Entry(label: String, note: String? = null, enabled: Boolean = true, busy: Boolean = false, press: () -> Unit) =
    Item(Modifier.clickable(enabled, onClick = press), after = if (busy) ({ Spin(small = true) }) else null, note = note?.let { n -> { Text(n) } }) { Text(label) }

/** A number set by a slide, in steps. */
@Composable
fun Slide(value: Int, range: IntRange, step: Int, set: (Int) -> Unit) = Slider(
    value.toFloat(), { set((it / step).roundToInt() * step) }, Modifier.padding(horizontal = Space.l),
    valueRange = range.first.toFloat()..range.last.toFloat(), steps = (range.last - range.first) / step - 1,
    colors = SliderDefaults.colors(inactiveTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest),
)

/** Words as an article shows them at this size. */
@Composable
fun Sample(text: String, percent: Int) = Text(text, Modifier.padding(horizontal = Space.l), style = articleStyle(percent))

/** Something new with the button that takes it. */
@Composable
fun Offer(label: String, note: String, action: Act) = Line(Modifier.fillMaxWidth().heightIn(min = Measure.offer).padding(horizontal = Space.l, vertical = Space.m), Space.l) {
    Stack(Modifier.weight(1f)) { Words(label, Say.Large); Words(note, Say.Medium, Ink.Dim) }
    MainButton(action)
}

/** A long work at the head of its list: what goes on, its button and its [share], 0..1, while it runs. */
@Composable
fun Work(label: String, note: String, share: Float?, action: Act) = Stack {
    Stack(Modifier.background(Ground.Raised.color)) {
        Item(ground = null, after = { if (share != null) QuietButton(action) else MainButton(action) }, note = { Text(note) }) { Text(label) }
        if (share != null) LinearProgressIndicator({ share }, Modifier.fillMaxWidth(), trackColor = MaterialTheme.colorScheme.outlineVariant)
    }
    Rule()
}

/** A search over a list: a round field with its glass and a button that clears it. */
@Composable
fun SearchField(value: String, hint: String, set: (String) -> Unit) {
    val focus = LocalFocusManager.current
    TextField(
        value, set, Modifier.fillMaxWidth().padding(start = Space.l, end = Space.l, top = Space.s), placeholder = { Text(hint, maxLines = 1) },
        leadingIcon = { Glyph(Pic.Search) }, trailingIcon = if (value.isEmpty()) null else ({ PicButton(Pic.Clear, "Очистить") { set("") } }),
        singleLine = true, shape = CircleShape, keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
        colors = bareField(Ground.Raised.color),
    )
}

/** Filters in one line that scrolls sideways. */
@Composable
fun Chips(chips: List<Chip>) = Line(Modifier.fillMaxWidth().horizontalScrolled().padding(horizontal = Space.l, vertical = Space.xs), Space.s) { for (c in chips) ChipView(c) }

/** How much was found, and the order of it with the menu that changes it. A line ends it. */
@Composable
fun Summary(text: String, order: String, menu: List<Choice>) {
    var open by remember { mutableStateOf(false) }
    Line(Modifier.fillMaxWidth().padding(start = Space.l, end = Space.xs)) {
        Words(text, Say.Medium, Ink.Dim, Modifier.weight(1f))
        Box { WordButton(Act(order) { open = true }); Menu(open, menu) { open = false } }
    }
    Rule()
}
