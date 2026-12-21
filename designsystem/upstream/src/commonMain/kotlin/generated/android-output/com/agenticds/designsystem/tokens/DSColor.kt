// Generated from Figma. Do not edit manually.
package com.agenticds.designsystem.tokens

import com.agenticds.designsystem.theme.isDesignSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color

/** Semantic palette tokens — values resolve to the current system colour scheme. */
object DSColor {
    /**
     * Raw primitive colours.
     *
     * Internal use only — not part of the public Design System API; consumers
     * should prefer semantic accessors on `DS.color.*`.
     */
    val primitive: DSColorPrimitive = DSColorPrimitive

    object Action {
        object Destructive {
            /** action.destructive.active — light Primitives.CoralRed.shade600 @ alpha 1, dark Primitives.CoralRed.shade300 @ alpha 1. */
            val active: Color
                @Composable @ReadOnlyComposable
                get() = if (isDesignSystemInDarkTheme()) DSColorPrimitive.CoralRed.shade300 else DSColorPrimitive.CoralRed.shade600
            /** action.destructive.default — light Primitives.CoralRed.shade500 @ alpha 1, dark Primitives.CoralRed.shade200 @ alpha 1. */
            val default: Color
                @Composable @ReadOnlyComposable
                get() = if (isDesignSystemInDarkTheme()) DSColorPrimitive.CoralRed.shade200 else DSColorPrimitive.CoralRed.shade500
            /** action.destructive.disabled — light Primitives.Grey.shade100 @ alpha 1, dark Primitives.Grey.shade500 @ alpha 1. */
            val disabled: Color
                @Composable @ReadOnlyComposable
                get() = if (isDesignSystemInDarkTheme()) DSColorPrimitive.Grey.shade500 else DSColorPrimitive.Grey.shade100
        }

        object Emphasis {
            /** action.emphasis.active — light Primitives.Yellow.shade100 @ alpha 1, dark Primitives.Yellow.shade100 @ alpha 1. */
            val active: Color
                @Composable @ReadOnlyComposable
                get() = if (isDesignSystemInDarkTheme()) DSColorPrimitive.Yellow.shade100 else DSColorPrimitive.Yellow.shade100
            /** action.emphasis.default — light Primitives.Yellow.shade200 @ alpha 1, dark Primitives.Yellow.shade200 @ alpha 1. */
            val default: Color
                @Composable @ReadOnlyComposable
                get() = if (isDesignSystemInDarkTheme()) DSColorPrimitive.Yellow.shade200 else DSColorPrimitive.Yellow.shade200
            /** action.emphasis.disabled — light Primitives.Grey.shade500 @ alpha 1, dark Primitives.Grey.shade500 @ alpha 1. */
            val disabled: Color
                @Composable @ReadOnlyComposable
                get() = if (isDesignSystemInDarkTheme()) DSColorPrimitive.Grey.shade500 else DSColorPrimitive.Grey.shade500
        }

        object OnBrand {
            /** action.on-brand.active — light Primitives.Grey.shade700 @ alpha 1, dark Primitives.Grey.shade700 @ alpha 1. */
            val active: Color
                @Composable @ReadOnlyComposable
                get() = if (isDesignSystemInDarkTheme()) DSColorPrimitive.Grey.shade700 else DSColorPrimitive.Grey.shade700
            /** action.on-brand.default — light Primitives.black @ alpha 1, dark Primitives.black @ alpha 1. */
            val default: Color
                @Composable @ReadOnlyComposable
                get() = if (isDesignSystemInDarkTheme()) DSColorPrimitive.black else DSColorPrimitive.black
            /** action.on-brand.disabled — light Primitives.Grey.shade100 @ alpha 1, dark Primitives.Grey.shade100 @ alpha 1. */
            val disabled: Color
                @Composable @ReadOnlyComposable
                get() = if (isDesignSystemInDarkTheme()) DSColorPrimitive.Grey.shade100 else DSColorPrimitive.Grey.shade100
        }

        object OnDark {
            /** action.on-dark.active — light Primitives.Grey.shade50 @ alpha 1, dark Primitives.Grey.shade50 @ alpha 1. */
            val active: Color
                @Composable @ReadOnlyComposable
                get() = if (isDesignSystemInDarkTheme()) DSColorPrimitive.Grey.shade50 else DSColorPrimitive.Grey.shade50
            /** action.on-dark.default — light Primitives.white @ alpha 1, dark Primitives.white @ alpha 1. */
            val default: Color
                @Composable @ReadOnlyComposable
                get() = if (isDesignSystemInDarkTheme()) DSColorPrimitive.white else DSColorPrimitive.white
            /** action.on-dark.disabled — light Primitives.Grey.shade500 @ alpha 1, dark Primitives.Grey.shade500 @ alpha 1. */
            val disabled: Color
                @Composable @ReadOnlyComposable
                get() = if (isDesignSystemInDarkTheme()) DSColorPrimitive.Grey.shade500 else DSColorPrimitive.Grey.shade500
        }

