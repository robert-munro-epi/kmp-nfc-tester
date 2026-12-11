package com.epi.nfctester.emv.decode

import com.epi.nfctester.emv.dictionary.TagDictionary
import com.epi.nfctester.emv.toHex

/** One line of readable text for a primitive tag value, from its dictionary format (04-emv-engine.md section 7). */
object ValueFormat {
    private val DATES = setOf(0x9AL, 0x5F24L, 0x5F25L)
    private val AMOUNTS = setOf(0x9F02L, 0x9F03L)
    private val CURRENCIES = setOf(0x5F2AL, 0x9F42L)
    private val COUNTRIES = setOf(0x9F1AL, 0x5F28L)

    private val currencyNames = mapOf(
        "978" to "EUR", "826" to "GBP", "840" to "USD", "756" to "CHF", "208" to "DKK", "752" to "SEK", "578" to "NOK",
        "985" to "PLN",
    )
    private val countryNames = mapOf(
        "056" to "Belgium", "250" to "France", "276" to "Germany", "528" to "Netherlands", "442" to "Luxembourg",
        "826" to "United Kingdom", "840" to "United States", "724" to "Spain", "380" to "Italy", "040" to "Austria",
    )

    fun text(tag: Long, value: ByteArray): String? {
        val digits = value.toHex()
        return when {
            value.isEmpty() -> "empty"
            tag in DATES && value.size == 3 -> "20${digits.take(2)}-${digits.substring(2, 4)}-${digits.substring(4, 6)}"
            tag == 0x9F21L && value.size == 3 -> "${digits.take(2)}:${digits.substring(2, 4)}:${digits.substring(4, 6)}"
            tag in AMOUNTS -> digits.trimStart('0').ifEmpty { "0" }.padStart(3, '0').let { "${it.dropLast(2)}.${it.takeLast(2)} (minor units ${it.trimStart('0').ifEmpty { "0" }})" }
            tag in CURRENCIES -> digits.takeLast(3).let { "$it ${currencyNames[it] ?: ""}".trim() }
            tag in COUNTRIES -> digits.takeLast(3).let { "$it ${countryNames[it] ?: ""}".trim() }
            tag == 0x5AL -> maskPan(digits.trimEnd('F'))
            else -> when (TagDictionary[tag]?.format) {
                "n" -> digits
                "cn" -> digits.trimEnd('F')
                "an", "ans" -> value.printable()
                else -> null
            }
        }
    }

    private fun ByteArray.printable(): String = map { b ->
        val c = b.toInt() and 0xFF
        if (c in 0x20..0x7E) c.toChar() else '.'
    }.joinToString("").let { "\"$it\"" }
}
