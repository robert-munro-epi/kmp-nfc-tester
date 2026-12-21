// Adapted from generated Android output for Compose Multiplatform. Maintained manually.
package com.agenticds.designsystem.components.pincode

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.autofill.contentType
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.agenticds.designsystem.components.DS
import com.agenticds.designsystem.components.PINCodeImeDismissEffect
import com.agenticds.designsystem.components.componentLog
import com.agenticds.designsystem.components.constants
import com.agenticds.designsystem.components.fonts
import com.agenticds.designsystem.components.images
import com.agenticds.designsystem.components.label
import com.agenticds.designsystem.components.platformTextStyleWithoutFontPadding
import com.agenticds.designsystem.constants.DSConstantsButton
import com.agenticds.designsystem.constants.DSConstantsIcon

/**
 * Visual implementation of `DS.component.pinCode.input(...)`. Internal to the
 * package — consumers use the public composable on
 * [com.agenticds.designsystem.components.DSComponentPINCodeNamespace].
 *
 * Composed of:
 *   * Optional label row (Label/Medium in secondary text colour).
 *   * Input row: a horizontal [Row] of [PINCodeCellView] instances, one per
 *     digit slot, with a hidden [BasicTextField] overlay that captures the
 *     value and provides the platform OTP autofill affordance.
 *   * Optional error row (Label/Medium + circleExclamation icon) shown only
 *     for [DSPINCodeState.Error] and [DSPINCodeState.Blocked] states.
 */
@Composable
internal fun PINCodeView(
    value: String,
    onValueChange: (String) -> Unit,
    onComplete: (String) -> Unit,
    digits: DSPINCodeLength,
    masked: Boolean,
    label: String?,
    state: DSPINCodeState,
    modifier: Modifier = Modifier,
    accessibilityLabel: String = "PIN code",
    accessibilityHint: String? = null,
) {
    val palette = pinCodeShellPalette()
    val defaultHint = "Enter a ${digits.digitCount}-digit PIN"
    val effectiveHint = accessibilityHint ?: defaultHint

    // ── Error auto-clear ───────────────────────────────────────────────────
    // Set to `true` the first time the user TYPES while the field is focused
    // in `.error` state. Using a simple flag avoids the "anchor" pattern that
    // was incorrectly triggered by programmatic value changes (showcase
    // initialisation) before the user had touched the field.
    var errorWasCleared by remember { mutableStateOf(false) }
    LaunchedEffect(state) { errorWasCleared = false }          // reset on new state
    val effectiveState: DSPINCodeState =
        if (state is DSPINCodeState.Error && errorWasCleared) DSPINCodeState.Enabled
        else state
    // ──────────────────────────────────────────────────────────────────────

    val errorMessage = effectiveState.errorMessageOrNull()
    val isInputEnabled = effectiveState.isInputEnabled()
    val digitsProgress = "${minOf(value.length, digits.digitCount)} of ${digits.digitCount} digits entered"
    // Verbalises the composite state so TalkBack users — who can't see the
    // dimmed disabled styling or the visual error/blocked banner — still learn
    // about it. Only the discrete state word is appended here (matching iOS and
    // Web for cross-platform parity); the error/blocked *message* itself is not
    // string-concatenated but surfaced via the dedicated `error()` semantics
    // property below, the idiomatic Compose API that reads the reason right
    // after the main content automatically.
    val stateAnnouncement = when (effectiveState) {
        is DSPINCodeState.Disabled -> "Disabled"
        is DSPINCodeState.Error    -> "Error"
        is DSPINCodeState.Blocked  -> "Blocked"
        else                       -> null
    }
    val accessibilityValue = if (stateAnnouncement != null) "$digitsProgress. $stateAnnouncement" else digitsProgress

    val focusRequester = remember { FocusRequester() }
    var isFieldFocused by remember { mutableStateOf(false) }
    val keyboard = LocalSoftwareKeyboardController.current

    Column(
        modifier = modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {
                contentDescription = "$accessibilityLabel. $effectiveHint"
                stateDescription   = accessibilityValue
                // Android analogue of iOS's `.accessibilityAddTraits(.isStaticText)`
                // when input is blocked — marks the composite non-interactive so
                // TalkBack doesn't imply it can still be tapped/edited (Disabled
                // and Blocked share this; Error remains editable).
                if (!isInputEnabled) disabled()
                if (errorMessage != null) {
                    // Marks the composite as being in an error state and
                    // supplies the reason — TalkBack reads the main content
                    // above, then this message, for both Error and Blocked
                    // (which share the same visual error-banner treatment).
                    error(errorMessage)
                    liveRegion = LiveRegionMode.Polite
                }
            },
        verticalArrangement = Arrangement.spacedBy(
            if (errorMessage == null) 0.dp else PINCodeMetrics.inputToErrorGap,
        ),
    ) {
        LabelAndInputBlock(
            value = value,
            onValueChange = onValueChange,
            onComplete = onComplete,
            digits = digits,
            masked = masked,
            label = label,
            state = effectiveState,
            isInputEnabled = isInputEnabled,
            isFieldFocused = isFieldFocused,
            focusRequester = focusRequester,
            onFocusChanged = { isFieldFocused = it },
            keyboardShow = { keyboard?.show() },
            palette = palette,
            // Signal PINCodeView when the user types while focused in error state.
            onUserEdited = {
                if (state is DSPINCodeState.Error) errorWasCleared = true
            },
        )
        if (errorMessage != null) {
            ErrorRow(message = errorMessage, palette = palette)
        }
    }
}

