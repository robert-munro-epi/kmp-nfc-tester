package com.epi.nfctester.ui

import com.epi.nfctester.transport.Capability

/** What the host app tells the shared UI about the platform it runs on. */
data class PlatformInfo(val name: String, val capabilities: Set<Capability>) {
    companion object {
        /** Desktop with a PC/SC reader (03-transport.md capability matrix). */
        val DESKTOP = PlatformInfo(
            "macOS desktop",
            setOf(Capability.TRANSMIT, Capability.PRESENCE_WITHOUT_APDU, Capability.FIELD_CONTROL, Capability.READER_IDLE, Capability.FIRMWARE_INFO, Capability.ESCAPE_COMMANDS),
        )

        /** Android phone as the terminal, IsoDep reader mode. */
        val ANDROID = PlatformInfo("Android", setOf(Capability.TRANSMIT, Capability.READER_IDLE))
    }
}
