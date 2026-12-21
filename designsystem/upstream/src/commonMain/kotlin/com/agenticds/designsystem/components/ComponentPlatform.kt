package com.agenticds.designsystem.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.text.PlatformTextStyle

internal expect fun componentLog(tag: String, message: String)

@Composable
internal expect fun platformTextStyleWithoutFontPadding(): PlatformTextStyle?

@Composable
internal expect fun PINCodeImeDismissEffect(
    isFieldFocused: Boolean,
    onDismiss: () -> Unit,
)