// MARK: - Label + input block

@Composable
private fun LabelAndInputBlock(
    value: String,
    onValueChange: (String) -> Unit,
    onComplete: (String) -> Unit,
    digits: DSPINCodeLength,
    masked: Boolean,
    label: String?,
    state: DSPINCodeState,
    isInputEnabled: Boolean,
    isFieldFocused: Boolean,
    focusRequester: FocusRequester,
    onFocusChanged: (Boolean) -> Unit,
    keyboardShow: () -> Unit,
    palette: PINCodeShellPalette,
    onUserEdited: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(PINCodeMetrics.labelToInputGap),
    ) {
        if (label != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = PINCodeMetrics.labelHorizontalPadding),
            ) {
                Text(
                    text = label,
                    style = DS.fonts.label.medium().copy(
                        lineHeight    = PINCodeMetrics.labelDesignLineHeight,
                        platformStyle = platformTextStyleWithoutFontPadding(),
                    ),
                    color = palette.label,
                )
            }
        }
        InputRow(
            value = value,
            onValueChange = onValueChange,
            onComplete = onComplete,
            digits = digits,
            masked = masked,
            state = state,
            isInputEnabled = isInputEnabled,
            isFieldFocused = isFieldFocused,
            focusRequester = focusRequester,
            onFocusChanged = onFocusChanged,
            keyboardShow = keyboardShow,
            onUserEdited = onUserEdited,
        )
    }
}

// MARK: - Input row (visible cells + hidden TextField overlay)

@Composable
private fun InputRow(
    value: String,
    onValueChange: (String) -> Unit,
    onComplete: (String) -> Unit,
    digits: DSPINCodeLength,
    masked: Boolean,
    state: DSPINCodeState,
    isInputEnabled: Boolean,
    isFieldFocused: Boolean,
    focusRequester: FocusRequester,
    onFocusChanged: (Boolean) -> Unit,
    keyboardShow: () -> Unit,
    onUserEdited: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }

    val focusManager = LocalFocusManager.current
    PINCodeImeDismissEffect(isFieldFocused = isFieldFocused) {
        focusManager.clearFocus()
    }
    val completionGate = remember(digits) {
        PINCodeCompletionGate(
            initialValue = value,
            digitCount = digits.digitCount,
        )
    }
    LaunchedEffect(value, digits) {
        completionGate.observeValue(value)
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = DSConstantsButton.TouchTarget.minimumDp)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = isInputEnabled,
                onClick = {
                    componentLog("DS.Component.PINCode", "input row tapped — focusing field")
                    focusRequester.requestFocus()
                    keyboardShow()
                },
            ),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(PINCodeMetrics.cellGap),
        ) {
            for (index in 0 until digits.digitCount) {
                Box(modifier = Modifier.weight(1f)) {
                    PINCodeCellView(
                        state  = cellState(compositeState = state, index = index, value = value, digits = digits, isFieldFocused = isFieldFocused),
                        masked = masked,
                        digit  = digitCharacterAt(index = index, value = value),
                    )
                }
            }
        }

        // Hidden BasicTextField captures the keyboard, drives focus, and
        // provides the OTP autofill affordance.
        val fieldValue = remember(value) {
            TextFieldValue(text = value, selection = TextRange(value.length))
        }
        val keyboardController = LocalSoftwareKeyboardController.current
        BasicTextField(
            value = fieldValue,
            onValueChange = { new ->
                val sanitised = sanitisePINCodeInput(new.text, digits)
                if (sanitised != value) {
                    componentLog(
                        "DS.Component.PINCode",
                        "value changed (${sanitised.length}/${digits.digitCount} digits)",
                    )
                    // User typed while focused in error state → signal to clear error visuals.
                    if (isFieldFocused) onUserEdited()
                    val completedValue = completionGate.completedValueOrNull(sanitised)
                    onValueChange(sanitised)
                    if (completedValue != null) {
                        componentLog(
                            "DS.Component.PINCode",
                            "onComplete fired (${completedValue.length} digits)",
                        )
                        onComplete(completedValue)
                    }
                }
            },
            enabled = isInputEnabled,
            singleLine = true,
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.NumberPassword,
                imeAction    = ImeAction.Done,
            ),
            keyboardActions = KeyboardActions(
                onDone = {
                    componentLog("DS.Component.PINCode", "keyboard dismissed via Done action")
                    keyboardController?.hide()
                    focusManager.clearFocus()
                }
            ),
            textStyle = DS.fonts.label.medium(),
            cursorBrush = SolidColor(Color.Transparent),
            visualTransformation = pinCodeVisualTransformation(masked),
            modifier = Modifier
                .size(1.dp)
                .alpha(0f)
                .contentType(ContentType.SmsOtpCode)
                .focusRequester(focusRequester)
                .onFocusChanged { onFocusChanged(it.isFocused) },
        )
    }
}

