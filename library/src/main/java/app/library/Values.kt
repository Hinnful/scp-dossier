package app.library

import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.scpdossier.library.R

// Values: every colour, size and type style of the app. Nothing else in the library writes a number or a colour (closed-screens).

/** Space between things and round them. */
internal object Space {
    val none = 0.dp; val xs = 4.dp; val s = 8.dp; val m = 12.dp; val l = 16.dp; val xl = 24.dp; val xxl = 32.dp
    /** Between the cells of a grid. */
    val cell = 6.dp
}
/** Sizes of drawings and places. */
internal object Measure {
    val mark = 10.dp; val markLine = 24.dp; val small = 16.dp; val wait = 24.dp; val press = 48.dp; val logo = 56.dp; val tab = 56.dp
    val search = 72.dp; val offer = 80.dp; val brand = 88.dp; val side = 128.dp; val percent = 52.dp; val dot = 8.dp; val edge = 3.dp
}

private val Dark = darkColorScheme(
    primary = Fill.Main.dark, onPrimary = Fill.Main.inkDark,
    primaryContainer = Color(0xFF33363B), onPrimaryContainer = Color(0xFFECEDEF),
    secondary = Color(0xFFC5C8CC), onSecondary = Color(0xFF1B1D20),
    secondaryContainer = Fill.Swept.dark, onSecondaryContainer = Fill.Swept.inkDark,
    tertiary = Color(0xFFC5C8CC), onTertiary = Color(0xFF1B1D20),
    background = Ground.Page.dark, onBackground = Ink.Main.dark,
    surface = Ground.Page.dark, onSurface = Ink.Main.dark,
    surfaceVariant = Color(0xFF1E2126), onSurfaceVariant = Ink.Dim.dark,
    surfaceTint = Color(0xFFECEDEF),
    surfaceContainerLowest = Color(0xFF0D0E10), surfaceContainerLow = Color(0xFF17191C),
    surfaceContainer = Color(0xFF17191C), surfaceContainerHigh = Ground.Raised.dark, surfaceContainerHighest = Color(0xFF282B30),
    outline = Color(0xFF6B7075), outlineVariant = Color(0xFF2B2E33),
    inverseSurface = Color(0xFF33363B), inverseOnSurface = Color(0xFFECEDEF), inversePrimary = Color.White,
)

/** Colours of the site's scp-base.css. */
private val Site = lightColorScheme(
    primary = Fill.Main.light, onPrimary = Fill.Main.inkLight,
    primaryContainer = Color(0xFFFFF0F0), onPrimaryContainer = Color(0xFF660000),
    secondary = Color(0xFF663333), onSecondary = Color.White,
    secondaryContainer = Fill.Swept.light, onSecondaryContainer = Fill.Swept.inkLight,
    tertiary = Color(0xFF882244), onTertiary = Color.White,
    background = Ground.Page.light, onBackground = Ink.Main.light,
    surface = Ground.Page.light, onSurface = Ink.Main.light,
    surfaceVariant = Color(0xFFEEEEEE), onSurfaceVariant = Ink.Dim.light,
    surfaceTint = Color(0xFF990011),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFFAFAFA),
    surfaceContainer = Color(0xFFF7F7F7), surfaceContainerHigh = Ground.Raised.light, surfaceContainerHighest = Color(0xFFEEEEEE),
    outline = Color(0xFF999999), outlineVariant = Color(0xFFCCCCCC),
    inverseSurface = Color(0xFF333333), inverseOnSurface = Color.White, inversePrimary = Color(0xFFFFB3B3),
)

@OptIn(ExperimentalTextApi::class)
private val Inter = FontFamily(listOf(400, 500, 600, 700).map {
    Font(R.font.inter, FontWeight(it), variationSettings = FontVariation.Settings(FontVariation.weight(it)))
})
private val SansNormalcy = FontFamily(Font(R.font.sans_normalcy))

private val Type = Typography().run {
    fun TextStyle.inter() = copy(fontFamily = Inter, letterSpacing = 0.sp)
    Typography(
        displayLarge.inter(), displayMedium.inter(), displaySmall.inter(), headlineLarge.inter(), headlineMedium.inter(), headlineSmall.inter(),
        titleLarge.inter(), titleMedium.inter(), titleSmall.inter(), bodyLarge.inter(), bodyMedium.inter(), bodySmall.inter(),
        labelLarge.inter(), labelMedium.inter(), labelSmall.inter(),
    )
}

/** The site has square blocks with a radius of 10px at most. */
private val Corners = Shapes(RoundedCornerShape(4.dp), RoundedCornerShape(4.dp), RoundedCornerShape(6.dp), RoundedCornerShape(10.dp), RoundedCornerShape(16.dp))

internal val LocalDark = staticCompositionLocalOf { false }

@Composable
internal fun Themed(dark: Boolean, content: @Composable () -> Unit) = CompositionLocalProvider(LocalDark provides dark) {
    MaterialTheme(if (dark) Dark else Site, Corners, Type, content)
}

/** Words and drawings, by what they are for. Each is read on every [Ground]. */
internal enum class Ink(val light: Color, val dark: Color) {
    Main(Color(0xFF333333), Color(0xFFECEDEF)),
    Dim(Color(0xFF666666), Color(0xFFB4B8BE)),
    // Links on the site change colour after a visit.
    Link(Color(0xFFBB0011), Color(0xFFECEDEF)),
    Visited(Color(0xFF882244), Color(0xFFB4B8BE)),
}

