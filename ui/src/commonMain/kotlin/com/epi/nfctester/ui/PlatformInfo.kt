package com.epi.nfctester.ui

import com.epi.nfctester.transport.Capability
import com.epi.nfctester.transport.NfcTransport
import com.epi.nfctester.transport.fake.FakeTransport

/** What the host app tells the shared UI about the platform it runs on. */
data class PlatformInfo(
    val name: String,
    val capabilities: Set<Capability>,
    /** Transports the tester can pick, the first one is the default. */
    val transports: List<TransportOption> = listOf(TransportOption.DEMO),
    /** Where reports go. Null: reports are not saved on this platform yet. */
    val reports: ReportStore? = null,
    val appVersion: String = "",
    /** Opens the share sheet with a text, where the platform has one (Android). */
    val share: ((subject: String, text: String) -> Unit)? = null,
    /** Keeps the screen on while a run or check is going (Android). */
    val keepScreenOn: (Boolean) -> Unit = {},
) {
    companion object {
        /** Desktop with a PC/SC reader (03-transport.md capability matrix). */
        val DESKTOP_CAPABILITIES = setOf(
            Capability.TRANSMIT, Capability.PRESENCE_WITHOUT_APDU, Capability.FIELD_CONTROL,
            Capability.READER_IDLE, Capability.FIRMWARE_INFO, Capability.ESCAPE_COMMANDS,
        )

        val DESKTOP = PlatformInfo("macOS desktop", DESKTOP_CAPABILITIES)

        /** Android phone as the terminal, IsoDep reader mode (03-transport.md section 4). */
        val ANDROID = PlatformInfo("Android", setOf(Capability.TRANSMIT, Capability.PRESENCE_WITHOUT_APDU, Capability.READER_IDLE))
    }
}

/**
 * A way to talk to a phone. [open] runs once after [create] and may throw a
 * [com.epi.nfctester.transport.TransportException] with a tester facing message.
 */
class TransportOption(
    val id: String,
    val label: String,
    val create: () -> NfcTransport,
    val open: suspend (NfcTransport) -> Unit = {},
) {
    companion object {
        /** Simulated Epi wallet, no hardware. The tester places and lifts the phone with buttons. */
        val DEMO = TransportOption("demo", "Demo (simulated wallet)", { FakeTransport() })
    }
}

/** Saves session reports. */
interface ReportStore {
    /** Where reports go, for the UI. */
    val location: String

    /** Writes (or overwrites) `<baseName>.nfcsession.json` and `<baseName>.md`. Returns the Markdown path. */
    fun save(baseName: String, sessionJson: String, markdown: String): String

    /** Saved sessions, newest first, by base name. */
    fun list(): List<String> = emptyList()

    /** The `.nfcsession.json` text of a saved session. */
    fun read(baseName: String): String = error("Reading reports is not supported here")

    /** Deletes both files of a session. */
    fun delete(baseName: String) {}

    /** Shows the files in the file manager (Finder), or shares them (Android), if the platform can. */
    val canReveal: Boolean get() = false
    val revealLabel: String get() = "Show in Finder"

    fun reveal(baseName: String) {}
}
