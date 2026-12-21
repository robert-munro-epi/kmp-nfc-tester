// Generated from Figma. Do not edit manually.

package com.agenticds.designsystem.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.text.TextStyle

/**
 * Composed text styles for the Body section.
 *
 * Each function returns a Compose `TextStyle` combining the matching `DS.fonts` cut
 * with the matching `DS.fonts.size` accessor. Surfaced as
 * `DS.fonts.body.<style>()`.
 */
object DSFontsBodyNamespace {

    /** Body/Large — regular cut at DS.fonts.size.body.large (16sp). */
    @Composable
    fun large(): TextStyle =
        DS.fonts.regular(DS.fonts.size.body.large)

    /** Body/Medium — regular cut at DS.fonts.size.body.medium (14sp). */
    @Composable
    fun medium(): TextStyle =
        DS.fonts.regular(DS.fonts.size.body.medium)

    /** Body/Small — regular cut at DS.fonts.size.body.small (12sp). */
    @Composable
    fun small(): TextStyle =
        DS.fonts.regular(DS.fonts.size.body.small)
}

/** Use as `DS.fonts.body.large()`, `DS.fonts.body.small()`, etc. */
val DSFontsNamespace.body get() = DSFontsBodyNamespace