        object Primary {
            /** action.primary.active — light Primitives.Grey.shade700 @ alpha 1, dark Primitives.Grey.shade50 @ alpha 1. */
            val active: Color
                @Composable @ReadOnlyComposable
                get() = if (isDesignSystemInDarkTheme()) DSColorPrimitive.Grey.shade50 else DSColorPrimitive.Grey.shade700
            /** action.primary.default — light Primitives.black @ alpha 1, dark Primitives.white @ alpha 1. */
            val default: Color
                @Composable @ReadOnlyComposable
                get() = if (isDesignSystemInDarkTheme()) DSColorPrimitive.white else DSColorPrimitive.black
            /** action.primary.disabled — light Primitives.Grey.shade100 @ alpha 1, dark Primitives.Grey.shade500 @ alpha 1. */
            val disabled: Color
                @Composable @ReadOnlyComposable
                get() = if (isDesignSystemInDarkTheme()) DSColorPrimitive.Grey.shade500 else DSColorPrimitive.Grey.shade100
            /** action.primary.inverse — light Primitives.white @ alpha 1, dark Primitives.black @ alpha 1. */
            val inverse: Color
                @Composable @ReadOnlyComposable
                get() = if (isDesignSystemInDarkTheme()) DSColorPrimitive.black else DSColorPrimitive.white
        }

    }

    object Alert {
        object Error {
            /** alert.error.accent — light Primitives.CoralRed.shade400 @ alpha 1, dark Primitives.CoralRed.shade300 @ alpha 1. */
            val accent: Color
                @Composable @ReadOnlyComposable
                get() = if (isDesignSystemInDarkTheme()) DSColorPrimitive.CoralRed.shade300 else DSColorPrimitive.CoralRed.shade400
            /** alert.error.background — light Primitives.CoralRed.shade50 @ alpha 1, dark Primitives.CoralRed.shade600 @ alpha 1. */
            val background: Color
                @Composable @ReadOnlyComposable
                get() = if (isDesignSystemInDarkTheme()) DSColorPrimitive.CoralRed.shade600 else DSColorPrimitive.CoralRed.shade50
            /** alert.error.border — light Primitives.CoralRed.shade100 @ alpha 1, dark Primitives.CoralRed.shade400 @ alpha 1. */
            val border: Color
                @Composable @ReadOnlyComposable
                get() = if (isDesignSystemInDarkTheme()) DSColorPrimitive.CoralRed.shade400 else DSColorPrimitive.CoralRed.shade100
            /** alert.error.icon — light Primitives.CoralRed.shade600 @ alpha 1, dark Primitives.CoralRed.shade100 @ alpha 1. */
            val icon: Color
                @Composable @ReadOnlyComposable
                get() = if (isDesignSystemInDarkTheme()) DSColorPrimitive.CoralRed.shade100 else DSColorPrimitive.CoralRed.shade600
            /** alert.error.text — light Primitives.CoralRed.shade600 @ alpha 1, dark Primitives.CoralRed.shade100 @ alpha 1. */
            val text: Color
                @Composable @ReadOnlyComposable
                get() = if (isDesignSystemInDarkTheme()) DSColorPrimitive.CoralRed.shade100 else DSColorPrimitive.CoralRed.shade600
        }

        object Info {
            /** alert.info.accent — light Primitives.DodgerBlue.shade400 @ alpha 1, dark Primitives.DodgerBlue.shade300 @ alpha 1. */
            val accent: Color
                @Composable @ReadOnlyComposable
                get() = if (isDesignSystemInDarkTheme()) DSColorPrimitive.DodgerBlue.shade300 else DSColorPrimitive.DodgerBlue.shade400
            /** alert.info.background — light Primitives.DodgerBlue.shade50 @ alpha 1, dark Primitives.DodgerBlue.shade600 @ alpha 1. */
            val background: Color
                @Composable @ReadOnlyComposable
                get() = if (isDesignSystemInDarkTheme()) DSColorPrimitive.DodgerBlue.shade600 else DSColorPrimitive.DodgerBlue.shade50
            /** alert.info.border — light Primitives.DodgerBlue.shade100 @ alpha 1, dark Primitives.DodgerBlue.shade400 @ alpha 1. */
            val border: Color
                @Composable @ReadOnlyComposable
                get() = if (isDesignSystemInDarkTheme()) DSColorPrimitive.DodgerBlue.shade400 else DSColorPrimitive.DodgerBlue.shade100
            /** alert.info.icon — light Primitives.DodgerBlue.shade600 @ alpha 1, dark Primitives.DodgerBlue.shade100 @ alpha 1. */
            val icon: Color
                @Composable @ReadOnlyComposable
                get() = if (isDesignSystemInDarkTheme()) DSColorPrimitive.DodgerBlue.shade100 else DSColorPrimitive.DodgerBlue.shade600
            /** alert.info.text — light Primitives.DodgerBlue.shade600 @ alpha 1, dark Primitives.DodgerBlue.shade100 @ alpha 1. */
            val text: Color
                @Composable @ReadOnlyComposable
                get() = if (isDesignSystemInDarkTheme()) DSColorPrimitive.DodgerBlue.shade100 else DSColorPrimitive.DodgerBlue.shade600
        }

