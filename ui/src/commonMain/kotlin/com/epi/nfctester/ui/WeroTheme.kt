package com.epi.nfctester.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import com.agenticds.designsystem.assets.GTWalsheimWeroFontFamily
import com.agenticds.designsystem.theme.DSThemeMode
import com.agenticds.designsystem.theme.DSThemeModeProvider
import com.agenticds.designsystem.tokens.DSColor

/**
 * Wero look for the tester: the design system colour tokens mapped onto Material 3, and the GT Walsheim Wero font.
 * Light or dark follows the system. Monospace text (hex, APDUs) keeps its own font family.
 */
@Composable
fun WeroTheme(content: @Composable () -> Unit) {
    DSThemeModeProvider(DSThemeMode.System) {
        val dark = isSystemInDarkTheme()
        val base = if (dark) darkColorScheme() else lightColorScheme()
        val colors = base.copy(
            primary = DSColor.Action.Primary.default,
            onPrimary = DSColor.Action.Primary.inverse,
            primaryContainer = DSColor.Surface.Brand.subtle,
            onPrimaryContainer = DSColor.Text.Default.primary,
            secondary = DSColor.Text.Default.secondary,
            onSecondary = DSColor.Text.Default.inverse,
            secondaryContainer = DSColor.Surface.Neutral.tertiary,
            onSecondaryContainer = DSColor.Text.Default.primary,
            tertiary = DSColor.Border.Default.focus,
            error = DSColor.Text.Default.error,
            onError = DSColor.Text.Default.inverse,
            errorContainer = DSColor.Alert.Error.background,
            onErrorContainer = DSColor.Alert.Error.text,
            background = DSColor.Surface.Neutral.primary,
            onBackground = DSColor.Text.Default.primary,
            surface = DSColor.Surface.Neutral.primary,
            onSurface = DSColor.Text.Default.primary,
            surfaceVariant = DSColor.Surface.Neutral.secondary,
            onSurfaceVariant = DSColor.Text.Default.secondary,
            surfaceContainerLowest = DSColor.Surface.Neutral.primary,
            surfaceContainerLow = DSColor.Surface.Neutral.secondary,
            surfaceContainer = DSColor.Surface.Neutral.secondary,
            surfaceContainerHigh = DSColor.Surface.Neutral.secondary,
            surfaceContainerHighest = DSColor.Surface.Neutral.tertiary,
            inverseSurface = DSColor.Surface.Neutral.inverse,
            inverseOnSurface = DSColor.Text.Default.inverse,
            outline = DSColor.Border.Default.secondary,
            outlineVariant = DSColor.Border.Default.subtle,
        )
        MaterialTheme(colorScheme = colors, typography = weroTypography(GTWalsheimWeroFontFamily), content = content)
    }
}

private fun weroTypography(font: FontFamily): Typography {
    val t = Typography()
    fun TextStyle.wero() = copy(fontFamily = font)
    return Typography(
        displayLarge = t.displayLarge.wero(), displayMedium = t.displayMedium.wero(), displaySmall = t.displaySmall.wero(),
        headlineLarge = t.headlineLarge.wero(), headlineMedium = t.headlineMedium.wero(), headlineSmall = t.headlineSmall.wero(),
        titleLarge = t.titleLarge.wero(), titleMedium = t.titleMedium.wero(), titleSmall = t.titleSmall.wero(),
        bodyLarge = t.bodyLarge.wero(), bodyMedium = t.bodyMedium.wero(), bodySmall = t.bodySmall.wero(),
        labelLarge = t.labelLarge.wero(), labelMedium = t.labelMedium.wero(), labelSmall = t.labelSmall.wero(),
    )
}
