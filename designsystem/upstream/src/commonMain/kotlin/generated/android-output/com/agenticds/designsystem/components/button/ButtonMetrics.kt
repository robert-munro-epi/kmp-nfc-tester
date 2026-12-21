// Generated from Figma. Do not edit manually.
package com.agenticds.designsystem.components.button

import androidx.compose.runtime.Composable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import com.agenticds.designsystem.components.DS
import com.agenticds.designsystem.components.label
import com.agenticds.designsystem.components.fonts
import com.agenticds.designsystem.constants.DSConstantsButton
import com.agenticds.designsystem.constants.DSConstantsIcon

/**
 * Resolved DS dimension references for a single [DSButtonSize]. The visual
 * layer consumes exclusively from this table so per-size numeric literals
 * never leak into the view code.
 */
internal data class ButtonMetrics(
    /** Intrinsic visual height in dp at 1x font scale. */
    val visualHeight: Dp,
    /** Icon dimension for the leading / trailing image (or centred image). */
    val iconSize: Dp,
    /** Loading indicator diameter. */
    val spinnerSize: Dp,
    /** Whether the button's visual height sits below the platform touch minimum. */
    val needsTouchTargetExpansion: Boolean,
)

/** Resolve the DS metrics for the given [DSButtonSize]. */
internal fun buttonMetrics(size: DSButtonSize): ButtonMetrics = when (size) {
    DSButtonSize.ExtraSmall -> ButtonMetrics(
        visualHeight              = DSConstantsButton.Height.extraSmall,
        iconSize                  = DSConstantsIcon.small,
        spinnerSize               = DSConstantsButton.Spinner.extraSmall,
        needsTouchTargetExpansion = true,
    )
    DSButtonSize.Small -> ButtonMetrics(
        visualHeight              = DSConstantsButton.Height.small,
        iconSize                  = DSConstantsIcon.small,
        spinnerSize               = DSConstantsButton.Spinner.small,
        needsTouchTargetExpansion = true,
    )
    DSButtonSize.Medium -> ButtonMetrics(
        visualHeight              = DSConstantsButton.Height.medium,
        iconSize                  = DSConstantsIcon.small,
        spinnerSize               = DSConstantsButton.Spinner.medium,
        needsTouchTargetExpansion = false,
    )
    DSButtonSize.Large -> ButtonMetrics(
        visualHeight              = DSConstantsButton.Height.large,
        iconSize                  = DSConstantsIcon.medium,
        spinnerSize               = DSConstantsButton.Spinner.large,
        needsTouchTargetExpansion = false,
    )
}

/**
 * Resolve the composed DS text style for the given [DSButtonSize]. `ExtraSmall`
 * uses Label/Medium (14/20) per Figma; every larger size uses Label/Large
 * (16/24). Both are `.sp`-based and scale with the system font scale.
 */
@Composable
internal fun buttonTextStyle(size: DSButtonSize): TextStyle = when (size) {
    DSButtonSize.ExtraSmall -> DS.fonts.label.medium()
    DSButtonSize.Small, DSButtonSize.Medium, DSButtonSize.Large -> DS.fonts.label.large()
}
