package com.epi.nfctester.desktop

import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.epi.nfctester.ui.NfcTesterApp
import com.epi.nfctester.ui.PlatformInfo

fun main() = application {
    Window(onCloseRequest = ::exitApplication, title = "NFC Payment Tester", state = rememberWindowState(width = 1200.dp, height = 800.dp)) {
        NfcTesterApp(PlatformInfo.DESKTOP)
    }
}
