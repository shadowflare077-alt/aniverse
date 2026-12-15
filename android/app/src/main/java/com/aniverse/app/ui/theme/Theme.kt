package com.aniverse.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable

private val DarkColors = darkColorScheme(
    primary = AniOrange,
    onPrimary = Color0A,
    primaryContainer = AniOrangeDark,
    onPrimaryContainer = AniText,
    secondary = AniPurple,
    onSecondary = AniText,
    tertiary = AniPurple,
    background = AniBackground,
    onBackground = AniText,
    surface = AniSurface,
    onSurface = AniText,
    surfaceVariant = AniSurfaceHigh,
    onSurfaceVariant = AniMuted,
    outline = AniOutline,
    error = AniRed,
)

private val LightColors = lightColorScheme(
    primary = AniOrange,
    onPrimary = Color0A,
    secondary = AniPurple,
    onSecondary = Color0A,
    background = LightBackground,
    onBackground = LightText,
    surface = LightSurface,
    onSurface = LightText,
    surfaceVariant = LightSurfaceHigh,
    onSurfaceVariant = LightMuted,
    outline = LightOutline,
    error = AniRed,
)

/** AniVerse palette: black + orange/purple. Dark is the default. */
@Composable
fun AniVerseTheme(darkTheme: Boolean = true, content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = AniVerseTypography,
        content = content,
    )
}
