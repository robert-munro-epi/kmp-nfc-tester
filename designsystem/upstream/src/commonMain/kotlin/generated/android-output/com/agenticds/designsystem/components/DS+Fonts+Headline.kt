// Generated from Figma. Do not edit manually.

package com.agenticds.designsystem.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.text.TextStyle

/**
 * Composed text styles for the Headline section.
 *
 * Each function returns a Compose `TextStyle` combining the matching `DS.fonts` cut
 * with the matching `DS.fonts.size` accessor. Surfaced as
 * `DS.fonts.headline.<style>()`.
 */
object DSFontsHeadlineNamespace {

    /** Headline/Large — bold cut at DS.fonts.size.headline.large (32sp). */
    @Composable
    fun large(): TextStyle =
        DS.fonts.bold(DS.fonts.size.headline.large)

    /** Headline/Medium — bold cut at DS.fonts.size.headline.medium (28sp). */
    @Composable
    fun medium(): TextStyle =
        DS.fonts.bold(DS.fonts.size.headline.medium)

    /** Headline/Small — bold cut at DS.fonts.size.headline.small (24sp). */
    @Composable
    fun small(): TextStyle =
        DS.fonts.bold(DS.fonts.size.headline.small)
}

/** Use as `DS.fonts.headline.large()`, `DS.fonts.headline.small()`, etc. */
val DSFontsNamespace.headline get() = DSFontsHeadlineNamespace
