package com.agenticds.designsystem

import com.agenticds.designsystem.components.alert.ALERT_CLOSE_HINT
import com.agenticds.designsystem.components.alert.ALERT_CLOSE_LABEL
import com.agenticds.designsystem.components.alert.AlertAction
import com.agenticds.designsystem.components.alert.AlertSeverity
import com.agenticds.designsystem.components.alert.alertSeverityAccessibilityName
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SharedAlertTest {
    @Test
    fun severityAccessibilityNamesAreStable() {
        assertEquals("Info", alertSeverityAccessibilityName(AlertSeverity.Info))
        assertEquals("Warning", alertSeverityAccessibilityName(AlertSeverity.Warning))
        assertEquals("Error", alertSeverityAccessibilityName(AlertSeverity.Error))
        assertEquals("Success", alertSeverityAccessibilityName(AlertSeverity.Success))
        assertEquals("Close alert", ALERT_CLOSE_LABEL)
        assertEquals("Dismisses the alert", ALERT_CLOSE_HINT)
    }

    @Test
    fun actionsPreserveLabelHintAndCallback() {
        var invoked = false
        val action = AlertAction(
            label = "Retry",
            hint = "Attempts the request again",
            onClick = { invoked = true },
        )

        assertEquals("Retry", action.label)
        assertEquals("Attempts the request again", action.hint)
        action.onClick()
        assertTrue(invoked)
    }
}
