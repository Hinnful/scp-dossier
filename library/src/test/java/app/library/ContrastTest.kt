package app.library

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File
import kotlin.math.max
import kotlin.math.pow

/** Every ink is read on every ground, and a plate's ink on its plate, in both themes: WCAG 4.5 to 1, and APCA 75 for the main ink and a plate's, 60 for the rest.
 *  With "contrast": { "apca": false } in closed-screens/settings.json, the owner's call, WCAG alone: 7 to 1 for the main ink and a plate's. */
class ContrastTest {
    private val alone = generateSequence(File("").absoluteFile) { it.parentFile }.map { File(it, "closed-screens/settings.json") }.first { it.exists() }
        .readText().contains(Regex("\"apca\"\\s*:\\s*false"))
    private fun wcag(a: Color, b: Color): Float {
        val (hi, lo) = listOf(a.luminance(), b.luminance()).sortedDescending()
        return (hi + .05f) / (lo + .05f)
    }
    private fun apca(ink: Color, ground: Color): Double {
        val (i, g) = listOf(ink, ground).map { c ->
            val y = .2126729 * c.red.toDouble().pow(2.4) + .7151522 * c.green.toDouble().pow(2.4) + .072175 * c.blue.toDouble().pow(2.4)
            if (y < .022) y + (.022 - y).pow(1.414) else y
        }
        return max(0.0, (if (g > i) g.pow(.56) - i.pow(.57) else i.pow(.62) - g.pow(.65)) * 114 - 2.7)
    }

    @Test fun inkIsReadOnEveryGround() {
        val faint = mutableListOf<String>()
        fun read(name: String, ink: Color, ground: Color, need: Int) {
            val w = wcag(ink, ground); val a = apca(ink, ground)
            if (w < (if (alone && need == 75) 7f else 4.5f) || (!alone && a < need)) faint += "$name: WCAG %.1f, APCA %.0f of $need".format(w, a)
        }
        for (dark in listOf(true, false)) {
            for (i in Ink.entries) for (g in Ground.entries) read("$i on $g, dark $dark", if (dark) i.dark else i.light, if (dark) g.dark else g.light, if (i == Ink.Main) 75 else 60)
            for (f in Fill.entries) read("ink of $f, dark $dark", if (dark) f.inkDark else f.inkLight, if (dark) f.dark else f.light, 75)
        }
        assertEquals(emptyList<String>(), faint)
    }
}
