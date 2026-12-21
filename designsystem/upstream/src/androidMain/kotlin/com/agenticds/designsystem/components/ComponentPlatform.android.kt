package com.agenticds.designsystem.components

import android.util.Log
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.text.PlatformTextStyle

internal actual fun componentLog(tag: String, message: String) {
    Log.d(tag, message)
}

@Composable
internal actual fun platformTextStyleWithoutFontPadding(): PlatformTextStyle? =
    PlatformTextStyle(includeFontPadding = false)

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal actual fun PINCodeImeDismissEffect(
    isFieldFocused: Boolean,
    onDismiss: () -> Unit,
) {
    val imeVisible = WindowInsets.isImeVisible
    LaunchedEffect(imeVisible) {
        if (!imeVisible && isFieldFocused) {
            onDismiss()
        }
    }
}
