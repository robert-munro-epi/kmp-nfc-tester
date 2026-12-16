package com.epi.nfctester.camera

import androidx.compose.ui.window.ComposeUIViewController
import platform.UIKit.UIApplication
import platform.UIKit.UIDevice
import platform.UIKit.UIViewController

/** Entry point for the iOS app shell (camera/ios). */
@Suppress("unused", "FunctionName")
fun MainViewController(): UIViewController {
    // The camera phone sits on a stand for the whole test session.
    UIApplication.sharedApplication.idleTimerDisabled = true
    return ComposeUIViewController { CameraApp(model = UIDevice.currentDevice.name) }
}
