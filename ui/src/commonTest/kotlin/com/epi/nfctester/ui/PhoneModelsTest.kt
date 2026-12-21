package com.epi.nfctester.ui

import kotlin.test.Test
import kotlin.test.assertEquals

class PhoneModelsTest {
    @Test
    fun androidPhonesAreNamedByMarketingNameElseMakerAndModel() {
        assertEquals("Xiaomi 14T Pro", PhoneModels.androidName("Xiaomi 14T Pro", "Xiaomi", "2407FPN8EG"))
        assertEquals("Google Pixel 9", PhoneModels.androidName("", "Google", "Pixel 9"))
        assertEquals("motorola edge 50 fusion", PhoneModels.androidName("", "motorola", "motorola edge 50 fusion"))
        assertEquals(ConnectedPhone("adb:1", "Google Pixel 9", "Android", "15").text, "Google Pixel 9, Android 15")
    }

    @Test
    fun iPhonesAreNamedFromTheProductTypeAndUnknownOnesKeepIt() {
        assertEquals("iPhone 15 Pro", PhoneModels.iPhoneName("iPhone16,1"))
        assertEquals("iPhone99,1", PhoneModels.iPhoneName("iPhone99,1"))
    }
}
