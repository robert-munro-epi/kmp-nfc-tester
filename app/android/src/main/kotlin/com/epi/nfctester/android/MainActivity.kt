package com.epi.nfctester.android

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.epi.nfctester.ui.NfcTesterApp
import com.epi.nfctester.ui.PlatformInfo

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { NfcTesterApp(PlatformInfo.ANDROID) }
    }
}
