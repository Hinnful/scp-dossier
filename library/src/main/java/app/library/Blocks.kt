package app.library

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics

/** What a block holds, in order; a line stands between two rows. */
class BlockScope internal constructor() {
    internal class Part(val row: Boolean, val key: Any?, val view: @Composable () -> Unit)
    internal val parts = mutableListOf<Part>()
    private fun add(row: Boolean, key: Any? = null, view: @Composable () -> Unit) { parts += Part(row, key, view) }

    /** A row that leads somewhere. [dot] marks news behind it. */
    fun row(label: String, value: String? = null, pic: Pic? = null, dot: Boolean = false, press: () -> Unit) = add(true) {
        Item(
            Modifier.clickable(onClick = press), null,
            before = pic?.let { p -> { BadgedBox({ if (dot) Badge(containerColor = alertColor) }) { Glyph(p) } } },
            after = { Line { if (value != null) Words(value, Say.Medium); Glyph(Pic.Next) } },
        ) { Words(label, Say.Strong, Ink.Link) }
    }
    fun article(key: String, look: ArticleLook, hold: () -> Unit, remove: () -> Unit, press: () -> Unit) = add(true, key) { Removable(remove) { ArticleView(look, Ground.Block, hold, press) } }
    /** Short names in equal cells. */
    fun cells(labels: List<String>, columns: Int, press: (Int) -> Unit) = add(false) {
        Stack(Modifier.padding(horizontal = Space.m, vertical = Space.s), Space.cell) {
            for (row in labels.indices.chunked(columns)) Line(gap = Space.cell) {
                for (i in row) FilledTonalButton(
                    { press(i) }, Modifier.weight(1f).heightIn(min = Measure.press), shape = MaterialTheme.shapes.small, contentPadding = PaddingValues(Space.none),
                    colors = ButtonDefaults.filledTonalButtonColors(MaterialTheme.colorScheme.surfaceContainerHighest, Ink.Link.color),
                ) { Words(labels[i], Say.Strong, lines = 1) }
                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
    fun words(text: String) = add(false) { Words(text, ink = Ink.Dim, modifier = Modifier.padding(start = Space.l, end = Space.l, top = Space.xs, bottom = Space.l)) }
    fun button(p: Act) = add(false) { WordButton(p, Modifier.padding(horizontal = Space.xs)) }
}

class BlocksScope internal constructor() {
    internal class Block(val title: String?, val scope: BlockScope)
    internal val blocks = mutableListOf<Block>()
    fun block(title: String? = null, content: BlockScope.() -> Unit) { blocks += Block(title, BlockScope().apply(content)) }
}

/** A page of framed blocks. */
@Composable
fun Blocks(content: BlocksScope.() -> Unit) {
    val blocks = BlocksScope().apply(content).blocks
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(Space.l), verticalArrangement = Arrangement.spacedBy(Space.m)) {
        for (b in blocks) item {
            OutlinedCard(Modifier.fillMaxWidth(), colors = CardDefaults.outlinedCardColors(containerColor = Ground.Block.color)) {
                if (b.title != null) Words(b.title, Say.Title, Ink.Dim, Modifier.padding(start = Space.l, end = Space.l, top = Space.m, bottom = Space.xs))
                b.scope.parts.forEachIndexed { i, p -> key(p.key ?: i) {
                    if (p.row && i > 0 && b.scope.parts[i - 1].row) Rule(inset = true)
                    p.view()
                } }
            }
        }
    }
}
