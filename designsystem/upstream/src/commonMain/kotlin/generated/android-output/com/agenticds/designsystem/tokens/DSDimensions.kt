// Generated from Figma. Do not edit manually.
package com.agenticds.designsystem.tokens

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Numeric dimension tokens — spacing, radius, stroke width. */
object DSDimensions {
    val Spaces: DSDimensionsSpaces = DSDimensionsSpaces
    val Radius: DSDimensionsRadius = DSDimensionsRadius
    /** Semantic stroke-width aliases — use these in components and consuming code. */
    val LayoutStrokeWidth: DSDimensionsLayoutStrokeWidth = DSDimensionsLayoutStrokeWidth
}

/** Backing object for [DSDimensions.Spaces]. */
object DSDimensionsSpaces {
    /** large — 32dp. */
    val large: Dp = 32.dp
    /** medium — 16dp. */
    val medium: Dp = 16.dp
    /** small — 8dp. */
    val small: Dp = 8.dp
    /** extra small — 4dp. */
    val extraSmall: Dp = 4.dp
}

/** Backing object for [DSDimensions.Radius]. */
object DSDimensionsRadius {
    /** radius-full — 9999dp. */
    val full: Dp = 9999.dp
    /** radius-64 — 64dp. */
    val size64: Dp = 64.dp
    /** radius-48 — 48dp. */
    val size48: Dp = 48.dp
    /** radius-40 — 40dp. */
    val size40: Dp = 40.dp
    /** radius-16 — 16dp. */
    val size16: Dp = 16.dp
    /** radius-8 — 8dp. */
    val size8: Dp = 8.dp
    /** radius-4 — 4dp. */
    val size4: Dp = 4.dp
    /** radius-2 — 2dp. */
    val size2: Dp = 2.dp
    /** radius-0 — 0dp. */
    val size0: Dp = 0.dp
}

/**
 * Primitive stroke-width scale. Internal to the design-system module —
 * consuming apps must use [DSDimensionsLayoutStrokeWidth] instead.
 */
internal object DSDimensionsStrokeWidth {
    val size10: Dp = 1.dp
    val size15: Dp = 1.5.dp
    val size20: Dp = 2.dp
    val size30: Dp = 3.dp
    val size40: Dp = 4.dp
    val size60: Dp = 6.dp
    val none: Dp = 0.dp
    val size05: Dp = 0.5.dp
}

/** Semantic stroke-width tokens aliased from the primitive scale. */
object DSDimensionsLayoutStrokeWidth {
    /** Thin stroke — 1dp. Aliases primitive `stroke width/10`. */
    val thin: Dp = 1.dp
    /** Thick stroke — 2dp. Aliases primitive `stroke width/20`. */
    val thick: Dp = 2.dp
}