        object Success {
            /** alert.success.accent — light Primitives.ScreaminGreen.shade400 @ alpha 1, dark Primitives.ScreaminGreen.shade300 @ alpha 1. */
            val accent: Color
                @Composable @ReadOnlyComposable
                get() = if (isDesignSystemInDarkTheme()) DSColorPrimitive.ScreaminGreen.shade300 else DSColorPrimitive.ScreaminGreen.shade400
            /** alert.success.background — light Primitives.ScreaminGreen.shade50 @ alpha 1, dark Primitives.ScreaminGreen.shade600 @ alpha 1. */
            val background: Color
                @Composable @ReadOnlyComposable
                get() = if (isDesignSystemInDarkTheme()) DSColorPrimitive.ScreaminGreen.shade600 else DSColorPrimitive.ScreaminGreen.shade50
            /** alert.success.border — light Primitives.ScreaminGreen.shade200 @ alpha 1, dark Primitives.ScreaminGreen.shade400 @ alpha 1. */
            val border: Color
                @Composable @ReadOnlyComposable
                get() = if (isDesignSystemInDarkTheme()) DSColorPrimitive.ScreaminGreen.shade400 else DSColorPrimitive.ScreaminGreen.shade200
            /** alert.success.icon — light Primitives.ScreaminGreen.shade600 @ alpha 1, dark Primitives.ScreaminGreen.shade50 @ alpha 1. */
            val icon: Color
                @Composable @ReadOnlyComposable
                get() = if (isDesignSystemInDarkTheme()) DSColorPrimitive.ScreaminGreen.shade50 else DSColorPrimitive.ScreaminGreen.shade600
            /** alert.success.text — light Primitives.ScreaminGreen.shade600 @ alpha 1, dark Primitives.ScreaminGreen.shade50 @ alpha 1. */
            val text: Color
                @Composable @ReadOnlyComposable
                get() = if (isDesignSystemInDarkTheme()) DSColorPrimitive.ScreaminGreen.shade50 else DSColorPrimitive.ScreaminGreen.shade600
        }

        object Warning {
            /** alert.warning.accent — light Primitives.NeonCarrot.shade400 @ alpha 1, dark Primitives.NeonCarrot.shade300 @ alpha 1. */
            val accent: Color
                @Composable @ReadOnlyComposable
                get() = if (isDesignSystemInDarkTheme()) DSColorPrimitive.NeonCarrot.shade300 else DSColorPrimitive.NeonCarrot.shade400
            /** alert.warning.background — light Primitives.NeonCarrot.shade50 @ alpha 1, dark Primitives.NeonCarrot.shade600 @ alpha 1. */
            val background: Color
                @Composable @ReadOnlyComposable
                get() = if (isDesignSystemInDarkTheme()) DSColorPrimitive.NeonCarrot.shade600 else DSColorPrimitive.NeonCarrot.shade50
            /** alert.warning.border — light Primitives.NeonCarrot.shade100 @ alpha 1, dark Primitives.NeonCarrot.shade400 @ alpha 1. */
            val border: Color
                @Composable @ReadOnlyComposable
                get() = if (isDesignSystemInDarkTheme()) DSColorPrimitive.NeonCarrot.shade400 else DSColorPrimitive.NeonCarrot.shade100
            /** alert.warning.icon — light Primitives.NeonCarrot.shade600 @ alpha 1, dark Primitives.NeonCarrot.shade100 @ alpha 1. */
            val icon: Color
                @Composable @ReadOnlyComposable
                get() = if (isDesignSystemInDarkTheme()) DSColorPrimitive.NeonCarrot.shade100 else DSColorPrimitive.NeonCarrot.shade600
            /** alert.warning.text — light Primitives.NeonCarrot.shade600 @ alpha 1, dark Primitives.NeonCarrot.shade100 @ alpha 1. */
            val text: Color
                @Composable @ReadOnlyComposable
                get() = if (isDesignSystemInDarkTheme()) DSColorPrimitive.NeonCarrot.shade100 else DSColorPrimitive.NeonCarrot.shade600
        }

    }

    object Border {
        object Default {
            /** border.default.focus — light Primitives.DodgerBlue.shade400 @ alpha 1, dark Primitives.DodgerBlue.shade200 @ alpha 1. */
            val focus: Color
                @Composable @ReadOnlyComposable
                get() = if (isDesignSystemInDarkTheme()) DSColorPrimitive.DodgerBlue.shade200 else DSColorPrimitive.DodgerBlue.shade400
            /** border.default.inverse — light Primitives.white @ alpha 1, dark Primitives.black @ alpha 1. */
            val inverse: Color
                @Composable @ReadOnlyComposable
                get() = if (isDesignSystemInDarkTheme()) DSColorPrimitive.black else DSColorPrimitive.white
            /** border.default.primary — light Primitives.black @ alpha 1, dark Primitives.white @ alpha 1. */
            val primary: Color
                @Composable @ReadOnlyComposable
                get() = if (isDesignSystemInDarkTheme()) DSColorPrimitive.white else DSColorPrimitive.black
            /** border.default.secondary — light Primitives.Grey.shade400 @ alpha 1, dark Primitives.Grey.shade300 @ alpha 1. */
            val secondary: Color
                @Composable @ReadOnlyComposable
                get() = if (isDesignSystemInDarkTheme()) DSColorPrimitive.Grey.shade300 else DSColorPrimitive.Grey.shade400
            /** border.default.subtle — light Primitives.Grey.shade100 @ alpha 1, dark Primitives.Grey.shade500 @ alpha 1. */
            val subtle: Color
                @Composable @ReadOnlyComposable
                get() = if (isDesignSystemInDarkTheme()) DSColorPrimitive.Grey.shade500 else DSColorPrimitive.Grey.shade100
        }

