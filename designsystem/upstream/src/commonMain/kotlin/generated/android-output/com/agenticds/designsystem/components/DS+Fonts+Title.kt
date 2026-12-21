// Generated from Figma. Do not edit manually.

package com.agenticds.designsystem.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.text.TextStyle

/**
 * Composed text styles for the Title section.
 *
 * Each function returns a Compose `TextStyle` combining the matching `DS.fonts` cut
 * with the matching `DS.fonts.size` accessor. Surfaced as
 * `DS.fonts.title.<style>()`.
 */
object DSFontsTitleNamespace {

    /** Title/Large — bold cut at DS.fonts.size.title.large (20sp). */
    @Composable
    fun large(): TextStyle =
        DS.fonts.bold(DS.fonts.size.title.large)

    /** Title/Medium — medium cut at DS.fonts.size.title.medium (16sp). */
    @Composable
    fun medium(): TextStyle =
        DS.fonts.medium(DS.fonts.size.title.medium)

    /** Title/Small — medium cut at DS.fonts.size.title.small (14sp). */
    @Composable
    fun small(): TextStyle =
        DS.fonts.medium(DS.fonts.size.title.small)
}

/** Use as `DS.fonts.title.large()`, `DS.fonts.title.small()`, etc. */
val DSFontsNamespace.title get() = DSFontsTitleNamespace
