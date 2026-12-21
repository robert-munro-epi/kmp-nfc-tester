package com.agenticds.designsystem.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.text.PlatformTextStyle

internal actual fun componentLog(tag: String, message: String) {
    println("$tag: $message")
}

@Composable
internal actual fun platformTextStyleWithoutFontPadding(): PlatformTextStyle? = null

@Composable
internal actual fun PINCodeImeDismissEffect(
    isFieldFocused: Boolean,
    onDismiss: () -> Unit,
) = Unit
