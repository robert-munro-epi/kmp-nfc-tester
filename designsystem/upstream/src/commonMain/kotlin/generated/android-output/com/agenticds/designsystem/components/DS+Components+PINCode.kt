// Generated from Figma. Do not edit manually.
package com.agenticds.designsystem.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.agenticds.designsystem.components.pincode.DSPINCodeLength
import com.agenticds.designsystem.components.pincode.DSPINCodeState
import com.agenticds.designsystem.components.pincode.PINCodeView

/**
 * Public accessors for the PIN code component. Surfaced as
 * `DS.component.pinCode.input(...)`.
 */
object DSComponentPINCodeNamespace {

    /**
     * A fixed-length numeric PIN / verification code input.
     *
     * Renders a horizontal row of pin cells whose value is bound to a caller-
     * supplied `String`. Each cell accepts a single digit and focus advances
     * automatically as the user types. When the last cell is filled, the
     * component invokes [onComplete] with the final value.
     *
     * The visual palette and layout mirror the Figma reference in
     * `design-system/figmaScreenshots/PINcode.png` exactly. Accessibility
     * strings default to sensible values but are fully configurable — see
     * [accessibilityLabel] / [accessibilityHint] below — since callers reuse
     * this component for different flows (PIN entry, email/SMS verification
     * codes, etc.) that need their own wording.
     *
     * @param value              Current value (0..[digits] digits). Passed
     *                           back through [onValueChange] on every edit.
     * @param onValueChange      Required. Invoked with the sanitised value
     *                           (digits only, capped at [digits] characters)
     *                           on every edit — the caller is responsible for
     *                           feeding the updated value back through the
     *                           [value] parameter.
     * @param onComplete         Required. Invoked with the final value the
     *                           first time the user fills every cell. Not
     *                           called again until the value drops below
     *                           [digits] and is completed again.
     * @param modifier           Optional modifier applied to the root
     *                           [androidx.compose.foundation.layout.Column].
     * @param digits             Number of pin cells to render. Defaults to
     *                           [DSPINCodeLength.Six] per the Figma default.
     * @param masked             When `true`, each filled cell shows a dot
     *                           instead of the entered digit. Defaults to
     *                           `false`.
     * @param label              Optional label rendered above the input row.
     *                           Pass `null` to omit the label entirely.
     * @param state              Composite state. Defaults to
     *                           [DSPINCodeState.Enabled]. Use
     *                           [DSPINCodeState.Error] and
     *                           [DSPINCodeState.Blocked] to surface a
     *                           caller-supplied error banner beneath the
     *                           input row; `Blocked` additionally disables
     *                           input (the user can no longer type).
     * @param accessibilityLabel TalkBack label announced for the whole
     *                           composite. Defaults to `"PIN code"`. Override
     *                           when the field represents something more
     *                           specific, e.g. `"Verification code"`.
     * @param accessibilityHint  TalkBack hint announced for the whole
     *                           composite. Defaults to `"Enter a <n>-digit
     *                           PIN"` (using [digits]) when `null`. Override
     *                           for flow-specific copy, e.g. `"Enter the
     *                           verification code sent to your email"`.
     */
    @Composable
    fun input(
        value:          String,
        onValueChange:  (String) -> Unit,
        onComplete:     (String) -> Unit,
        modifier:       Modifier        = Modifier,
        digits:         DSPINCodeLength = DSPINCodeLength.Six,
        masked:         Boolean         = false,
        label:          String?         = null,
        state:          DSPINCodeState  = DSPINCodeState.Enabled,
        accessibilityLabel: String      = "PIN code",
        accessibilityHint:  String?     = null,
    ) {
        PINCodeView(
            value         = value,
            onValueChange = onValueChange,
            onComplete    = onComplete,
            digits        = digits,
            masked        = masked,
            label         = label,
            state         = state,
            modifier      = modifier,
            accessibilityLabel = accessibilityLabel,
            accessibilityHint  = accessibilityHint,
        )
    }
}

/** Use as `DS.component.pinCode.input(...)`. */
val DSComponentNamespace.pinCode get() = DSComponentPINCodeNamespace
