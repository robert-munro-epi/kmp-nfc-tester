package com.epi.nfctester.desktop

import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.epi.nfctester.transport.pcsc.PcscTransport
import com.epi.nfctester.ui.NfcTesterApp
import com.epi.nfctester.ui.PlatformInfo
import com.epi.nfctester.ui.ProtocolCameraLink
import com.epi.nfctester.ui.TransportOption
import java.io.File

private const val MAC_PCSC = "/System/Library/Frameworks/PCSC.framework/Versions/Current/PCSC"

fun main() {
    configureSmartcardIo()
    val platform = PlatformInfo.DESKTOP.copy(
        transports = listOf(
            TransportOption("pcsc", "USB reader (PC/SC)", { PcscTransport() }, open = { (it as PcscTransport).open() }),
            TransportOption.DEMO,
        ),
        reports = FileReportStore(Workspace.reportsDir()),
        scenarios = FileScenarioStore(Workspace.scenariosDir()),
        phoneScreen = AdbPhoneScreen(),
        camera = UsbCameraPhones().let { usb -> ProtocolCameraLink({ usb.endpoints() }, { usb.hint() }) },
        appVersion = APP_VERSION,
    )
    application {
        Window(onCloseRequest = ::exitApplication, title = "NFC Payment Tester", state = rememberWindowState(width = 1280.dp, height = 860.dp)) {
            NfcTesterApp(platform)
        }
    }
}

/** Must run before the first `javax.smartcardio` call (03-transport.md section 3.5). */
private fun configureSmartcardIo() {
    // Raw parity with the Python tool: the scenario handles 61XX / 6CXX itself.
    System.setProperty("sun.security.smartcardio.t0GetResponse", "false")
    System.setProperty("sun.security.smartcardio.t1GetResponse", "false")
    if (System.getProperty("sun.security.smartcardio.library") == null && File(MAC_PCSC).exists()) {
        System.setProperty("sun.security.smartcardio.library", MAC_PCSC)
    }
}

const val APP_VERSION = "1.0.0"
