package dev.dolphindroid

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/**
 * Material 3 theme built around the KDE Breeze blue accent.
 * Dark: deep neutral surfaces, luminous blue. Light: clean white/grey,
 * darker blue for contrast. All components should use MaterialTheme roles.
 */

// Brand accent (Breeze blue) — kept for special cases only.
val BreezeBlue = Color(0xFF3DAEE9)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF63C5F4),
    onPrimary = Color(0xFF00344A),
    primaryContainer = Color(0xFF00496B),
    onPrimaryContainer = Color(0xFFC7E9FF),
    secondary = Color(0xFF4FD8C4),
    onSecondary = Color(0xFF003730),
    secondaryContainer = Color(0xFF00514A),
    onSecondaryContainer = Color(0xFF6FF5E0),
    tertiary = Color(0xFFC9A0FF),
    onTertiary = Color(0xFF3E008D),
    error = Color(0xFFFF7168),
    onError = Color(0xFF670007),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
    background = Color(0xFF111417),
    onBackground = Color(0xFFE1E3E6),
    surface = Color(0xFF191D21),
    onSurface = Color(0xFFE1E3E6),
    surfaceVariant = Color(0xFF24292E),
    onSurfaceVariant = Color(0xFFA8AEB5),
    surfaceContainer = Color(0xFF1D2226),
    surfaceContainerHigh = Color(0xFF22272C),
    surfaceContainerHighest = Color(0xFF272D32),
    surfaceContainerLow = Color(0xFF171B1F),
    outline = Color(0xFF6E757C),
    outlineVariant = Color(0xFF33393F),
    scrim = Color(0xFF000000)
)

private val LightColors = lightColorScheme(
    primary = Color(0xFF006790),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFC7E9FF),
    onPrimaryContainer = Color(0xFF002536),
    secondary = Color(0xFF006B60),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFF6FF5E0),
    onSecondaryContainer = Color(0xFF00201C),
    tertiary = Color(0xFF6B3FA0),
    onTertiary = Color(0xFFFFFFFF),
    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
    background = Color(0xFFF6F8FA),
    onBackground = Color(0xFF191C1E),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF191C1E),
    surfaceVariant = Color(0xFFDDE3EA),
    onSurfaceVariant = Color(0xFF41474D),
    surfaceContainer = Color(0xFFECEFF2),
    surfaceContainerHigh = Color(0xFFE6E9EC),
    surfaceContainerHighest = Color(0xFFE0E3E6),
    surfaceContainerLow = Color(0xFFF1F3F6),
    outline = Color(0xFF71787E),
    outlineVariant = Color(0xFFC1C7CE),
    scrim = Color(0xFF000000)
)

@Composable
fun DolphinDroidTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        content = content
    )
}