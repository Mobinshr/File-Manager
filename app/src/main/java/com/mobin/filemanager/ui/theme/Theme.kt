package com.mobin.filemanager.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val LightColors = lightColorScheme(
    primary = Color(0xFF2D67C7),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFDFEAFE),
    onPrimaryContainer = Color(0xFF17345F),
    secondary = Color(0xFF53677F),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE7EDF5),
    onSecondaryContainer = Color(0xFF25364A),
    tertiary = Color(0xFF16877D),
    onTertiary = Color(0xFFFFFFFF),
    background = Color(0xFFF5F7FA),
    onBackground = Color(0xFF202938),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF202938),
    surfaceVariant = Color(0xFFEDF1F6),
    onSurfaceVariant = Color(0xFF5C6878),
    outline = Color(0xFF8997A8),
    outlineVariant = Color(0xFFD8E0EA)
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF91B9FF),
    onPrimary = Color(0xFF102B52),
    primaryContainer = Color(0xFF233D63),
    onPrimaryContainer = Color(0xFFDCE8FF),
    secondary = Color(0xFFB6C5DA),
    onSecondary = Color(0xFF253447),
    secondaryContainer = Color(0xFF243247),
    onSecondaryContainer = Color(0xFFDCE6F3),
    tertiary = Color(0xFF7DD5C8),
    onTertiary = Color(0xFF003731),
    background = Color(0xFF000000),
    onBackground = Color(0xFFE8EDF5),
    surface = Color(0xFF15191F),
    onSurface = Color(0xFFE8EDF5),
    surfaceVariant = Color(0xFF222832),
    onSurfaceVariant = Color(0xFFB1BDCC),
    outline = Color(0xFF596575),
    outlineVariant = Color(0xFF343E4A)
)

@Composable
fun FileManagerTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (darkTheme) DarkColors else LightColors, content = content)
}
