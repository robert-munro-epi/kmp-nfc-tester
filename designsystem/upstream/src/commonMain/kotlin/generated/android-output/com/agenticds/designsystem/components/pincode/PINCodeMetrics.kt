// Generated from Figma. Do not edit manually.
package com.agenticds.designsystem.components.pincode

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.TextUnit
import com.agenticds.designsystem.components.DS
import com.agenticds.designsystem.components.dimensions

/**
 * Static (non-scaled) dimensions and paddings for the PIN code component.
 * Every value resolves to a `DS.dimensions.<…>` accessor — no raw numeric
 * literals appear in the visual layer.
 *
 * Values that scale with system font scaling (cell height, digit glyph size,
 * error icon size) are multiplied by `LocalConfiguration.current.fontScale`
 * at render time per R6 and are not part of this metrics object.
 */
internal object PINCodeMetrics {
    /** Base (non-scaled) height of a single pin input cell. Figma spec: 40dp. */
    val cellBaseHeight: Dp = 40.dp

    /** Base (non-scaled) diameter of the masked-dot glyph. 8dp matches the
     *  visual weight shown in the Figma reference (`Spaces.small`). */
    val dotBaseDiameter: Dp = DS.dimensions.Spaces.small

    /** Horizontal padding inside a single cell (Figma `p=small=8dp`). */
    val cellPadding: Dp = DS.dimensions.Spaces.small

    /** Gap between adjacent cells inside the input row (Figma `gap=small=8dp`). */
    val cellGap: Dp = DS.dimensions.Spaces.small

    /** Vertical gap between the optional label and the input row
     *  (Figma `gap=extraSmall=4dp`). */
    val labelToInputGap: Dp = DS.dimensions.Spaces.extraSmall

    /** Vertical gap between the input row and the error row
     *  (Figma `gap=small=8dp`). */
    val inputToErrorGap: Dp = DS.dimensions.Spaces.small

    /** Horizontal gap between the error icon and the error message text
     *  (Figma `gap=extraSmall=4dp`). */
    val errorIconGap: Dp = DS.dimensions.Spaces.extraSmall

    /** Horizontal padding applied to the label row so it aligns with the cell
     *  content (Figma `px=small=8dp`). */
    val labelHorizontalPadding: Dp = DS.dimensions.Spaces.small

    /** Bottom-border stroke width beneath each cell
     *  (Figma `border-b-2` ≈ `LayoutStrokeWidth.thick=2dp`). */
    val underlineWidth: Dp = DS.dimensions.LayoutStrokeWidth.thick

    /** Corner radius applied to the top edges of the focused-cell background
     *  (Figma `rounded-tl-2 rounded-tr-2` = `Radius.size2=2dp`). */
    val focusedBackgroundCornerRadius: Dp = DS.dimensions.Radius.size2

    /**
     * Design line-height for the digit glyph (Figma `Headline/Small` = 28sp).
     * Kept as a numeric constant per R9 until line-height becomes a first-class
     * DS token — recorded in the sync record's `flagged.notes`.
     */
    val digitDesignLineHeight: TextUnit = 28.sp

    /**
     * Design line-height for the label / error message (Figma `Label/Medium` = 20sp).
     * Same R9 exception applies — recorded in the sync record.
     */
    val labelDesignLineHeight: TextUnit = 20.sp
}
