package com.epi.nfctester.ui

/** Finds the phones connected to this computer, to name the phone under test (06-ui-ux.md section 2.1). */
interface PhoneFinder {
    suspend fun phones(): List<ConnectedPhone>
}

/** A connected phone: [id] is "adb:<serial>" or "ios:<serial>", like camera phone ids, so camera phones can be left out. */
data class ConnectedPhone(val id: String, val model: String, val os: String, val osVersion: String = "") {
    /** For the Phone field, for example "Xiaomi 14T Pro, Android 15". */
    val text: String get() = if (osVersion.isBlank()) model else "$model, $os $osVersion"
}

object PhoneModels {
    /**
     * Android name from `getprop`: the marketing name when the maker sets one (Xiaomi, Samsung on recent builds),
     * else maker and model, for example "Google Pixel 9".
     */
    fun androidName(marketName: String, manufacturer: String, model: String): String {
        if (marketName.isNotBlank()) return marketName.trim()
        val maker = manufacturer.trim().replaceFirstChar { it.uppercase() }
        val m = model.trim()
        return when {
            m.isBlank() -> maker.ifBlank { "Android phone" }
            maker.isBlank() || m.startsWith(maker, ignoreCase = true) -> m
            else -> "$maker $m"
        }
    }

    /** iPhone name for a lockdownd ProductType such as "iPhone16,1"; unknown ones stay as they are. */
    fun iPhoneName(productType: String): String = IPHONES[productType] ?: productType.ifBlank { "iPhone" }

    private val IPHONES = mapOf(
        "iPhone12,1" to "iPhone 11", "iPhone12,3" to "iPhone 11 Pro", "iPhone12,5" to "iPhone 11 Pro Max",
        "iPhone12,8" to "iPhone SE (2nd gen)",
        "iPhone13,1" to "iPhone 12 mini", "iPhone13,2" to "iPhone 12", "iPhone13,3" to "iPhone 12 Pro", "iPhone13,4" to "iPhone 12 Pro Max",
        "iPhone14,4" to "iPhone 13 mini", "iPhone14,5" to "iPhone 13", "iPhone14,2" to "iPhone 13 Pro", "iPhone14,3" to "iPhone 13 Pro Max",
        "iPhone14,6" to "iPhone SE (3rd gen)", "iPhone14,7" to "iPhone 14", "iPhone14,8" to "iPhone 14 Plus",
        "iPhone15,2" to "iPhone 14 Pro", "iPhone15,3" to "iPhone 14 Pro Max", "iPhone15,4" to "iPhone 15", "iPhone15,5" to "iPhone 15 Plus",
        "iPhone16,1" to "iPhone 15 Pro", "iPhone16,2" to "iPhone 15 Pro Max",
        "iPhone17,3" to "iPhone 16", "iPhone17,4" to "iPhone 16 Plus", "iPhone17,1" to "iPhone 16 Pro", "iPhone17,2" to "iPhone 16 Pro Max",
        "iPhone17,5" to "iPhone 16e",
        "iPhone18,3" to "iPhone 17", "iPhone18,1" to "iPhone 17 Pro", "iPhone18,2" to "iPhone 17 Pro Max", "iPhone18,4" to "iPhone Air",
    )
}
