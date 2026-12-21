// Generated from Figma. Do not edit manually.
package com.agenticds.designsystem.components.pincode

/**
 * Number of digits the PIN code accepts. Mirrors the Figma `Digits` variant
 * (4 / 6 / 8) and never accepts other values — a PIN code with 5 or 7 digits
 * is not part of the design system.
 */
enum class DSPINCodeLength(val digitCount: Int) {
    Four(4),
    Six(6),
    Eight(8),
}

/**
 * Composite state of the PIN code. Mirrors Figma's `State` variant. Callers
 * pass one of [Enabled] / [Disabled] and use [Error] / [Blocked] when a
 * user-facing message is required — the message is announced by TalkBack and
 * rendered inside the error row beneath the input cells.
 */
sealed class DSPINCodeState {
    /**
     * Interactive PIN input. The caller supplies [onValueChange] and
     * [com.agenticds.designsystem.components.DSComponentPINCodeNamespace.input]'s
     * `onComplete` so the entered value can be captured.
     */
    object Enabled : DSPINCodeState()

    /** Non-interactive PIN input rendered in the disabled palette. No error message. */
    object Disabled : DSPINCodeState()

    /**
     * Interactive PIN input with an error banner. Underline turns red and each
     * filled cell renders its digit in the error text colour.
     */
    data class Error(val message: String) : DSPINCodeState()

    /**
     * Non-interactive PIN input with an error banner. Underline is red, the
     * entered value renders at reduced opacity, and typing is disabled — use
     * after too many failed attempts or when the flow must be restarted.
     */
    data class Blocked(val message: String) : DSPINCodeState()
}

/**
 * Runtime state of an individual pin input cell. Derived from the composite
 * state + which cell (if any) currently has focus. Consumers never construct
 * this directly.
 */
internal enum class PINCodeCellState {
    Default,
    Focused,
    Error,
    Disabled,
    Blocked,
}
