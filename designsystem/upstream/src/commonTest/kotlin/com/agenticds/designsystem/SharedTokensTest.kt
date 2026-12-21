package com.agenticds.designsystem

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.agenticds.designsystem.components.DS
import com.agenticds.designsystem.components.body
import com.agenticds.designsystem.components.color
import com.agenticds.designsystem.components.dimensions
import com.agenticds.designsystem.components.display
import com.agenticds.designsystem.components.fonts
import com.agenticds.designsystem.components.label
import com.agenticds.designsystem.components.size
import com.agenticds.designsystem.theme.DSThemeMode
import com.agenticds.designsystem.theme.resolveDSDarkTheme
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SharedTokensTest {
    @Test
    fun primitiveColoursPreserveGeneratedValues() {
        assertEquals(Color(0xFF1D1C1C), DS.color.primitive.black)
        assertEquals(Color(0xFFFFFFFF), DS.color.primitive.white)
        assertEquals(Color(0xFFBE3E3E), DS.color.primitive.CoralRed.shade500)
    }

    @Test
    fun dimensionsPreserveGeneratedValues() {
        assertEquals(4.dp, DS.dimensions.Spaces.extraSmall)
        assertEquals(16.dp, DS.dimensions.Spaces.medium)
        assertEquals(9999.dp, DS.dimensions.Radius.full)
        assertEquals(2.dp, DS.dimensions.LayoutStrokeWidth.thick)
    }

    @Test
    fun fontSizesPreserveGeneratedValues() {
        assertEquals(56.sp, DS.fonts.size.display.largeImpact)
        assertEquals(16.sp, DS.fonts.size.body.large)
        assertEquals(12.sp, DS.fonts.size.label.small)
    }

    @Test
    fun themeModeResolvesDeterministically() {
        assertFalse(resolveDSDarkTheme(DSThemeMode.Light, systemInDarkTheme = true))
        assertTrue(resolveDSDarkTheme(DSThemeMode.Dark, systemInDarkTheme = false))
        assertFalse(resolveDSDarkTheme(DSThemeMode.System, systemInDarkTheme = false))
        assertTrue(resolveDSDarkTheme(DSThemeMode.System, systemInDarkTheme = true))
    }
}
