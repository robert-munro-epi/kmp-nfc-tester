// Generated from Figma. Do not edit manually.
package com.agenticds.designsystem.constants

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Button-metric constants used by components until first-class Figma variables
 * land (design team flagged).
 */
object DSConstantsButton {
    /** Height sub-namespace. Access as `DS.constants.button.Height.<size>`. */
    val Height: DSConstantsButtonHeight = DSConstantsButtonHeight

    /** Spinner sub-namespace. Access as `DS.constants.button.Spinner.<size>`. */
    val Spinner: DSConstantsButtonSpinner = DSConstantsButtonSpinner

    /** Touch-target sub-namespace. Access as `DS.constants.button.TouchTarget.<value>`. */
    val TouchTarget: DSConstantsButtonTouchTarget = DSConstantsButtonTouchTarget

    /** Icon-only size sub-namespace. Access as `DS.constants.button.IconOnlySize.<size>`. */
    val IconOnlySize: DSConstantsButtonIconOnlySize = DSConstantsButtonIconOnlySize
}

/** Backing object for [DSConstantsButton.Height]. */
object DSConstantsButtonHeight {
    /** button.height.extraSmall — 32dp. Extra small button. Figma uses raw 32dp; pending a first-class token. */
    val extraSmall: Dp = 32.dp

    /** button.height.small — 40dp. Small button. Figma uses raw 40dp; pending a first-class token. */
    val small: Dp = 40.dp

    /** button.height.medium — 48dp. Medium (default) button. Figma uses raw 48dp; pending a first-class token. */
    val medium: Dp = 48.dp

    /** button.height.large — 56dp. Large button. Figma uses raw 56dp; pending a first-class token. */
    val large: Dp = 56.dp

    /**
     * button.height.standard — 40dp. Historical alias for [small] — kept for
     * backward compatibility with components (e.g. Alert action buttons) that
     * adopted it before per-size values were added.
     */
    val standard: Dp = 40.dp
}

/** Backing object for [DSConstantsButton.Spinner]. Loading indicator sizes per button size. */
object DSConstantsButtonSpinner {
    /** button.spinner.extraSmall — 20dp. Per Figma "20 px — Extra small buttons". */
    val extraSmall: Dp = 20.dp

    /** button.spinner.small — 24dp. Per Figma "24 px — Compact UI elements". */
    val small: Dp = 24.dp

    /** button.spinner.medium — 32dp. Per Figma "32 px — Inline & Large UI elements". */
    val medium: Dp = 32.dp

    /** button.spinner.large — 32dp. Per Figma "32 px — Inline & Large UI elements". */
    val large: Dp = 32.dp
}

/** Backing object for [DSConstantsButton.TouchTarget]. */
object DSConstantsButtonTouchTarget {
    /**
     * button.touchTarget.minimumDp — 48dp. Platform accessibility minimum for
     * interactive touch targets on Android (Material 3 baseline). Not a
     * design token — this is an OS-level accessibility baseline used to
     * expand the tap region of the [DSConstantsButtonHeight.extraSmall] and
     * [DSConstantsButtonHeight.small] buttons beyond their visual height.
     */
    val minimumDp: Dp = 48.dp
}

object DSConstantsButtonIconOnlySize {
    val extraSmall: Dp = 16.dp
    val small: Dp = 20.dp
    val medium: Dp = 24.dp
    val large: Dp = 28.dp
}
