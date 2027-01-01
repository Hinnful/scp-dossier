package app.library

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier

/** One line of a menu; [apart] draws a line over it. */
class Choice(val label: String, val picked: Boolean = false, val enabled: Boolean = true, val apart: Boolean = false, val press: () -> Unit)

/** A value made smaller and bigger in a menu; a null press is at its end. */
class Steps(val text: String, val lessLabel: String, val moreLabel: String, val less: (() -> Unit)?, val more: (() -> Unit)?)

/** A drawing that is pressed, in a header. It tools at once, or opens its [menu] or its [steps]. */
class Tool(val pic: Pic, val label: String, val enabled: Boolean = true, val menu: List<Choice>? = null, val steps: Steps? = null, val press: () -> Unit = {})

/** Words that are pressed. */
class Act(val label: String, val enabled: Boolean = true, val press: () -> Unit)

@Composable
internal fun MainButton(p: Act) = Button(p.press, enabled = p.enabled) { Text(p.label) }
@Composable
internal fun QuietButton(p: Act) = OutlinedButton(p.press, enabled = p.enabled) { Text(p.label) }
@Composable
internal fun WordButton(p: Act, modifier: Modifier = Modifier) = TextButton(p.press, modifier, p.enabled) { Text(p.label) }

@Composable
internal fun PicButton(pic: Pic, label: String, enabled: Boolean = true, press: () -> Unit) = IconButton(press, enabled = enabled) { Glyph(pic, label) }

@Composable
internal fun ToolButton(a: Tool) {
    var open by remember { mutableStateOf(false) }
    Box {
        PicButton(a.pic, a.label, a.enabled) { if (a.menu != null || a.steps != null) open = true else a.press() }
        if (a.menu != null) Menu(open, a.menu) { open = false }
        if (a.steps != null) DropdownMenu(open, { open = false }) {
            Line(Modifier.padding(horizontal = Space.s)) {
                PicButton(Pic.Less, a.steps.lessLabel, a.steps.less != null) { a.steps.less?.invoke() }
                Words(a.steps.text, modifier = Modifier.width(Measure.percent), middle = true)
                PicButton(Pic.More, a.steps.moreLabel, a.steps.more != null) { a.steps.more?.invoke() }
            }
        }
    }
}

@Composable
internal fun Menu(open: Boolean, choices: List<Choice>, close: () -> Unit) = DropdownMenu(open, close) {
    // Where one is picked, every line keeps the room of the tick.
    val tick = choices.any { it.picked }
    for (c in choices) {
        if (c.apart) Rule()
        DropdownMenuItem({ Text(c.label) }, { close(); c.press() }, enabled = c.enabled, trailingIcon = if (tick) ({ if (c.picked) Glyph(Pic.Check, "Выбрано") }) else null)
    }
}

/** A filter: pressed at once, or with a [menu] of its values. */
class Chip(val label: String, val on: Boolean, val menu: List<Choice>? = null, val press: () -> Unit = {})

@Composable
internal fun ChipView(c: Chip) {
    var open by remember { mutableStateOf(false) }
    Box {
        FilterChip(c.on, { if (c.menu != null) open = true else c.press() }, { Text(c.label) })
        if (c.menu != null) Menu(open, c.menu) { open = false }
    }
}