// MARK: - Error row

@Composable
private fun ErrorRow(message: String, palette: PINCodeShellPalette) {
    val fontScale = LocalDensity.current.fontScale
    val errorIconSize = DS.constants.icon.small * fontScale

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(PINCodeMetrics.errorIconGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(
            painter = DS.images.outlined.circleExclamation(),
            contentDescription = null,
            modifier = Modifier
                .size(errorIconSize)
                .semantics { role = Role.Image },
            colorFilter = ColorFilter.tint(palette.errorIcon),
        )
        Text(
            text = message,
            style = DS.fonts.label.medium().copy(
                lineHeight    = PINCodeMetrics.labelDesignLineHeight,
                platformStyle = platformTextStyleWithoutFontPadding(),
            ),
            color = palette.errorText,
        )
    }
}

// MARK: - State helpers

internal fun sanitisePINCodeInput(
    input: String,
    digits: DSPINCodeLength,
): String = input.filter { it.isDigit() }.take(digits.digitCount)

internal fun pinCodeVisualTransformation(masked: Boolean): VisualTransformation =
    if (masked) PasswordVisualTransformation() else VisualTransformation.None

internal class PINCodeCompletionGate(
    initialValue: String,
    private val digitCount: Int,
) {
    private var isComplete = initialValue.length >= digitCount

    fun observeValue(value: String) {
        isComplete = value.length >= digitCount
    }

    fun completedValueOrNull(value: String): String? {
        val valueIsComplete = value.length >= digitCount
        val shouldComplete = valueIsComplete && !isComplete
        isComplete = valueIsComplete
        return if (shouldComplete) value else null
    }
}

internal fun DSPINCodeState.errorMessageOrNull(): String? = when (this) {
    is DSPINCodeState.Error   -> message
    is DSPINCodeState.Blocked -> message
    DSPINCodeState.Enabled, DSPINCodeState.Disabled -> null
}

internal fun DSPINCodeState.isInputEnabled(): Boolean = when (this) {
    DSPINCodeState.Enabled -> true
    is DSPINCodeState.Error -> true
    DSPINCodeState.Disabled -> false
    is DSPINCodeState.Blocked -> false
}

internal fun cellState(
    compositeState: DSPINCodeState,
    index: Int,
    value: String,
    digits: DSPINCodeLength,
    isFieldFocused: Boolean,
): PINCodeCellState = when (compositeState) {
    DSPINCodeState.Disabled -> PINCodeCellState.Disabled
    is DSPINCodeState.Blocked -> PINCodeCellState.Blocked
    is DSPINCodeState.Error -> {
        // In the error state, the active (caret-position) cell still shows the
        // focused treatment so the user can see which cell they are editing.
        // All other cells show the error (red-underline) treatment.
        if (isFieldFocused) {
            val focusIndex = minOf(value.length, digits.digitCount - 1)
            if (index == focusIndex) PINCodeCellState.Focused else PINCodeCellState.Error
        } else {
            PINCodeCellState.Error
        }
    }
    DSPINCodeState.Enabled -> {
        if (isFieldFocused) {
            val focusIndex = minOf(value.length, digits.digitCount - 1)
            if (index == focusIndex) PINCodeCellState.Focused else PINCodeCellState.Default
        } else {
            PINCodeCellState.Default
        }
    }
}

internal fun digitCharacterAt(index: Int, value: String): String =
    if (index < value.length) value.substring(index, index + 1) else ""