        object OnBrand {
            /** border.on-brand.default — light Primitives.black @ alpha 1, dark Primitives.black @ alpha 1. */
            val default: Color
                @Composable @ReadOnlyComposable
                get() = if (isDesignSystemInDarkTheme()) DSColorPrimitive.black else DSColorPrimitive.black
            /** border.on-brand.focus — light Primitives.DodgerBlue.shade400 @ alpha 1, dark Primitives.DodgerBlue.shade400 @ alpha 1. */
            val focus: Color
                @Composable @ReadOnlyComposable
                get() = if (isDesignSystemInDarkTheme()) DSColorPrimitive.DodgerBlue.shade400 else DSColorPrimitive.DodgerBlue.shade400
        }

        object OnDark {
            /** border.on-dark.brand — light Primitives.Yellow.shade200 @ alpha 1, dark Primitives.Yellow.shade200 @ alpha 1. */
            val brand: Color
                @Composable @ReadOnlyComposable
                get() = if (isDesignSystemInDarkTheme()) DSColorPrimitive.Yellow.shade200 else DSColorPrimitive.Yellow.shade200
            /** border.on-dark.focus — light Primitives.DodgerBlue.shade200 @ alpha 1, dark Primitives.DodgerBlue.shade200 @ alpha 1. */
            val focus: Color
                @Composable @ReadOnlyComposable
                get() = if (isDesignSystemInDarkTheme()) DSColorPrimitive.DodgerBlue.shade200 else DSColorPrimitive.DodgerBlue.shade200
            /** border.on-dark.focus-offset — light Primitives.black @ alpha 1, dark Primitives.black @ alpha 1. */
            val focusOffset: Color
                @Composable @ReadOnlyComposable
                get() = if (isDesignSystemInDarkTheme()) DSColorPrimitive.black else DSColorPrimitive.black
            /** border.on-dark.primary — light Primitives.white @ alpha 1, dark Primitives.white @ alpha 1. */
            val primary: Color
                @Composable @ReadOnlyComposable
                get() = if (isDesignSystemInDarkTheme()) DSColorPrimitive.white else DSColorPrimitive.white
        }

        object OnLight {
            /** border.on-light.focus — light Primitives.DodgerBlue.shade400 @ alpha 1, dark Primitives.DodgerBlue.shade400 @ alpha 1. */
            val focus: Color
                @Composable @ReadOnlyComposable
                get() = if (isDesignSystemInDarkTheme()) DSColorPrimitive.DodgerBlue.shade400 else DSColorPrimitive.DodgerBlue.shade400
            /** border.on-light.focus-offset — light Primitives.white @ alpha 1, dark Primitives.white @ alpha 1. */
            val focusOffset: Color
                @Composable @ReadOnlyComposable
                get() = if (isDesignSystemInDarkTheme()) DSColorPrimitive.white else DSColorPrimitive.white
            /** border.on-light.primary — light Primitives.black @ alpha 1, dark Primitives.black @ alpha 1. */
            val primary: Color
                @Composable @ReadOnlyComposable
                get() = if (isDesignSystemInDarkTheme()) DSColorPrimitive.black else DSColorPrimitive.black
        }

    }

    object Components {
        object Avatar {
            object Fill {
                /** components.avatar.fill.brand — light Primitives.Yellow.shade200 @ alpha 1, dark Primitives.Yellow.shade200 @ alpha 1. */
                val brand: Color
                    @Composable @ReadOnlyComposable
                    get() = if (isDesignSystemInDarkTheme()) DSColorPrimitive.Yellow.shade200 else DSColorPrimitive.Yellow.shade200
                /** components.avatar.fill.destructive — light Primitives.CoralRed.shade50 @ alpha 1, dark Primitives.CoralRed.shade600 @ alpha 1. */
                val destructive: Color
                    @Composable @ReadOnlyComposable
                    get() = if (isDesignSystemInDarkTheme()) DSColorPrimitive.CoralRed.shade600 else DSColorPrimitive.CoralRed.shade50
                /** components.avatar.fill.information — light Primitives.DodgerBlue.shade50 @ alpha 1, dark Primitives.DodgerBlue.shade600 @ alpha 1. */
                val information: Color
                    @Composable @ReadOnlyComposable
                    get() = if (isDesignSystemInDarkTheme()) DSColorPrimitive.DodgerBlue.shade600 else DSColorPrimitive.DodgerBlue.shade50
                /** components.avatar.fill.success — light Primitives.ScreaminGreen.shade50 @ alpha 1, dark Primitives.ScreaminGreen.shade600 @ alpha 1. */
                val success: Color
                    @Composable @ReadOnlyComposable
                    get() = if (isDesignSystemInDarkTheme()) DSColorPrimitive.ScreaminGreen.shade600 else DSColorPrimitive.ScreaminGreen.shade50
                /** components.avatar.fill.warning — light Primitives.NeonCarrot.shade50 @ alpha 1, dark Primitives.NeonCarrot.shade600 @ alpha 1. */
                val warning: Color
                    @Composable @ReadOnlyComposable
                    get() = if (isDesignSystemInDarkTheme()) DSColorPrimitive.NeonCarrot.shade600 else DSColorPrimitive.NeonCarrot.shade50
            }

        }

