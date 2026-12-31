// Estilo "Rojo diablo", versión 3. Origen: skill estilos-apk.
package com.example.marshall.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.sp

/** Los usos de cada color están en GUIA.md. */
object Palette {
    // Fondos
    val chatBackground = Color(0xFF100C0D)
    val background = Color(0xFF171213)
    val bar = Color(0xFF241B1D)
    val sheet = Color(0xFF1A1415)
    val card = Color(0xFF211819)
    val menu = Color(0xFF2A2022)
    val input = Color(0xFF292123)
    val border = Color(0xFF4A3B3E)

    val bubbleIn = Color(0xFF2C2628)
    val bubbleOut = Color(0xFF5C1A21)

    val text = Color(0xFFF1EDED)
    val textSoft = Color(0xFFD0C6C7)
    val textMuted = Color(0xFFB3ABAD)

    /** Solo para rellenos: como texto sobre fondo oscuro no se lee; para eso está [accentText]. */
    val primary = Color(0xFFC62B35)
    val onPrimary = Color.White
    val accentText = Color(0xFFFF9197)
    val avatar = Color(0xFF7A1D26)

    /** Errores, advertencias y eliminar: el rojo es el color de la app, no una señal. */
    val alert = Color(0xFFFFB27A)
    val alertFill = Color(0xFF44291A)
    val bell = Color(0xFFFFC94D)
    val onBell = chatBackground
}

/** Tamaños de letra de la app. */
object TextSize {
    val headline = 22.sp
    val title = 18.sp
    val input = 17.sp
    val message = 16.sp
    val body = 14.sp
    val label = 12.sp
}

private val DarkColors = darkColorScheme(
    primary = Palette.primary,
    onPrimary = Palette.onPrimary,
    primaryContainer = Palette.avatar,
    onPrimaryContainer = Palette.text,
    secondary = Palette.primary,
    onSecondary = Palette.onPrimary,
    secondaryContainer = Palette.avatar,
    onSecondaryContainer = Palette.text,
    tertiary = Palette.accentText,
    onTertiary = Palette.chatBackground,
    background = Palette.background,
    onBackground = Palette.text,
    surface = Palette.menu,
    onSurface = Palette.text,
    surfaceVariant = Palette.input,
    onSurfaceVariant = Palette.textSoft,
    surfaceContainerLowest = Palette.chatBackground,
    surfaceContainerLow = Palette.sheet,
    surfaceContainer = Palette.menu,
    surfaceContainerHigh = Palette.menu,
    surfaceContainerHighest = Palette.border,
    outline = Palette.border,
    outlineVariant = Palette.border,
    error = Palette.alert,
    onError = Palette.chatBackground
)

/** Siempre oscuro. */
@Composable
fun AppTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = DarkColors, content = content)
}
