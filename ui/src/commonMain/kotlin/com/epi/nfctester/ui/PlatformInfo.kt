package com.epi.nfctester.ui

import com.epi.nfctester.camera.TappedPhoto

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
    /** Editable scenario files. Null: only the bundled scenarios, read only. */
    val scenarios: ScenarioStore? = null,
    /** Keeps the screen on while a run or check is going (Android). */
    val keepScreenOn: (Boolean) -> Unit = {},
    /** Screenshots of the phone under test (desktop: adb). Null: not available here. */
    val phoneScreen: PhoneScreen? = null,
    /** Photos of the phone under test from a second phone running the camera app. Null: not available here. */
    val camera: CameraLink? = null,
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

    /** Lets the tester pick a report to import (Markdown or `.nfcsession.json`): file name and text, or null if cancelled. */
    suspend fun pickImport(): Pair<String, String>? = null

    val canImport: Boolean get() = false

    /** Deletes both files of a session. */
    fun delete(baseName: String) {}

    /** Shows the files in the file manager (Finder), or shares them (Android), if the platform can. */
    val canReveal: Boolean get() = false
    val revealLabel: String get() = "Show in Finder"

    fun reveal(baseName: String) {}

    /** Writes a snapshot image of session [baseName]. Returns its path relative to the session file, or null if images are not kept here. */
    fun saveImage(baseName: String, name: String, png: ByteArray): String? = null

    /** Reads an image by the relative path [saveImage] returned. */
    fun readImage(baseName: String, path: String): ByteArray? = null
}

/** Takes screenshots of the phone under test (06-ui-ux.md section 2.12). Failures throw [SnapshotException]. */
interface PhoneScreen {
    /** How, for the UI, for example "adb". */
    val label: String

    suspend fun devices(): List<PhoneDevice>

    suspend fun capture(serial: String): PhoneShot
}

/** A connected phone. [problem]: why it cannot be used, for example USB debugging not allowed yet. */
class PhoneDevice(val serial: String, val name: String, val problem: String? = null)

/** [blank]: every pixel is black, which is what Android returns when the app on screen blocks screenshots. */
class PhoneShot(val png: ByteArray, val blank: Boolean)

class SnapshotException(message: String) : Exception(message)

/** Talks to the camera app on a second phone (06-ui-ux.md section 2.12). Failures throw [SnapshotException]. */
interface CameraLink {
    /** Camera phones found: over USB (adb, usbmuxd) and the Wi-Fi address set in [address]. */
    suspend fun cameras(): List<CameraDevice>

    /** A JPEG photo from camera [id]. */
    suspend fun shoot(id: String): ByteArray

    /** "host:port" of a camera phone on Wi-Fi, empty for none. */
    var address: String

    /** The camera phone's clock in epoch ms, to place tapped photos; null when not supported. */
    suspend fun clock(id: String): Long? = null

    /** Removes and returns the oldest photo tapped on the camera phone's screen, null when none. */
    suspend fun next(id: String): TappedPhoto? = null
}

/** [adbSerial]: the camera phone is also on adb, so adb screenshots of the phone under test skip it. */
class CameraDevice(val id: String, val name: String, val via: String, val adbSerial: String? = null)
