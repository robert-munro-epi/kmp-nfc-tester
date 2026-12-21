// Generated from Figma. Do not edit manually.
package com.agenticds.designsystem.components.pincode

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color
import com.agenticds.designsystem.components.DS
import com.agenticds.designsystem.components.color

/**
 * Resolved DS palette references for a single [PINCodeCellState].
 *
 * The visual layer reads exclusively from this table so palette lookups stay
 * in one place. Every value is a `DS.color.<…>` accessor — no primitives are
 * consumed directly and no hex literals appear.
 */
internal data class PINCodeCellPalette(
    /** Bottom-border colour beneath the cell. */
    val underline: Color,
    /** Foreground colour for the digit or dot rendered inside the cell. */
    val content: Color,
    /** Fill applied behind the content when the cell is focused. Null in every
     *  other state — the cell has no surface of its own outside of focus. */
    val background: Color?,
    /** Opacity applied to the content (digit or dot). Blocked state renders
     *  its content at 70 % opacity per the Figma spec. */
    val contentOpacity: Float,
)

/** Resolved DS palette references for the composite PIN code shell (label + error row). */
internal data class PINCodeShellPalette(
    /** Colour of the optional label above the input row. */
    val label: Color,
    /** Colour of the error message text (Error / Blocked states only). */
    val errorText: Color,
    /** Colour of the leading circle-exclamation glyph in the error row. */
    val errorIcon: Color,
)

/** Resolve the DS palette for a single pin input cell. */
@Composable
@ReadOnlyComposable
internal fun pinCodeCellPalette(state: PINCodeCellState): PINCodeCellPalette = when (state) {
    PINCodeCellState.Default -> PINCodeCellPalette(
        underline      = DS.color.Components.Input.Outlined.default,
        content        = DS.color.Text.Default.primary,
        background     = null,
        contentOpacity = 1.0f,
    )
    PINCodeCellState.Focused -> PINCodeCellPalette(
        underline      = DS.color.Components.Input.Outlined.active,
        content        = DS.color.Text.Default.primary,
        background     = DS.color.Components.Input.Filled.active,
        contentOpacity = 1.0f,
    )
    PINCodeCellState.Error -> PINCodeCellPalette(
        underline      = DS.color.Components.Input.Outlined.error,
        content        = DS.color.Text.Default.error,
        background     = null,
        contentOpacity = 1.0f,
    )
    PINCodeCellState.Disabled -> PINCodeCellPalette(
        underline      = DS.color.Components.Input.Outlined.disabled,
        content        = DS.color.Text.Default.disabled,
        background     = null,
        contentOpacity = 1.0f,
    )
    PINCodeCellState.Blocked -> PINCodeCellPalette(
        underline      = DS.color.Components.Input.Outlined.error,
        content        = DS.color.Text.Default.error,
        background     = null,
        contentOpacity = 0.7f,
    )
}

/**
 * Resolve the DS palette for the composite PIN code shell. The shell is a
 * single palette shared across all cell states — only the presence of the
 * error row depends on [DSPINCodeState].
 */
@Composable
@ReadOnlyComposable
internal fun pinCodeShellPalette(): PINCodeShellPalette = PINCodeShellPalette(
    label     = DS.color.Text.Default.secondary,
    errorText = DS.color.Text.Default.error,
    errorIcon = DS.color.Icon.Default.error,
)
