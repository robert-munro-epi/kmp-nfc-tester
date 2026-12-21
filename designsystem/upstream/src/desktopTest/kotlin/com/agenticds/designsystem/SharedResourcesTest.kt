package com.agenticds.designsystem

import com.agenticds.designsystem.assets.DSResourceInventory
import com.agenticds.designsystem.generated.resources.Res
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SharedResourcesTest {
    @Test
    fun allImportedResourcesArePackaged() = runBlocking {
        assertEquals(355, DSResourceInventory.drawableNames.size)
        assertEquals(9, DSResourceInventory.fontNames.size)

        DSResourceInventory.drawableNames.forEach { name ->
            assertTrue(
                Res.readBytes("drawable/$name.xml").isNotEmpty(),
                "Drawable resource is empty: $name",
            )
        }
        DSResourceInventory.fontNames.forEach { name ->
            assertTrue(
                Res.readBytes("font/$name.otf").isNotEmpty(),
                "Font resource is empty: $name",
            )
        }
    }
}