        object CreditCard {
            object Chip {
                object Error {
                    /** components.credit card.chip.error.background — light Primitives.CoralRed.shade50 @ alpha 1, dark Primitives.CoralRed.shade50 @ alpha 1. */
                    val background: Color
                        @Composable @ReadOnlyComposable
                        get() = if (isDesignSystemInDarkTheme()) DSColorPrimitive.CoralRed.shade50 else DSColorPrimitive.CoralRed.shade50
                    /** components.credit card.chip.error.text — light Primitives.CoralRed.shade600 @ alpha 1, dark Primitives.CoralRed.shade600 @ alpha 1. */
                    val text: Color
                        @Composable @ReadOnlyComposable
                        get() = if (isDesignSystemInDarkTheme()) DSColorPrimitive.CoralRed.shade600 else DSColorPrimitive.CoralRed.shade600
                }

            }

        }

        object Input {
            object Filled {
                /** components.input.filled.active — light Primitives.Grey.shade100 @ alpha 1, dark Primitives.Grey.shade600 @ alpha 1. */
                val active: Color
                    @Composable @ReadOnlyComposable
                    get() = if (isDesignSystemInDarkTheme()) DSColorPrimitive.Grey.shade600 else DSColorPrimitive.Grey.shade100
            }

            object Outlined {
                /** components.input.outlined.active — light Primitives.black @ alpha 1, dark Primitives.white @ alpha 1. */
                val active: Color
                    @Composable @ReadOnlyComposable
                    get() = if (isDesignSystemInDarkTheme()) DSColorPrimitive.white else DSColorPrimitive.black
                /** components.input.outlined.default — light Primitives.Grey.shade600 @ alpha 1, dark Primitives.Grey.shade50 @ alpha 1. */
                val default: Color
                    @Composable @ReadOnlyComposable
                    get() = if (isDesignSystemInDarkTheme()) DSColorPrimitive.Grey.shade50 else DSColorPrimitive.Grey.shade600
                /** components.input.outlined.disabled — light Primitives.Grey.shade400 @ alpha 1, dark Primitives.Grey.shade200 @ alpha 1. */
                val disabled: Color
                    @Composable @ReadOnlyComposable
                    get() = if (isDesignSystemInDarkTheme()) DSColorPrimitive.Grey.shade200 else DSColorPrimitive.Grey.shade400
                /** components.input.outlined.error — light Primitives.CoralRed.shade400 @ alpha 1, dark Primitives.CoralRed.shade200 @ alpha 1. */
                val error: Color
                    @Composable @ReadOnlyComposable
                    get() = if (isDesignSystemInDarkTheme()) DSColorPrimitive.CoralRed.shade200 else DSColorPrimitive.CoralRed.shade400
            }

        }

        object LoadingIndicator {
            object Emphasis {
                /** components.loading Indicator.emphasis.end — light Primitives.Yellow.shade200 @ alpha 1, dark Primitives.white @ alpha 1. */
                val end: Color
                    @Composable @ReadOnlyComposable
                    get() = if (isDesignSystemInDarkTheme()) DSColorPrimitive.white else DSColorPrimitive.Yellow.shade200
                /** components.loading Indicator.emphasis.start — light Primitives.Yellow.shade200 @ alpha 0, dark Primitives.white @ alpha 0. */
                val start: Color
                    @Composable @ReadOnlyComposable
                    get() = if (isDesignSystemInDarkTheme()) DSColorPrimitive.white.copy(alpha = 0f) else DSColorPrimitive.Yellow.shade200.copy(alpha = 0f)
            }

            object Error {
                /** components.loading Indicator.error.end — light Primitives.CoralRed.shade600 @ alpha 1, dark Primitives.white @ alpha 1. */
                val end: Color
                    @Composable @ReadOnlyComposable
                    get() = if (isDesignSystemInDarkTheme()) DSColorPrimitive.white else DSColorPrimitive.CoralRed.shade600
                /** components.loading Indicator.error.start — light Primitives.CoralRed.shade600 @ alpha 0, dark Primitives.white @ alpha 0. */
                val start: Color
                    @Composable @ReadOnlyComposable
                    get() = if (isDesignSystemInDarkTheme()) DSColorPrimitive.white.copy(alpha = 0f) else DSColorPrimitive.CoralRed.shade600.copy(alpha = 0f)
            }

