// Generated from Figma. Do not edit manually.

package com.agenticds.designsystem.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import com.agenticds.designsystem.assets.GTWalsheimWeroFontFamily
import com.agenticds.designsystem.assets.GTWalsheimWeroCondensedFontFamily

/** Namespace object surfaced as `DS.fonts`. Size tokens attach via `DS.fonts.size`. */
object DSFontsNamespace {

    // Convenience factories: one per discovered (weight, style, stretch) cut.
    // Mirror DS.Fonts.SwiftUI.<accessor>(size:) on iOS — a single call returns
    // a fully-baked TextStyle.

    /** Returns a TextStyle for the GT Walsheim Wero bold (weightClass=700, style=normal, stretch=normal) cut at the requested size. */
    @Composable
    fun bold(size: TextUnit): TextStyle = TextStyle(
        fontFamily = GTWalsheimWeroFontFamily,
        fontWeight = FontWeight.Bold,
        fontStyle = FontStyle.Normal,
        fontSize = size,
    )

    /** Returns a TextStyle for the GT Walsheim Wero boldOblique (weightClass=700, style=oblique, stretch=normal) cut at the requested size. */
    @Composable
    fun boldOblique(size: TextUnit): TextStyle = TextStyle(
        fontFamily = GTWalsheimWeroFontFamily,
        fontWeight = FontWeight.Bold,
        fontStyle = FontStyle.Italic,
        fontSize = size,
    )

    /** Returns a TextStyle for the GT Walsheim Wero condensedRegular (weightClass=400, style=normal, stretch=condensed) cut at the requested size. */
    @Composable
    fun condensedRegular(size: TextUnit): TextStyle = TextStyle(
        fontFamily = GTWalsheimWeroCondensedFontFamily,
        fontWeight = FontWeight.Normal,
        fontStyle = FontStyle.Normal,
        fontSize = size,
    )

    /** Returns a TextStyle for the GT Walsheim Wero extraBold (weightClass=800, style=normal, stretch=normal) cut at the requested size. */
    @Composable
    fun extraBold(size: TextUnit): TextStyle = TextStyle(
        fontFamily = GTWalsheimWeroFontFamily,
        fontWeight = FontWeight.ExtraBold,
        fontStyle = FontStyle.Normal,
        fontSize = size,
    )

    /** Returns a TextStyle for the GT Walsheim Wero extraBoldOblique (weightClass=800, style=oblique, stretch=normal) cut at the requested size. */
    @Composable
    fun extraBoldOblique(size: TextUnit): TextStyle = TextStyle(
        fontFamily = GTWalsheimWeroFontFamily,
        fontWeight = FontWeight.ExtraBold,
        fontStyle = FontStyle.Italic,
        fontSize = size,
    )

    /** Returns a TextStyle for the GT Walsheim Wero medium (weightClass=500, style=normal, stretch=normal) cut at the requested size. */
    @Composable
    fun medium(size: TextUnit): TextStyle = TextStyle(
        fontFamily = GTWalsheimWeroFontFamily,
        fontWeight = FontWeight.Medium,
        fontStyle = FontStyle.Normal,
        fontSize = size,
    )

    /** Returns a TextStyle for the GT Walsheim Wero mediumOblique (weightClass=500, style=oblique, stretch=normal) cut at the requested size. */
    @Composable
    fun mediumOblique(size: TextUnit): TextStyle = TextStyle(
        fontFamily = GTWalsheimWeroFontFamily,
        fontWeight = FontWeight.Medium,
        fontStyle = FontStyle.Italic,
        fontSize = size,
    )

    /** Returns a TextStyle for the GT Walsheim Wero regular (weightClass=400, style=normal, stretch=normal) cut at the requested size. */
    @Composable
    fun regular(size: TextUnit): TextStyle = TextStyle(
        fontFamily = GTWalsheimWeroFontFamily,
        fontWeight = FontWeight.Normal,
        fontStyle = FontStyle.Normal,
        fontSize = size,
    )

    /** Returns a TextStyle for the GT Walsheim Wero regularOblique (weightClass=400, style=oblique, stretch=normal) cut at the requested size. */
    @Composable
    fun regularOblique(size: TextUnit): TextStyle = TextStyle(
        fontFamily = GTWalsheimWeroFontFamily,
        fontWeight = FontWeight.Normal,
        fontStyle = FontStyle.Italic,
        fontSize = size,
    )

    // Underlying FontFamily accessors are still exposed for advanced usage
    // (e.g. building a custom TextStyle that mixes weights inside a single Text).

    /** Underlying GT Walsheim Wero FontFamily (normal stretch). */
    val gtWalsheimWero: FontFamily
        @Composable get() = GTWalsheimWeroFontFamily
    /** Underlying GT Walsheim Wero FontFamily (condensed stretch). */
    val gtWalsheimWeroCondensed: FontFamily
        @Composable get() = GTWalsheimWeroCondensedFontFamily
}

val DS.fonts get() = DSFontsNamespace
