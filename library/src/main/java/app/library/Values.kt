package app.library

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// Values: every colour, size, space and type style of the app. Nothing else in the library writes one (closed-screens.gradle.kts), so a look
// changes here in one line. The numbers below are a neutral start: the project puts in its own.

/** Space between things and round them. */
internal object Space { val s = 4.dp; val m = 8.dp; val l = 16.dp; val xl = 32.dp }

/** Sizes of things and places. */
internal object Measure { val press = 48.dp; val line = 1.dp }

internal val Corner = RoundedCornerShape(8.dp)

internal enum class Say(val style: TextStyle) {
    Title(TextStyle(fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight.SemiBold)),
    Body(TextStyle(fontSize = 16.sp, lineHeight = 24.sp)),
    Note(TextStyle(fontSize = 14.sp, lineHeight = 20.sp)),
}

/** Words and drawings, by what they are for. Each is read on every [Ground]. */
internal enum class Ink(val light: Color, val dark: Color) {
    Main(Color(0xFF1A1A1A), Color(0xFFF2F2F2)),
    Dim(Color(0xFF595959), Color(0xFFBDBDBD)),
    Alert(Color(0xFFA11212), Color(0xFFFFB3AD)),
}

/** What they lie on. */
internal enum class Ground(val light: Color, val dark: Color) {
    Page(Color(0xFFFFFFFF), Color(0xFF141414)),
    Block(Color(0xFFF4F4F4), Color(0xFF1F1F1F)),
}

/** A plate with a colour of its own, and the ink on it. */
internal enum class Fill(val light: Color, val dark: Color, val inkLight: Color, val inkDark: Color) {
    Main(Color(0xFF1A1A1A), Color(0xFFF2F2F2), Color(0xFFFFFFFF), Color(0xFF141414)),
}

internal val LocalDark = staticCompositionLocalOf { false }
internal val Ink.color @Composable get() = if (LocalDark.current) dark else light
internal val Ground.color @Composable get() = if (LocalDark.current) dark else light
internal val Fill.color @Composable get() = if (LocalDark.current) dark else light
internal val Fill.ink @Composable get() = if (LocalDark.current) inkDark else inkLight

/** Material's own controls in the same colours. */
@Composable
internal fun Themed(dark: Boolean, content: @Composable () -> Unit) = CompositionLocalProvider(LocalDark provides dark) {
    val base = if (dark) darkColorScheme() else lightColorScheme()
    MaterialTheme(
        base.copy(
            primary = Fill.Main.color, onPrimary = Fill.Main.ink, background = Ground.Page.color, onBackground = Ink.Main.color, surface = Ground.Page.color, onSurface = Ink.Main.color,
            surfaceContainer = Ground.Block.color, onSurfaceVariant = Ink.Dim.color, error = Ink.Alert.color,
        ),
        content = content,
    )
}
