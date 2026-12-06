package dev.dolphindroid

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/** KDE Breeze dark palette. */
object Breeze {
    val Background   = Color(0xFF232629)
    val Window       = Color(0xFF2A2E32)
    val Base         = Color(0xFF1F2225)
    val TextNormal   = Color(0xFFFCFCFC)
    val TextDisabled = Color(0xFFA0A3A6)
    val Accent       = Color(0xFF3DAEE9) // Breeze blue
    val Hover        = Color(0xFF31363B)
    val Selection    = Color(0xFF1D3448)
    val Separator    = Color(0xFF424649)
    val Negative     = Color(0xFFED1515)
}

@Composable
fun DolphinDroidTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Breeze.Accent,
            background = Breeze.Background,
            surface = Breeze.Window,
            onPrimary = Color.Black,
            onBackground = Breeze.TextNormal,
            onSurface = Breeze.TextNormal
        ),
        content = content
    )
}
