// Generated from Figma. Do not edit manually.
package com.agenticds.designsystem.components.button

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.agenticds.designsystem.components.DS
import com.agenticds.designsystem.components.color
import com.agenticds.designsystem.components.dimensions

/**
 * Fully-resolved DS palette references for a single ([ButtonVariant],
 * [DSButtonStyle], [ButtonState]) triple. The visual layer reads exclusively
 * from this table so palette lookups stay in one place.
 *
 * Empty layers (no background, no border) use [Color.Transparent] and a zero
 * width so the view code can render unconditionally without per-state `if`
 * branches.
 */
internal data class ButtonPalette(
    val background:     Color,
    val border:         Color,
    val borderWidth:    Dp,
    val label:          Color,
    val spinnerStart:   Color,
    val spinnerEnd:     Color,
)

/** Compact bundle of DS token accessors used by a single [ButtonVariant]. */
private data class ButtonVariantFamily(
    val action:          Color,
    val actionActive:    Color,
    val actionDisabled:  Color,
    val labelOnAction:   Color,
    val labelStandalone: Color,
    val labelDisabled:   Color,
)

@Composable
@ReadOnlyComposable
private fun buttonVariantFamily(variant: ButtonVariant): ButtonVariantFamily = when (variant) {
    ButtonVariant.Primary -> ButtonVariantFamily(
        action          = DS.color.Action.Primary.default,
        actionActive    = DS.color.Action.Primary.active,
        actionDisabled  = DS.color.Action.Primary.disabled,
        labelOnAction   = DS.color.Text.Default.inverse,
        labelStandalone = DS.color.Text.Default.primary,
        labelDisabled   = DS.color.Text.Default.disabled,
    )
    ButtonVariant.Emphasis -> ButtonVariantFamily(
        action          = DS.color.Action.Emphasis.default,
        actionActive    = DS.color.Action.Emphasis.active,
        actionDisabled  = DS.color.Action.Emphasis.disabled,
        labelOnAction   = DS.color.Text.OnBrand.primary,
        labelStandalone = DS.color.Text.OnDark.brand,
        labelDisabled   = DS.color.Text.OnDark.disabled,
    )
    ButtonVariant.Destructive -> ButtonVariantFamily(
        action          = DS.color.Action.Destructive.default,
        actionActive    = DS.color.Action.Destructive.active,
        actionDisabled  = DS.color.Action.Destructive.disabled,
        labelOnAction   = DS.color.Text.Default.inverse,
        labelStandalone = DS.color.Text.Default.error,
        labelDisabled   = DS.color.Text.Default.disabled,
    )
}

/**
 * Placeholder fill token. Resolves via [DS.color.Utilities.Skeleton.default]
 * which auto-flips light↔dark via the palette accessor.
 */
@Composable
@ReadOnlyComposable
private fun buttonPlaceholderBackground(): Color = DS.color.Utilities.Skeleton.default

/**
 * Resolve the fully-composed [ButtonPalette] for a given ([variant], [style],
 * [state]) triple. Exhaustive `when` — missing combinations fail to compile.
 */
@Composable
@ReadOnlyComposable
internal fun buttonPalette(
    variant: ButtonVariant,
    style:   DSButtonStyle,
    state:   ButtonState,
): ButtonPalette {
    val family = buttonVariantFamily(variant)
    val borderWidth    = DS.dimensions.LayoutStrokeWidth.thick

    return when (state) {
        ButtonState.Placeholder -> ButtonPalette(
            background     = buttonPlaceholderBackground(),
            border         = Color.Transparent,
            borderWidth    = 0.dp,
            label          = Color.Transparent,
            spinnerStart   = Color.Transparent,
            spinnerEnd     = Color.Transparent
        )

        ButtonState.Disabled -> when (style) {
            DSButtonStyle.Filled -> ButtonPalette(
                background     = family.actionDisabled,
                border         = Color.Transparent,
                borderWidth    = 0.dp,
                label          = family.labelDisabled,
                spinnerStart   = Color.Transparent, spinnerEnd = Color.Transparent
            )
            DSButtonStyle.Outlined -> ButtonPalette(
                background     = Color.Transparent,
                border         = family.actionDisabled,
                borderWidth    = borderWidth,
                label          = family.labelDisabled,
                spinnerStart   = Color.Transparent, spinnerEnd = Color.Transparent
            )
            DSButtonStyle.Text -> ButtonPalette(
                background     = Color.Transparent,
                border         = Color.Transparent,
                borderWidth    = 0.dp,
                label          = family.labelDisabled,
                spinnerStart   = Color.Transparent, spinnerEnd = Color.Transparent
            )
        }

        ButtonState.Enabled -> when (style) {
            DSButtonStyle.Filled -> ButtonPalette(
                background     = family.action,
                border         = Color.Transparent,
                borderWidth    = 0.dp,
                label          = family.labelOnAction,
                spinnerStart   = Color.Transparent, spinnerEnd = Color.Transparent
            )
            DSButtonStyle.Outlined -> ButtonPalette(
                background     = Color.Transparent,
                border         = family.action,
                borderWidth    = borderWidth,
                label          = family.labelStandalone,
                spinnerStart   = Color.Transparent, spinnerEnd = Color.Transparent
            )
            DSButtonStyle.Text -> ButtonPalette(
                background     = Color.Transparent,
                border         = Color.Transparent,
                borderWidth    = 0.dp,
                label          = family.labelStandalone,
                spinnerStart   = Color.Transparent, spinnerEnd = Color.Transparent
            )
        }

        ButtonState.Pressed -> when (style) {
            DSButtonStyle.Filled -> ButtonPalette(
                background     = family.actionActive,
                border         = Color.Transparent,
                borderWidth    = 0.dp,
                label          = family.labelOnAction,
                spinnerStart   = Color.Transparent, spinnerEnd = Color.Transparent
            )
            DSButtonStyle.Outlined -> ButtonPalette(
                background     = family.actionActive,
                border         = family.action,
                borderWidth    = borderWidth,
                label          = family.labelOnAction,
                spinnerStart   = Color.Transparent, spinnerEnd = Color.Transparent
            )
            DSButtonStyle.Text -> ButtonPalette(
                background     = family.actionActive,
                border         = Color.Transparent,
                borderWidth    = 0.dp,
                label          = family.labelOnAction,
                spinnerStart   = Color.Transparent, spinnerEnd = Color.Transparent
            )
        }

        ButtonState.Loading -> when (style) {
            DSButtonStyle.Filled -> ButtonPalette(
                background     = family.actionActive,
                border         = Color.Transparent,
                borderWidth    = 0.dp,
                label          = family.labelOnAction,
                spinnerStart   = family.labelOnAction.copy(alpha = 0f),
                spinnerEnd     = family.labelOnAction
            )
            DSButtonStyle.Outlined -> ButtonPalette(
                background     = Color.Transparent,
                border         = family.action,
                borderWidth    = borderWidth,
                label          = family.labelStandalone,
                spinnerStart   = family.labelStandalone.copy(alpha = 0f),
                spinnerEnd     = family.labelStandalone
            )
            DSButtonStyle.Text -> ButtonPalette(
                background     = Color.Transparent,
                border         = Color.Transparent,
                borderWidth    = 0.dp,
                label          = family.labelStandalone,
                spinnerStart   = family.labelStandalone.copy(alpha = 0f),
                spinnerEnd     = family.labelStandalone
            )
        }
    }
}
