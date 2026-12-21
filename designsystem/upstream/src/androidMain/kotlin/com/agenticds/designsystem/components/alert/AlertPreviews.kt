package com.agenticds.designsystem.components.alert

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import com.agenticds.designsystem.components.ComponentPreviewSurface
import com.agenticds.designsystem.components.DS
import com.agenticds.designsystem.components.alert
import com.agenticds.designsystem.components.component
import com.agenticds.designsystem.components.dimensions

@Preview(
    name = "Alert severities",
    group = "Alert",
    widthDp = 420,
)
@Composable
private fun AlertSeveritiesPreview() {
    val primaryAction = AlertAction(label = "Primary", onClick = {})
    val secondaryAction = AlertAction(label = "Secondary", onClick = {})

    ComponentPreviewSurface {
        Column(
            verticalArrangement = Arrangement.spacedBy(DS.dimensions.Spaces.medium),
        ) {
            DS.component.alert.info(
                text = "Informational alert",
                primaryAction = primaryAction,
                secondaryAction = secondaryAction,
                onClose = {},
            )
            DS.component.alert.warning(
                text = "Warning alert",
                primaryAction = primaryAction,
                onClose = {},
            )
            DS.component.alert.error(
                text = "Error alert",
                primaryAction = primaryAction,
                onClose = {},
            )
            DS.component.alert.success(
                text = "Success alert",
                primaryAction = primaryAction,
                onClose = {},
            )
        }
    }
}