            object Primary {
                /** components.loading Indicator.primary.end — light Primitives.black @ alpha 1, dark Primitives.white @ alpha 1. */
                val end: Color
                    @Composable @ReadOnlyComposable
                    get() = if (isDesignSystemInDarkTheme()) DSColorPrimitive.white else DSColorPrimitive.black
                /** components.loading Indicator.primary.start — light Primitives.black @ alpha 0 (substituted — source hex #1D1D1C is not a primitive; closest opaque primitive picked, both render fully transparent), dark Primitives.white @ alpha 0. */
                val start: Color
                    @Composable @ReadOnlyComposable
                    get() = if (isDesignSystemInDarkTheme()) DSColorPrimitive.white.copy(alpha = 0f) else DSColorPrimitive.black.copy(alpha = 0f)
            }

        }

        object Switch {
            /** components.switch.knobFillDisabled — light Primitives.Grey.shade100 @ alpha 1, dark Primitives.Grey.shade400 @ alpha 1. */
            val knobFillDisabled: Color
                @Composable @ReadOnlyComposable
                get() = if (isDesignSystemInDarkTheme()) DSColorPrimitive.Grey.shade400 else DSColorPrimitive.Grey.shade100
            /** components.switch.knobFillEnabled — light Primitives.Grey.shade400 @ alpha 1, dark Primitives.Grey.shade200 @ alpha 1. */
            val knobFillEnabled: Color
                @Composable @ReadOnlyComposable
                get() = if (isDesignSystemInDarkTheme()) DSColorPrimitive.Grey.shade200 else DSColorPrimitive.Grey.shade400
            /** components.switch.slideFill — light Primitives.black @ alpha 1, dark Primitives.white @ alpha 1. */
            val slideFill: Color
                @Composable @ReadOnlyComposable
                get() = if (isDesignSystemInDarkTheme()) DSColorPrimitive.white else DSColorPrimitive.black
        }

        object Tabs {
            object Underline {
                /** components.tabs.underline.decorative — light Primitives.Grey.shade100 @ alpha 1, dark Primitives.Grey.shade500 @ alpha 1. */
                val decorative: Color
                    @Composable @ReadOnlyComposable
                    get() = if (isDesignSystemInDarkTheme()) DSColorPrimitive.Grey.shade500 else DSColorPrimitive.Grey.shade100
            }

        }

    }

    object Icon {
        object Default {
            /** icon.default.disabled — light Primitives.Grey.shade400 @ alpha 1, dark Primitives.Grey.shade300 @ alpha 1. */
            val disabled: Color
                @Composable @ReadOnlyComposable
                get() = if (isDesignSystemInDarkTheme()) DSColorPrimitive.Grey.shade300 else DSColorPrimitive.Grey.shade400
            /** icon.default.error — light Primitives.CoralRed.shade500 @ alpha 1, dark Primitives.CoralRed.shade100 @ alpha 1. */
            val error: Color
                @Composable @ReadOnlyComposable
                get() = if (isDesignSystemInDarkTheme()) DSColorPrimitive.CoralRed.shade100 else DSColorPrimitive.CoralRed.shade500
            /** icon.default.inverse — light Primitives.white @ alpha 1, dark Primitives.black @ alpha 1. */
            val inverse: Color
                @Composable @ReadOnlyComposable
                get() = if (isDesignSystemInDarkTheme()) DSColorPrimitive.black else DSColorPrimitive.white
            /** icon.default.primary — light Primitives.black @ alpha 1, dark Primitives.white @ alpha 1. */
            val primary: Color
                @Composable @ReadOnlyComposable
                get() = if (isDesignSystemInDarkTheme()) DSColorPrimitive.white else DSColorPrimitive.black
            /** icon.default.secondary — light Primitives.Grey.shade600 @ alpha 1, dark Primitives.Grey.shade100 @ alpha 1. */
            val secondary: Color
                @Composable @ReadOnlyComposable
                get() = if (isDesignSystemInDarkTheme()) DSColorPrimitive.Grey.shade100 else DSColorPrimitive.Grey.shade600
            /** icon.default.tertiary — light Primitives.Grey.shade400 @ alpha 1, dark Primitives.Grey.shade300 @ alpha 1. */
            val tertiary: Color
                @Composable @ReadOnlyComposable
                get() = if (isDesignSystemInDarkTheme()) DSColorPrimitive.Grey.shade300 else DSColorPrimitive.Grey.shade400
        }

        object OnBrand {
            /** icon.on-brand.primary — light Primitives.black @ alpha 1, dark Primitives.black @ alpha 1. */
            val primary: Color
                @Composable @ReadOnlyComposable
                get() = if (isDesignSystemInDarkTheme()) DSColorPrimitive.black else DSColorPrimitive.black
        }

