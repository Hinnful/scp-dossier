package app.scpdossier.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.scpdossier.R
import app.scpdossier.data.Marker

private val Dark = darkColorScheme(
    primary = Color(0xFFECEDEF), onPrimary = Color(0xFF1B1D20),
    primaryContainer = Color(0xFF33363B), onPrimaryContainer = Color(0xFFECEDEF),
    secondary = Color(0xFFC5C8CC), onSecondary = Color(0xFF1B1D20),
    secondaryContainer = Color(0xFFECEDEF), onSecondaryContainer = Color(0xFF1B1D20),
    tertiary = Color(0xFFC5C8CC), onTertiary = Color(0xFF1B1D20),
    background = Color(0xFF121316), onBackground = Color(0xFFECEDEF),
    surface = Color(0xFF121316), onSurface = Color(0xFFECEDEF),
    surfaceVariant = Color(0xFF1E2126), onSurfaceVariant = Color(0xFFA9ADB3),
    surfaceTint = Color(0xFFECEDEF),
    surfaceContainerLowest = Color(0xFF0D0E10), surfaceContainerLow = Color(0xFF17191C),
    surfaceContainer = Color(0xFF17191C), surfaceContainerHigh = Color(0xFF1E2126), surfaceContainerHighest = Color(0xFF282B30),
    outline = Color(0xFF6B7075), outlineVariant = Color(0xFF2B2E33),
    inverseSurface = Color(0xFF33363B), inverseOnSurface = Color(0xFFECEDEF), inversePrimary = Color.White,
)

/** Colours of the site's scp-base.css. */
private val Site = lightColorScheme(
    primary = Color(0xFF990011), onPrimary = Color.White,
    primaryContainer = Color(0xFFFFF0F0), onPrimaryContainer = Color(0xFF660000),
    secondary = Color(0xFF663333), onSecondary = Color.White,
    secondaryContainer = Color(0xFF770000), onSecondaryContainer = Color.White,
    tertiary = Color(0xFF882244), onTertiary = Color.White,
    background = Color.White, onBackground = Color(0xFF333333),
    surface = Color.White, onSurface = Color(0xFF333333),
    surfaceVariant = Color(0xFFEEEEEE), onSurfaceVariant = Color(0xFF666666),
    surfaceTint = Color(0xFF990011),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFFAFAFA),
    surfaceContainer = Color(0xFFF7F7F7), surfaceContainerHigh = Color(0xFFF4F4F4), surfaceContainerHighest = Color(0xFFEEEEEE),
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

val LocalDark = staticCompositionLocalOf { false }

@Composable
fun AppTheme(dark: Boolean, content: @Composable () -> Unit) = CompositionLocalProvider(LocalDark provides dark) {
    MaterialTheme(if (dark) Dark else Site, Corners, Type, content)
}

val dotColor @Composable get() = Color(if (LocalDark.current) 0xFFF28B82 else 0xFFB3261E)

/** Links on the site change colour after a visit. */
@Composable
fun linkColor(read: Boolean) = if (LocalDark.current) MaterialTheme.colorScheme.run { if (read) onSurfaceVariant else onSurface }
else Color(if (read) 0xFF882244 else 0xFFBB0011)

val Marker.color
    @Composable get() = when (this) {
        Marker.Safe -> Color(0xFF15B411)
        Marker.Euclid -> Color(0xFFFFC000)
        Marker.Keter -> Color(0xFFFD2020)
        Marker.Thaumiel -> Color(if (LocalDark.current) 0xFFA768D6 else 0xFF7C35B1)
        Marker.Esoteric -> Color(0xFF418DFF)
        Marker.None -> Color(0xFF909090)
    }

private val HeaderTop = Color(0xFF140C0C)
private val HeaderBottom = Color(0xFF663F3F)
private val HeaderLine = Color(0xFF535353)

/** Background of the site header with its grey line; [down] turns it over for the bottom bar. */
@Composable
fun Modifier.siteHeader(down: Boolean = true): Modifier {
    if (LocalDark.current) return background(MaterialTheme.colorScheme.surfaceContainer)
    val brush = if (down) Brush.verticalGradient(0.35f to HeaderTop, 1f to HeaderBottom) else Brush.verticalGradient(0f to HeaderBottom, 0.7f to HeaderTop)
    return background(brush).drawWithContent {
        drawContent()
        val h = 3.dp.toPx()
        drawRect(HeaderLine, Offset(0f, if (down) size.height - h else 0f), Size(size.width, h))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun siteBarColors(): TopAppBarColors {
    val c = if (LocalDark.current) MaterialTheme.colorScheme.onSurface else Color(0xFFEEEEEE)
    return TopAppBarDefaults.topAppBarColors(
        containerColor = Color.Transparent, scrolledContainerColor = Color.Transparent,
        navigationIconContentColor = c, titleContentColor = c, actionIconContentColor = c,
    )
}

@Composable
fun HeaderTitle(text: String, modifier: Modifier = Modifier) = Text(
    text, modifier, maxLines = 1, overflow = TextOverflow.Ellipsis,
    style = if (LocalDark.current) MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold)
    else TextStyle(fontFamily = SansNormalcy, fontSize = 22.sp, lineHeight = 28.sp, shadow = Shadow(Color.Black, Offset(5f, 5f), 9f)),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SiteBar(
    title: @Composable () -> Unit, scroll: TopAppBarScrollBehavior? = null, back: (() -> Unit)? = null,
    height: Dp = TopAppBarDefaults.TopAppBarExpandedHeight, actions: @Composable RowScope.() -> Unit = {},
) = TopAppBar(
    title, Modifier.siteHeader(), { if (back != null) IconButton(back) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Назад") } },
    actions, height, colors = siteBarColors(), scrollBehavior = scroll,
)
