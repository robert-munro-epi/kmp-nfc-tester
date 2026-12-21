package com.agenticds.designsystem

import com.agenticds.designsystem.components.button.ButtonState
import com.agenticds.designsystem.components.button.DSButtonSize
import com.agenticds.designsystem.components.button.buttonMetrics
import com.agenticds.designsystem.components.button.resolveButtonState
import com.agenticds.designsystem.constants.DSConstantsButton
import com.agenticds.designsystem.constants.DSConstantsIcon
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SharedButtonTest {
    @Test
    fun metricsPreserveGeneratedTokenMappings() {
        val extraSmall = buttonMetrics(DSButtonSize.ExtraSmall)
        assertEquals(DSConstantsButton.Height.extraSmall, extraSmall.visualHeight)
        assertEquals(DSConstantsIcon.small, extraSmall.iconSize)
        assertEquals(DSConstantsButton.Spinner.extraSmall, extraSmall.spinnerSize)
        assertTrue(extraSmall.needsTouchTargetExpansion)

        val small = buttonMetrics(DSButtonSize.Small)
        assertEquals(DSConstantsButton.Height.small, small.visualHeight)
        assertEquals(DSConstantsIcon.small, small.iconSize)
        assertEquals(DSConstantsButton.Spinner.small, small.spinnerSize)
        assertTrue(small.needsTouchTargetExpansion)

        val medium = buttonMetrics(DSButtonSize.Medium)
        assertEquals(DSConstantsButton.Height.medium, medium.visualHeight)
        assertEquals(DSConstantsIcon.small, medium.iconSize)
        assertEquals(DSConstantsButton.Spinner.medium, medium.spinnerSize)
        assertFalse(medium.needsTouchTargetExpansion)

        val large = buttonMetrics(DSButtonSize.Large)
        assertEquals(DSConstantsButton.Height.large, large.visualHeight)
        assertEquals(DSConstantsIcon.medium, large.iconSize)
        assertEquals(DSConstantsButton.Spinner.large, large.spinnerSize)
        assertFalse(large.needsTouchTargetExpansion)
    }

    @Test
    fun stateResolutionPreservesPrecedence() {
        assertEquals(
            ButtonState.Placeholder,
            resolveButtonState(
                enabled = false,
                loading = true,
                placeholder = true,
                isPressed = true,
            ),
        )
        assertEquals(
            ButtonState.Loading,
            resolveButtonState(
                enabled = false,
                loading = true,
                placeholder = false,
                isPressed = true,
            ),
        )
        assertEquals(
            ButtonState.Disabled,
            resolveButtonState(
                enabled = false,
                loading = false,
                placeholder = false,
                isPressed = true,
            ),
        )
        assertEquals(
            ButtonState.Pressed,
            resolveButtonState(
                enabled = true,
                loading = false,
                placeholder = false,
                isPressed = true,
            ),
        )
        assertEquals(
            ButtonState.Enabled,
            resolveButtonState(
                enabled = true,
                loading = false,
                placeholder = false,
                isPressed = false,
            ),
        )
    }
}
