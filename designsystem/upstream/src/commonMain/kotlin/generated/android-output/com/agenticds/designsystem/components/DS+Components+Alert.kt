// Generated from Figma. Do not edit manually.
package com.agenticds.designsystem.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.agenticds.designsystem.components.alert.ALERT_CLOSE_HINT
import com.agenticds.designsystem.components.alert.ALERT_CLOSE_LABEL
import com.agenticds.designsystem.components.alert.AlertAction
import com.agenticds.designsystem.components.alert.AlertSeverity
import com.agenticds.designsystem.components.alert.AlertView

/**
 * Public accessors for the Alert component. Surfaced as
 * `DS.component.alert.<severity>(...)`.
 */
object DSComponentAlertNamespace {

    /**
     * Informational Alert. Use for neutral, low-urgency notices — non-blocking.
     * Rendered with the palette from `DS.color.Alert.Info`.
     *
     * @param text            Alert description. Announced by TalkBack.
     * @param onClose         Invoked when the dismiss (X) button is tapped.
     * @param modifier        Optional modifier applied to the root frame.
     * @param primaryAction   Optional first action button; hidden when `null`.
     * @param secondaryAction Optional second action button; hidden when `null`.
     * @param closeAccessibilityLabel TalkBack label for the dismiss (X) button. Defaults to `"Close alert"`.
     * @param closeAccessibilityHint  TalkBack hint for the dismiss (X) button. Defaults to `"Dismisses the alert"`.
     */
    @Composable
    fun info(
        text:            String,
        onClose:         () -> Unit,
        modifier:        Modifier = Modifier,
        primaryAction:   AlertAction? = null,
        secondaryAction: AlertAction? = null,
        closeAccessibilityLabel: String = ALERT_CLOSE_LABEL,
        closeAccessibilityHint:  String = ALERT_CLOSE_HINT,
    ) {
        AlertView(
            severity        = AlertSeverity.Info,
            text            = text,
            onClose         = onClose,
            primaryAction   = primaryAction,
            secondaryAction = secondaryAction,
            modifier        = modifier,
            closeAccessibilityLabel = closeAccessibilityLabel,
            closeAccessibilityHint  = closeAccessibilityHint,
        )
    }

    /**
     * Warning Alert. Announced assertively by TalkBack.
     */
    @Composable
    fun warning(
        text:            String,
        onClose:         () -> Unit,
        modifier:        Modifier = Modifier,
        primaryAction:   AlertAction? = null,
        secondaryAction: AlertAction? = null,
        closeAccessibilityLabel: String = ALERT_CLOSE_LABEL,
        closeAccessibilityHint:  String = ALERT_CLOSE_HINT,
    ) {
        AlertView(
            severity        = AlertSeverity.Warning,
            text            = text,
            onClose         = onClose,
            primaryAction   = primaryAction,
            secondaryAction = secondaryAction,
            modifier        = modifier,
            closeAccessibilityLabel = closeAccessibilityLabel,
            closeAccessibilityHint  = closeAccessibilityHint,
        )
    }

    /**
     * Error Alert. Announced assertively by TalkBack. Use for critical failures
     * that block the current flow.
     */
    @Composable
    fun error(
        text:            String,
        onClose:         () -> Unit,
        modifier:        Modifier = Modifier,
        primaryAction:   AlertAction? = null,
        secondaryAction: AlertAction? = null,
        closeAccessibilityLabel: String = ALERT_CLOSE_LABEL,
        closeAccessibilityHint:  String = ALERT_CLOSE_HINT,
    ) {
        AlertView(
            severity        = AlertSeverity.Error,
            text            = text,
            onClose         = onClose,
            primaryAction   = primaryAction,
            secondaryAction = secondaryAction,
            modifier        = modifier,
            closeAccessibilityLabel = closeAccessibilityLabel,
            closeAccessibilityHint  = closeAccessibilityHint,
        )
    }

    /** Success Alert. Announced politely by TalkBack. Confirms a completed action. */
    @Composable
    fun success(
        text:            String,
        onClose:         () -> Unit,
        modifier:        Modifier = Modifier,
        primaryAction:   AlertAction? = null,
        secondaryAction: AlertAction? = null,
        closeAccessibilityLabel: String = ALERT_CLOSE_LABEL,
        closeAccessibilityHint:  String = ALERT_CLOSE_HINT,
    ) {
        AlertView(
            severity        = AlertSeverity.Success,
            text            = text,
            onClose         = onClose,
            primaryAction   = primaryAction,
            secondaryAction = secondaryAction,
            modifier        = modifier,
            closeAccessibilityLabel = closeAccessibilityLabel,
            closeAccessibilityHint  = closeAccessibilityHint,
        )
    }
}

/** Use as `DS.component.alert.info(text = "…")`. */
val DSComponentNamespace.alert get() = DSComponentAlertNamespace
