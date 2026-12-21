package com.agenticds.designsystem.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.compositionLocalOf

/** Controls how semantic design-system colours select their light or dark value. */
enum class DSThemeMode {
    System,
    Light,
    Dark,
}

private val LocalDSThemeMode = compositionLocalOf { DSThemeMode.System }

/**
 * Overrides semantic colour mode for [content].
 *
 * [DSThemeMode.System] preserves the generated Android behavior.
 */
@Composable
fun DSThemeModeProvider(
    mode: DSThemeMode,
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(LocalDSThemeMode provides mode, content = content)
}

@Composable
@ReadOnlyComposable
internal fun isDesignSystemInDarkTheme(): Boolean {
    val mode = LocalDSThemeMode.current
    return resolveDSDarkTheme(
        mode = mode,
        systemInDarkTheme = mode == DSThemeMode.System && isSystemInDarkTheme(),
    )
}

internal fun resolveDSDarkTheme(
    mode: DSThemeMode,
    systemInDarkTheme: Boolean,
): Boolean = when (mode) {
    DSThemeMode.System -> systemInDarkTheme
    DSThemeMode.Light -> false
    DSThemeMode.Dark -> true
}
