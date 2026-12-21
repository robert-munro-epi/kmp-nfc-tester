// Generated from Figma. Do not edit manually.

package com.agenticds.designsystem.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.text.TextStyle

/**
 * Composed text styles for the Display section.
 *
 * Each function returns a Compose `TextStyle` combining the matching `DS.fonts` cut
 * with the matching `DS.fonts.size` accessor. Surfaced as
 * `DS.fonts.display.<style>()`.
 */
object DSFontsDisplayNamespace {

    /** Display/Large Impact — extraBold cut at DS.fonts.size.display.largeImpact (56sp). */
    @Composable
    fun largeImpact(): TextStyle =
        DS.fonts.extraBold(DS.fonts.size.display.largeImpact)

    /** Display/Impact — extraBold cut at DS.fonts.size.display.impact (42sp). */
    @Composable
    fun impact(): TextStyle =
        DS.fonts.extraBold(DS.fonts.size.display.impact)

    /** Display/Impact Compact — extraBold cut at DS.fonts.size.display.impactCompact (38sp). */
    @Composable
    fun impactCompact(): TextStyle =
        DS.fonts.extraBold(DS.fonts.size.display.impactCompact)

    /** Display/Classic — medium cut at DS.fonts.size.display.classic (42sp). */
    @Composable
    fun classic(): TextStyle =
        DS.fonts.medium(DS.fonts.size.display.classic)
}

/** Use as `DS.fonts.display.largeImpact()`, `DS.fonts.display.classic()`, etc. */
val DSFontsNamespace.display get() = DSFontsDisplayNamespace
