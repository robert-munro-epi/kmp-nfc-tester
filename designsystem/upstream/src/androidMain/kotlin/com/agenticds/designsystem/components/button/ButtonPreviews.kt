package com.agenticds.designsystem.components.button

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.agenticds.designsystem.components.ComponentPreviewSurface
import com.agenticds.designsystem.components.DS
import com.agenticds.designsystem.components.button
import com.agenticds.designsystem.components.color
import com.agenticds.designsystem.components.component
import com.agenticds.designsystem.components.dimensions

@Preview(
    name = "Button variants",
    group = "Button",
    widthDp = 420,
)
@Composable
private fun ButtonVariantsPreview() {
    ComponentPreviewSurface {
        Column(
            verticalArrangement = Arrangement.spacedBy(DS.dimensions.Spaces.small),
        ) {
            DS.component.button.primary(
                text = "Primary",
                onClick = {},
            )
            DS.component.button.primary(
                text = "Primary outlined",
                style = DSButtonStyle.Outlined,
                onClick = {},
            )
            DS.component.button.primary(
                text = "Primary text",
                style = DSButtonStyle.Text,
                onClick = {},
            )
            DS.component.button.destructive(
                text = "Delete account",
                onClick = {},
            )
        }
    }
}

@Preview(
    name = "Button states",
    group = "Button",
    widthDp = 420,
)
@Composable
private fun ButtonStatesPreview() {
    ComponentPreviewSurface {
        Column(
            verticalArrangement = Arrangement.spacedBy(DS.dimensions.Spaces.small),
        ) {
            DS.component.button.primary(
                text = "Enabled",
                onClick = {},
            )
            DS.component.button.primary(
                text = "Loading",
                loading = true,
                onClick = {},
            )
            DS.component.button.primary(
                text = "Disabled",
                enabled = false,
                onClick = {},
            )
            DS.component.button.primary(
                text = "Placeholder",
                placeholder = true,
                onClick = {},
            )
        }
    }
}

@Preview(
    name = "Emphasis button",
    group = "Button",
    widthDp = 420,
)
@Composable
private fun EmphasisButtonPreview() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(DS.color.Surface.Static.dark)
            .padding(DS.dimensions.Spaces.medium),
    ) {
        DS.component.button.emphasis(
            text = "Emphasis",
            onClick = {},
        )
    }
}