        object OnDark {
            /** icon.on-dark.brand — light Primitives.Yellow.shade200 @ alpha 1, dark Primitives.Yellow.shade200 @ alpha 1. */
            val brand: Color
                @Composable @ReadOnlyComposable
                get() = if (isDesignSystemInDarkTheme()) DSColorPrimitive.Yellow.shade200 else DSColorPrimitive.Yellow.shade200
            /** icon.on-dark.disabled — light Primitives.Grey.shade300 @ alpha 1, dark Primitives.Grey.shade300 @ alpha 1. */
            val disabled: Color
                @Composable @ReadOnlyComposable
                get() = if (isDesignSystemInDarkTheme()) DSColorPrimitive.Grey.shade300 else DSColorPrimitive.Grey.shade300
            /** icon.on-dark.primary — light Primitives.white @ alpha 1, dark Primitives.white @ alpha 1. */
            val primary: Color
                @Composable @ReadOnlyComposable
                get() = if (isDesignSystemInDarkTheme()) DSColorPrimitive.white else DSColorPrimitive.white
            /** icon.on-dark.secondary — light Primitives.Grey.shade200 @ alpha 1, dark Primitives.Grey.shade200 @ alpha 1. */
            val secondary: Color
                @Composable @ReadOnlyComposable
                get() = if (isDesignSystemInDarkTheme()) DSColorPrimitive.Grey.shade200 else DSColorPrimitive.Grey.shade200
        }

    }

    object StatusIllustration {
        /** status illustration.declined — light Primitives.CoralRed.shade500 @ alpha 1, dark Primitives.CoralRed.shade400 @ alpha 1. */
        val declined: Color
            @Composable @ReadOnlyComposable
            get() = if (isDesignSystemInDarkTheme()) DSColorPrimitive.CoralRed.shade400 else DSColorPrimitive.CoralRed.shade500
        /** status illustration.default — light Primitives.black @ alpha 1, dark Primitives.white @ alpha 1. */
        val default: Color
            @Composable @ReadOnlyComposable
            get() = if (isDesignSystemInDarkTheme()) DSColorPrimitive.white else DSColorPrimitive.black
        /** status illustration.success — light Primitives.ScreaminGreen.shade600 @ alpha 1, dark Primitives.ScreaminGreen.shade400 @ alpha 1. */
        val success: Color
            @Composable @ReadOnlyComposable
            get() = if (isDesignSystemInDarkTheme()) DSColorPrimitive.ScreaminGreen.shade400 else DSColorPrimitive.ScreaminGreen.shade600
        /** status illustration.warning — light Primitives.NeonCarrot.shade500 @ alpha 1, dark Primitives.NeonCarrot.shade400 @ alpha 1. */
        val warning: Color
            @Composable @ReadOnlyComposable
            get() = if (isDesignSystemInDarkTheme()) DSColorPrimitive.NeonCarrot.shade400 else DSColorPrimitive.NeonCarrot.shade500
    }

    object Surface {
        object Brand {
            /** surface.brand.subtle — light Primitives.Yellow.shade200 @ alpha 1, dark Primitives.black @ alpha 1. */
            val subtle: Color
                @Composable @ReadOnlyComposable
                get() = if (isDesignSystemInDarkTheme()) DSColorPrimitive.black else DSColorPrimitive.Yellow.shade200
        }

        object Logo {
            /** surface.logo.logo — light Primitives.white @ alpha 0, dark Primitives.white @ alpha 1. */
            val logo: Color
                @Composable @ReadOnlyComposable
                get() = if (isDesignSystemInDarkTheme()) DSColorPrimitive.white else DSColorPrimitive.white.copy(alpha = 0f)
        }

        object Neutral {
            /** surface.neutral.inverse — light Primitives.black @ alpha 1, dark Primitives.white @ alpha 1. */
            val inverse: Color
                @Composable @ReadOnlyComposable
                get() = if (isDesignSystemInDarkTheme()) DSColorPrimitive.white else DSColorPrimitive.black
            /** surface.neutral.primary — light Primitives.white @ alpha 1, dark Primitives.black @ alpha 1. */
            val primary: Color
                @Composable @ReadOnlyComposable
                get() = if (isDesignSystemInDarkTheme()) DSColorPrimitive.black else DSColorPrimitive.white
            /** surface.neutral.secondary — light Primitives.Grey.shade20 @ alpha 1, dark Primitives.Grey.shade700 @ alpha 1. */
            val secondary: Color
                @Composable @ReadOnlyComposable
                get() = if (isDesignSystemInDarkTheme()) DSColorPrimitive.Grey.shade700 else DSColorPrimitive.Grey.shade20
            /** surface.neutral.tertiary — light Primitives.Grey.shade50 @ alpha 1, dark Primitives.Grey.shade600 @ alpha 1. */
            val tertiary: Color
                @Composable @ReadOnlyComposable
                get() = if (isDesignSystemInDarkTheme()) DSColorPrimitive.Grey.shade600 else DSColorPrimitive.Grey.shade50
        }

        object Static {
            /** surface.static.brand — light Primitives.Yellow.shade200 @ alpha 1, dark Primitives.Yellow.shade200 @ alpha 1. */
            val brand: Color
                @Composable @ReadOnlyComposable
                get() = if (isDesignSystemInDarkTheme()) DSColorPrimitive.Yellow.shade200 else DSColorPrimitive.Yellow.shade200
            /** surface.static.dark — light Primitives.black @ alpha 1, dark Primitives.black @ alpha 1. */
            val dark: Color
                @Composable @ReadOnlyComposable
                get() = if (isDesignSystemInDarkTheme()) DSColorPrimitive.black else DSColorPrimitive.black
            /** surface.static.light — light Primitives.white @ alpha 1, dark Primitives.white @ alpha 1. */
            val light: Color
                @Composable @ReadOnlyComposable
                get() = if (isDesignSystemInDarkTheme()) DSColorPrimitive.white else DSColorPrimitive.white
        }

    }

