// Generated from Figma. Do not edit manually.

package com.agenticds.designsystem.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.text.TextStyle

/**
 * Composed text styles for the Label section.
 *
 * Each function returns a Compose `TextStyle` combining the matching `DS.fonts` cut
 * with the matching `DS.fonts.size` accessor. Surfaced as
 * `DS.fonts.label.<style>()`.
 */
object DSFontsLabelNamespace {

    /** Label/Large — medium cut at DS.fonts.size.label.large (16sp). */
    @Composable
    fun large(): TextStyle =
        DS.fonts.medium(DS.fonts.size.label.large)

    /** Label/Medium — medium cut at DS.fonts.size.label.medium (14sp). */
    @Composable
    fun medium(): TextStyle =
        DS.fonts.medium(DS.fonts.size.label.medium)

    /** Label/Small — medium cut at DS.fonts.size.label.small (12sp). */
    @Composable
    fun small(): TextStyle =
        DS.fonts.medium(DS.fonts.size.label.small)
}

/** Use as `DS.fonts.label.large()`, `DS.fonts.label.small()`, etc. */
val DSFontsNamespace.label get() = DSFontsLabelNamespace
