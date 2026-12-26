package app.scpdossier.ui

import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color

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
)

private val Light = lightColorScheme(
    primary = Color(0xFF24272B), onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFE1E3E6), onPrimaryContainer = Color(0xFF1B1D20),
    secondary = Color(0xFF50545A), onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFF24272B), onSecondaryContainer = Color(0xFFFFFFFF),
    tertiary = Color(0xFF50545A), onTertiary = Color(0xFFFFFFFF),
    background = Color(0xFFFFFFFF), onBackground = Color(0xFF1B1D20),
    surface = Color(0xFFFFFFFF), onSurface = Color(0xFF1B1D20),
    surfaceVariant = Color(0xFFEEF0F2), onSurfaceVariant = Color(0xFF5A5F66),
    surfaceTint = Color(0xFF24272B),
    surfaceContainerLowest = Color(0xFFFFFFFF), surfaceContainerLow = Color(0xFFF6F7F8),
    surfaceContainer = Color(0xFFF3F4F6), surfaceContainerHigh = Color(0xFFEEF0F2), surfaceContainerHighest = Color(0xFFE6E8EB),
    outline = Color(0xFF7A7F86), outlineVariant = Color(0xFFDFE2E5),
)

val LocalDark = staticCompositionLocalOf { true }

@Composable
fun AppTheme(dark: Boolean, content: @Composable () -> Unit) = CompositionLocalProvider(LocalDark provides dark) {
    MaterialTheme(if (dark) Dark else Light, content = content)
}

val dotColor @Composable get() = Color(if (LocalDark.current) 0xFFF28B82 else 0xFFB3261E)

/** Always shown next to the class name, never alone. */
@Composable
fun classColor(tag: String): Color {
    val (onDark, onLight) = when (tag.substringAfter(':')) {
        "безопасный" -> 0xFF62C98A to 0xFF1B7A43
        "евклид" -> 0xFFE3B94E to 0xFF8A6100
        "кетер" -> 0xFFF28B82 to 0xFFB3261E
        "таумиэль" -> 0xFF8AB4F8 to 0xFF2A5DB0
        "аполлион" -> 0xFFE57BB1 to 0xFF9C2A66
        "архонт" -> 0xFFC3A1F2 to 0xFF6A3FB0
        else -> 0xFFB4B8BE to 0xFF5A5F66
    }
    return Color(if (LocalDark.current) onDark else onLight)
}