/** What they lie on. */
internal enum class Ground(val light: Color, val dark: Color) {
    Page(Color(0xFFFFFFFF), Color(0xFF121316)),
    Block(Color(0xFFFFFFFF), Color(0xFF17191C)),
    Raised(Color(0xFFF4F4F4), Color(0xFF1E2126)),
}

/** A plate with a colour of its own, and the ink on it. [Header] is the lightest end of its gradient. */
internal enum class Fill(val light: Color, val dark: Color, val inkLight: Color, val inkDark: Color) {
    Main(Color(0xFF990011), Color(0xFFECEDEF), Color(0xFFFFFFFF), Color(0xFF1B1D20)),
    Swept(Color(0xFF770000), Color(0xFFECEDEF), Color(0xFFFFFFFF), Color(0xFF1B1D20)),
    Header(Color(0xFF663F3F), Color(0xFF17191C), Color(0xFFEEEEEE), Color(0xFFECEDEF)),
    Tab(Color(0xFFEEEEEE), Color(0xFFECEDEF), Color(0xFF990011), Color(0xFF1B1D20)),
}

internal val Ink.color @Composable get() = if (LocalDark.current) dark else light
internal val Ground.color @Composable get() = if (LocalDark.current) dark else light
internal val Fill.color @Composable get() = if (LocalDark.current) dark else light
internal val Fill.ink @Composable get() = if (LocalDark.current) inkDark else inkLight

internal val alertColor @Composable get() = Color(if (LocalDark.current) 0xFFF28B82 else 0xFFB3261E)
internal val alertOnBar = Color(0xFFFF5A4D)
internal val mottoColor @Composable get() = if (LocalDark.current) Ink.Dim.color else Color(0xFFF0F0C0)

/** Colour group of an object, as the site marks it. */
enum class Mark { Safe, Euclid, Keter, Thaumiel, Esoteric, None }
internal fun Mark.color(dark: Boolean) = when (this) {
    Mark.Safe -> Color(0xFF15B411)
    Mark.Euclid -> Color(0xFFFFC000)
    Mark.Keter -> Color(0xFFFD2020)
    Mark.Thaumiel -> Color(if (dark) 0xFFA768D6 else 0xFF7C35B1)
    Mark.Esoteric -> Color(0xFF418DFF)
    Mark.None -> Color(0xFF909090)
}
/** The same colour for the page of an article. */
internal fun Mark.css(dark: Boolean) = String.format("#%06x", color(dark).toArgb() and 0xffffff)

/** Ground of an article's page before it says its own. */
internal fun paper(dark: Boolean) = if (dark) Color(0xFF121212) else Color.White
internal fun colorOf(argb: Int) = Color(argb)
/** Above it the phone's own signs are dark. */
internal val Color.isDark get() = luminance() < .4f

private val HeaderTop = Color(0xFF140C0C)
private val HeaderLine = Color(0xFF535353)

/** Background of the site header with its grey line; [down] turns it over for the bottom bar. */
@Composable
internal fun Modifier.siteHeader(down: Boolean = true): Modifier {
    if (LocalDark.current) return background(Fill.Header.color)
    val brush = if (down) Brush.verticalGradient(0.35f to HeaderTop, 1f to Fill.Header.light) else Brush.verticalGradient(0f to Fill.Header.light, 0.7f to HeaderTop)
    return background(brush).drawWithContent {
        drawContent()
        val h = Measure.edge.toPx()
        drawRect(HeaderLine, Offset(0f, if (down) size.height - h else 0f), Size(size.width, h))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun headerColors(): TopAppBarColors {
    val c = Fill.Header.ink
    return TopAppBarDefaults.topAppBarColors(
        containerColor = Color.Transparent, scrolledContainerColor = Color.Transparent,
        navigationIconContentColor = c, titleContentColor = c, actionIconContentColor = c,
    )
}

@Composable
internal fun tabColors() = if (LocalDark.current) NavigationBarItemDefaults.colors() else NavigationBarItemDefaults.colors(
    selectedIconColor = Fill.Tab.ink, indicatorColor = Fill.Tab.color, selectedTextColor = Color.White,
    unselectedIconColor = Fill.Header.ink, unselectedTextColor = Fill.Header.ink,
)

/** Size of every page's title. */
private val TITLE = 22.sp
internal val headerStyle
    @Composable get() = if (LocalDark.current) MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold, fontSize = TITLE)
    else TextStyle(fontFamily = SansNormalcy, fontSize = TITLE, lineHeight = 28.sp, shadow = Shadow(Color.Black, Offset(5f, 5f), 9f))

/** Text of an article at [percent] of its size. */
@Composable
internal fun articleStyle(percent: Int) = LocalTextStyle.current.run { copy(fontSize = 17.sp * (percent / 100f), lineHeight = 25.5.sp * (percent / 100f)) }

/** A field that shows only its words: the plate is its place's. */
@Composable
internal fun bareField(ground: Color, ink: Color = Color.Unspecified) = if (ink == Color.Unspecified) TextFieldDefaults.colors(
    focusedContainerColor = ground, unfocusedContainerColor = ground, focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
) else TextFieldDefaults.colors(
    focusedContainerColor = ground, unfocusedContainerColor = ground, focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
    focusedTextColor = ink, unfocusedTextColor = ink, cursorColor = ink, focusedPlaceholderColor = ink.copy(alpha = .7f), unfocusedPlaceholderColor = ink.copy(alpha = .7f),
)
