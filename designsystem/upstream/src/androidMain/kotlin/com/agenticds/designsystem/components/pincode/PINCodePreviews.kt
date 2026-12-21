package com.agenticds.designsystem.components.pincode

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import com.agenticds.designsystem.components.ComponentPreviewSurface
import com.agenticds.designsystem.components.DS
import com.agenticds.designsystem.components.component
import com.agenticds.designsystem.components.dimensions
import com.agenticds.designsystem.components.pinCode

@Preview(
    name = "PIN Code states",
    group = "PIN Code",
    widthDp = 420,
)
@Composable
private fun PINCodeStatesPreview() {
    ComponentPreviewSurface {
        Column(
            verticalArrangement = Arrangement.spacedBy(DS.dimensions.Spaces.medium),
        ) {
            DS.component.pinCode.input(
                value = "12",
                onValueChange = {},
                onComplete = {},
                label = "PIN code",
                digits = DSPINCodeLength.Four,
            )
            DS.component.pinCode.input(
                value = "123456",
                onValueChange = {},
                onComplete = {},
                label = "Masked PIN code",
                masked = true,
                state = DSPINCodeState.Error("Incorrect PIN code"),
            )
            DS.component.pinCode.input(
                value = "123456",
                onValueChange = {},
                onComplete = {},
                label = "Disabled PIN code",
                masked = true,
                state = DSPINCodeState.Disabled,
            )
            DS.component.pinCode.input(
                value = "12345678",
                onValueChange = {},
                onComplete = {},
                label = "Blocked PIN code",
                digits = DSPINCodeLength.Eight,
                state = DSPINCodeState.Blocked("Too many attempts"),
            )
        }
    }
}
