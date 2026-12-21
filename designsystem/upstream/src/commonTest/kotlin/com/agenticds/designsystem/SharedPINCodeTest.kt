package com.agenticds.designsystem

import com.agenticds.designsystem.components.pincode.DSPINCodeLength
import com.agenticds.designsystem.components.pincode.DSPINCodeState
import com.agenticds.designsystem.components.pincode.PINCodeCellState
import com.agenticds.designsystem.components.pincode.PINCodeCompletionGate
import com.agenticds.designsystem.components.pincode.cellState
import com.agenticds.designsystem.components.pincode.digitCharacterAt
import com.agenticds.designsystem.components.pincode.errorMessageOrNull
import com.agenticds.designsystem.components.pincode.isInputEnabled
import com.agenticds.designsystem.components.pincode.pinCodeVisualTransformation
import com.agenticds.designsystem.components.pincode.sanitisePINCodeInput
import androidx.compose.ui.text.AnnotatedString
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SharedPINCodeTest {
    @Test
    fun sanitisationKeepsDigitsAndHonoursEverySupportedLimit() {
        DSPINCodeLength.entries.forEach { length ->
            val sanitised = sanitisePINCodeInput(
                input = "a1 2-3b456789",
                digits = length,
            )
            assertTrue(sanitised.all(Char::isDigit))
            assertEquals(length.digitCount, sanitised.length)
        }
    }

    @Test
    fun maskedVisualTransformationDoesNotExposeRawDigits() {
        val raw = AnnotatedString("1234")
        val masked = pinCodeVisualTransformation(masked = true).filter(raw).text
        val unmasked = pinCodeVisualTransformation(masked = false).filter(raw).text

        assertEquals(raw.length, masked.length)
        assertFalse(masked.text.contains(raw.text))
        assertEquals(raw, unmasked)
    }

    @Test
    fun inputEnabledAndErrorMessagesMatchCompositeState() {
        assertTrue(DSPINCodeState.Enabled.isInputEnabled())
        assertTrue(DSPINCodeState.Error("Try again").isInputEnabled())
        assertFalse(DSPINCodeState.Disabled.isInputEnabled())
        assertFalse(DSPINCodeState.Blocked("Locked").isInputEnabled())

        assertNull(DSPINCodeState.Enabled.errorMessageOrNull())
        assertNull(DSPINCodeState.Disabled.errorMessageOrNull())
        assertEquals("Try again", DSPINCodeState.Error("Try again").errorMessageOrNull())
        assertEquals("Locked", DSPINCodeState.Blocked("Locked").errorMessageOrNull())
    }

    @Test
    fun digitExtractionReturnsFilledAndEmptyCells() {
        assertEquals("1", digitCharacterAt(index = 0, value = "12"))
        assertEquals("2", digitCharacterAt(index = 1, value = "12"))
        assertEquals("", digitCharacterAt(index = 2, value = "12"))
    }

    @Test
    fun cellStateMatrixPreservesFocusErrorDisabledAndBlockedRules() {
        val digits = DSPINCodeLength.Four
        assertEquals(
            PINCodeCellState.Disabled,
            cellState(DSPINCodeState.Disabled, 0, "12", digits, isFieldFocused = true),
        )
        assertEquals(
            PINCodeCellState.Blocked,
            cellState(DSPINCodeState.Blocked("Locked"), 0, "12", digits, isFieldFocused = true),
        )
        assertEquals(
            PINCodeCellState.Error,
            cellState(DSPINCodeState.Error("Retry"), 2, "12", digits, isFieldFocused = false),
        )
        assertEquals(
            PINCodeCellState.Focused,
            cellState(DSPINCodeState.Error("Retry"), 2, "12", digits, isFieldFocused = true),
        )
        assertEquals(
            PINCodeCellState.Error,
            cellState(DSPINCodeState.Error("Retry"), 1, "12", digits, isFieldFocused = true),
        )
        assertEquals(
            PINCodeCellState.Focused,
            cellState(DSPINCodeState.Enabled, 2, "12", digits, isFieldFocused = true),
        )
        assertEquals(
            PINCodeCellState.Default,
            cellState(DSPINCodeState.Enabled, 1, "12", digits, isFieldFocused = true),
        )
        assertEquals(
            PINCodeCellState.Focused,
            cellState(DSPINCodeState.Enabled, 3, "1234", digits, isFieldFocused = true),
        )
    }

    @Test
    fun completionFiresOnceUntilValueDropsBelowLimit() {
        val gate = PINCodeCompletionGate(
            initialValue = "",
            digitCount = DSPINCodeLength.Four.digitCount,
        )

        assertNull(gate.completedValueOrNull("123"))
        assertEquals("1234", gate.completedValueOrNull("1234"))
        assertNull(gate.completedValueOrNull("1234"))
        assertNull(gate.completedValueOrNull("9234"))
        assertNull(gate.completedValueOrNull("12"))
        assertEquals("1234", gate.completedValueOrNull("1234"))
    }

    @Test
    fun initialAndExternallyObservedCompleteValuesDoNotTriggerCompletion() {
        val initiallyComplete = PINCodeCompletionGate(
            initialValue = "123456",
            digitCount = DSPINCodeLength.Six.digitCount,
        )
        assertNull(initiallyComplete.completedValueOrNull("123456"))

        val externallyCompleted = PINCodeCompletionGate(
            initialValue = "",
            digitCount = DSPINCodeLength.Eight.digitCount,
        )
        externallyCompleted.observeValue("12345678")
        assertNull(externallyCompleted.completedValueOrNull("12345678"))
        externallyCompleted.observeValue("1234567")
        assertEquals("12345678", externallyCompleted.completedValueOrNull("12345678"))
    }
}
