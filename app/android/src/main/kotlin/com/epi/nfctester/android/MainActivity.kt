package com.epi.nfctester.android

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.enableEdgeToEdge
import com.epi.nfctester.transport.android.ActivityReaderModeHost
import com.epi.nfctester.transport.android.ReaderModeTransport
import com.epi.nfctester.ui.NfcTesterApp
import com.epi.nfctester.ui.PlatformInfo
import com.russhwolf.settings.SharedPreferencesSettings
import com.epi.nfctester.ui.ProtocolCameraLink
import com.epi.nfctester.ui.TransportOption
import kotlinx.coroutines.CompletableDeferred

class MainActivity : ComponentActivity() {
    private lateinit var readerHost: ActivityReaderModeHost
    private var picked: CompletableDeferred<Uri?>? = null
    private val openDocument = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        picked?.complete(uri)
        picked = null
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        readerHost = ActivityReaderModeHost(this)
        val platform = PlatformInfo.ANDROID.copy(
            transports = listOf(
                TransportOption("android", "This phone's NFC (reader mode)", { ReaderModeTransport(readerHost) }, open = { (it as ReaderModeTransport).open() }),
                TransportOption.DEMO,
            ),
            reports = AndroidReportStore(this, ::pickDocument),
            scenarios = AndroidScenarioStore(this, ::pickDocument),
            appVersion = packageManager.getPackageInfo(packageName, 0).versionName.orEmpty(),
            share = ::shareText,
            settings = SharedPreferencesSettings(getSharedPreferences("nfc-tester", MODE_PRIVATE)),
            // A camera phone on the same Wi-Fi; there is no adb on the phone.
            camera = ProtocolCameraLink(),
            keepScreenOn = { on ->
                runOnUiThread {
                    if (on) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
            },
        )
        setContent { NfcTesterApp(platform) }
    }

    override fun onResume() {
        super.onResume()
        readerHost.onResume()
    }

    override fun onPause() {
        readerHost.onPause()
        super.onPause()
    }

    private suspend fun pickDocument(): Uri? {
        picked?.cancel()
        val result = CompletableDeferred<Uri?>()
        picked = result
        openDocument.launch(arrayOf("application/json", "text/plain", "text/markdown", "text/*", "application/octet-stream"))
        return result.await()
    }

    private fun shareText(subject: String, text: String) {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_TEXT, text)
        }
        startActivity(Intent.createChooser(send, subject))
    }
}