    object Text {
        object Default {
            /** text.default.disabled — light Primitives.Grey.shade400 @ alpha 1, dark Primitives.Grey.shade300 @ alpha 1. */
            val disabled: Color
                @Composable @ReadOnlyComposable
                get() = if (isDesignSystemInDarkTheme()) DSColorPrimitive.Grey.shade300 else DSColorPrimitive.Grey.shade400
            /** text.default.error — light Primitives.CoralRed.shade500 @ alpha 1, dark Primitives.CoralRed.shade100 @ alpha 1. */
            val error: Color
                @Composable @ReadOnlyComposable
                get() = if (isDesignSystemInDarkTheme()) DSColorPrimitive.CoralRed.shade100 else DSColorPrimitive.CoralRed.shade500
            /** text.default.inverse — light Primitives.white @ alpha 1, dark Primitives.black @ alpha 1. */
            val inverse: Color
                @Composable @ReadOnlyComposable
                get() = if (isDesignSystemInDarkTheme()) DSColorPrimitive.black else DSColorPrimitive.white
            /** text.default.primary — light Primitives.black @ alpha 1, dark Primitives.white @ alpha 1. */
            val primary: Color
                @Composable @ReadOnlyComposable
                get() = if (isDesignSystemInDarkTheme()) DSColorPrimitive.white else DSColorPrimitive.black
            /** text.default.secondary — light Primitives.Grey.shade600 @ alpha 1, dark Primitives.Grey.shade100 @ alpha 1. */
            val secondary: Color
                @Composable @ReadOnlyComposable
                get() = if (isDesignSystemInDarkTheme()) DSColorPrimitive.Grey.shade100 else DSColorPrimitive.Grey.shade600
        }

        object OnBrand {
            /** text.on-brand.primary — light Primitives.black @ alpha 1, dark Primitives.black @ alpha 1. */
            val primary: Color
                @Composable @ReadOnlyComposable
                get() = if (isDesignSystemInDarkTheme()) DSColorPrimitive.black else DSColorPrimitive.black
        }

        object OnDark {
            /** text.on-dark.brand — light Primitives.Yellow.shade200 @ alpha 1, dark Primitives.Yellow.shade200 @ alpha 1. */
            val brand: Color
                @Composable @ReadOnlyComposable
                get() = if (isDesignSystemInDarkTheme()) DSColorPrimitive.Yellow.shade200 else DSColorPrimitive.Yellow.shade200
            /** text.on-dark.disabled — light Primitives.Grey.shade300 @ alpha 1, dark Primitives.Grey.shade300 @ alpha 1. */
            val disabled: Color
                @Composable @ReadOnlyComposable
                get() = if (isDesignSystemInDarkTheme()) DSColorPrimitive.Grey.shade300 else DSColorPrimitive.Grey.shade300
            /** text.on-dark.primary — light Primitives.white @ alpha 1, dark Primitives.white @ alpha 1. */
            val primary: Color
                @Composable @ReadOnlyComposable
                get() = if (isDesignSystemInDarkTheme()) DSColorPrimitive.white else DSColorPrimitive.white
            /** text.on-dark.secondary — light Primitives.Grey.shade200 @ alpha 1, dark Primitives.Grey.shade200 @ alpha 1. */
            val secondary: Color
                @Composable @ReadOnlyComposable
                get() = if (isDesignSystemInDarkTheme()) DSColorPrimitive.Grey.shade200 else DSColorPrimitive.Grey.shade200
        }

    }

    object Utilities {
        object Elevation {
            /** utilities.elevation.contrast — light Primitives.black @ alpha 1, dark Primitives.Grey.shade400 @ alpha 1. */
            val contrast: Color
                @Composable @ReadOnlyComposable
                get() = if (isDesignSystemInDarkTheme()) DSColorPrimitive.Grey.shade400 else DSColorPrimitive.black
            /** utilities.elevation.default — light Primitives.Grey.shade100 @ alpha 1, dark Primitives.Grey.shade600 @ alpha 1. */
            val default: Color
                @Composable @ReadOnlyComposable
                get() = if (isDesignSystemInDarkTheme()) DSColorPrimitive.Grey.shade600 else DSColorPrimitive.Grey.shade100
        }

        object Skeleton {
            /** utilities.skeleton.blink — light Primitives.Grey.shade300 @ alpha 1, dark Primitives.Grey.shade300 @ alpha 1. */
            val blink: Color
                @Composable @ReadOnlyComposable
                get() = if (isDesignSystemInDarkTheme()) DSColorPrimitive.Grey.shade300 else DSColorPrimitive.Grey.shade300
            /** utilities.skeleton.default — light Primitives.Grey.shade100 @ alpha 1, dark Primitives.Grey.shade500 @ alpha 1. */
            val default: Color
                @Composable @ReadOnlyComposable
                get() = if (isDesignSystemInDarkTheme()) DSColorPrimitive.Grey.shade500 else DSColorPrimitive.Grey.shade100
        }

    }

}
