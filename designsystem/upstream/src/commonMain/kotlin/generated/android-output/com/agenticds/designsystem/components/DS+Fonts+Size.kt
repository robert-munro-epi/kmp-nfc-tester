// Generated from Figma. Do not edit manually.
package com.agenticds.designsystem.components

import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp

/** Typography tokens from fontScaling.tokens.json — size only. */
object DSFontsSizeNamespace {
    val Display: DSFontsSizeDisplay = DSFontsSizeDisplay
    val Headline: DSFontsSizeHeadline = DSFontsSizeHeadline
    val Title: DSFontsSizeTitle = DSFontsSizeTitle
    val Body: DSFontsSizeBody = DSFontsSizeBody
    val Label: DSFontsSizeLabel = DSFontsSizeLabel
    val Payment: DSFontsSizePayment = DSFontsSizePayment
}

/** Namespace object surfaced as `DS.fonts.size`. */
val DSFontsNamespace.size get() = DSFontsSizeNamespace

/** Lowercase convenience accessors matching the public namespace convention. */
val DSFontsSizeNamespace.display get() = Display
val DSFontsSizeNamespace.headline get() = Headline
val DSFontsSizeNamespace.title get() = Title
val DSFontsSizeNamespace.body get() = Body
val DSFontsSizeNamespace.label get() = Label
val DSFontsSizeNamespace.payment get() = Payment

/** Backing object for [DSFontsSizeNamespace.Display]. */
object DSFontsSizeDisplay {
    /** font.size.display.large impact — 56sp. */
    val largeImpact: TextUnit = 56.sp
    /** font.size.display.impact — 42sp. */
    val impact: TextUnit = 42.sp
    /** font.size.display.impact compact — 38sp. */
    val impactCompact: TextUnit = 38.sp
    /** font.size.display.classic — 42sp. */
    val classic: TextUnit = 42.sp
}

/** Backing object for [DSFontsSizeNamespace.Headline]. */
object DSFontsSizeHeadline {
    /** font.size.headline.large — 32sp. */
    val large: TextUnit = 32.sp
    /** font.size.headline.medium — 28sp. */
    val medium: TextUnit = 28.sp
    /** font.size.headline.small — 24sp. */
    val small: TextUnit = 24.sp
}

/** Backing object for [DSFontsSizeNamespace.Title]. */
object DSFontsSizeTitle {
    /** font.size.title.large — 20sp. */
    val large: TextUnit = 20.sp
    /** font.size.title.medium — 16sp. */
    val medium: TextUnit = 16.sp
    /** font.size.title.small — 14sp. */
    val small: TextUnit = 14.sp
}

/** Backing object for [DSFontsSizeNamespace.Body]. */
object DSFontsSizeBody {
    /** font.size.body.large — 16sp. */
    val large: TextUnit = 16.sp
    /** font.size.body.medium — 14sp. */
    val medium: TextUnit = 14.sp
    /** font.size.body.small — 12sp. */
    val small: TextUnit = 12.sp
}

/** Backing object for [DSFontsSizeNamespace.Label]. */
object DSFontsSizeLabel {
    /** font.size.label.large — 16sp. */
    val large: TextUnit = 16.sp
    /** font.size.label.medium — 14sp. */
    val medium: TextUnit = 14.sp
    /** font.size.label.small — 12sp. */
    val small: TextUnit = 12.sp
}

/** Backing object for [DSFontsSizeNamespace.Payment]. */
object DSFontsSizePayment {
    /** font.size.payment.pan — 18sp. */
    val pan: TextUnit = 18.sp
}

