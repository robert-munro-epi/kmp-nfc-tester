package com.epi.nfctester.transport.pcsc

import com.epi.nfctester.transport.Capability

/** How a reader switches the RF field (03-transport.md section 3.3). */
enum class FieldMethod(val label: String) {
    PN532("PN532 command"),
    PART3("PC/SC Part 3 session"),
    ESCAPE("escape command"),
}

enum class FirmwareQuery { PN532_APDU, ACS_ESCAPE }

/** Model specific behaviour (03-transport.md section 3.4). */
data class ReaderProfile(
    val model: String,
    val fieldMethods: List<FieldMethod>,
    val firmware: FirmwareQuery?,
    val ledHelp: String?,
    val verified: Boolean,
) {
    val capabilities: Set<Capability> = buildSet {
        add(Capability.TRANSMIT)
        add(Capability.PRESENCE_WITHOUT_APDU)
        add(Capability.READER_IDLE)
        if (fieldMethods.isNotEmpty()) add(Capability.FIELD_CONTROL)
        if (firmware != null) add(Capability.FIRMWARE_INFO)
        if (FieldMethod.ESCAPE in fieldMethods || firmware == FirmwareQuery.ACS_ESCAPE) add(Capability.ESCAPE_COMMANDS)
    }

    companion object {
        val ACR122U = ReaderProfile("ACR122U", listOf(FieldMethod.PN532), FirmwareQuery.PN532_APDU, "Red when idle, green flash when a phone is detected", verified = true)
        val ACR1552U = ReaderProfile("ACR1552U", listOf(FieldMethod.PART3, FieldMethod.ESCAPE), FirmwareQuery.ACS_ESCAPE, "Blue LED", verified = false)

        /** Field control still to be taken from the Identiv manual and verified (03 section 3.4), so generic behaviour for now. */
        val UTRUST_3700F = ReaderProfile("uTrust 3700 F", emptyList(), null, null, verified = false)
        val GENERIC = ReaderProfile("Generic PC/SC reader", emptyList(), null, null, verified = false)

        /** Null for readers that cannot talk to a phone (SAM slots). */
        fun forName(name: String): ReaderProfile? {
            val upper = name.uppercase()
            return when {
                "SAM" in upper -> null
                "ACR122" in upper -> ACR122U
                "ACR1552" in upper -> ACR1552U
                "3700 F" in upper || "3700F" in upper -> UTRUST_3700F
                else -> GENERIC
            }
        }

        /** Known models first, then generic readers, keeping PC/SC order. */
        fun choose(names: List<String>): Pair<String, ReaderProfile>? =
            names.mapNotNull { n -> forName(n)?.let { n to it } }.sortedBy { if (it.second == GENERIC) 1 else 0 }.firstOrNull()
    }
}
