package com.mangashelf.reader.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.mangashelf.reader.data.AppTheme

private val DarkScheme = darkColorScheme(
    primary = Color(0xFFE8C46A),
    onPrimary = Color(0xFF241E0C),
    primaryContainer = Color(0xFF3A3220),
    onPrimaryContainer = Color(0xFFF6E4B0),
    secondary = Color(0xFFB9C4A8),
    onSecondary = Color(0xFF232B1C),
    background = Color(0xFF101014),
    onBackground = Color(0xFFE7E3DA),
    surface = Color(0xFF15151B),
    onSurface = Color(0xFFE7E3DA),
    surfaceVariant = Color(0xFF23232C),
    onSurfaceVariant = Color(0xFFBDB7A8),
    outline = Color(0xFF4A4638),
    outlineVariant = Color(0xFF2E2E38),
    error = Color(0xFFE88B8B),
)

private val PaperScheme = lightColorScheme(
    primary = Color(0xFF9A6B22),
    onPrimary = Color(0xFFFFFBF2),
    primaryContainer = Color(0xFFF3E3BF),
    onPrimaryContainer = Color(0xFF3A2B10),
    secondary = Color(0xFF6E7A5E),
    onSecondary = Color(0xFFFFFFFF),
    background = Color(0xFFFAF7EF),
    onBackground = Color(0xFF24231F),
    surface = Color(0xFFFFFDF7),
    onSurface = Color(0xFF24231F),
    surfaceVariant = Color(0xFFEFE9DC),
    onSurfaceVariant = Color(0xFF6B6558),
    outline = Color(0xFFC9C1B0),
    outlineVariant = Color(0xFFE2DACA),
    error = Color(0xFFB3261E),
)

private val GreenScheme = lightColorScheme(
    primary = Color(0xFF3E7A52),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD3E8D4),
    onPrimaryContainer = Color(0xFF12291A),
    secondary = Color(0xFF5C7A63),
    onSecondary = Color(0xFFFFFFFF),
    background = Color(0xFFE9F1E7),
    onBackground = Color(0xFF1E3324),
    surface = Color(0xFFF2F8F0),
    onSurface = Color(0xFF1E3324),
    surfaceVariant = Color(0xFFD8E7D6),
    onSurfaceVariant = Color(0xFF55694F),
    outline = Color(0xFFA9BFA8),
    outlineVariant = Color(0xFFC6D8C4),
    error = Color(0xFFB3261E),
)

private val YellowScheme = lightColorScheme(
    primary = Color(0xFF9A6B2F),
    onPrimary = Color(0xFFFFFBF2),
    primaryContainer = Color(0xFFF0DDB4),
    onPrimaryContainer = Color(0xFF33260F),
    secondary = Color(0xFF7A6A4F),
    onSecondary = Color(0xFFFFFFFF),
    background = Color(0xFFF7EEDB),
    onBackground = Color(0xFF3B2E1C),
    surface = Color(0xFFFDF6E8),
    onSurface = Color(0xFF3B2E1C),
    surfaceVariant = Color(0xFFEFE2C8),
    onSurfaceVariant = Color(0xFF7A6A4F),
    outline = Color(0xFFCBB894),
    outlineVariant = Color(0xFFE3D3B4),
    error = Color(0xFFB3261E),
)

@Composable
fun MangaTheme(theme: AppTheme = AppTheme.DARK, content: @Composable () -> Unit) {
    val scheme = when (theme) {
        AppTheme.DARK -> DarkScheme
        AppTheme.PAPER -> PaperScheme
        AppTheme.GREEN -> GreenScheme
        AppTheme.YELLOW -> YellowScheme
    }
    MaterialTheme(colorScheme = scheme, content = content)
}
