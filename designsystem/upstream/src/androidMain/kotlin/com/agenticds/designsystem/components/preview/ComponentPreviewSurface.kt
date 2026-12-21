package com.agenticds.designsystem.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.agenticds.designsystem.theme.DSThemeMode
import com.agenticds.designsystem.theme.DSThemeModeProvider

@Composable
internal fun ComponentPreviewSurface(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    DSThemeModeProvider(mode = DSThemeMode.Light) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .background(DS.color.Surface.Neutral.primary)
                .padding(DS.dimensions.Spaces.medium),
        ) {
            content()
        }
    }
}
