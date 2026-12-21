// Generated from Figma. Do not edit manually.
package com.agenticds.designsystem.components.alert

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import com.agenticds.designsystem.components.color
import com.agenticds.designsystem.components.DS
import com.agenticds.designsystem.components.images

/**
 * Resolved DS palette references for a single [AlertSeverity]. The visual layer
 * reads exclusively from this table so palette lookups stay in one place.
 */
internal data class AlertPalette(
    val background: Color,
    val border:     Color,
    val icon:       Color,
    val text:       Color,
)

/** Resolve the DS palette for the given [AlertSeverity]. */
@Composable
@ReadOnlyComposable
internal fun alertPalette(severity: AlertSeverity): AlertPalette = when (severity) {
    AlertSeverity.Info -> AlertPalette(
        background = DS.color.Alert.Info.background,
        border     = DS.color.Alert.Info.border,
        icon       = DS.color.Alert.Info.icon,
        text       = DS.color.Alert.Info.text,
    )
    AlertSeverity.Warning -> AlertPalette(
        background = DS.color.Alert.Warning.background,
        border     = DS.color.Alert.Warning.border,
        icon       = DS.color.Alert.Warning.icon,
        text       = DS.color.Alert.Warning.text,
    )
    AlertSeverity.Error -> AlertPalette(
        background = DS.color.Alert.Error.background,
        border     = DS.color.Alert.Error.border,
        icon       = DS.color.Alert.Error.icon,
        text       = DS.color.Alert.Error.text,
    )
    AlertSeverity.Success -> AlertPalette(
        background = DS.color.Alert.Success.background,
        border     = DS.color.Alert.Success.border,
        icon       = DS.color.Alert.Success.icon,
        text       = DS.color.Alert.Success.text,
    )
}

/** Resolve the leading severity glyph for the given [AlertSeverity]. */
@Composable
internal fun alertSeverityIcon(severity: AlertSeverity): Painter = when (severity) {
    AlertSeverity.Info    -> DS.images.outlined.circleInfo()
    AlertSeverity.Warning -> DS.images.outlined.triangleExclamation()
    AlertSeverity.Error   -> DS.images.outlined.circleExclamation()
    AlertSeverity.Success -> DS.images.outlined.circleCheck()
}

/** Human-readable severity name used in TalkBack strings. */
internal fun alertSeverityAccessibilityName(severity: AlertSeverity): String = when (severity) {
    AlertSeverity.Info    -> "Info"
    AlertSeverity.Warning -> "Warning"
    AlertSeverity.Error   -> "Error"
    AlertSeverity.Success -> "Success"
}
